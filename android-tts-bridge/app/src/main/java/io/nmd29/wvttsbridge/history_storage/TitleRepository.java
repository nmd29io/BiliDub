package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.infrastructure.SingleFlight;
import io.nmd29.wvttsbridge.narration.Softsub;
import io.nmd29.wvttsbridge.narration.TtsChoices;

import android.content.Context;
import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;
import org.json.JSONArray;

/** Shared title translation strategy, cache and single-flight requests for every surface. */
public final class TitleRepository {
    public static final String PREF="feedTranslateTitles";
    public static boolean enabled(Context c){return TtsChoices.prefs(c).getBoolean(PREF,true);}
    public static void setEnabled(Context c,boolean value){TtsChoices.prefs(c).edit().putBoolean(PREF,value).apply();AppEvents.publish(AppEvents.Change.TITLES);}
    public static boolean enabled(Context c,String list){return list.isEmpty()?enabled(c):TtsChoices.prefs(c).getBoolean(PREF+"."+list,enabled(c));}
    public static void setEnabled(Context c,String list,boolean value){TtsChoices.prefs(c).edit().putBoolean(PREF+"."+list,value).apply();AppEvents.publish(AppEvents.Change.TITLE_LIST);}
    public static String profile(Context c){try{return Settings.manual(c.getFilesDir()).cacheProfile();}catch(Exception e){return "";}}
    public interface Result {void batch(Map<String,String> translated);void done(String error);}
    private static final LinkedHashMap<String,String> cache=new LinkedHashMap<>(128,.75f,true);
    private static final SingleFlight<String,String> flights=new SingleFlight<>();
    public static boolean cardNeeds(TitleRef row){return TitleRef.cardNeeds(row);}
    public static boolean cardMissing(TitleRef row,Map<String,String> known){return TitleRef.cardMissing(row,known);}
    public static List<TitleRef> cardWork(List<? extends TitleRef> rows,Map<String,String> known){return TitleRef.cardWork(rows,known);}
    public static String authorTranslation(TitleRef row,Map<String,String> known){return row.authorEligible()?known.get(row.authorTranslationId()):null;}
    public static String authorMetadata(String metadata,String original,String translated){return TitleRef.withAuthor(metadata,original,translated);}
    public static boolean cardTranslated(TitleRef row,Map<String,String> known){
        String title=known.get(row.titleId()),author=authorTranslation(row,known);
        return title!=null&&!title.equals(row.originalTitle())||author!=null&&!author.equals(row.originalAuthor());
    }
    public static boolean needsTranslation(String title){return TitleRef.hasHan(title);}
    public static boolean needsTranslation(TitleRef row){return needsTranslation(row.originalTitle(),row.multilingual());}
    public static boolean needsTranslation(String text,boolean multilingual){return TitleRef.needsTranslation(text,multilingual);}
    public static boolean supported(Settings config,String text,boolean multilingual){return TitleRef.supported(config.isApi(),text,multilingual);}
    // Preserve existing disk keys for already-normalized titles and current translator profile.
    public static String key(Settings config,String title){return CueContext.hash("feed-title-v1",config.cacheProfile(),TitleRef.normalize(title));}
    private static synchronized String get(String key){return cache.get(key);}
    public static synchronized void clear(){cache.clear();}
    private static synchronized void put(String key,String value,long epoch){
        if(!FeedCache.usable(epoch))return;
        cache.put(key,value);while(cache.size()>512)cache.remove(cache.keySet().iterator().next());
    }
    private static final class Pending {
        final TitleRef row;final String key,flightKey;final SingleFlight.Claim<String> claim;
        Pending(TitleRef row,Settings config,long epoch){this.row=row;key=key(config,row.originalTitle());flightKey=epoch+":"+key;claim=flights.claim(flightKey);}
    }
    public static final class Job {
        private volatile boolean canceled;
        private final boolean manual;private final String list;public Job(){this(false);}public Job(boolean manual){this(manual,"");}public Job(boolean manual,String list){this.manual=manual;this.list=list;}
        public void cancel(){canceled=true;}
        private boolean valid(Context c,long epoch,long revision){return !canceled&&FeedCache.usable(epoch)&&(manual||enabled(c,list))&&revision==AppEvents.titleRevision();}
        public void run(Context c,List<? extends TitleRef> rows,Result result){
            final long epoch=FeedCache.epoch(),revision=AppEvents.titleRevision();
            Softsub source=null;String failure="";try{
                Settings config=manual||!list.isEmpty()?Settings.manual(c.getFilesDir()):Settings.online(c.getFilesDir(),false);
                if(!manual&&!enabled(c,list))return;if(!config.translate)throw new IOException("Bộ dịch đang tắt");
                int size=Math.max(1,Math.min(6,config.batch));
                for(int start=0;start<rows.size()&&valid(c,epoch,revision);start+=size){
                    List<Pending> claims=new ArrayList<>(),misses=new ArrayList<>();
                    Map<String,String> values=new LinkedHashMap<>();
                    Exception batchFailure=null;
                    try{
                        for(int i=start;i<Math.min(start+size,rows.size());i++){
                            TitleRef row=rows.get(i);if(!supported(config,row.originalTitle(),row.multilingual()))continue;
                            String key=key(config,row.originalTitle()),hit=get(key);
                            if(hit==null){hit=FeedCache.title(c,key);if(hit!=null)put(key,hit,epoch);}
                            if(hit!=null){values.put(row.titleId(),hit);continue;}
                            Pending p=new Pending(row,config,epoch);claims.add(p);
                            if(p.claim.owner){
                                // A previous owner may have completed since the initial cache lookup.
                                String late=get(p.key);
                                if(late!=null)flights.finish(p.flightKey,p.claim,late,null);else misses.add(p);
                            }
                        }
                        if(!misses.isEmpty()){
                            // Finish the bounded in-flight batch even if the original UI leaves.
                            // Other subscribers may still need it; later batches will not start.
                            if(!FeedCache.usable(epoch))throw new IOException("Cache đã thay đổi");
                            if(source==null){String secret=ApiSecret.read(c,config);source=new Softsub(config,secret);}
                            JSONArray input=new JSONArray();for(Pending p:misses)input.put(TitleRef.normalize(p.row.originalTitle()));
                            JSONArray output=source.titles(input);
                            for(int i=0;i<misses.size();i++){
                                Pending p=misses.get(i);String value=output.getString(i).trim();
                                if(value.isEmpty()||value.length()>500)value=null;
                                if(value!=null&&FeedCache.usable(epoch)){put(p.key,value,epoch);FeedCache.title(c,p.key,value,epoch);}
                                flights.finish(p.flightKey,p.claim,value,null);
                            }
                        }
                    }catch(Exception e){batchFailure=e;for(Pending p:misses)flights.finish(p.flightKey,p.claim,null,e);}
                    finally{for(Pending p:claims)if(p.claim.owner&&!p.claim.result.isDone())flights.finish(p.flightKey,p.claim,null,new IOException("Không dịch được tiêu đề"));}
                    for(Pending p:claims){
                        if(!valid(c,epoch,revision))break;
                        try{String value=null;while(valid(c,epoch,revision)){try{value=p.claim.result.get(150,TimeUnit.MILLISECONDS);break;}catch(TimeoutException e){/* allow cancellation while joining */}}if(value!=null)values.put(p.row.titleId(),value);}
                        catch(ExecutionException e){if(batchFailure==null)batchFailure=new IOException("Không dịch được tiêu đề",e);}
                    }
                    if(valid(c,epoch,revision)&&!values.isEmpty())result.batch(values);
                    if(batchFailure!=null)throw batchFailure;
                }
            }catch(Exception e){failure="Không dịch được tiêu đề · "+e.getClass().getSimpleName();}
            finally{if(source!=null)source.stop();if(!canceled)result.done(failure);}
        }
    }
}
