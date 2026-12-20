package io.nmd29.wvttsbridge;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import org.json.*;

/** One active track. Only the render worker can block on network or TTS. */
final class Playback {
    static final class RenderFailure extends java.io.IOException {
        RenderFailure(String message,Throwable cause){super(message,cause);}
    }
    interface Renderer {
        byte[] render(String source,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception;
        default void translateOnly(String source,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception{throw new UnsupportedOperationException("Translate-only renderer unavailable");}
        default byte[] renderContext(String source,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{return render(source,lines,translated);}
        default void translateContext(String source,JSONArray lines,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{translateOnly(source,lines,translated);}
        default Map<Integer,String> restore(String track,String source){return Collections.emptyMap();}
        default Map<Integer,String> restore(String track,String source,String group,String[] keys){return restore(track,source);}
        default int batchSize(){return 8;}
        default void cancel(){}
    }
    // A successfully translated cue which intentionally has no narration.
    static final byte[] SILENT_AUDIO=new byte[0];
    interface Captions {
        void show(String previous,String current,String original,String next,boolean inCue);
        default void transcript(String id,int count,int row,long revision,boolean playing){}
        default void connection(boolean estimated,boolean pending){}
    }
    static final class Row {
        final double start;
        final String original,text;
        final boolean failed,music;
        Row(double start,String original,String text,boolean failed,boolean music){this.start=start;this.original=original;this.text=text;this.failed=failed;this.music=music;}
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
    private long revision,command,lastPlayBlocked;
    private int pendingCue=-1;
    private String pendingAction;
    private boolean desiredPlaying;
    private boolean[] failed,music;
    private boolean skipMusic;
    private long retryAt;
    private int retryCue=-1,retryCount;
    private Future<?> renderTask;
    private SessionTrace trace=SessionTrace.OFF;
    synchronized void setTrace(SessionTrace value){trace=value;}
    private String renderError="",manualRetryStatus="";
    private int manualRetryCue=-1;
    synchronized String retryStatus(){return manualRetryStatus;}
    synchronized String renderError(){return renderError;}
    synchronized String language(){return lines==null?null:source;}
    synchronized void refreshRenderer(){refreshRenderer(false);}
    synchronized void refreshRenderer(boolean keepTranslations){
        renderError="";manualRetryStatus="";manualRetryCue=-1;resetRetry();
        if(lines==null)return;
        double t=seq<0?0:time(clock.getAsLong());
        boolean allowed=prepareAllowed;
        reset();clearCache();
        if(!keepTranslations){Arrays.fill(translated,null);restoreTranslations();}Arrays.fill(failed,false);revision++;
        prepareAllowed=allowed;index=0;
        while(index<ends.length&&startDeadline(index)<=t)index++;
        tick();
    }
    /** Retry only the current/next cue; retain successfully translated transcript and earlier audio cache. */
    synchronized boolean retryCurrent(){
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
    synchronized void setSkipMusic(boolean enabled){
        if(skipMusic==enabled)return;
        skipMusic=enabled;
        if(lines==null||music==null)return;
        boolean any=false;for(boolean marked:music)if(marked){any=true;break;}
        if(!any)return;
        double t=seq<0?0:time(clock.getAsLong());boolean allowed=prepareAllowed;
        reset();
        for(int i=0;i<music.length;i++)if(music[i]){
            byte[] old=cache.remove(i);if(old!=null)cacheBytes-=old.length;
            failed[i]=false;
        }
        renderError="";manualRetryCue=-1;manualRetryStatus="";revision++;
        index=0;while(index<ends.length&&startDeadline(index)<=t)index++;
        prepareAllowed=allowed;tick();
    }
    synchronized String sourceStatus(){
        if(lines==null)return sourceStatus;
        return sourceStatus+(nativeMode?(seq<0?"\nChờ MPV":estimated?"\nMPV mất trạng thái · dừng TTS":"\nĐồng bộ MPV"):(seq<0?"\nChờ trạng thái player":estimated?
            playing?"\nTự đồng bộ · ước tính timeline":"\nMất heartbeat · timeline tạm dừng":"\nĐồng bộ với player"))
            +(pendingAction!=null?" · Chờ trình duyệt xác nhận":"")+(renderError.isEmpty()?"":"\n"+renderError);
    }
    private void clearTrack(){
        reset();clearCache();id=null;lines=translated=null;starts=ends=cueEnds=null;failed=music=null;
        metadata=null;trackKey=cacheGroup="";cueKeys=new String[0];manualRetryCue=-1;manualRetryStatus="";seq=-1;route="";setPlaying(false);desiredPlaying=false;estimated=localPause=nativeMode=false;browserVisible=true;pendingCue=-1;pendingAction=null;resetRetry();renderError="";revision++;
    }
    synchronized JSONObject source(JSONObject request)throws Exception{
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
    synchronized Row row(String session,int at){
        if(id==null||!id.equals(session)||lines==null||at<0||at>=lines.length)return null;
        return new Row(starts[at],lines[at],translated[at],failed[at],music[at]);
    }
    private boolean controllable(String session){
        return id!=null&&id.equals(session)&&lines!=null&&prepareAllowed;
    }
    synchronized boolean seek(String session,int at){
        if(!controllable(session)||row(session,at)==null)return false;
        pendingAction="seek";pendingCue=at;command++;log.accept("Tua tới cue "+(at+1)+" · chờ player");tick();return true;
    }
    synchronized boolean toggle(String session){
        if(!controllable(session))return false;
        boolean willPlay=pendingAction==null?!desiredPlaying:!"play".equals(pendingAction)&&!"seek".equals(pendingAction);
        pendingAction=willPlay?"play":"pause";pendingCue=-1;command++;desiredPlaying=willPlay;
        if(!willPlay){
            long now=clock.getAsLong();base=time(now);stamp=now;localPause=true;setPlaying(false);output.pause();
        }
        log.accept("Yêu cầu "+(willPlay?"Play · chờ player":"Pause · đã dừng TTS, chờ player"));
        tick();return true;
    }
    private String line(int i){
        if(i<0||i>=lines.length)return "";
        return translated[i]==null?lines[i]:translated[i];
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
    synchronized Row currentRow(String session){
        return row(session,captionRow);
    }
    synchronized int rowCount(String session){return id!=null&&id.equals(session)&&lines!=null?lines.length:0;}
    synchronized int activeRow(String session){return id!=null&&id.equals(session)?captionRow:-1;}
    synchronized long transcriptRevision(String session){return id!=null&&id.equals(session)?revision:-1;}
    synchronized boolean speechActive(){if(!playing)return false;for(int cue:active.keySet())if(output.hasCue(cue))return true;return false;}
    private SpeechSync.Mode syncMode=SpeechSync.Mode.AUTO;
    private final LinkedHashMap<Integer,Double> active=new LinkedHashMap<>();
    synchronized void setSyncMode(SpeechSync.Mode mode){
        if(syncMode==mode)return;syncMode=mode;
        // Keep the newest voice when switching to a single-voice mode.
        int max=output.supportsOverlap()?SpeechSync.voices(syncMode):1;
        while(active.size()>max)stopSpeech(active.keySet().iterator().next());
        if(playing)adjustSpeech(time(clock.getAsLong()));
        tick();
    }
    private double naturalEnd(int cue){
        return cue==lines.length-1?limit():SpeechSync.naturalEnd(ends[cue],limit());
    }
    private double hardEnd(int cue){return SpeechSync.end(syncMode,naturalEnd(cue),limit(),rate);}
    private double startDeadline(int cue){
        if(ends[cue]==starts[cue]&&output.supportsOverlap()&&SpeechSync.voices(syncMode)>1)
            return Math.min(cueEnds[cue],Math.min(hardEnd(cue),starts[cue]+.2*rate));
        return Math.min(ends[cue],limit());
    }
    private void adjustSpeech(double t){
        for(int cue:new ArrayList<>(active.keySet())){
            double end=output.supportsOverlap()?hardEnd(cue):naturalEnd(cue);
            if(end<=t||!output.hasCue(cue)){stopSpeech(cue);continue;}
            try{active.put(cue,end);output.resumeCue(cue,(naturalEnd(cue)-t)/rate,(end-t)/rate,rate);}
            catch(RuntimeException e){error="Audio resume failed · "+e.getMessage();log.accept(error);stopSpeech(cue);}
        }
    }
    private void stopSpeech(int cue){output.stopCue(cue);active.remove(cue);}
    private void stopSpeech(){output.stop();active.clear();}
    private void reap(double t){
        for(int cue:new ArrayList<>(active.keySet())){
            if(!output.hasCue(cue)){active.remove(cue);continue;}
            if(active.get(cue)<=t)stopSpeech(cue);
        }
    }
    interface Output {
        void play(byte[] data,double secondsLeft,double rate)throws Exception;
        void pause();
        void resume(double secondsLeft,double rate);
        void stop();
        default boolean supportsOverlap(){return false;}
        default boolean hasCue(int cue){return true;}
        default void playCue(int cue,byte[] data,double natural,double hard,double rate)throws Exception{play(data,natural,rate);}
        default void resumeCue(int cue,double natural,double hard,double rate){resume(natural,rate);}
        default void stopCue(int cue){stop();}
    }
    private final Renderer renderer;
    private final Output output;
    private final LongSupplier clock;
    private java.util.function.Consumer<Boolean> runningChanged=run->{};
    synchronized void onRunningChanged(java.util.function.Consumer<Boolean> listener){runningChanged=listener;}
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

    Playback(Renderer renderer,Output output,LongSupplier clock,Captions captions){
        this(renderer,output,clock,captions,msg->{});
    }
    Playback(Renderer renderer,Output output,LongSupplier clock,Captions captions,java.util.function.Consumer<String> log){
        this.captions=captions;this.log=log;
        this.renderer=renderer;this.output=output;this.clock=clock;
    }

    synchronized String load(String language,JSONArray cues)throws Exception{
        return load(null,language,cues,null);
    }
    synchronized String load(String session,String language,JSONArray cues,JSONObject info)throws Exception{
        return loadTrack(session,language,cues,info,false);
    }
    synchronized String attachDeferred(String session,String language,JSONArray cues,JSONObject info)throws Exception{
        if(session==null||!session.equals(id)||metadata==null||lines==null||lines.length!=0||!"none".equals(metadata.method))throw new IllegalArgumentException("Unknown pending session");
        TrackInfo next=new TrackInfo(info,route);
        if(!metadata.bvid.equals(next.bvid)||!metadata.aid.equals(next.aid)||!metadata.cid.equals(next.cid)||metadata.part!=next.part||Math.abs(metadata.duration-next.duration)>0.01)throw new IllegalArgumentException("Deferred track identity mismatch");
        if(cues.length()==0||"none".equals(next.method))throw new IllegalArgumentException("Empty deferred track");
        return loadTrack(session,language,cues,info,true);
    }
    private String loadTrack(String session,String language,JSONArray cues,JSONObject info,boolean deferred)throws Exception{
        if(session!=null&&(!session.equals(id)||(!deferred&&lines!=null)))throw new IllegalArgumentException("Unknown session");
        TrackInfo next=info==null?null:new TrackInfo(info,route);
        int n=cues.length();
        if(n>50000||closed||n==0&&(next==null||!"none".equals(next.method)))throw new IllegalArgumentException("Invalid track");
        String[] text=new String[n];boolean[] marked=new boolean[n];
        double[] a=new double[n],b=new double[n];
        for(int i=0;i<n;i++){
            JSONArray c=cues.getJSONArray(i);
            a[i]=c.getDouble(0);b[i]=c.getDouble(1);text[i]=c.getString(2).trim();marked[i]=MusicCue.isMusic(text[i])||c.optBoolean(3,false);
            if(!Double.isFinite(a[i])||!Double.isFinite(b[i])||a[i]<0||b[i]<=a[i]||
               i>0&&a[i]<a[i-1]||text[i].isEmpty()||text[i].length()>3995||next!=null&&b[i]>next.duration+2)
                throw new IllegalArgumentException("Invalid cue");

        }
        reset();clearCache();manualRetryCue=-1;manualRetryStatus="";cueEnds=b.clone();translated=new String[n];failed=new boolean[n];music=marked;revision++;resetRetry();renderError="";pendingCue=-1;pendingAction=null;metadata=next;
        for(int i=1;i<n;i++)b[i-1]=a[i];
        source=language;lines=text;starts=a;ends=b;trackKey=CueContext.track(route,language,next,lines,starts,cueEnds);cacheGroup=CueContext.group(route,language,next);cueKeys=CueContext.keys(lines,starts);restoreTranslations();seq=-1;index=0;setPlaying(false);desiredPlaying=false;estimated=localPause=nativeMode=false;browserVisible=true;
        log.accept("Track · "+language+" · "+n+" cue");
        sourceStatus=next==null?"Đã có phụ đề · "+n+" cue · "+language+" (chưa xác minh nguồn)":next.summary(language,n);
        return id=session==null?UUID.randomUUID().toString():session;
    }
    private void restoreTranslations(){
        if(lines==null||lines.length==0||trackKey.isEmpty())return;
        try{Map<Integer,String> rows=renderer.restore(trackKey,source,cacheGroup,cueKeys);
            if(rows!=null)for(Map.Entry<Integer,String> e:rows.entrySet())if(e.getKey()>=0&&e.getKey()<lines.length&&e.getValue()!=null)translated[e.getKey()]=e.getValue();
        }catch(Exception ignored){}
    }
    private void reset(){
        hide();prepareAllowed=false;epoch++;cancelRender();resetRetry();audio.clear();bytes=0;active.clear();error=null;building=-1;
        if(alarm!=null)alarm.cancel(false);
        output.stop();
    }
    private double limit(){return metadata!=null?metadata.duration:ends[ends.length-1];}
    private double time(long now){return Math.min(limit(),base+(playing?Math.max(0,now-stamp)*rate/1000:0));}
    synchronized JSONObject sync(JSONObject state)throws Exception{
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
        boolean resetPosition=seq<0||Math.abs(drift)>.65||state.optBoolean("seek")&&Math.abs(t-base)>.1;
        if(estimated)log.accept(String.format(Locale.ROOT,"Kết nối lại · lệch %+.2fs · hiệu chỉnh timeline",drift));
        estimated=false;
        boolean shown=state.optBoolean("visible",true);
        if(seq>=0&&shown!=browserVisible)log.accept(shown?"Player · hiện lại":"Player · chạy nền");
        browserVisible=shown;
        String lifecycle=state.optString("lifecycle");
        if("freeze".equals(lifecycle)||"resume".equals(lifecycle))log.accept("Player · "+lifecycle);
        if(resetPosition){
            rate=speed;
            if(manualRetryCue>=0){manualRetryCue=-1;manualRetryStatus="";}
            reset();index=0;
            while(index<ends.length&&startDeadline(index)<=t)index++;
        }
        // A queued native Pause silences speech immediately, even before browser ACK.
        run=run&&!localPause;
        boolean adjust=run&&(!playing||speed!=rate);
        if(resetPosition||run!=playing||speed!=rate)
            log.accept(String.format(Locale.ROOT,"Sync · %.2fs · %s · %.2fx",t,run?"Play":"Pause",speed));
        seq=number;base=t;stamp=lastSync=now;rate=speed;setPlaying(run);
        if(pendingAction==null)desiredPlaying=state.optBoolean("intentPlaying",run)&&!state.optBoolean("ended")&&t<limit();
        prepareAllowed=true;
        if(!run&&!active.isEmpty())output.pause();
        if(adjust&&!active.isEmpty())adjustSpeech(t);
        if(state.optBoolean("ended")||t>=limit()){
            stopSpeech();
            while(index<lines.length)discard(index++);
        }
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
    synchronized void tick(){
        if(alarm!=null)alarm.cancel(false);
        if(closed||id==null||!prepareAllowed||seq<0)return;
        long now=clock.getAsLong(),untilStale=(nativeMode?1500:HEARTBEAT_STALE)-(now-lastSync);
        if(untilStale<=0&&!estimated){
            estimated=true;
            if(nativeMode){base=time(now);stamp=now;setPlaying(false);output.pause();log.accept("MPV · mất trạng thái native, dừng TTS");}
            else log.accept(playing?"Tự đồng bộ · mất heartbeat, tiếp tục timeline Android":"Mất heartbeat · giữ trạng thái Pause");
        }
        double t=time(now);
        if(playing&&t>=limit()){
            base=limit();stamp=now;setPlaying(false);desiredPlaying=false;stopSpeech();
            while(index<lines.length)discard(index++);
            log.accept("Kết thúc timeline · dừng TTS");
        }
        double boundary=caption(t);
        // Local cue density and measured render latency determine how early to prepare.
        int sample=Math.min(lines.length-1,index+8);
        double spacing=sample>index?(starts[sample]-starts[index])/(sample-index):2;
        double horizon=SpeechSync.lookahead(average,rate,spacing);
        if(playing)while(index<lines.length&&startDeadline(index)<=t)discard(index++);
        if(retryCue>=0&&retryCue<index&&!busy)resetRetry();
        // Reuse previously synthesized cues on backward seek, bounded by an LRU.
        for(int j=index;j<lines.length&&starts[j]<=t+horizon&&bytes<16*1024*1024;j++){
            if(!audio.containsKey(j)){byte[] hit=cache.get(j);if(hit!=null){trace.inc(SessionTrace.Count.MEMORY_HIT);audio.put(j,hit);bytes+=hit.length;}}
        }
        if(playing){
            reap(t);
            while(index<lines.length&&starts[index]<=t&&audio.containsKey(index)){
                if(startDeadline(index)<=t){discard(index++);continue;}
                // Do not replay an expired cue. Queue mode waits at most .8s
                // of wall time and never creates an unbounded narration backlog.
                if(syncMode==SpeechSync.Mode.QUEUE&&!active.isEmpty()&&audio.get(index).length>0){
                    if(t<Math.min(naturalEnd(index),starts[index]+.8*rate))break;
                }
                byte[] data=discard(index);
                if(data.length>0){
                    int max=output.supportsOverlap()?SpeechSync.voices(syncMode):1;
                    while(active.size()>=max)stopSpeech(active.keySet().iterator().next());
                    double end=output.supportsOverlap()?hardEnd(index):naturalEnd(index);
                    try{
                        output.playCue(index,data,(naturalEnd(index)-t)/rate,(end-t)/rate,rate);
                        active.put(index,end);log.accept("Phát cue "+(index+1)+(active.size()>1?" · chồng TTS":""));
                    }catch(Exception e){error="Lỗi phát audio · "+e.getClass().getSimpleName()+" · "+e.getMessage();renderError=error;log.accept(error);stopSpeech();}
                }
                index++;
            }
        }
        int i=index;
        while(i<lines.length&&audio.containsKey(i))i++;
        if(!busy&&i<lines.length&&starts[i]<=t+horizon&&bytes<16*1024*1024&&now>=retryAt){
            JSONArray items=new JSONArray();
            for(int j=i;j<lines.length&&j<i+Math.max(1,Math.min(32,renderer.batchSize()))&&starts[j]<=t+horizon;j++)items.put(lines[j]);
            final CueContext context=CueContext.from(trackKey,metadata==null?"":metadata.title,i,items.length(),lines,translated,i==manualRetryCue,starts,cueEnds).withKeys(cacheGroup,cueKeys,items.length()).withTrace(trace);
            final int at=i,version=epoch;final boolean silent=skipMusic&&music[at];
            String lang=source;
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
                    if(silent){renderer.translateContext(lang,items,context,update);result=SILENT_AUDIO;}
                    else result=renderer.renderContext(lang,items,context,update);
                }
                catch(Exception e){failure=e.getMessage();}
                synchronized(Playback.this){
                    if(version!=epoch||closed)return;
                    busy=false;building=-1;renderTask=null;
                    if(at>=index){
                        if(result==null||result.length==0&&result!=SILENT_AUDIO){
                            error=failure==null?"TTS failed":failure;failed[at]=true;revision++;
                            renderError=error;if(at==manualRetryCue){manualRetryStatus="Thử lại thất bại · cue "+(at+1);manualRetryCue=-1;}retryCount++;retryAt=clock.getAsLong()+Math.min(12000,3000L*retryCount);
                            log.accept("Lỗi cue "+(at+1)+" · thử lại sau "+(retryAt-clock.getAsLong())+" ms · "+error);
                            if(retryCount>=2){audio.put(at,new byte[0]);retryCue=-1;retryCount=0;}
                        }else{
                            renderError="";failed[at]=false;resetRetry();if(at==manualRetryCue){manualRetryStatus="Thử lại thành công · cue "+(at+1);manualRetryCue=-1;}
                            long elapsed=clock.getAsLong()-started;
                            average=average==0?elapsed:.8*average+.2*elapsed;
                            audio.put(at,result);bytes+=result.length;remember(at,result);
                            log.accept((silent?"Dịch nhạc (không TTS) ":result==SILENT_AUDIO?"Lọc văn bản (không TTS) ":"Ready ")+(at+1)+" · "+elapsed+" ms");
                        }
                    }
                    tick();
                }
            });
        }
        if(!playing){
            if(!estimated||retryAt>now)alarm=timer.schedule(this::tick,Math.max(1,estimated?retryAt-now:retryAt>now?Math.min(untilStale,retryAt-now):untilStale),TimeUnit.MILLISECONDS);
            return;
        }
        double next=Math.min(limit(),boundary);
        for(double end:active.values())next=Math.min(next,end);
        // Detect natural audio completion early for queue mode and ducking.
        if(!active.isEmpty()&&output.supportsOverlap())next=Math.min(next,t+.10*rate);
        if(index<lines.length)next=Math.min(next,starts[index]>t?starts[index]:startDeadline(index));
        if(i<lines.length&&starts[i]>t+horizon)next=Math.min(next,starts[i]-horizon);
        long delay=Math.max(1,(long)Math.ceil((next-t)*1000/rate));
        if(!estimated)delay=Math.min(delay,Math.max(1,untilStale));
        if(retryAt>now)delay=Math.min(delay,retryAt-now);
        alarm=timer.schedule(this::tick,delay,TimeUnit.MILLISECONDS);
    }
    private byte[] discard(int i){
        byte[] data=audio.remove(i);if(data!=null)bytes-=data.length;return data;
    }
    synchronized void close(){closed=true;setPlaying(false);reset();timer.shutdownNow();worker.shutdownNow();}
}
