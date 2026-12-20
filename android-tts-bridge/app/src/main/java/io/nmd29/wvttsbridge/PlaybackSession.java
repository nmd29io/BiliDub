package io.nmd29.wvttsbridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.*;
import android.os.*;
import android.view.Surface;
import is.xyz.mpv.MPV;
import is.xyz.mpv.MPVNode;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Native playback owner. All MPV calls are serialized; UI observes immutable frames.
 *  Only application Context is retained, never Activity or View. */
final class PlaybackSession implements AutoCloseable {
    interface Listener {
        void frame(Frame frame);
        void loading(String quality,String message);
        void ready(String quality,boolean recovered);
        void failed(String reason);
        void closeRequested();
        void gesture(String text,int duration);
        void holdSpeed(boolean active);
        void qualityList();
        void message(String text);
    }
    static final class Frame {
        final double position; final boolean running,stopped,ended,buffering,ready; final String caption,retry,error; final int active; final long revision;
        Frame(double p,boolean run,boolean stop,boolean end,boolean buf,String text,boolean ready,String retry,String error,int active,long revision){
            position=p;running=run;stopped=stop;ended=end;buffering=buf;caption=text;this.ready=ready;this.retry=retry;this.error=error;this.active=active;this.revision=revision;
        }
    }
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private java.lang.ref.WeakReference<Listener> listener;
    boolean belongsTo(String key){return !closed&&!failed&&Objects.equals(id,key);}
    void observe(Listener next){listener=new java.lang.ref.WeakReference<>(next);}
    boolean observes(Listener owner){return listener.get()==owner;}
    void unobserve(Listener owner){
        if(!observes(owner))return;
        listener.clear();surfaceDestroyed();presentation(false,false,false,false);
    }
    void serviceStopped(){
        Listener observer=failed?null:listener.get();
        close();
        if(observer!=null)observer.closeRequested();
    }
    private NativeMedia media;
    private String id;
    private volatile boolean closing,closed,ready,failed,backgroundAllowed=true,running;
    private volatile BackgroundPolicy.Presentation presentation=new BackgroundPolicy.Presentation(false,false,false,false);
    private SharedPreferences preferences;
    private double resumeAt; private int appliedVolume=-1;
    private boolean holdActive;private double restoreSpeed=1;private long lastClockAt;
    private MPV mpv;
    private SessionTrace trace=SessionTrace.OFF;
    private volatile Frame latestFrame;
    PlaybackSession(Context context,Listener observer){app=context.getApplicationContext();listener=new java.lang.ref.WeakReference<>(observer);}
    private void emit(Consumer<Listener> event){ui.post(()->{Listener l=listener.get();if(l!=null&&!closed)event.accept(l);});}
    private void postFrame(){if(!framePending.compareAndSet(false,true))return;long queued=trace.enabled()?SystemClock.elapsedRealtime():0;
        ui.post(()->{framePending.set(false);Listener l=listener.get();Frame frame=latestFrame;if(l!=null&&!closed&&!changingQuality&&frame!=null){if(trace.enabled())diagnostics.uiDelay(SystemClock.elapsedRealtime()-queued);l.frame(frame);}});
    }
    void bind(NativeMedia m,Playback p,double at,long opened){
        media=m;trace=m.trace;diagnostics.setTrace(trace);playback=p;id=m.id;resumeAt=at;openStarted=opened;historyRecorder=new HistoryRecorder(m);
        preferences=TtsChoices.prefs(app);backgroundAllowed=preferences.getBoolean(BackgroundPolicy.AUDIO,true);
        audioManager=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        qualities=m.qualities;apiQuality=m.apiQuality;qualityPreference=preferences.getInt("videoQuality",StreamQuality.AUTO);selected=StreamQuality.select(qualities,qualityPreference,apiQuality);
        preferences.registerOnSharedPreferenceChangeListener(prefsListener);
    }
    synchronized void start(){if(!closed&&!failed&&!refreshingStartup&&sampler==null)sampler=worker.scheduleWithFixedDelay(this::sample,0,250,TimeUnit.MILLISECONDS);}
    private synchronized void pauseSampling(){if(sampler!=null){sampler.cancel(false);sampler=null;}}
    private void cancelRefreshTimeout(){ScheduledFuture<?> t=refreshTimeout;refreshTimeout=null;if(t!=null)t.cancel(false);}
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener=(prefs,key)->{
        if(BackgroundPolicy.AUDIO.equals(key)){backgroundAllowed=prefs.getBoolean(key,true);if(!mayPlay())pauseIfHidden();}
        if("originalVolume".equals(key)||"duckVideo".equals(key))submit(this::applyVideoVolume);
    };
    void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed){
        BackgroundPolicy.Presentation before=presentation;
        presentation=new BackgroundPolicy.Presentation(visible,pip,requesting,dismissed);
        if(before.showsVideo()!=presentation.showsVideo())diagnostics.presentation(presentation.showsVideo());
        if(!mayPlay())pauseIfHidden();
    }
    void enableBackgroundAudio(){
        // Publish permission before the Activity starts its background transition.
        backgroundAllowed=true;
        if(!preferences.getBoolean(BackgroundPolicy.AUDIO,true))preferences.edit().putBoolean(BackgroundPolicy.AUDIO,true).apply();
    }
    private boolean mayPlay(){return presentation.mayPlay(backgroundAllowed,closing||closed);}
    boolean ready(){return ready;} boolean failed(){return failed;} boolean changingQuality(){return changingQuality;}boolean qualityRequest(){return qualityRequest;}
    double position(){return position;}double speed(){return speed;}boolean intent(){return running||playbackController.intent();}
    StreamQuality selected(){return selected;}List<StreamQuality> qualities(){return qualities;}int qualityPreference(){return qualityPreference;}
    void zoom(double value){submit(()->{if(mpv!=null)mpv.setPropertyDouble("video-zoom",value);});}
    void speed(double value){submit(()->{if(ready&&mpv!=null){clearHold();mpv.setPropertyDouble("speed",value);speed=value;}});}
    void volumeChanged(){submit(this::applyVideoVolume);}
    void mediaCommand(String action){
        if(closed)return;
        if("STOP".equals(action))serviceStopped();
        else if("PLAY".equals(action))setPlaying(true);
        else if("PAUSE".equals(action))setPlaying(false);
        else if("BACK10".equals(action))relativeSeek(-10);
        else if("FORWARD10".equals(action))relativeSeek(10);
        else if("TOGGLE".equals(action))togglePlayback();
    }
    @Override public void close(){
        if(closed)return;saveHistory();closing=true;closed=true;listener.clear();
        if(preferences!=null)preferences.unregisterOnSharedPreferenceChangeListener(prefsListener);
        BiliSource a=startupRefresh;if(a!=null)a.close();BiliSource b=qualityRefresh;if(b!=null)b.close();qualityWorker.shutdownNow();startupWorker.shutdownNow();transcriptWorker.shutdownNow();
        pauseSampling();cancelRefreshTimeout();if(cdnProbe!=null)cdnProbe.close();ui.removeCallbacksAndMessages(null);
        if(id!=null)HistoryRecorder.afterPending(()->{try{PlaybackService.closeMedia(id);}finally{trace.closePart(false);if(trace.enabled())BridgeLog.flushNow();}});else trace.closePart(false);
        worker.execute(()->{try{try{abandonFocus();detach();}catch(Throwable ignored){}finally{MPV m=mpv;mpv=null;if(m!=null){try{m.removeLogObserver(mpvLogs);m.removeObserver(mpvEvents);}finally{m.close();trace.inc(SessionTrace.Count.MPV_CLOSE);}}}}finally{trace.closePart(true);if(trace.enabled())BridgeLog.flushNow();}});
    }
    private static final ScheduledThreadPoolExecutor SERIAL = new ScheduledThreadPoolExecutor(1,r->new Thread(r,"bilidub-mpv"));
    static { SERIAL.setRemoveOnCancelPolicy(true); }
    private final ScheduledThreadPoolExecutor worker=SERIAL;
    private final VideoSurfaceState<Surface> surfaces=new VideoSurfaceState<>();
    private final java.util.concurrent.atomic.AtomicBoolean surfacePending=new java.util.concurrent.atomic.AtomicBoolean();
    private final VideoOutputHealth videoHealth=new VideoOutputHealth();
    private Surface attachedSurface;
    private long attachedGeneration=-1,nextVideoCheck;
    private int attachedWidth,attachedHeight;
    private boolean restoreVideoTrack;
    long surfaceCreated(Surface value){
        long generation=surfaces.created(value);diagnostics.surface("created",generation);scheduleSurface();return generation;
    }
    void surfaceDestroyed(){surfaceDestroyed(surfaces.snapshot().generation);}
    void surfaceDestroyed(long generation){
        if(surfaces.destroyed(generation)){diagnostics.surface("destroyed",generation);scheduleSurface();}
    }
    void surfaceSize(long generation,int w,int h){if(surfaces.resize(generation,w,h))scheduleSurface();}
    private void scheduleSurface(){
        if(closed||!surfacePending.compareAndSet(false,true))return;
        submit(()->{surfacePending.set(false);attach();});
    }
    private boolean videoProperty(MPV m,String key,String value){
        int result=m.setPropertyString(key,value);
        if(result<0)BridgeLog.add("Perf · video "+key+" · "+m.errorString(result));
        return result>=0;
    }
    private void attach(){
        VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();Surface s=target.surface;MPV m=mpv;
        if(m==null)return;
        try{
            if(s==null||!s.isValid()){detach();return;}
            if(s!=attachedSurface||target.generation!=attachedGeneration){
                detach();
                if(surfaces.snapshot().generation!=target.generation||!s.isValid())return;
                m.attachSurface(s);
                attachedSurface=s;attachedGeneration=target.generation;
                // Geometry before GPU reconfiguration avoids another resize/reinit.
                updateSurfaceSize(m,target);
                videoProperty(m,"vo","gpu");videoProperty(m,"force-window","yes");
                // Restore selection only if MPV actually disabled the video track.
                if(restoreVideoTrack||"no".equals(m.getPropertyString("vid")))restoreVideoTrack=!videoProperty(m,"vid","auto");
                videoHealth.resetObservation();
                diagnostics.surface("attached",attachedGeneration);
            }else updateSurfaceSize(m,target);
        }catch(RuntimeException e){BridgeLog.add("Perf · Surface attach "+e.getClass().getSimpleName());}
    }
    private void updateSurfaceSize(MPV m,VideoSurfaceState.Snapshot<Surface> target){
        if(target.width>0&&target.height>0&&(attachedWidth!=target.width||attachedHeight!=target.height)){
            videoProperty(m,"android-surface-size",target.width+"x"+target.height);
            attachedWidth=target.width;attachedHeight=target.height;
        }
    }
    private void detach(){
        MPV m=mpv;
        if(m==null||attachedSurface==null)return;
        long generation=attachedGeneration,began=trace.enabled()?SystemClock.elapsedRealtime():0;
        try{
            // Lifecycle transition changes output only. Switching tracks here can
            // reconfigure the demux/decoder and disturb the continuing audio clock.
            videoProperty(m,"force-window","no");videoProperty(m,"vo","null");
        }finally{
            try{m.detachSurface();}finally{
                attachedSurface=null;attachedGeneration=-1;attachedWidth=attachedHeight=0;
                videoHealth.resetObservation();diagnostics.surface("detached",generation);
                if(trace.enabled())diagnostics.surfaceTransition(SystemClock.elapsedRealtime()-began);
            }
        }
    }
    String videoDecoder(){return decoderPreference(preferences.getString("videoHwdec","auto-safe"));}
    private static String decoderPreference(String value){return "mediacodec-copy".equals(value)||"no".equals(value)?value:"auto-safe";}
    void videoDecoder(String value){
        String mode=decoderPreference(value);
        submit(()->{
            preferences.edit().putString("videoHwdec",mode).apply();
            if(mpv!=null){videoProperty(mpv,"hwdec",mode);restoreVideoOutput("decoder");}
        });
    }
    void restoreVideo(){submit(()->restoreVideoOutput("manual"));}
    private void restoreVideoOutput(String reason){
        Surface s=surfaces.snapshot().surface;
        if(mpv==null||s==null||!s.isValid()||!started||changingQuality||refreshingStartup){
            if("manual".equals(reason))emit(l->l.message("Hình ảnh chưa sẵn sàng để khôi phục"));
            return;
        }
        trace.inc(SessionTrace.Count.OUTPUT_RECOVERY);BridgeLog.add("Perf · video output recovery · "+reason);
        try{
            // Explicit recovery only: rebuild the video decoder, not the audio track/file.
            if(hasAudio(mpv))restoreVideoTrack=videoProperty(mpv,"vid","no")||restoreVideoTrack;
            detach();attach();
        }catch(RuntimeException e){BridgeLog.add("Perf · video recovery "+e.getClass().getSimpleName());}
    }
    private void checkVideoOutput(MPV m,long now,double time,boolean run,boolean jumped){
        VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();
        if(!run||jumped||!presentation.showsVideo()||target.surface==null||!target.surface.isValid()||target.generation!=attachedGeneration){
            videoHealth.resetObservation();return;
        }
        if(now<nextVideoCheck)return;
        nextVideoCheck=now+1000;
        try{
            String vid=m.getPropertyString("vid");Boolean configured=m.getPropertyBoolean("vo-configured");
            if(videoHealth.observe(now,target.generation,true,time,vid,configured))restoreVideoOutput("vid="+vid+" vo="+configured);
        }catch(RuntimeException ignored){}
    }
    private volatile java.util.List<StreamQuality> qualities;
    private volatile StreamQuality selected;
    private volatile boolean changingQuality,qualityRequest;
    private volatile int qualityPreference=StreamQuality.AUTO;
    private int apiQuality;
    private StreamQuality rollbackQuality,loadingQuality;
    private int requestedPreference;
    private boolean restoringQuality,restorePlay,switchSeekIssued;
    private double switchAt,switchRate;
    private long switchStarted;
    private final ExecutorService qualityWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-stream-io"));
    private final ExecutorService transcriptWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-transcript"));
    private volatile BiliSource qualityRefresh;
    private final StreamRecovery qualityRecovery=new StreamRecovery();
    private Playback playback;
    private ScheduledFuture<?> sampler;
    private boolean audioAdded,started,verified,wasSeeking,recoveringPlayback;
    private boolean recoverPlay;private double recoverRate=1;
    private volatile BiliSource startupRefresh;
    private final ExecutorService startupWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-startup-io"));
    private volatile ScheduledFuture<?> refreshTimeout;
    private volatile BiliCdnProbe cdnProbe;
    private boolean probed403;
    private final StreamRecovery startupRecovery=new StreamRecovery();
    private final PlaybackController playbackController=new PlaybackController();
    private boolean resumeSeekIssued;private long stableSince;
    private boolean refreshedStartup;

    private volatile int lastMpvHttp;
    private volatile boolean lastMpvTls;
    private volatile boolean mpvEndError,mpvFileLoaded,mpvAudioError,mpvStartSeen;
    private volatile Long mpvEntry;
    private final MPV.EventObserver mpvEvents=new MPV.EventObserver(){
        public void eventProperty(String p){}
        public void eventProperty(String p,long v){}
        public void eventProperty(String p,boolean v){}
        public void eventProperty(String p,String v){}
        public void eventProperty(String p,double v){}
        public void eventProperty(String p,MPVNode v){}
        public void event(int event,MPVNode data){
            if(event==6){mpvEndError=false;mpvFileLoaded=false;mpvStartSeen=true;MPVNode n=data==null?null:data.get("playlist_entry_id");mpvEntry=n==null?null:n.asInt();}
            else if(event==8&&mpvStartSeen)mpvFileLoaded=true;
            else if(event==7&&data!=null&&mpvStartSeen){
                MPVNode entry=data.get("playlist_entry_id");Long eventEntry=entry==null?null:entry.asInt();
                if(mpvEntry!=null&&eventEntry!=null&&!mpvEntry.equals(eventEntry))return;
                MPVNode reason=data.get("reason"),error=data.get("error");
                if((reason!=null&&("error".equals(reason.asString())||Long.valueOf(4).equals(reason.asInt())))||
                    (error!=null&&error.asInt()!=null&&error.asInt()<0))mpvEndError=true;
            }
        }
    };
    private volatile String lastMpvIssue="";
    private volatile long lastVideoWarning;
    private static final java.util.regex.Pattern HTTP_ERROR=java.util.regex.Pattern.compile("(?:http[^0-9]{0,16}|server returned )([45][0-9]{2})");
    // Report diagnostic categories, never the signed URL or account credentials.
    private final MPV.LogObserver mpvLogs=(prefix,level,message)->{
        if(message==null||closed||level>30)return;
        String m=message.toLowerCase(Locale.ROOT),issue="";
        // Record a category, not the complete native message, which can contain signed URLs.
        String source=prefix==null?"":prefix.toLowerCase(Locale.ROOT);
        if(trace.enabled()&&level<=30&&(source.contains("mediacodec")||source.contains("vd")||source.contains("vo")||source.contains("gpu")||m.contains("mediacodec")||m.contains("egl_"))){
            long now=SystemClock.elapsedRealtime();
            if(now-lastVideoWarning>2000){lastVideoWarning=now;BridgeLog.add("Perf · native video warning · "+(source.contains("vd")||source.contains("mediacodec")||m.contains("mediacodec")?"decoder":"output/GPU"));}
        }
        java.util.regex.Matcher h=HTTP_ERROR.matcher(m);
        if(h.find()){lastMpvHttp=Integer.parseInt(h.group(1));issue="HTTP "+h.group(1);}
        else if(m.contains("certificate")||m.contains("ssl")||m.contains("tls")){lastMpvTls=true;issue="TLS/chứng chỉ";}
        else if(m.contains("resolve host")||m.contains("could not resolve")||m.contains("name or service not known"))issue="DNS";
        else if(m.contains("timed out")||m.contains("timeout"))issue="Timeout";
        else if(m.contains("connection refused")||m.contains("network is unreachable")||m.contains("failed to connect"))issue="Kết nối CDN";
        else if(m.contains("failed to open")||m.contains("error opening")||m.contains("invalid data"))issue="Không đọc được luồng";
        if(level<=20&&(m.contains("failed to open")||m.contains("error opening")||m.contains("no audio")||m.contains("could not open")))mpvAudioError=true;
        if(!issue.isEmpty()&&!issue.equals(lastMpvIssue)){lastMpvIssue=issue;BridgeLog.add("MPV · "+issue);}
    };
    private long seq,loadStarted,openStarted,startupBegan=-1;
    private boolean everReady;
    private volatile double position;
    private volatile double speed=1;
    private final PlaybackStatePublisher statePublisher=new PlaybackStatePublisher();
    private HistoryRecorder historyRecorder;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean focused;
    void togglePlayback(){
        submit(()->{
            if(ready&&mpv!=null){
                boolean paused=Boolean.TRUE.equals(mpv.getPropertyBoolean("pause"));
                if(Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached"))){seekCommand(mpv,"0","absolute");paused=true;}
                boolean nextPlay=paused&&mayPlay()&&requestFocus();playbackController.setIntent(nextPlay);
                mpv.setPropertyBoolean("pause",!nextPlay);
            }
        });
    }
    void setPlaying(boolean value){
        submit(()->{if(!value){playbackController.setIntent(false);recoverPlay=false;restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);return;}if(mpv==null||!ready)return;
            boolean next=value&&mayPlay()&&requestFocus();
            if(next&&Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached")))seekCommand(mpv,"0","absolute");
            playbackController.setIntent(next);mpv.setPropertyBoolean("pause",!next);
        });
    }
    void relativeSeek(int seconds){
        submit(()->{
            if(!ready||mpv==null)return;
            Double at=mpv.getPropertyDouble("time-pos");if(at==null)return;
            double target=GesturePolicy.seekTarget(at,seconds,media.duration);
            if(seekCommand(mpv,Double.toString(target),"absolute+exact")>=0)
                emit(l->l.gesture((seconds>0?"+":"")+seconds+" giây",850));
        });
    }
    void startHold(){
        submit(()->{
            if(!ready||mpv==null||holdActive||Boolean.TRUE.equals(mpv.getPropertyBoolean("pause"))
                ||Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached")))return;
            Double original=mpv.getPropertyDouble("speed");
            restoreSpeed=original==null||!Double.isFinite(original)||original<=0?speed:original;
            if(mpv.setPropertyDouble("speed",GesturePolicy.HOLD_SPEED)>=0){
                holdActive=true;speed=2.0;emit(l->l.holdSpeed(true));
            }
        });
    }
    private void clearHold(){if(holdActive){holdActive=false;emit(l->l.holdSpeed(false));}}
    void endHold(){
        submit(()->{
            if(!holdActive)return;
            clearHold();
            if(mpv!=null){mpv.setPropertyDouble("speed",restoreSpeed);speed=restoreSpeed;}
        });
    }
    void seekAbsolute(double t){submit(()->{if(ready&&mpv!=null)seekCommand(mpv,Double.toString(Math.max(0,Math.min(media.duration,t))),"absolute+exact");});}
    private void pauseIfHidden(){submit(()->{if(!mayPlay())pauseHiddenWorker();});}
    private void pauseHiddenWorker(){playbackController.setIntent(false);recoverPlay=false;restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);abandonFocus();}
    private boolean requestFocus(){
        if(focused)return true;if(audioManager==null)return true;
        if(focusRequest==null)focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(change->{if(change<0)submit(()->{focused=false;playbackController.setIntent(false);recoverPlay=false;restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);});},ui).build();
        focused=audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return focused;
    }
    private void abandonFocus(){if(audioManager!=null&&focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);focused=false;}
    void refreshQualityMenu(){
        if(!ready||changingQuality||qualityRequest)return;
        qualityRequest=true;emit(l->l.gesture("Đang làm mới chất lượng…",1800));
        try{qualityWorker.execute(()->{
            try(BiliSource source=new BiliSource(app,trace)){
                qualityRefresh=source;if(closed||closing)return;
                java.util.List<StreamQuality> fresh=StreamQuality.read(source.refreshMedia(media));
                submit(()->{qualityRequest=false;qualities=StreamQuality.merge(qualities,fresh);emit(Listener::qualityList);});
            }catch(Exception e){qualityRequest=false;emit(l->l.message("Không làm mới được danh sách chất lượng"));}finally{qualityRefresh=null;}
        });}catch(RejectedExecutionException e){qualityRequest=false;}
    }
    void requestQuality(int pref){submit(()->requestQualityWorker(pref));}
    private void requestQualityWorker(int pref){
        if(!ready||changingQuality||qualityRequest){emit(l->l.message("Trình phát chưa sẵn sàng"));return;}
        StreamQuality candidate=StreamQuality.select(qualities,pref,apiQuality);
        if(pref!=StreamQuality.AUTO&&candidate.qn!=pref){emit(l->l.message("Chất lượng chưa khả dụng"));return;}
        if(candidate.qn==selected.qn){qualityPreference=pref;preferences.edit().putInt("videoQuality",pref).apply();emit(l->l.ready(selected.label(),false));return;}
        prepareQuality(candidate,pref);
    }
    private void prepareQuality(StreamQuality candidate,int pref){
        if(closed||closing||qualityRequest||changingQuality||!ready)return;
        // The selected representation goes directly to MPV; even manual quality changes do not probe CDN.
        beginQuality(candidate,pref);
    }
    private void beginQuality(StreamQuality next,int pref){
        if(closed||!ready||mpv==null||changingQuality)return;
        MPV m=mpv;Double t=m.getPropertyDouble("time-pos");switchAt=t==null?position:t;
        if(!Double.isFinite(switchAt))switchAt=0;
        switchAt=Math.max(0,Math.min(switchAt,Math.max(0,media.duration-.2)));
        restorePlay=!Boolean.TRUE.equals(m.getPropertyBoolean("pause"))&&!Boolean.TRUE.equals(m.getPropertyBoolean("eof-reached"));
        switchRate=holdActive?restoreSpeed:speed;clearHold();rollbackQuality=selected;requestedPreference=pref;
        trace.inc(SessionTrace.Count.QUALITY);restoringQuality=false;changingQuality=true;ready=false;qualityRecovery.reset();
        loadQuality(next);
    }
    private void loadQuality(StreamQuality next){
        loadingQuality=next;switchStarted=SystemClock.elapsedRealtime();switchSeekIssued=false;resetLoadState();
        BridgeLog.add("Chất lượng · mở "+next.label()+" · "+next.codec+" · "+StartupSources.host(next.video));
        try{
            mpv.setPropertyBoolean("pause",true);
            pausedQualityClock();
            trace.inc(SessionTrace.Count.VIDEO_LOAD);if(mpv.command("loadfile",next.video,"replace")<0){qualityFailed();return;}
            emit(l->l.loading(next.label(),"Đang đổi "+next.label()+"…"));
        }catch(Exception e){qualityFailed();}
    }
    private int seekCommand(MPV m,String target,String mode){trace.inc(SessionTrace.Count.SEEK);return m.command("seek",target,mode);}
    private void pausedQualityClock()throws Exception{
        playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",switchAt).put("rate",switchRate)
            .put("native",true).put("playing",false).put("intentPlaying",restorePlay).put("visible",presentation.showsVideo()));
    }
    private void sampleQuality(MPV m)throws Exception{
        pausedQualityClock();
        if(mpvEndError||(!audioAdded&&accessDenied())){qualityFailed(false);return;}
        long now=SystemClock.elapsedRealtime();
        Double duration=m.getPropertyDouble("duration"),t=m.getPropertyDouble("time-pos");
        if(!mpvFileLoaded||!loadingQuality.video.equals(m.getPropertyString("path"))||duration==null||!media.matches(duration)){
            if(StartupDeadline.expired(now,switchStarted,StartupDeadline.VIDEO_MS)){lastMpvIssue="Timeout video";qualityFailed(false);}return;
        }
        if(!audioAdded){
            audioAdded=true;mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";switchStarted=now;
            if(!loadingQuality.audio.isEmpty()){trace.inc(SessionTrace.Count.AUDIO_ADD);if(m.command("audio-add",loadingQuality.audio,"select")<0){qualityFailed(true);return;}}
            return;
        }
        String aid=m.getPropertyString("aid");
        if(aid==null||!aid.matches("[0-9]+")||(!switchSeekIssued&&t==null)){
            if(mpvAudioError||accessDenied()||StartupDeadline.expired(now,switchStarted,StartupDeadline.AUDIO_MS)){
                if(!mpvAudioError&&!accessDenied())lastMpvIssue="Timeout audio/timeline";
                qualityFailed(!loadingQuality.audio.isEmpty());
            }return;
        }
        if(!switchSeekIssued){
            if(seekCommand(m,Double.toString(switchAt),"absolute+exact")<0){qualityFailed();return;}
            switchSeekIssued=true;switchStarted=now;return;
        }
        if(Boolean.TRUE.equals(m.getPropertyBoolean("seeking"))||t==null||Math.abs(t-switchAt)>.75){
            if(StartupDeadline.expired(now,switchStarted,StartupDeadline.SEEK_MS)){lastMpvIssue="Timeout seek";qualityFailed(false);}return;
        }
        selected=loadingQuality;position=t;wasSeeking=false;speed=switchRate;m.setPropertyDouble("speed",switchRate);
        playbackController.setIntent(restorePlay&&mayPlay());m.setPropertyBoolean("pause",!restorePlay||!mayPlay()||!requestFocus());
        changingQuality=false;ready=true;
        if(!restoringQuality){startupRecovery.reset();refreshedStartup=false;qualityPreference=requestedPreference;preferences.edit().putInt("videoQuality",qualityPreference).apply();}
        boolean recovered=restoringQuality;restoringQuality=false;
        BridgeLog.add("Chất lượng · "+selected.label()+(recovered?" · khôi phục":""));
        emit(l->l.ready(selected.label(),recovered));
    }
    private void qualityFailed(){qualityFailed(false);}
    private void qualityFailed(boolean audioFailure){
        if(restoringQuality||rollbackQuality==null){changingQuality=false;fail("MPV · không mở được chất lượng video");return;}
        if(closed||closing)return;
        BridgeLog.add("Chất lượng · "+loadingQuality.label()+" lỗi · "+(lastMpvHttp>0?"HTTP "+lastMpvHttp:lastMpvIssue.isEmpty()?"không sẵn sàng":lastMpvIssue));
        if(qualityRecovery.record(loadingQuality,audioFailure,SystemClock.elapsedRealtime())){trace.inc(SessionTrace.Count.FALLBACK);
            if(audioFailure&&!mpvEndError&&mpvFileLoaded){
                StreamQuality audio=qualityRecovery.sameVideoAudio(loadingQuality);
                if(audio!=null){
                    removeFailedAudio(loadingQuality.audio);loadingQuality=audio;audioAdded=false;
                    mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";switchStarted=SystemClock.elapsedRealtime();switchSeekIssued=false;
                    BridgeLog.add("MPV · đổi riêng audio · "+audio.audioLabel());return;
                }
            }
            StreamQuality alternate=qualityRecovery.next(loadingQuality,Collections.singletonList(loadingQuality),false);
            if(alternate!=null&&!closed&&!closing){loadQuality(alternate);return;}
        }
        restoringQuality=true;loadQuality(rollbackQuality);
    }
    private void applyVideoVolume(){if(mpv==null||preferences==null)return;int v=preferences.getInt("originalVolume",100);if(preferences.getBoolean("duckVideo",false)&&playback.speechActive())v=Math.round(v*.35f);if(v!=appliedVolume){mpv.setPropertyDouble("volume",v);appliedVolume=v;}}
    private void submit(Runnable task){if(!closed&&!worker.isShutdown())try{long queued=SystemClock.elapsedRealtime();worker.execute(()->{if(!closed)try{if(trace.enabled())diagnostics.commandDelay(SystemClock.elapsedRealtime()-queued);task.run();}catch(Throwable t){fail("MPV · "+t.getClass().getSimpleName());}});}catch(RejectedExecutionException ignored){}}
    private void option(MPV m,String key,String value){int result=m.setOptionString(key,value);if(result<0)BridgeLog.add("MPV · option "+key+" · "+m.errorString(result));}
    private File caFile()throws IOException{
        File file=new File(app.getCacheDir(),"mpv-ca.pem");
        if(!file.isFile()||file.length()<1024)try(InputStream in=app.getAssets().open("cacert.pem");OutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        return file;
    }
    private void init()throws Exception{
        File config=new File(app.getFilesDir(),"mpv"),cache=new File(app.getCacheDir(),"mpv");config.mkdirs();cache.mkdirs();
        MpvRuntime.ensureLoaded(app);
        trace.inc(SessionTrace.Count.MPV_INIT);MPV m=new MPV(app,config.getPath(),cache.getPath());mpv=m;m.addLogObserver(mpvLogs);m.addObserver(mpvEvents);
        option(m,"vo","gpu");option(m,"vid","auto");option(m,"gpu-context","android");option(m,"hwdec",videoDecoder());option(m,"msg-level","all=warn");
        option(m,"volume",Integer.toString(app.getSharedPreferences("bridge",android.content.Context.MODE_PRIVATE).getInt("originalVolume",100)));option(m,"audio-display","no");option(m,"ytdl","no");option(m,"load-scripts","no");option(m,"autoload-files","no");
        option(m,"idle","yes");option(m,"keep-open","yes");option(m,"network-timeout","5");
        // MPV handles network buffering using its native defaults; no local relay or disk range cache.
        option(m,"cache","auto");
        int bufferMB=preferences.getInt("mpvBufferMB",0);
        if(bufferMB==32||bufferMB==64||bufferMB==128||bufferMB==256||bufferMB==512){option(m,"demuxer-max-bytes",Long.toString(bufferMB*786432L));option(m,"demuxer-max-back-bytes",Long.toString(bufferMB*262144L));}
        option(m,"user-agent",BiliLogin.UA);option(m,"referrer",streamReferer());option(m,"http-header-fields","Origin: https://www.bilibili.com");option(m,"cookies","no");
        BridgeLog.add("MPV · header Bilibili · Referer video · Origin · không cookie CDN");
        BridgeLog.add("MPV · phát trực tiếp · cache auto");
        if(m.setOptionString("tls-verify","yes")<0||m.setOptionString("tls-ca-file",caFile().getAbsolutePath())<0)throw new IOException("Không cấu hình được TLS MPV");
        m.setPropertyBoolean("pause",true);
        attach();
        if(!loadStartup(selected)&&!recoverStartup(false))fail("MPV · không mở được nguồn");
    }
    private String streamReferer(){return media.videoId==null?"https://www.bilibili.com/":media.videoId.url();}
    private boolean hasAudio(MPV m){String aid=m.getPropertyString("aid");return aid!=null&&aid.matches("[0-9]+");}
    private volatile boolean refreshingStartup;
    private boolean startupExpired(){return startupBegan>=0&&StartupDeadline.expired(SystemClock.elapsedRealtime(),startupBegan,StartupDeadline.TOTAL_MS);}
    private boolean beginStartupRefresh(){
        if(closed||closing||refreshedStartup||startupExpired()||startupRecovery.expired(SystemClock.elapsedRealtime()))return false;
        refreshedStartup=true;trace.inc(SessionTrace.Count.REFRESH);
        final int pref=qualityPreference;
        final int requested=pref==StreamQuality.AUTO?(apiQuality>0?apiQuality:80):pref;
        BridgeLog.add("MPV · làm mới API DASH một lần");
        emit(l->l.loading(selected.label(),"Đang làm mới luồng…"));
        long budget=StartupDeadline.refreshBudget(SystemClock.elapsedRealtime(),startupBegan);
        if(budget<=0)return false;
        final long deadline=SystemClock.elapsedRealtime()+budget;
        refreshingStartup=true;pauseSampling();
        refreshTimeout=worker.schedule(()->{if(!closed&&!failed&&refreshingStartup)fail("MPV · API fallback quá hạn ("+budget+" ms)");},budget,TimeUnit.MILLISECONDS);
        startupWorker.execute(()->{
            List<StreamQuality> result=Collections.emptyList();
            long begin=trace.enabled()?SystemClock.elapsedRealtime():0;
            try(BiliSource source=new BiliSource(app,trace,deadline)){
                startupRefresh=source;
                if(!closed&&!closing&&!failed)result=StreamQuality.read(source.refreshMedia(media,false,requested));
            }catch(Exception e){BridgeLog.add("MPV · refresh "+e.getClass().getSimpleName());}
            finally{startupRefresh=null;}
            final List<StreamQuality> fresh=result;
            if(trace.enabled())BridgeLog.add("Perf · stream refresh "+(SystemClock.elapsedRealtime()-begin)+" ms");
            submit(()->{
                cancelRefreshTimeout();refreshingStartup=false;if(failed||closed)return;
                if(startupExpired()||startupRecovery.expired(SystemClock.elapsedRealtime())){fail("MPV · hết thời gian thử nguồn dự phòng");return;}
                StreamQuality hit=fresh.isEmpty()?null:startupRecovery.next(StreamQuality.select(fresh,pref,requested),fresh,true);
                if(hit!=null){qualities=StreamQuality.merge(qualities,fresh);if(loadStartup(hit)){start();return;}if(recoverStartup(false)){start();return;}}
                fail("MPV · không mở được nguồn dự phòng");
            });
        });
        return true;
    }
    private StreamQuality findStartup(StreamQuality q){
        return startupRecovery.next(q,qualities,false);
    }
    private void resetLoadState(){audioAdded=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";mpvEndError=false;mpvFileLoaded=false;mpvAudioError=false;mpvStartSeen=false;mpvEntry=null;}
    private boolean loadStartup(StreamQuality source){
        if(closed||closing||startupExpired())return false;
        if(startupBegan<0)startupBegan=SystemClock.elapsedRealtime();
        selected=source;
        verified=false;started=false;ready=false;resumeSeekIssued=false;stableSince=0;resetLoadState();
        mpv.setPropertyBoolean("pause",true);
        loadStarted=SystemClock.elapsedRealtime();
        trace.inc(SessionTrace.Count.VIDEO_LOAD);if(mpv.command("loadfile",source.video,"replace")<0)return false;
        BridgeLog.add("MPV · đang mở nguồn "+source.label()+" · audio "+source.audioLabel()+" · "+StartupSources.host(source.video));
        int cap=qualityPreference==StreamQuality.AUTO?apiQuality:qualityPreference;
        boolean reduced=source.qn<cap&&source.qn>0;
        emit(l->l.loading(source.label(),reduced?"Đang mở "+source.label()+" · chất lượng khả dụng":startupRecovery.attempts()==0?"Đang mở video…":"Đang thử CDN khác…"));
        return true;
    }
    private boolean accessDenied(){int h=lastMpvHttp;return h==401||h==403||h==404||h==410;}
    /** Only remove the failed external audio track; never touch the video or unknown tracks. */
    private void removeFailedAudio(String url){
        if(url.isEmpty())return;
        try{
            Integer count=mpv.getPropertyInt("track-list/count");
            if(count==null)return;
            for(int i=Math.min(64,count)-1;i>=0;i--){
                String path="track-list/"+i+"/";
                if("audio".equals(mpv.getPropertyString(path+"type"))&&url.equals(mpv.getPropertyString(path+"external-filename"))){
                    String aid=mpv.getPropertyString(path+"id");if(aid!=null&&aid.matches("[0-9]+"))mpv.command("audio-remove",aid);
                }
            }
        }catch(Throwable ignored){}
    }
    private boolean recoverStartup(boolean audioFailure){
        if(startupBegan<0)startupBegan=SystemClock.elapsedRealtime();
        if(startupExpired())return false;
        StreamCache.invalidate(BiliAccountStore.feedScope(app),media.videoId);
        if(trace.enabled()&&!audioFailure&&lastMpvHttp==403&&!probed403){probed403=true;cdnProbe=new BiliCdnProbe(selected.video,streamReferer());cdnProbe.start();}
        while(!closed&&!closing&&!startupExpired()&&startupRecovery.record(selected,audioFailure,SystemClock.elapsedRealtime())){
            trace.inc(SessionTrace.Count.FALLBACK);emit(l->l.loading(selected.label(),"Đang thử nguồn dự phòng…"));
            BridgeLog.add("MPV · thử lại "+startupRecovery.attempts()+"/"+StreamRecovery.MAX_ATTEMPTS+" · "+(audioFailure?"audio":"video")+(lastMpvHttp>0?" · HTTP "+lastMpvHttp:lastMpvIssue.isEmpty()?"":" · "+lastMpvIssue));
            if(audioFailure&&!mpvEndError&&mpvFileLoaded&&verified){
                StreamQuality alternative=startupRecovery.sameVideoAudio(selected);
                if(alternative!=null){
                    removeFailedAudio(selected.audio);selected=alternative;audioAdded=false;resumeSeekIssued=false;mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";
                    loadStarted=SystemClock.elapsedRealtime();
                    BridgeLog.add("MPV · đổi riêng audio · "+selected.audioLabel());return true;
                }
            }
            if(!audioFailure&&startupRecovery.shouldRefreshVideo(lastMpvHttp,refreshedStartup,SystemClock.elapsedRealtime())&&beginStartupRefresh())return true;
            StreamQuality next=findStartup(selected);
            if(startupRecovery.expired(SystemClock.elapsedRealtime()))return false;
            if(next==null)return beginStartupRefresh();
            if(loadStartup(next))return true;
            // A synchronous loadfile error applies to that new video URL, not the old audio.
            audioFailure=false;
        }
        return false;
    }
    static final class TranscriptItem {
        final int index;final Playback.Row row;
        TranscriptItem(int index,Playback.Row row){this.index=index;this.row=row;}
    }
    void transcript(String query,Consumer<List<TranscriptItem>> done){
        if(closed||playback==null)return;
        try{transcriptWorker.execute(()->{
            List<TranscriptItem> rows=new ArrayList<>();
            int count=playback.rowCount(id);
            for(int i=0;i<count&&!closed&&!Thread.currentThread().isInterrupted();i++){
                Playback.Row row=playback.row(id,i);if(row==null)continue;
                if(query.isEmpty()||row.original.toLowerCase(Locale.ROOT).contains(query)||
                   row.text!=null&&row.text.toLowerCase(Locale.ROOT).contains(query)||HistoryRepository.stamp(row.start).contains(query))
                    rows.add(new TranscriptItem(i,row));
            }
            ui.post(()->{if(!closed)done.accept(rows);});
        });}catch(RejectedExecutionException ignored){}
    }
    private final PlaybackDiagnostics diagnostics=new PlaybackDiagnostics();
    private final java.util.concurrent.atomic.AtomicBoolean framePending=new java.util.concurrent.atomic.AtomicBoolean();
    private void sample(){
        long tickStart=trace.enabled()?SystemClock.elapsedRealtime():0;
        if(closing||closed||failed)return;
        try{
            if(!started&&startupExpired()){fail("MPV · quá hạn mở nguồn (18 giây)");return;}
            if(refreshingStartup)return;
            if(PlaybackService.nativePlayback(id)!=playback){emit(Listener::closeRequested);return;}
            if(mpv==null){if(!mayPlay())return;Surface s=surfaces.snapshot().surface;if(s==null||!s.isValid())return;init();if(failed||closed||closing||refreshingStartup)return;}
            attach();MPV m=mpv;
            if(changingQuality){sampleQuality(m);return;}
            if(started&&(mpvEndError||(!selected.audio.isEmpty()&&!hasAudio(m)&&mpvAudioError))){
                boolean audioFailure=!mpvEndError;
                PlaybackController.Snapshot snapshot=playbackController.snapshot(position,speed,media.duration,holdActive,restoreSpeed);
                resumeAt=snapshot.position;recoverRate=snapshot.rate;recoverPlay=snapshot.play;recoveringPlayback=true;clearHold();
                started=false;ready=false;resumeSeekIssued=false;
                m.setPropertyBoolean("pause",true);
                playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",resumeAt).put("rate",recoverRate)
                    .put("native",true).put("playing",false).put("intentPlaying",recoverPlay).put("visible",presentation.showsVideo()));
                if(!recoverStartup(audioFailure))fail("MPV · phát video/audio lỗi");
                return;
            }
            // The episode budget gates new retries; allow the in-flight phase its own deadline.
            if(!verified){
                Double duration=m.getPropertyDouble("duration");
                if(mpvEndError||accessDenied()){if(!recoverStartup(false))fail("MPV · không mở được nguồn video");return;}
                if(!mpvFileLoaded||duration==null||duration<=0||!selected.video.equals(m.getPropertyString("path"))){
                    if(StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.VIDEO_MS)){
                        lastMpvIssue="Timeout video";if(!recoverStartup(false))fail("MPV · video quá hạn, hết nguồn dự phòng");
                    }
                    return;
                }
                if(!media.matches(duration)){fail("MPV · thời lượng video không khớp phụ đề");return;}
                // A paused video-only DASH file may expose duration before time-pos. Audio is attached first.
                verified=true;
                BridgeLog.add(String.format(Locale.ROOT,"MPV · timeline hợp lệ · %.2fs",duration));
            }
            if(!audioAdded){
                if(!selected.audio.isEmpty()){
                    mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";
                    BridgeLog.add("MPV · mở audio "+selected.audioLabel()+" · "+StartupSources.host(selected.audio));
                    loadStarted=SystemClock.elapsedRealtime();
                    trace.inc(SessionTrace.Count.AUDIO_ADD);int result=m.command("audio-add",selected.audio,"select");
                    if(result<0){if(!recoverStartup(true))fail("MPV · không mở được DASH audio");return;}
                }
                audioAdded=true;
                if(selected.audio.isEmpty())loadStarted=SystemClock.elapsedRealtime();
            }
            if(!started){
                if(mpvEndError){if(!recoverStartup(false))fail("MPV · lỗi luồng video");return;}
                // Never start narration until mpv has a verified timeline and an audio track.
                String aid=m.getPropertyString("aid");
                if(aid==null||!aid.matches("[0-9]+")){
                    boolean timeout=StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.AUDIO_MS);
                    if(mpvAudioError||accessDenied()||timeout){
                        if(timeout&&!mpvAudioError&&!accessDenied())lastMpvIssue="Timeout audio";
                        if(!recoverStartup(!selected.audio.isEmpty()))fail("MPV · audio không sẵn sàng, hết nguồn dự phòng");
                    }
                    return;
                }
                if(resumeAt>0&&resumeAt<media.duration-.1){
                    Double at=m.getPropertyDouble("time-pos");
                    if(!resumeSeekIssued&&(at==null||Math.abs(at-resumeAt)>.75)){
                        loadStarted=SystemClock.elapsedRealtime();
                        if(seekCommand(m,Double.toString(resumeAt),"absolute+exact")<0){lastMpvIssue="Lỗi seek";if(!recoverStartup(false))fail("MPV · không khôi phục được vị trí");return;}
                        resumeSeekIssued=true;
                        BridgeLog.add("MPV · khôi phục vị trí");return;
                    }
                    if(Boolean.TRUE.equals(m.getPropertyBoolean("seeking"))||at==null||Math.abs(at-resumeAt)>.75){
                        if(StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.SEEK_MS)){
                            lastMpvIssue="Timeout seek";if(!recoverStartup(false))fail("MPV · không khôi phục được vị trí");
                        }
                        return;
                    }
                }
                started=true;ready=true;everReady=true;startupBegan=-1;
                Double t=m.getPropertyDouble("time-pos");double target=resumeAt>0?resumeAt:(t==null?0:t);position=target;if(historyRecorder!=null)historyRecorder.enqueue(app,target,SystemClock.elapsedRealtime(),true);resumeAt=0;resumeSeekIssued=false;
                double rate=recoveringPlayback?recoverRate:1;
                if(recoveringPlayback)m.setPropertyDouble("speed",rate);
                playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",target).put("rate",rate)
                    .put("native",true).put("playing",false).put("intentPlaying",false).put("visible",presentation.showsVideo()));
                boolean intended=recoveringPlayback?recoverPlay:playbackController.intent();
                playbackController.setIntent(intended&&mayPlay());
                m.setPropertyBoolean("pause",!mayPlay()||!intended||!requestFocus());
                recoveringPlayback=false;stableSince=SystemClock.elapsedRealtime();
                trace.ready();BridgeLog.add("MPV · video + audio sẵn sàng");
                emit(l->l.ready(selected.label(),false));
                if(openStarted>0){BridgeLog.add("Mở video · MPV sẵn sàng sau "+(SystemClock.elapsedRealtime()-openStarted)+" ms");openStarted=0;}
            }
            Double real=m.getPropertyDouble("time-pos"),r=m.getPropertyDouble("speed");
            Boolean paused=m.getPropertyBoolean("pause"),buffering=m.getPropertyBoolean("paused-for-cache"),
                seeking=m.getPropertyBoolean("seeking"),ended=m.getPropertyBoolean("eof-reached");
            if(real==null||r==null||paused==null){return;}
            playbackController.setIntent(!paused&&!Boolean.TRUE.equals(ended));
            if(stableSince!=0&&SystemClock.elapsedRealtime()-stableSince>=30000){startupRecovery.reset();refreshedStartup=false;stableSince=0;}
            boolean run=mayPlay()&&!paused&&!Boolean.TRUE.equals(buffering)&&!Boolean.TRUE.equals(seeking)&&!Boolean.TRUE.equals(ended);
            boolean seekNow=Boolean.TRUE.equals(seeking);long now=SystemClock.elapsedRealtime();
            boolean jumped=PlaybackTiming.jumped(position,real,lastClockAt==0?-1:now-lastClockAt,speed,r,running,seekNow,wasSeeking);
            wasSeeking=seekNow;lastClockAt=now;
            position=real;speed=r;
            long syncAt=trace.enabled()?SystemClock.elapsedRealtime():0;
            playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",real).put("rate",r)
                .put("native",true).put("playing",run).put("intentPlaying",!paused&&!Boolean.TRUE.equals(ended))
                .put("visible",presentation.showsVideo()).put("seek",jumped).put("ended",Boolean.TRUE.equals(ended)));
            if(trace.enabled())diagnostics.syncDelay(SystemClock.elapsedRealtime()-syncAt,playback.speechActive());
            applyVideoVolume();
            checkVideoOutput(m,now,real,run,jumped);
            if(trace.enabled())diagnostics.sample(m,real,r,run,!paused&&!Boolean.TRUE.equals(ended),Boolean.TRUE.equals(buffering),Boolean.TRUE.equals(seeking));
            int mediaState=Boolean.TRUE.equals(ended)?android.media.session.PlaybackState.STATE_STOPPED:paused?android.media.session.PlaybackState.STATE_PAUSED:run?android.media.session.PlaybackState.STATE_PLAYING:android.media.session.PlaybackState.STATE_BUFFERING;
            if(statePublisher.shouldPublish(mediaState,real,r,jumped,SystemClock.elapsedRealtime()))PlaybackService.playerState(id,mediaState,real,r);
            if(changingQuality)return;
            running=run;if(!presentation.showsVideo())return;
            Playback.Row row=playback.currentRow(id);
            final String text=row==null?"":MusicCue.display(row.original,row.text,row.music)+(row.failed?" · Lỗi dịch/TTS":"");
            Frame next=new Frame(real,run,paused||Boolean.TRUE.equals(ended),Boolean.TRUE.equals(ended),Boolean.TRUE.equals(buffering)||Boolean.TRUE.equals(seeking),text,ready,playback.retryStatus(),playback.renderError(),playback.activeRow(id),playback.transcriptRevision(id));
            latestFrame=next;postFrame();
        }catch(Throwable e){fail("MPV · "+e.getClass().getSimpleName()+": "+safe(e.getMessage()));}finally{if(trace.enabled())diagnostics.workerEnd(SystemClock.elapsedRealtime()-tickStart);}
    }
    private static String safe(String s){
        if(s==null)return "";
        return s.replaceAll("https?://\\S+","[URL]").substring(0,Math.min(160,s.replaceAll("https?://\\S+","[URL]").length()));
    }
    private void fail(String reason){
        if(failed||closed)return;saveHistory();failed=true;ready=false;pauseSampling();cancelRefreshTimeout();BiliSource pending=startupRefresh;if(pending!=null)pending.close();BridgeLog.add(reason);if(selected!=null)BridgeLog.add("MPV · chẩn đoán cuối · host "+StartupSources.host(selected.video)+" · HTTP "+lastMpvHttp+" · TLS "+lastMpvTls+" · file "+mpvFileLoaded+" · timeline "+verified+" · audio "+audioAdded+" · "+lastMpvIssue);trace.failed();BridgeLog.flushNow();
        try{if(mpv!=null)mpv.setPropertyBoolean("pause",true);}catch(Throwable ignored){}
        HistoryRecorder.afterPending(()->PlaybackService.closeMedia(id));
        emit(l->l.failed(reason));
    }
    void saveHistory(){if(everReady&&historyRecorder!=null)historyRecorder.enqueue(app,position,SystemClock.elapsedRealtime(),true);}

}
