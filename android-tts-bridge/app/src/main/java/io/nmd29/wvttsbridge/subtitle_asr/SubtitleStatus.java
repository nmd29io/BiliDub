package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.catalog.VideoListItem;
import io.nmd29.wvttsbridge.catalog.SeriesInfo;
import io.nmd29.wvttsbridge.catalog.XSessionStore;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.playback.VideoId;

import android.content.Context;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Account and exact BV/aid/CID/part scope. URLs are short-lived memory hints, never persisted. */
public final class SubtitleStatus {
    static final long HAS_TTL=24*60*60*1000L,URL_TTL=2*60*1000L;
    private static final LinkedHashMap<String,Record> MEMORY=new LinkedHashMap<>(16,.75f,true);
    public static final class Record {
        public final String bvid,aid,cid;public final int part,state;public final long time,epoch;
        public final BiliSubtitle.Availability hint;
        public Record(TrackInfo i,BiliSubtitle.Availability a,long epoch){this(i.bvid,i.aid,i.cid,i.part,a.state,System.currentTimeMillis(),epoch,a);}
        public Record(String b,String a,String c,int p,int s,long t,long e,BiliSubtitle.Availability h){bvid=b;aid=a;cid=c;part=p;state=s;time=t;epoch=e;hint=h;}
        public boolean fresh(long now){return FeedCache.usable(epoch)&&time<=now&&(state==BiliSubtitle.Availability.NONE||now-time<=HAS_TTL);}
        public boolean matches(String a,String c,int p){return part==p&&(a.isEmpty()||aid.equals(a))&&(c.isEmpty()||cid.equals(c));}
        public BiliSubtitle.Availability playbackHint(){
            if(state==BiliSubtitle.Availability.NONE)return new BiliSubtitle.Availability(state,"",Collections.emptyList());
            return System.currentTimeMillis()-time<=URL_TTL?hint:null;
        }
    }
    private static String key(String scope,String bvid,int part){return CueContext.hash("subtitle-status-v1",scope,bvid,Integer.toString(part));}
    private static synchronized Record memory(String key){Record r=MEMORY.get(key);if(r!=null&&!r.fresh(System.currentTimeMillis())){MEMORY.remove(key);return null;}if(r!=null&&r.hint!=null&&System.currentTimeMillis()-r.time>URL_TTL){r=new Record(r.bvid,r.aid,r.cid,r.part,r.state,r.time,r.epoch,null);MEMORY.put(key,r);}return r;}
    private static synchronized void remember(String key,Record r){MEMORY.put(key,r);while(MEMORY.size()>512)MEMORY.remove(MEMORY.keySet().iterator().next());}
    public static final int CC=1,MIC=2,TRANSLATED=4,NO_CC=8,RAW_CC=16;
    public static int progress(int flags){return (flags&32)!=0?(flags>>>8)&127:-1;}
    public static int asrProgress(int flags){return ((flags>>>16)&127)-1;}
    private static final long BADGE_TTL=60_000;
    private static final LinkedHashMap<String,Badge> BADGE_MEMORY=new LinkedHashMap<>(32,.75f,true);
    private static final class Badge {
        int flags,hint=-1,wantedHint=-1;long at,revision=-1;boolean pending;
        final List<java.util.function.IntConsumer> listeners=new ArrayList<>();
    }
    private static final java.util.concurrent.Executor BADGES=new java.util.concurrent.ThreadPoolExecutor(1,1,0L,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.ArrayBlockingQueue<>(96),r->new Thread(r,"subtitle-badges"),new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
    public static final class BadgeRef {
        final VideoId id;final String account,cid,aid;final long epoch;public final String key;
        public boolean bili(){return !id.isX()&&!id.isWeb();}
        BadgeRef(VideoId id,String account,String cid,String aid){this.id=id;this.account=account;this.cid=cid;this.aid=aid;epoch=FeedCache.epoch();key=CueContext.hash("badge-v2",id.route(),account,cid,aid,Long.toString(epoch));}
    }
    private static String account(Context app,VideoId id){return id.isX()?XSessionStore.scope(app):id.isWeb()?"web-public":BiliAccountStore.feedScope(app);}
    public static BadgeRef badgeRef(Context app,Object entry){
        try{String cid="",aid="";VideoId id=null;
        if(entry instanceof WatchEntry){WatchEntry e=(WatchEntry)entry;id=e.videoId;cid=e.cid;aid=e.aid;}
        else if(entry instanceof SeriesInfo.Episode){SeriesInfo.Episode e=(SeriesInfo.Episode)entry;id=VideoId.fromRoute(e.route);cid=e.cid;}
        else if(entry instanceof VideoListItem){VideoListItem e=(VideoListItem)entry;id=VideoId.parse(e.url());if(e instanceof BiliFeed.Item){cid=((BiliFeed.Item)e).cid;aid=((BiliFeed.Item)e).aid;}}
        return id==null?null:new BadgeRef(id,account(app,id),cid,aid);
        }catch(Exception ignored){return null;}
    }
    private static int withHint(int flags,int hint){
        if((flags&RAW_CC)!=0)return (flags&~NO_CC)|CC;
        if(hint==BiliSubtitle.Availability.HAS)return (flags&~NO_CC)|CC;
        if(hint==BiliSubtitle.Availability.NONE)return (flags&~CC)|NO_CC;
        return flags;
    }
    /** Main-thread projection: keep completed values during a background refresh. */
    public static int peekBadge(BadgeRef ref,int hint){
        Badge b=ref==null?null:BADGE_MEMORY.get(ref.key);return withHint(b==null?0:b.flags,hint);
    }
    public static void badges(Context c,BadgeRef ref,int hint,java.util.function.IntConsumer done){
        if(ref==null)return;
        Context app=c.getApplicationContext();
        long revision=io.nmd29.wvttsbridge.shell.AppEvents.subtitleRevision();
        Badge b=BADGE_MEMORY.get(ref.key);
        if(b==null){b=new Badge();BADGE_MEMORY.put(ref.key,b);}
        final Badge entry=b;b.wantedHint=hint;b.flags=withHint(b.flags,hint);
        if(!b.pending&&b.at>0&&b.revision==revision&&b.hint==hint&&System.currentTimeMillis()-b.at<BADGE_TTL){done.accept(withHint(b.flags,hint));return;}
        if(b.listeners.size()>=32)b.listeners.remove(0);
        b.listeners.add(done);
        if(b.pending)return;
        b.pending=true;
        try{BADGES.execute(()->{
            int result=withHint(0,hint);boolean success=false;
            try{
                VideoId id=ref.id;String cid=ref.cid,aid=ref.aid,bv=id.key;if(id.isX()||id.isWeb())result|=NO_CC;
                if(!id.isX()&&!id.isWeb()){
                    Record record=id.key.startsWith("BV")?read(app,ref.account,id.key,ref.aid,cid,id.part):cid.isEmpty()?null:readCid(app,ref.account,ref.aid,cid,id.part);
                    if(record!=null){result=withHint(result,record.state);cid=record.cid;aid=record.aid;bv=record.bvid;}
                }
                DiskCache disk=DiskCache.get(app);
                int translated=disk.mediaBadge(id.route(),cid);
                if(translated==0&&id.key.startsWith("BV")&&!cid.isEmpty()){
                    Settings settings=Settings.load(app.getFilesDir());
                    for(String lang:new String[]{"zh","vi"})if(disk.hasCueScope(DiskCache.cueScope(settings,CueContext.hash("cue-group-v1",id.key,cid,lang)))){translated|=1;break;}
                }
                if((translated&1)!=0&&(result&NO_CC)==0)result|=CC;
                AsrSegmentCache.Badge asr=AsrSegmentCache.badge(app,id.route(),ref.account,cid);
                if(asr.present)result|=MIC|((asr.percent+1)<<16);
                if(translated!=0)result|=TRANSLATED;
                // Validated raw cues can survive a missing/expired catalogue record.
                if(!id.isX()&&!id.isWeb()&&!cid.isEmpty()&&!aid.isEmpty()){
                    int mb=new io.nmd29.wvttsbridge.settings.AndroidPreferenceStore(app).get(io.nmd29.wvttsbridge.settings.PreferenceStore.SUBTITLE_CACHE_MB);
                    JSONObject raw=new SubtitleCache(new java.io.File(app.getCacheDir(),"raw-subtitles")).badgeTrack(id.route(),aid,cid,id.part,ref.account,mb);
                    if(raw!=null){
                        result=(result&~NO_CC)|CC|RAW_CC;
                        JSONArray cues=raw.getJSONArray("cues");String[] lines=new String[cues.length()];double[] starts=new double[lines.length];
                        for(int i=0;i<lines.length;i++){JSONArray cue=cues.getJSONArray(i);starts[i]=cue.getDouble(0);lines[i]=cue.getString(2);}
                        Settings active=Settings.load(app.getFilesDir());String lang=raw.getString("source");
                        int count=disk.cachedCueCount(DiskCache.cueScope(active,CueContext.hash("cue-group-v1",bv,cid,lang)),CueContext.keys(lines,starts));
                        int percent=lines.length==0?0:count==lines.length?100:Math.min(99,(int)(100L*count/lines.length));result|=32|percent<<8;
                    }
                }
                success=true;
            }catch(Exception ignored){}
            final int value=result;final boolean ok=success;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                entry.pending=false;
                List<java.util.function.IntConsumer> callbacks=new ArrayList<>(entry.listeners);entry.listeners.clear();
                if(!FeedCache.usable(ref.epoch)||!ref.account.equals(account(app,ref.id))){BADGE_MEMORY.remove(ref.key);return;}
                if(revision!=io.nmd29.wvttsbridge.shell.AppEvents.subtitleRevision()||hint!=entry.wantedHint){
                    for(java.util.function.IntConsumer callback:callbacks)badges(app,ref,entry.wantedHint,callback);return;
                }
                if(ok){int original=value&(CC|NO_CC);entry.flags=original==0&&(entry.flags&RAW_CC)==0?value|(entry.flags&(CC|NO_CC)):value;entry.at=System.currentTimeMillis();entry.revision=revision;entry.hint=hint;}
                int shown=withHint(entry.flags,hint);
                for(java.util.function.IntConsumer callback:callbacks)callback.accept(shown);
                trimBadges();
            });
        });}catch(java.util.concurrent.RejectedExecutionException ignored){entry.pending=false;entry.listeners.clear();trimBadges();}
    }
    private static void trimBadges(){
        Iterator<Map.Entry<String,Badge>> it=BADGE_MEMORY.entrySet().iterator();
        while(BADGE_MEMORY.size()>768&&it.hasNext())if(!it.next().getValue().pending)it.remove();
    }
    public static int state(String scope,VideoListItem row){return row instanceof BiliFeed.Item?state(scope,(BiliFeed.Item)row):-1;}
    public static int state(String scope,BiliFeed.Item i){Record r=memory(key(scope,i.id,1));return r!=null&&r.matches(i.aid,i.cid,1)?r.state:BiliSubtitle.Availability.UNKNOWN;}
    public static Record read(Context c,String scope,String b,String a,String cid,int part){
        String k=key(scope,b,part);Record r=memory(k);
        if(r!=null)return r.matches(a,cid,part)?r:null;
        long epoch=FeedCache.epoch();
        try{
            byte[] bytes=FeedCache.subtitleStatus(c,k);if(bytes==null)return null;
            JSONObject j=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            int state=j.getInt("state");if(state!=BiliSubtitle.Availability.HAS&&state!=BiliSubtitle.Availability.NONE)return null;
            r=new Record(j.getString("bv"),j.getString("aid"),j.getString("cid"),j.getInt("part"),state,j.getLong("time"),epoch,null);
            if(!r.bvid.equals(b)||!r.aid.matches("[1-9][0-9]{0,19}")||!r.cid.matches("[1-9][0-9]{0,19}")||!r.matches(a,cid,part)||!r.fresh(System.currentTimeMillis()))return null;
            remember(k,r);return r;
        }catch(Exception e){return null;}
    }
    private static String cidKey(String scope,String cid){return CueContext.hash("subtitle-cid-v1",scope,cid);}
    private static Record readCid(Context c,String scope,String aid,String cid,int part){
        if(!cid.matches("[1-9][0-9]{0,19}"))return null;
        try{
            byte[] bytes=FeedCache.subtitleStatus(c,cidKey(scope,cid));if(bytes==null)return null;
            JSONObject j=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            Record r=new Record(j.getString("bv"),j.getString("aid"),j.getString("cid"),j.getInt("part"),j.getInt("state"),j.getLong("time"),FeedCache.epoch(),null);
            return r.matches(aid,cid,part)&&r.fresh(System.currentTimeMillis())&&(r.state==BiliSubtitle.Availability.HAS||r.state==BiliSubtitle.Availability.NONE)?r:null;
        }catch(Exception ignored){return null;}
    }
    public static void save(Context c,String scope,TrackInfo i,BiliSubtitle.Availability a,long epoch){
        if(a.state==BiliSubtitle.Availability.UNKNOWN||!FeedCache.usable(epoch)||!scope.equals(BiliAccountStore.feedScope(c)))return;
        Record r=new Record(i,a,epoch);String k=key(scope,i.bvid,i.part);Record previous=memory(k);remember(k,r);
        try{JSONObject j=new JSONObject().put("bv",i.bvid).put("aid",i.aid).put("cid",i.cid).put("part",i.part).put("state",r.state).put("time",r.time);
            byte[] encoded=j.toString().getBytes(StandardCharsets.UTF_8);FeedCache.subtitleStatus(c,k,encoded,epoch);FeedCache.subtitleStatus(c,cidKey(scope,i.cid),encoded,epoch);
            if(previous==null||previous.state!=r.state||!previous.matches(i.aid,i.cid,i.part))io.nmd29.wvttsbridge.shell.AppEvents.publish(io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE);
        }catch(Exception ignored){}
    }
}
