package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import org.json.*;

/** One active track. Only the render worker can block on network or TTS. */
public final class Playback {
    public static final class RenderFailure extends java.io.IOException {
        public RenderFailure(String message,Throwable cause){super(message,cause);}
    }
    public interface Renderer {
        byte[] render(String source,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception;
        default void translateOnly(String source,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception{throw new UnsupportedOperationException("Translate-only renderer unavailable");}
        default byte[] renderContext(String source,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{return render(source,lines,translated);}
        default byte[] renderContext(String source,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> translated,SpeechTextRules rules)throws Exception{return renderContext(source,lines,ctx,translated);}
        default void translateContext(String source,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{translateOnly(source,lines,translated);}
        default Map<Integer,String> restore(String track,String source){return Collections.emptyMap();}
        default Map<Integer,String> restore(String track,String source,String group,String[] keys){return restore(track,source);}
        default boolean deferRestore(){return false;}
        default int batchSize(){return 8;}
        default boolean translating(){return false;}
        default int[] translatingRange(){return new int[0];}
        default boolean synthesizing(){return false;}
        default boolean supportsMergedSpeech(){return false;}
        default byte[] synthesizeSpoken(String source,String spoken,CueContext ctx)throws Exception{throw new UnsupportedOperationException();}
        default void cancel(){}
    }
    // A successfully translated cue which intentionally has no narration.
    static final byte[] SILENT_AUDIO=new byte[0];
    public interface Captions {
        void show(String previous,String current,String original,String next,boolean inCue);
        default void transcript(String id,int count,int row,long revision,boolean playing){}
        default void connection(boolean estimated,boolean pending){}
    }
    public static final class Row {
        public final double start;
        public final String original,text;
        public final java.util.List<SpeechTextRules.Mark> marks;
        public final boolean failed,music;
        public Row(double start,String original,String text,boolean failed,boolean music,java.util.List<SpeechTextRules.Mark> marks){this.start=start;this.original=original;this.text=text;this.failed=failed;this.music=music;this.marks=marks;}
    }
    private final Captions captions;
    private final java.util.function.Consumer<String> log;
    private double[] cueEnds;
    private String[] translated;
    private boolean estimated,localPause,nativeMode;
    private int captionRow=-1;
    private boolean browserVisible=true;
    private void hide(){captionRow=-1;if(captions==null)return;captions.show("","","","",false);captions.transcript(null,0,0,revision,false);captions.connection(false,false);}
    private String trackKey="",cacheGroup="";private String[] cueKeys=new String[0];
    private String route="",sourceStatus="Chưa nhận video";
    private TrackInfo metadata;
    private long revision,command,lastPlayBlocked,asrGeneration;
    private boolean incrementalAsr;private String[] asrLanguages=new String[0];
    private Runnable asrSeekListener;
    private int pendingCue=-1;
    private String pendingAction;
    private boolean desiredPlaying;
    private boolean[] failed;
    // 0 = not classified yet; 1 = dialogue; 2 = marked music (including legacy cached flags).
    private byte[] music;
    private static final byte MUSIC_UNKNOWN=0, MUSIC_NO=1, MUSIC_YES=2;
    private boolean isMusic(int at){
        if(music[at]==MUSIC_UNKNOWN)music[at]=MusicCue.isMusic(lines[at])?MUSIC_YES:MUSIC_NO;
        return music[at]==MUSIC_YES;
    }
    private boolean skipMusic;
    private long retryAt;
    private int retryCue=-1,retryCount;
    private Future<?> renderTask,restoreTask;
    private final ExecutorService restoreWorker=Executors.newSingleThreadExecutor();
    private boolean restorePending;
    private long restoreGeneration;
    private SessionTrace trace=SessionTrace.OFF;
    public synchronized void setTrace(SessionTrace value){trace=value;}
    private String renderError="",manualRetryStatus="";
    private int manualRetryCue=-1;
    public synchronized String retryStatus(){return manualRetryStatus;}
    public synchronized String renderError(){return renderError;}
    public synchronized String language(){return lines==null?null:source;}
    private boolean voiceEnabled=true;
    public synchronized void setVoiceEnabled(boolean enabled){if(voiceEnabled!=enabled){voiceEnabled=enabled;refreshRenderer(true);}}
    public synchronized void refreshRenderer(){refreshRenderer(false);}
    public synchronized void refreshRenderer(boolean keepTranslations){
        renderError="";manualRetryStatus="";manualRetryCue=-1;resetRetry();
        if(lines==null)return;
        double t=seq<0?0:time(clock.getAsLong());
        boolean allowed=prepareAllowed;
        reset();clearCache();
        if(!keepTranslations){cancelRestore();Arrays.fill(translated,null);restoreTranslations();}Arrays.fill(failed,false);revision++;
        prepareAllowed=allowed;index=0;
        while(index<ends.length&&startDeadline(index)<=t)index++;
        tick();
    }
    /** Retry only the current/next cue; retain successfully translated transcript and earlier audio cache. */
    public synchronized boolean retryCurrent(){
        if(closed||lines==null||lines.length==0||seq<0||!prepareAllowed)return false;
        double t=time(clock.getAsLong());int at=0;
        while(at<ends.length&&ends[at]<=t)at++;
        if(at>=lines.length||starts[at]>t+15)return false;
        boolean allowed=prepareAllowed;
        reset();
        // Preserve other successful cues; current audio must be rebuilt even if it had been cached.
        byte[] old=cache.remove(at);if(old!=null)cacheBytes-=old.length;
        for(int i=at;i<failed.length;i++)failed[i]=false;
        renderError="";revision++;index=at;prepareAllowed=allowed;
        manualRetryCue=at;manualRetryStatus="Đang thử lại cue "+(at+1);
        log.accept(manualRetryStatus);tick();return true;
    }
    private CueMergePolicy mergePolicy=new CueMergePolicy(CueMergePolicy.OFF,400,6);
    private final Map<Integer,Integer> groups=new HashMap<>();
    private int mergeGeneration,groupFallbackAt=-1;
    public synchronized void setMergePolicy(CueMergePolicy next){
        if(mergePolicy.same(next))return;
        mergePolicy=next;mergeGeneration++;groupFallbackAt=-1;
        for(int at:new ArrayList<>(groups.keySet()))discardGroup(at);
        if(prepareAllowed&&seq>=0)tick();
    }
    private void discardGroup(int at){
        Integer count=groups.remove(at);if(count!=null)for(int i=at;i<at+count;i++)discard(i);
    }
    private SpeechTextRules textRules=SpeechTextRules.create(false,"","");
    synchronized void setSkipMusic(boolean enabled){if(skipMusic!=enabled)setTextRules(textRules,enabled);}
    private String spoken(int cue,SpeechTextRules rules,boolean skip){
        if(skip&&isMusic(cue))return "";
        return rules.apply(translated[cue]==null?lines[cue]:translated[cue]);
    }
    /** Preserve current speech and scheduler index; replace only future or cached changed audio. */
    public synchronized void setTextRules(SpeechTextRules next,boolean skip){
        SpeechTextRules previous=textRules;boolean oldSkip=skipMusic;
        textRules=next;skipMusic=skip;
        if(lines==null)return;
        for(int at:new ArrayList<>(groups.keySet())){
            int count=groups.get(at);
            for(int i=at;i<at+count;i++)if(!spoken(i,previous,oldSkip).equals(spoken(i,next,skip))){discardGroup(at);break;}
        }
        Set<Integer> candidates=new HashSet<>(cache.keySet());candidates.addAll(audio.keySet());
        if(retryCue>=0)candidates.add(retryCue);
        for(int cue:candidates)if(!spoken(cue,previous,oldSkip).equals(spoken(cue,next,skip))){
            byte[] old=cache.remove(cue);if(old!=null)cacheBytes-=old.length;
            discard(cue);failed[cue]=false;if(retryCue==cue)resetRetry();
        }
        revision++;if(prepareAllowed&&seq>=0)tick();
    }
    public synchronized String sourceStatus(){
        if(lines==null)return sourceStatus;
        return sourceStatus+(nativeMode?(seq<0?"\nChờ MPV":estimated?"\nMPV mất trạng thái · dừng TTS":"\nĐồng bộ MPV"):(seq<0?"\nChờ trạng thái player":estimated?
            playing?"\nTự đồng bộ · ước tính timeline":"\nMất heartbeat · timeline tạm dừng":"\nĐồng bộ với player"))
            +(pendingAction!=null?" · Chờ trình duyệt xác nhận":"")+(renderError.isEmpty()?"":"\n"+renderError);
    }
    private void clearTrack(){
        cancelRestore();
        reset();clearCache();id=null;lines=translated=null;starts=ends=cueEnds=null;failed=null;music=null;
        metadata=null;incrementalAsr=false;asrSeekListener=null;asrGeneration++;trackKey=cacheGroup="";cueKeys=new String[0];manualRetryCue=-1;manualRetryStatus="";seq=-1;route="";setPlaying(false);desiredPlaying=false;estimated=localPause=nativeMode=false;browserVisible=true;pendingCue=-1;pendingAction=null;resetRetry();renderError="";revision++;
    }
    public synchronized JSONObject source(JSONObject request)throws Exception{
        String state=request.getString("state");
        if(state.equals("searching")){
            String next=TrackInfo.bounded(request.getString("route"),120);
            clearTrack();route=next;id=UUID.randomUUID().toString();
            sourceStatus="Đang tìm phụ đề · "+route;log.accept(sourceStatus);
            return new JSONObject().put("id",id);
        }
        if(!request.getString("id").equals(id))return new JSONObject();
        if(state.equals("close")){clearTrack();sourceStatus="Chưa nhận video";log.accept("Đóng video");}
        else if(lines==null){
            String label;
            switch(state){
                case "mismatch":label="Sai video / timeline";break;
                case "no-track":label="Chưa có phụ đề khả dụng";break;
                case "error":label="Lỗi lấy phụ đề";break;
                default:throw new IllegalArgumentException("Invalid source state");
            }
            sourceStatus=label+" · "+route+"\n"+TrackInfo.bounded(request.optString("message"),200);log.accept(sourceStatus);
        }
        return new JSONObject();
    }
    public synchronized Row row(String session,int at){return row(session,at,true);}
    public synchronized Row rowForSearch(String session,int at){return row(session,at,false);}
    private Row row(String session,int at,boolean classify){
        if(id==null||!id.equals(session)||lines==null||at<0||at>=lines.length)return null;
        SpeechTextRules.Display display=textRules.marked(translated[at]==null?lines[at]:translated[at]);String shown=display.text;
        return new Row(starts[at],lines[at],translated[at]==null&&shown.equals(lines[at])?null:shown,failed[at],classify?isMusic(at):music[at]==MUSIC_YES,display.marks);
    }
    // Bulk transcript search must not classify all cues. Only bound, visible rows ask for music.
    public synchronized boolean rowMusic(String session,int at,Row snapshot){
        if(snapshot==null)return false;
        if(snapshot.music)return true;
        if(id!=null&&id.equals(session)&&lines!=null&&at>=0&&at<lines.length&&starts[at]==snapshot.start&&lines[at].equals(snapshot.original))return isMusic(at);
        return MusicCue.isMusic(snapshot.original);
    }
    private boolean controllable(String session){
        return id!=null&&id.equals(session)&&lines!=null&&prepareAllowed;
    }
    public synchronized boolean seek(String session,int at){
        if(!controllable(session)||row(session,at)==null)return false;
        pendingAction="seek";pendingCue=at;command++;log.accept("Tua tới cue "+(at+1)+" · chờ player");tick();return true;
    }
    public synchronized boolean toggle(String session){
        if(!controllable(session))return false;
        boolean willPlay=pendingAction==null?!desiredPlaying:!"play".equals(pendingAction)&&!"seek".equals(pendingAction);
        pendingAction=willPlay?"play":"pause";pendingCue=-1;command++;desiredPlaying=willPlay;
        if(!willPlay){
            long now=clock.getAsLong();advanceAudio(now);base=time(now);stamp=now;localPause=true;setPlaying(false);output.pause();
        }
        log.accept("Yêu cầu "+(willPlay?"Play · chờ player":"Pause · đã dừng TTS, chờ player"));
        tick();return true;
    }
    private String line(int i){
        if(i<0||i>=lines.length)return "";
        return textRules.display(translated[i]==null?lines[i]:translated[i]);
    }
    // Speech may use a gap, but subtitles keep the original end timestamp.
    private double caption(double t){
        if(captions!=null)captions.connection(estimated,pendingAction!=null);
        int i=Arrays.binarySearch(starts,t);
        if(i<0)i=-i-2;
        while(i+1<starts.length&&starts[i+1]<=t)i++;
        int row=Math.max(0,i);
        if(starts.length==0){captionRow=-1;if(captions!=null)captions.show("","","","",false);return Double.POSITIVE_INFINITY;}
        boolean onTimeline=i>=0&&t<cueEnds[i];
        captionRow=nativeMode&&!onTimeline?-1:row;
        boolean inCue=playing&&onTimeline;
        if(captions!=null){captions.show(line(row-1),line(row),lines[row],line(row+1),inCue);
        captions.transcript(id,lines.length,row,revision,desiredPlaying);}
        return onTimeline?Math.min(cueEnds[i],ends[i]):i+1<starts.length?starts[i+1]:Double.POSITIVE_INFINITY;
    }
    public synchronized Row currentRow(String session){
        return row(session,captionRow);
    }
    public synchronized int rowCount(String session){return id!=null&&id.equals(session)&&lines!=null?lines.length:0;}
    public synchronized int activeRow(String session){return id!=null&&id.equals(session)?captionRow:-1;}
    public synchronized long transcriptRevision(String session){return id!=null&&id.equals(session)?revision:-1;}
    public synchronized int[] translatingRange(){return busy&&renderer.translating()?renderer.translatingRange():new int[0];}
    public synchronized boolean translating(){return busy&&renderer.translating();}
    public synchronized boolean synthesizing(){return busy&&renderer.synthesizing();}
    public synchronized boolean canTranslateComments(){return !busy&&(lines==null||!playing||index>=lines.length||audio.containsKey(index));}
    public synchronized boolean speechActive(){return playing&&activeCue>=0&&output.hasCue(activeCue);}
    private int activeCue=-1;
    private double userRate=1,videoFactor=1,speechRate=1,remaining;
    private long audioStamp,lastAdapt;
    private boolean allowSlow,draining;
    private double lastLoggedSpeech=1,lastLoggedVideo=1;
    private boolean loggedLate;
    private final double[] plannedStarts=new double[AdaptiveDubScheduler.LOOKAHEAD],plannedLengths=new double[AdaptiveDubScheduler.LOOKAHEAD];
    public synchronized double videoFactor(){return videoFactor;}
    private double startDeadline(int cue){return Math.min(ends[cue],limit());}
    private void advanceAudio(long now){
        if(activeCue>=0&&playing)remaining=Math.max(0,remaining-Math.max(0,now-audioStamp)*speechRate/1000);
        if(activeCue>=0){double measured=output.remainingSeconds(activeCue);if(Double.isFinite(measured))remaining=measured;}
        audioStamp=now;
        if(activeCue>=0&&!output.hasCue(activeCue)){activeCue=-1;remaining=0;}
    }
    private double duration(byte[] data,int cue){
        double seconds=AdaptiveDubScheduler.wavSeconds(data);
        return Double.isFinite(seconds)?seconds:Math.max(.1,cueEnds[cue]-starts[cue]);
    }
    private AdaptiveDubScheduler.Plan plan(double t){
        int count=0,i=index;
        while(i<lines.length&&i-index<AdaptiveDubScheduler.LOOKAHEAD&&audio.containsKey(i)){
            byte[] data=audio.get(i);
            if(data.length>0){plannedStarts[count]=starts[i];plannedLengths[count]=duration(data,i);count++;}
            i++;
        }
        double boundary=i<starts.length?starts[i]:limit();
        return AdaptiveDubScheduler.plan(t,userRate,remaining,plannedStarts,plannedLengths,count,boundary,allowSlow&&!draining);
    }
    private void adapt(double t,long now,boolean force){
        AdaptiveDubScheduler.Plan plan=plan(t);
        if(force||now-lastAdapt>=750){
            double nextVideo=playing&&!draining&&(activeCue>=0||index<starts.length&&starts[index]<=t+1.5)?plan.video:1;
            if(playing&&!draining&&index<starts.length)
                nextVideo=Math.min(nextVideo,CueMergePolicy.waitingVideo(t,starts[index],busy&&building==index&&!audio.containsKey(index),allowSlow));
            double nextSpeech=userRate*plan.speech;
            if(activeCue>=0&&playing&&(force||Math.abs(nextSpeech-speechRate)>=.09)){
                try{output.resumeAdaptive(activeCue,nextSpeech);speechRate=nextSpeech;}
                catch(RuntimeException ex){log.accept("Sync · không đổi được tốc độ TTS");}
            }
            videoFactor=nextVideo;lastAdapt=now;
            boolean late=plan.delay>AdaptiveDubScheduler.MAX_DELAY;
            if(Math.abs(plan.speech-lastLoggedSpeech)>.04||Math.abs(nextVideo-lastLoggedVideo)>.04||late!=loggedLate){
                log.accept(String.format(Locale.ROOT,"Sync · lookahead %d · delay %.0f ms · TTS %.2fx · video %.2fx%s",
                    AdaptiveDubScheduler.LOOKAHEAD,plan.delay*1000,plan.speech,nextVideo,!late&&loggedLate?" · Recovered":""));
                lastLoggedSpeech=plan.speech;lastLoggedVideo=nextVideo;loggedLate=late;
            }
        }
    }
    private void stopSpeech(){output.stop();activeCue=-1;remaining=0;videoFactor=1;}
    public interface Output {
        void play(byte[] data,double secondsLeft,double rate)throws Exception;
        void pause();
        void resume(double secondsLeft,double rate);
        void stop();
        default boolean supportsOverlap(){return false;}
        default boolean hasCue(int cue){return true;}
        default void playCue(int cue,byte[] data,double natural,double hard,double rate)throws Exception{play(data,natural,rate);}
        default void resumeCue(int cue,double natural,double hard,double rate){resume(natural,rate);}
        default void stopCue(int cue){stop();}
        default void playAdaptive(int cue,byte[] data,double rate)throws Exception{playCue(cue,data,3600,3600,rate);}
        default void resumeAdaptive(int cue,double rate){resumeCue(cue,3600,3600,rate);}
        default void onCompletion(Runnable listener){}
        default double remainingSeconds(int cue){return Double.NaN;}
    }
    private final Renderer renderer;
    private final Output output;
    private final LongSupplier clock;
    private java.util.function.Consumer<Boolean> runningChanged=run->{};
    public synchronized void onRunningChanged(java.util.function.Consumer<Boolean> listener){runningChanged=listener;}
    private void setPlaying(boolean value){if(playing!=value){playing=value;runningChanged.accept(value);}}
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1);
    { timer.setRemoveOnCancelPolicy(true); }
    private ScheduledFuture<?> alarm;
    private final Map<Integer,byte[]> audio=new HashMap<>();
    private final LinkedHashMap<Integer,byte[]> cache=new LinkedHashMap<>(16,.75f,true);
    private int cacheBytes;
    private static final int CACHE_LIMIT=12*1024*1024;
    private void clearCache(){cache.clear();cacheBytes=0;}
    private void remember(int cue,byte[] data){
        if(data!=SILENT_AUDIO&&data.length==0||data.length>CACHE_LIMIT)return;
        byte[] old=cache.put(cue,data);cacheBytes+=data.length-(old==null?0:old.length);
        while(cacheBytes>CACHE_LIMIT||cache.size()>2048){Integer first=cache.keySet().iterator().next();cacheBytes-=cache.remove(first).length;}
    }
    private void resetRetry(){retryAt=0;retryCue=-1;retryCount=0;}
    private void cancelRender(){
        Future<?> task=renderTask;renderTask=null;
        if(task!=null&&!task.isDone()){trace.inc(SessionTrace.Count.CUE_CANCEL);task.cancel(true);renderer.cancel();}
        busy=false;building=-1;
    }
    private String id,source,error;
    private String[] lines;
    private double[] starts,ends;
    private double base,rate;
    private long stamp,lastSync,seq,started;
    private int index,building=-1,epoch,bytes;
    private boolean playing,busy,closed,prepareAllowed;
    private double average;
    private static final long HEARTBEAT_STALE=6500;

    public Playback(Renderer renderer,Output output,LongSupplier clock,Captions captions){
        this(renderer,output,clock,captions,msg->{});
    }
    public Playback(Renderer renderer,Output output,LongSupplier clock,Captions captions,java.util.function.Consumer<String> log){
        this.captions=captions;this.log=log;
        this.renderer=renderer;this.output=output;this.clock=clock;
        output.onCompletion(this::tick);
    }

    public synchronized String load(String language,JSONArray cues)throws Exception{
        return load(null,language,cues,null);
    }
    public synchronized String load(String session,String language,JSONArray cues,JSONObject info)throws Exception{
        return loadTrack(session,language,cues,info,false);
    }
    public synchronized String attachDeferred(String session,String language,JSONArray cues,JSONObject info)throws Exception{
        if(session==null||!session.equals(id)||metadata==null||lines==null||lines.length!=0||!"none".equals(metadata.method))throw new IllegalArgumentException("Unknown pending session");
        TrackInfo next=new TrackInfo(info,route);
        if(!metadata.bvid.equals(next.bvid)||!metadata.aid.equals(next.aid)||!metadata.cid.equals(next.cid)||metadata.part!=next.part||Math.abs(metadata.duration-next.duration)>0.01)throw new IllegalArgumentException("Deferred track identity mismatch");
        if(cues.length()==0||"none".equals(next.method))throw new IllegalArgumentException("Empty deferred track");
        return loadTrack(session,language,cues,info,true);
    }
    public synchronized String replaceSubtitle(String session,String language,JSONArray cues,JSONObject info)throws Exception{
        if(session==null||!session.equals(id)||metadata==null)throw new IllegalArgumentException("Unknown session");
        TrackInfo next=new TrackInfo(info,route);
        if(!metadata.bvid.equals(next.bvid)||!metadata.aid.equals(next.aid)||!metadata.cid.equals(next.cid)||metadata.part!=next.part||Math.abs(metadata.duration-next.duration)>.01)throw new IllegalArgumentException("Track identity mismatch");
        return loadTrack(session,language,cues,info,true);
    }
    public synchronized long asrGeneration(String session){return session.equals(id)&&lines!=null?asrGeneration:-1;}
    public synchronized double asrPosition(String session){return session.equals(id)&&lines!=null&&seq>=0?time(clock.getAsLong()):-1;}
    public synchronized boolean beginAsr(String session,String language,String profile){
        if(!session.equals(id)||metadata==null||lines==null||!"none".equals(metadata.method)||lines.length!=0)return false;
        incrementalAsr=true;source=language;asrLanguages=new String[0];
        cacheGroup=CueContext.hash("asr-group-v1",route,metadata.cid,language,profile);trackKey=cacheGroup;sourceStatus="ASR · đang nhận dạng";
        return true;
    }
    public synchronized boolean stopAsr(String session){
        if(!incrementalAsr||!session.equals(id))return false;
        boolean allowed=prepareAllowed;reset();clearCache();cancelRestore();incrementalAsr=false;asrSeekListener=null;asrGeneration++;source="none";lines=translated=new String[0];starts=ends=cueEnds=new double[0];failed=new boolean[0];music=new byte[0];cueKeys=asrLanguages=new String[0];index=0;sourceStatus="Chưa có phụ đề";revision++;prepareAllowed=allowed;return true;
    }
    public synchronized void onAsrSeek(String session,Runnable r){if(session.equals(id)&&incrementalAsr)asrSeekListener=r;}
    /** Reject non-speech punctuation/format-only recognizer output before it reaches cue caches. */
    public static String cleanAsrText(String raw){
        if(raw==null)return "";
        String text=raw.replaceAll("\\s+"," ").trim();
        return text.codePoints().anyMatch(Character::isLetterOrDigit)?text:"";
    }
    /** Prepared by the ASR worker, outside the player lock. */
    public static final class CachedCue {
        final double a,b;
        final String text,language,key;
        public CachedCue(double a,double b,String raw,String language,boolean auto){
            this.a=a;this.b=b;this.language=language;text=cleanAsrText(raw);
            String k=CueContext.keys(new String[]{text},new double[]{a})[0];
            key=auto?CueContext.hash("asr-language-v1",language,k):k;
        }
    }
    /** Restore history once, without queuing expired speech or shifting a live render. */
    public synchronized int restoreAsr(String session,long generation,List<CachedCue> rows){
        if(!incrementalAsr||!session.equals(id)||generation!=asrGeneration||lines.length!=0||rows.isEmpty())return 0;
        int n=rows.size();if(n>50000)return 0;
        double last=0;
        for(CachedCue r:rows){
            if(!Double.isFinite(r.a)||!Double.isFinite(r.b)||r.a<0||r.a<last-.001||r.b<=r.a||
                r.b>limit()+.01||r.text.isEmpty()||r.text.length()>3995)return 0;
            last=r.b;
        }
        lines=new String[n];translated=new String[n];starts=new double[n];ends=new double[n];cueEnds=new double[n];
        failed=new boolean[n];music=new byte[n];cueKeys=new String[n];asrLanguages=new String[n];
        int i=0;
        for(CachedCue r:rows){
            lines[i]=r.text;starts[i]=r.a;ends[i]=cueEnds[i]=r.b;cueKeys[i]=r.key;
            asrLanguages[i]="auto".equals(source)?r.language:source;i++;
        }
        index=0;
        double position=seq<0?0:time(clock.getAsLong());
        while(index<n&&cueEnds[index]<=position)index++;
        revision++;sourceStatus="ASR · "+n+" cue";tick();return n;
    }
    public synchronized boolean appendAsr(String session,long generation,double a,double b,String raw)throws Exception{return appendAsr(session,generation,a,b,raw,source);}
    public synchronized boolean appendAsr(String session,long generation,double a,double b,String raw,String language)throws Exception{
        if(!incrementalAsr||!session.equals(id)||generation!=asrGeneration)return false;
        String text=cleanAsrText(raw);int n=lines.length;
        if(n>=50000||text.isEmpty()||text.length()>3995||!Double.isFinite(a)||!Double.isFinite(b)||a<0||b<=a||b>limit()+.01)return false;
        if(seq>=0&&b<=time(clock.getAsLong()))return false;
        int at=Arrays.binarySearch(starts,a);
        if(at>=0)return false; // an existing timestamp has already been recognized
        at=-at-1;
        if(at>0&&a<cueEnds[at-1]-.001||at<n&&b>starts[at]+.001)return false;
        if(at<n){
            // A backward seek may fill a hole before existing future cues. Never let
            // an in-flight render write into a shifted index; keep active earlier speech.
            if(activeCue>=at)return false;
            epoch++;cancelRender();cancelRestore();resetRetry();manualRetryCue=-1;manualRetryStatus="";
            for(Integer key:new ArrayList<>(audio.keySet()))if(key>=at)discard(key);
            for(Integer key:new ArrayList<>(cache.keySet()))if(key>=at){byte[] old=cache.remove(key);cacheBytes-=old.length;}
            index=Math.min(index,at);
        }
        lines=insert(lines,at,text);translated=insert(translated,at,null);
        starts=insert(starts,at,a);ends=insert(ends,at,b);cueEnds=insert(cueEnds,at,b);
        failed=Arrays.copyOf(failed,n+1);System.arraycopy(failed,at,failed,at+1,n-at);failed[at]=false;
        music=Arrays.copyOf(music,n+1);System.arraycopy(music,at,music,at+1,n-at);music[at]=MUSIC_UNKNOWN;
        String key=CueContext.keys(new String[]{text},new double[]{a})[0];
        cueKeys=insert(cueKeys,at,"auto".equals(source)?CueContext.hash("asr-language-v1",language,key):key);
        asrLanguages=insert(asrLanguages,at,"auto".equals(source)?language:source);revision++;
        sourceStatus="ASR · "+(n+1)+" cue · "+asrLanguages[at];tick();return true;
    }
    private static String[] insert(String[] input,int at,String value){
        String[] result=Arrays.copyOf(input,input.length+1);System.arraycopy(input,at,result,at+1,input.length-at);result[at]=value;return result;
    }
    private static double[] insert(double[] input,int at,double value){
        double[] result=Arrays.copyOf(input,input.length+1);System.arraycopy(input,at,result,at+1,input.length-at);result[at]=value;return result;
    }
    public synchronized boolean adoptWebDuration(String session,double duration){
        if(!session.equals(id)||!route.startsWith("/web/")||metadata==null||!Double.isFinite(duration)||duration<=0||duration>86400)return false;
        if(metadata.duration>0)return Math.abs(metadata.duration-duration)<=3;
        metadata.duration=duration;return true;
    }
    private String loadTrack(String session,String language,JSONArray cues,JSONObject info,boolean deferred)throws Exception{
        if(session!=null&&(!session.equals(id)||(!deferred&&lines!=null)))throw new IllegalArgumentException("Unknown session");
        TrackInfo next=info==null?null:new TrackInfo(info,route);
        int n=cues.length();
        if(n>50000||closed||n==0&&(next==null||!"none".equals(next.method)))throw new IllegalArgumentException("Invalid track");
        String[] text=new String[n];byte[] marked=new byte[n];
        double[] a=new double[n],b=new double[n];
        for(int i=0;i<n;i++){
            JSONArray c=cues.getJSONArray(i);
            a[i]=c.getDouble(0);b[i]=c.getDouble(1);text[i]=c.getString(2).trim();marked[i]=c.optBoolean(3,false)?MUSIC_YES:MUSIC_UNKNOWN;
            if(!Double.isFinite(a[i])||!Double.isFinite(b[i])||a[i]<0||b[i]<=a[i]||
               i>0&&a[i]<a[i-1]||text[i].isEmpty()||text[i].length()>3995||next!=null&&b[i]>next.duration+2)
                throw new IllegalArgumentException("Invalid cue");

        }
        cancelRestore();reset();clearCache();incrementalAsr=false;asrSeekListener=null;asrGeneration++;manualRetryCue=-1;manualRetryStatus="";cueEnds=b.clone();translated=new String[n];failed=new boolean[n];music=marked;revision++;resetRetry();renderError="";pendingCue=-1;pendingAction=null;metadata=next;
        for(int i=1;i<n;i++)b[i-1]=a[i];
        source=language;lines=text;starts=a;ends=b;trackKey=CueContext.track(route,language,next,lines,starts,cueEnds);cacheGroup=CueContext.group(route,language,next);cueKeys=CueContext.keys(lines,starts);if(deferred&&renderer.deferRestore())restorePending=true;else restoreTranslations();seq=-1;index=0;setPlaying(false);desiredPlaying=false;estimated=localPause=nativeMode=false;browserVisible=true;
        log.accept("Track · "+language+" · "+n+" cue");
        sourceStatus=next==null?"Đã có phụ đề · "+n+" cue · "+language+" (chưa xác minh nguồn)":next.summary(language,n);
        return id=session==null?UUID.randomUUID().toString():session;
    }
    private void cancelRestore(){
        restoreGeneration++;restorePending=false;
        if(restoreTask!=null){restoreTask.cancel(true);restoreTask=null;}
    }
    /** Avoid reading/migrating an entire translation DB before the first visible cue. */
    private void scheduleRestore(){
        if(!restorePending||closed)return;
        restorePending=false;
        final long generation=restoreGeneration;
        final String track=trackKey,lang=source,group=cacheGroup;
        final String[] keys=cueKeys,target=translated;
        restoreTask=restoreWorker.submit(()->{
            Map<Integer,String> rows;
            try{rows=renderer.restore(track,lang,group,keys);}catch(Exception e){return;}
            synchronized(Playback.this){
                if(closed||generation!=restoreGeneration||target!=translated||rows==null)return;
                for(Map.Entry<Integer,String> row:rows.entrySet()){
                    int at=row.getKey();if(at>=0&&at<target.length&&target[at]==null&&row.getValue()!=null)target[at]=row.getValue();
                }
                revision++;
            }
        });
    }
    private void restoreTranslations(){
        if(lines==null||lines.length==0||trackKey.isEmpty())return;
        try{Map<Integer,String> rows=renderer.restore(trackKey,source,cacheGroup,cueKeys);
            if(rows!=null)for(Map.Entry<Integer,String> e:rows.entrySet())if(e.getKey()>=0&&e.getKey()<lines.length&&e.getValue()!=null)translated[e.getKey()]=e.getValue();
        }catch(Exception ignored){}
    }
    private void reset(){
        hide();prepareAllowed=false;epoch++;cancelRender();resetRetry();audio.clear();groups.clear();groupFallbackAt=-1;bytes=0;activeCue=-1;remaining=0;videoFactor=1;draining=false;lastAdapt=0;error=null;building=-1;
        if(alarm!=null)alarm.cancel(false);
        output.stop();
    }
    private double limit(){return metadata!=null?metadata.duration:ends[ends.length-1];}
    private double time(long now){return Math.min(limit(),base+(playing?Math.max(0,now-stamp)*rate/1000:0));}
    public synchronized JSONObject sync(JSONObject state)throws Exception{
        if(closed||lines==null||!state.getString("id").equals(id))throw new IllegalArgumentException("Unknown session");
        long number=state.getLong("seq");
        JSONObject reply=new JSONObject();
        if(number<=seq)return reply;
        if(state.optBoolean("close")){log.accept("Đóng video");clearTrack();sourceStatus="Chưa nhận video";return reply;}
        double t=state.getDouble("time"),speed=state.getDouble("rate");
        nativeMode=state.optBoolean("native",false);
        boolean run=state.getBoolean("playing")&&!state.optBoolean("ended");
        if(!Double.isFinite(t)||t<0||!Double.isFinite(speed)||speed<=0||speed>16)
            throw new IllegalArgumentException("Invalid playback");
        t=Math.min(t,limit());run=run&&t<limit();
        if(pendingAction!=null&&state.optLong("ack",0)==command){
            log.accept("Playback xác nhận · "+pendingAction);
            pendingCue=-1;pendingAction=null;localPause=false;
        }
        if(command>0&&state.optLong("playBlocked",0)==command&&lastPlayBlocked!=command){
            lastPlayBlocked=command;log.accept("Trình duyệt chưa cho tự phát · nhấn Play trên video");
        }
        long now=clock.getAsLong();
        double drift=seq<0?0:t-time(now);
        boolean resetPosition=seq<0||(!nativeMode&&Math.abs(drift)>.65)||state.optBoolean("seek")&&(nativeMode||Math.abs(t-base)>.1);
        advanceAudio(now);
        double requested=state.optDouble("userRate",speed);if(!Double.isFinite(requested)||requested<=0||requested>16)requested=speed;
        boolean requestedChanged=Math.abs(requested-userRate)>.001;userRate=requested;allowSlow=nativeMode&&!state.optBoolean("hold",false)&&state.optBoolean("allowSlow",true);
        if(estimated)log.accept(String.format(Locale.ROOT,"Kết nối lại · lệch %+.2fs · hiệu chỉnh timeline",drift));
        estimated=false;
        boolean shown=state.optBoolean("visible",true);
        if(seq>=0&&shown!=browserVisible)log.accept(shown?"Player · hiện lại":"Player · chạy nền");
        browserVisible=shown;
        String lifecycle=state.optString("lifecycle");
        if("freeze".equals(lifecycle)||"resume".equals(lifecycle))log.accept("Player · "+lifecycle);
        if(resetPosition){
            boolean asrSeek=seq>=0&&incrementalAsr;
            if(seq>=0)asrGeneration++;
            rate=speed;
            if(manualRetryCue>=0){manualRetryCue=-1;manualRetryStatus="";}
            reset();index=0;
            if(asrSeek){if(asrSeekListener!=null)asrSeekListener.run();/* Keep recognized cues and their translations; reset() invalidates only scheduled audio. */}
            while(index<ends.length&&startDeadline(index)<=t)index++;
        }
        // A queued native Pause silences speech immediately, even before browser ACK.
        run=run&&!localPause;
        boolean eof=state.optBoolean("ended")||t>=limit();
        draining=eof&&!resetPosition&&(playing||draining)&&(activeCue>=0||index<lines.length);
        run=run||draining;
        boolean adjust=run&&(!playing||requestedChanged);
        if(resetPosition||run!=playing||requestedChanged)
            log.accept(String.format(Locale.ROOT,"Sync · %.2fs · %s · %.2fx",t,run?"Play":"Pause",speed));
        seq=number;base=t;stamp=lastSync=now;rate=speed;setPlaying(run);
        if(pendingAction==null)desiredPlaying=state.optBoolean("intentPlaying",run)&&!state.optBoolean("ended")&&t<limit();
        prepareAllowed=true;
        if(!run){if(activeCue>=0)output.pause();videoFactor=1;}
        if(run&&adjust)adapt(t,now,true);
        tick();
        if(pendingAction!=null){
            reply.put("command",command).put("action",pendingAction);
            if(pendingCue>=0)reply.put("seekTo",starts[pendingCue]);
        }
        if(error!=null){reply.put("error",error);error=null;}
        if(index<lines.length&&building==index&&starts[index]<=t){
            reply.put("waiting",index);
            if(average>0)reply.put("etaMs",Math.max(0,Math.round(average-(now-started))));
        }
        return reply;
    }
    public synchronized void tick(){
        if(alarm!=null)alarm.cancel(false);
        if(closed||id==null||!prepareAllowed||seq<0)return;
        long now=clock.getAsLong(),untilStale=(nativeMode?1500:HEARTBEAT_STALE)-(now-lastSync);
        if(untilStale<=0&&!estimated){
            estimated=true;
            if(nativeMode){advanceAudio(now);base=time(now);stamp=now;setPlaying(false);videoFactor=1;output.pause();log.accept("MPV · mất trạng thái native, dừng TTS");}
            else log.accept(playing?"Tự đồng bộ · mất heartbeat, tiếp tục timeline Android":"Mất heartbeat · giữ trạng thái Pause");
        }
        double t=time(now);
        advanceAudio(now);
        if(playing&&t>=limit()){base=limit();stamp=now;desiredPlaying=false;draining=true;}
        if(draining&&activeCue<0&&index>=lines.length){
            draining=false;setPlaying(false);videoFactor=1;log.accept("Kết thúc timeline · đã đọc hết");
        }
        double boundary=caption(t);
        // Local cue density and measured render latency determine how early to prepare.
        int sample=Math.min(lines.length-1,index+8);
        double spacing=sample>index?(starts[sample]-starts[index])/(sample-index):2;
        double horizon=SpeechSync.lookahead(average,rate,spacing);
        if(retryCue>=0&&retryCue<index&&!busy)resetRetry();
        // Reuse previously synthesized cues on backward seek, bounded by an LRU.
        for(int j=index;j<lines.length&&starts[j]<=t+horizon&&bytes<16*1024*1024;j++){
            if(!audio.containsKey(j)){byte[] hit=cache.get(j);if(hit!=null){trace.inc(SessionTrace.Count.MEMORY_HIT);audio.put(j,hit);bytes+=hit.length;}}
        }
        if(playing){
            if(incrementalAsr)while(index<lines.length&&cueEnds[index]<=t){discard(index);index++;}
            adapt(t,now,false);
            while(activeCue<0&&index<lines.length&&starts[index]<=t&&audio.containsKey(index)){
                int cue=index;
                AdaptiveDubScheduler.Plan choice=plan(t);
                byte[] data=discard(index++);
                Integer joined=groups.remove(cue);if(joined!=null)while(index<cue+joined)discard(index++);
                if(data.length==0)continue;
                try{
                    remaining=duration(data,cue);speechRate=userRate*choice.speech;audioStamp=now;
                    activeCue=cue;output.playAdaptive(cue,data,speechRate);
                    log.accept(String.format(Locale.ROOT,"Phát cue %d · audio %.2fs / cue %.2fs · gap %.2fs · delay %.0fms",cue+1,remaining,cueEnds[cue]-starts[cue],Math.max(0,ends[cue]-cueEnds[cue]),Math.max(0,t-starts[cue])*1000));
                }catch(Exception ex){error="Lỗi phát audio · "+ex.getMessage();renderError=error;log.accept(error);stopSpeech();}
            }
        }
        int i=index;
        while(i<lines.length&&audio.containsKey(i))i++;
        if(!busy&&i<lines.length&&starts[i]<=t+horizon&&bytes<16*1024*1024&&now>=retryAt){
            int candidate=voiceEnabled&&!incrementalAsr&&nativeMode&&renderer.supportsMergedSpeech()&&i!=manualRetryCue&&i!=groupFallbackAt?mergePolicy.count(i,starts,cueEnds,lines,this::isMusic):1;
            int count=1;
            for(int j=i+1;j<i+candidate&&starts[j]<=t+horizon&&!audio.containsKey(j)&&!cache.containsKey(j);j++)count++;
            // Do not delay a due first cue to wait for extra untranslated rows.
            if(starts[i]<=t+.35)for(int j=i+1;j<i+count;j++)if(translated[j]==null){count=j-i;break;}
            int adaptiveBatch=SpeechSync.adaptiveBatch(renderer.batchSize(),starts[i]-t,translated[i]==null);
            if(translated[i]==null)count=Math.min(count,adaptiveBatch);
            final int merged=count,mergeVersion=mergeGeneration;
            JSONArray items=new JSONArray();
            for(int j=i;j<lines.length&&j<i+Math.max(merged,adaptiveBatch)&&starts[j]<=t+horizon&&(!incrementalAsr||Objects.equals(asrLanguages[i],asrLanguages[j]));j++)items.put(lines[j]);
            final CueContext[] mergeContexts=new CueContext[merged];
            final JSONArray[] mergeItems=new JSONArray[merged];
            if(merged>1)for(int k=0;k<merged;k++){
                int start=i+k;JSONArray suffix=new JSONArray();
                for(int j=k;j<items.length();j++)suffix.put(items.optString(j));
                mergeItems[k]=suffix;
                mergeContexts[k]=CueContext.from(trackKey,metadata==null?"":metadata.title,start,suffix.length(),lines,translated,false,starts,cueEnds).withKeys(cacheGroup,cueKeys,suffix.length()).withTrace(trace).withMedia(route,metadata==null?"":metadata.cid,incrementalAsr);
            }
            final CueContext context=CueContext.from(trackKey,metadata==null?"":metadata.title,i,items.length(),lines,translated,i==manualRetryCue,starts,cueEnds).withKeys(cacheGroup,cueKeys,items.length()).withTrace(trace).withMedia(route,metadata==null?"":metadata.cid,incrementalAsr);
            final int at=i,version=epoch;final boolean skipAtRender=skipMusic;final SpeechTextRules rulesAtRender=textRules;final boolean silent=!voiceEnabled||skipAtRender&&isMusic(at);
            String lang=incrementalAsr?asrLanguages[i]:source;
            if(retryCue!=i){retryCue=i;retryCount=0;}
            building=i;started=now;busy=true;
            log.accept("Chuẩn bị cue "+(i+1)+" / "+lines.length);
            trace.inc(SessionTrace.Count.CUE_RENDER);renderTask=worker.submit(()->{
                byte[] result=null;String failure=null;
                try{
                    java.util.function.Consumer<String> update=text->{
                        synchronized(Playback.this){
                            if(version!=epoch)return;
                            translated[at]=text;revision++;
                            long updated=clock.getAsLong();
                            if(prepareAllowed)caption(time(updated));
                        }
                    };
                    if(merged>1){
                        StringBuilder combined=new StringBuilder();
                        for(int k=0;k<merged;k++){
                            final int row=at+k;final String[] translatedRow={null};
                            renderer.translateContext(lang,mergeItems[k],mergeContexts[k],text->{
                                translatedRow[0]=text;
                                synchronized(Playback.this){if(version==epoch){translated[row]=text;revision++;}}
                            });
                            if(translatedRow[0]==null)throw new java.io.IOException("Thiếu bản dịch cue");
                            String part=rulesAtRender.apply(translatedRow[0]).trim();
                            if(!part.isEmpty()){if(combined.length()>0)combined.append(' ');combined.append(part);}
                        }
                        result=combined.length()==0?SILENT_AUDIO:renderer.synthesizeSpoken(lang,combined.toString(),context);
                    }else if(silent){renderer.translateContext(lang,items,context,update);result=SILENT_AUDIO;}
                    else result=renderer.renderContext(lang,items,context,update,rulesAtRender);
                }
                catch(Exception e){failure=e.getMessage();}
                synchronized(Playback.this){
                    if(version!=epoch||closed)return;
                    busy=false;building=-1;renderTask=null;
                    if(at>=index){
                        // Rule edits during translation/synthesis never publish stale audio.
                        boolean stale=merged>1&&mergeVersion!=mergeGeneration;
                        for(int row=at;row<at+merged&&!stale;row++)stale=!spoken(row,rulesAtRender,skipAtRender).equals(spoken(row,textRules,skipMusic));
                        if(stale){resetRetry();tick();return;}
                        if(merged>1&&(result==null||result.length==0&&result!=SILENT_AUDIO)){
                            groupFallbackAt=at;resetRetry();log.accept("Gộp cue · thử từng câu");tick();return;
                        }
                        if(result==null||result.length==0&&result!=SILENT_AUDIO){
                            error=failure==null?"TTS failed":failure;failed[at]=true;revision++;
                            renderError=error;if(at==manualRetryCue){manualRetryStatus="Thử lại thất bại · cue "+(at+1);manualRetryCue=-1;}retryCount++;retryAt=clock.getAsLong()+Math.min(12000,3000L*retryCount);
                            log.accept("Lỗi cue "+(at+1)+" · thử lại sau "+(retryAt-clock.getAsLong())+" ms · "+error);
                            if(retryCount>=2){audio.put(at,new byte[0]);retryCue=-1;retryCount=0;}
                        }else{
                            renderError="";failed[at]=false;resetRetry();if(at==manualRetryCue){manualRetryStatus="Thử lại thành công · cue "+(at+1);manualRetryCue=-1;}
                            long elapsed=clock.getAsLong()-started;
                            average=average==0?elapsed:.8*average+.2*elapsed;
                            audio.put(at,result);bytes+=result.length;
                            if(merged>1){groups.put(at,merged);for(int row=at+1;row<at+merged;row++){audio.put(row,SILENT_AUDIO);failed[row]=false;}log.accept("Gộp cue "+(at+1)+"–"+(at+merged));}
                            else remember(at,result);
                            log.accept((silent?"Dịch nhạc (không TTS) ":result==SILENT_AUDIO?"Lọc văn bản (không TTS) ":"Ready ")+(at+1)+" · "+elapsed+" ms");
                        }
                    }
                    scheduleRestore();tick();
                }
            });
        }
        if(!busy)scheduleRestore();
        if(!playing){
            if(!estimated||retryAt>now)alarm=timer.schedule(this::tick,Math.max(1,estimated?retryAt-now:retryAt>now?Math.min(untilStale,retryAt-now):untilStale),TimeUnit.MILLISECONDS);
            return;
        }
        double next=boundary>t?boundary:Double.POSITIVE_INFINITY;
        if(limit()>t)next=Math.min(next,limit());
        if(activeCue>=0)next=Math.min(next,t+Math.max(.25,remaining/Math.max(.1,speechRate))*rate);
        if(index<lines.length&&starts[index]>t)next=Math.min(next,starts[index]);
        if(i<lines.length&&starts[i]>t+horizon)next=Math.min(next,starts[i]-horizon);
        long delay=Double.isFinite(next)?Math.max(25,(long)Math.ceil((next-t)*1000/rate)):1000;
        if(!estimated)delay=Math.min(delay,Math.max(1,untilStale));
        if(retryAt>now)delay=Math.min(delay,retryAt-now);
        alarm=timer.schedule(this::tick,delay,TimeUnit.MILLISECONDS);
    }
    private byte[] discard(int i){
        byte[] data=audio.remove(i);if(data!=null)bytes-=data.length;return data;
    }
    public synchronized void close(){closed=true;cancelRestore();setPlaying(false);reset();timer.shutdownNow();worker.shutdownNow();restoreWorker.shutdownNow();}
}
