package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.BiliPlaySession;
import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.narration.CueMergePolicy;
import io.nmd29.wvttsbridge.player_ui.GesturePolicy;
import io.nmd29.wvttsbridge.history_storage.HistoryRecorder;
import io.nmd29.wvttsbridge.shared.MediaClock;
import io.nmd29.wvttsbridge.runtime.MpvRuntime;
import io.nmd29.wvttsbridge.narration.MusicCue;
import io.nmd29.wvttsbridge.narration.Playback;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.history_storage.StreamCache;
import io.nmd29.wvttsbridge.catalog.WebStreamResolver;

import android.content.Context;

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
final class PlaybackSession implements AutoCloseable,PlayerSessionPort<Surface> {
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private java.lang.ref.WeakReference<Listener> listener;
    boolean belongsTo(String key){return !closed&&!failed&&Objects.equals(id,key);}
    void observe(Listener next){listener=new java.lang.ref.WeakReference<>(next);audioOnlyDetached=false;}
    public boolean observes(Listener owner){return listener.get()==owner;}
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
    private volatile boolean closing,closed,ready,failed,backgroundAllowed=true,running,audioOnlyDetached;
    private volatile BackgroundPolicy.Presentation presentation=new BackgroundPolicy.Presentation(false,false,false,false);
    private PreferenceStore preferences;
    private volatile MediaMode mode=MediaMode.VIDEO;
    private MediaMode loadingMode=MediaMode.VIDEO,rollbackMode=MediaMode.VIDEO;
    private final NarrationClock narrationClock=new NarrationClock();
    private boolean narrationSeek;
    private double resumeAt; private int appliedVolume=-1;
    private boolean holdActive;private double restoreSpeed=1;private final PlaybackTiming timing=new PlaybackTiming();
    private MPV mpv;
    private SessionTrace trace=SessionTrace.OFF;
    private volatile Frame latestFrame;
    PlaybackSession(Context context,Listener observer){app=context.getApplicationContext();listener=new java.lang.ref.WeakReference<>(observer);}
    private void emit(Consumer<Listener> event){ui.post(()->{Listener l=listener.get();if(l!=null&&!closed)event.accept(l);});}
    private void postFrame(){if(!framePending.compareAndSet(false,true))return;long queued=trace.enabled()?SystemClock.elapsedRealtime():0;
        ui.post(()->{framePending.set(false);Listener l=listener.get();Frame frame=latestFrame;if(l!=null&&!closed&&!failed&&!changingQuality&&frame!=null){if(trace.enabled())diagnostics.uiDelay(SystemClock.elapsedRealtime()-queued);l.frame(frame);}});
    }
    void bind(NativeMedia m,Playback p,double at,long opened){
        media=m;trace=m.trace;diagnostics.setTrace(trace);playback=p;id=m.id;resumeAt=at;openStarted=opened;historyRecorder=m.isWeb?null:new HistoryRecorder(m,()->PlaybackService.currentMedia()==m);
        preferences=new AndroidPreferenceStore(app);mode=m.isWeb?MediaMode.VIDEO:MediaMode.read(preferences.get(PreferenceStore.MEDIA_MODE));playback.setMergePolicy(defaultMerge());backgroundAllowed=preferences.get(PreferenceStore.BACKGROUND_AUDIO);
        audioManager=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        qualities=m.qualities;apiQuality=m.apiQuality;qualityPreference=preferences.get(PreferenceStore.VIDEO_QUALITY);selected=StreamQuality.select(qualities,StreamQuality.AUTO,apiQuality);

        preferences.subscribe(prefsListener);
    }
    public synchronized void start(){if(!closed&&!failed&&sampler==null)sampler=worker.scheduleWithFixedDelay(this::sample,0,250,TimeUnit.MILLISECONDS);}
    private synchronized void pauseSampling(){if(sampler!=null){sampler.cancel(false);sampler=null;}}
    private final PreferenceStore.Listener prefsListener=(prefs,key)->{
        if(closing||closed)return;
        if(PreferenceStore.BACKGROUND_AUDIO.matches(key)){backgroundAllowed=prefs.get(PreferenceStore.BACKGROUND_AUDIO);if(!mayPlay())pauseIfHidden();}
        if(PreferenceStore.ORIGINAL_VOLUME.matches(key)||PreferenceStore.DUCK_VIDEO.matches(key))submit(this::applyVideoVolume);
        if(PreferenceStore.MERGE_MODE.matches(key)||PreferenceStore.MERGE_GAP.matches(key)||PreferenceStore.MERGE_SPAN.matches(key))applyDefaultMerge();
        if(PreferenceStore.DECODER.matches(key))submit(this::applyVideoDecoder);
    };
    public void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed){presentation(visible,pip,requesting,dismissed,requesting);}
    public void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed,boolean transitioning){
        BackgroundPolicy.Presentation before=presentation;
        BackgroundPolicy.Presentation next=new BackgroundPolicy.Presentation(visible,pip,requesting,dismissed,transitioning);
        if(!next.sameOutputState(before))presentation=next;
        if(before.showsVideo()!=presentation.showsVideo())diagnostics.presentation(presentation.showsVideo());
        if(!mayPlay())pauseIfHidden();
    }
    public void enableBackgroundAudio(){
        // Publish permission before the Activity starts its background transition.
        backgroundAllowed=true;
        if(!preferences.get(PreferenceStore.BACKGROUND_AUDIO))preferences.edit().put(PreferenceStore.BACKGROUND_AUDIO,true).apply();
    }
    public void retainAudioAfterPip(){enableBackgroundAudio();audioOnlyDetached=true;}
    boolean retainedAudioAfterPip(){return audioOnlyDetached&&!closed&&!failed;}
    private boolean mayPlay(){return presentation.mayPlay(backgroundAllowed,closing||closed);}
    public boolean ready(){return ready;} public boolean failed(){return failed;} public boolean changingQuality(){return changingQuality;}public boolean qualityRequest(){return qualityRequest;}
    private void applyDefaultMerge(){if(playback!=null)playback.setMergePolicy(defaultMerge());}
    private CueMergePolicy defaultMerge(){return new CueMergePolicy(preferences.get(PreferenceStore.MERGE_MODE),preferences.get(PreferenceStore.MERGE_GAP),preferences.get(PreferenceStore.MERGE_SPAN));}
    public double position(){return position;}public double speed(){return userSpeed;}public boolean intent(){return playbackController.intent();}
    public Quality selectedQuality(){return new Quality(selected.qn,selected.codec,selected.label());}
    public List<Quality> qualityChoices(){List<Quality> out=new ArrayList<>();for(StreamQuality q:qualities)out.add(new Quality(q.qn,q.codec,q.label()));return out;}
    public void updateTitle(String title){PlaybackService.updateTitle(id,title);}
    public boolean retryCurrent(){return PlaybackService.retryCurrent(id);}
    public void retryAsr(){PlaybackService.retryAsr(media);}
    public void selectSubtitle(String track){PlaybackService.selectSubtitle(media,track);}
    StreamQuality selected(){return selected;}List<StreamQuality> qualities(){return qualities;}public int qualityPreference(){return qualityPreference;}
    public MediaMode mode(){return mode;}
    public boolean supportsAudioOnly(){return selected!=null&&!selected.audio.isEmpty();}
    public String playbackLabel(){return mode==MediaMode.VIDEO?selected.label():mode.label;}
    private MediaMode outputMode(){return changingQuality?loadingMode:mode;}
    public void requestMode(MediaMode target){submit(()->switchMode(target));}
    private void switchMode(MediaMode target){
        if(target==mode)return;if(changingQuality||qualityRequest){emit(l->l.message("Đang đổi nguồn, thử lại sau"));return;}
        if(target==MediaMode.AUDIO&&selected.audio.isEmpty()){emit(l->l.message("Nguồn không có DASH audio riêng"));return;}
        if(target==MediaMode.TTS&&!media.hasSubtitles&&!media.subtitlePending){emit(l->l.message("Video không có phụ đề để đọc"));return;}
        if(!ready){
            // Before transport is ready, restart only its opening phase at the original resume point.
            if(target==MediaMode.TTS){mode=target;enterNarration(resumeAt,playbackController.intent(),userSpeed,false);if(ready)saveMode();}
            else if(mpv!=null){mode=target;startupBegan=-1;configureOutput(target);if(!loadStartup(selected))fail("MPV · không mở được nguồn");saveMode();}
            else{mode=target;saveMode();}
            return;
        }
        double at=position;boolean play=playbackController.intent();
        if(target==MediaMode.TTS){mode=target;enterNarration(at,play,userSpeed,false);if(ready)saveMode();return;}
        rollbackMode=mode;rollbackQuality=selected;loadingMode=target;requestedPreference=qualityPreference;
        switchAt=Math.max(0,Math.min(at,Math.max(0,media.duration-.2)));switchRate=userSpeed;restorePlay=play;clearHold();
        restoringQuality=false;changingQuality=true;ready=false;
        try{pausedQualityClock();if(mpv==null)openMpv();loadQuality(selected);}
        catch(Exception e){qualityFailed();}
    }
    private void saveMode(){preferences.edit().put(PreferenceStore.MEDIA_MODE,mode.name()).apply();}
    private void enterNarration(double at,boolean play,double rate,boolean recovered){
        clearHold();
        try{playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",at).put("rate",rate).put("native",true).put("playing",false).put("intentPlaying",play));}catch(Exception e){fail("TTS · không đồng bộ được timeline");return;}
        releaseTransport();
        mode=MediaMode.TTS;changingQuality=false;startupBegan=-1;started=verified=ready=everReady=true;resumeAt=0;
        position=narrationClock.anchor(at,rate,SystemClock.elapsedRealtime(),media.duration);narrationSeek=false;
        userSpeed=speed=rate;playbackController.setIntent(play&&mayPlay()&&requestFocus());
        trace.ready();BridgeLog.add("Phát · chỉ TTS");
        emit(l->l.ready(mode.label,recovered));
    }
    private void releaseTransport(){
        MPV old=mpv;if(old==null)return;
        try{old.setPropertyBoolean("pause",true);old.command("stop");detach();}catch(RuntimeException ignored){}
        finally{mpv=null;attachedSurface=null;attachedGeneration=-1;attachedWidth=attachedHeight=0;suspendedVideoTrack=null;restoreVideoTrack=false;
            try{old.removeLogObserver(mpvLogs);old.removeObserver(mpvEvents);}finally{old.close();trace.inc(SessionTrace.Count.MPV_CLOSE);}
        }
    }
    private void seekNarration(double at){
        position=narrationClock.anchor(at,speed,SystemClock.elapsedRealtime(),media.duration);narrationSeek=true;sampleNarration();
    }
    private void sampleNarration(){
        try{
            long now=SystemClock.elapsedRealtime();
            if(!media.hasSubtitles&&!media.subtitlePending)playbackController.setIntent(false);
            boolean run=playbackController.intent()&&mayPlay()&&media.hasSubtitles&&position<media.duration;
            position=narrationClock.sample(now,run,media.duration);
            boolean eof=position>=media.duration,paused=!playbackController.intent()||eof;
            boolean jumped=narrationSeek;narrationSeek=false;run=run&&!eof;
            if(eof)playbackController.setIntent(false);
            playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",position).put("rate",speed)
                .put("native",true).put("userRate",holdActive?GesturePolicy.HOLD_SPEED:userSpeed).put("hold",holdActive).put("allowSlow",preferences.get(PreferenceStore.ADAPTIVE_SLOW))
                .put("playing",run).put("intentPlaying",!paused).put("visible",presentation.showsVideo()).put("seek",jumped).put("ended",eof));
            double next=holdActive?GesturePolicy.HOLD_SPEED:userSpeed*(run?playback.videoFactor():1);
            if(Math.abs(speed-next)>.015){speed=next;narrationClock.rate(speed);}
            int state=eof?android.media.session.PlaybackState.STATE_STOPPED:paused?android.media.session.PlaybackState.STATE_PAUSED:run?android.media.session.PlaybackState.STATE_PLAYING:android.media.session.PlaybackState.STATE_BUFFERING;
            if(statePublisher.shouldPublish(state,position,speed,jumped,now))PlaybackService.playerState(id,state,position,speed);
            if(historyRecorder!=null)historyRecorder.observe(app,position,now,run,paused);
            running=run;if(!presentation.showsVideo())return;Playback.Row row=playback.currentRow(id);
            String text=row==null?"":MusicCue.display(row.original,row.text,row.music)+(row.failed?" · Lỗi dịch/TTS":"");
            latestFrame=new Frame(position,run,paused,eof,!paused&&!media.hasSubtitles,false,text,ready,playback.retryStatus(),playback.renderError(),playback.activeRow(id),playback.transcriptRevision(id),playback.translating(),playback.synthesizing(),playback.translatingRange());postFrame();
        }catch(Exception e){fail("TTS · "+e.getClass().getSimpleName());}
    }
    private void configureOutput(MediaMode target){
        if(mpv==null)return;suspendedVideoTrack=null;restoreVideoTrack=false;
        if(target!=MediaMode.VIDEO){videoProperty(mpv,"vid","no");videoProperty(mpv,"force-window","no");videoProperty(mpv,"vo","null");}
        else{videoProperty(mpv,"vid","auto");if(surfaces.snapshot().hasGeometry()){videoProperty(mpv,"vo","gpu");videoProperty(mpv,"force-window","yes");attach();}else{videoProperty(mpv,"vo","null");videoProperty(mpv,"force-window","no");}}
        outputTransition();
    }
    public void zoom(double value){submit(()->{if(mpv!=null)mpv.setPropertyDouble("video-zoom",value);});}
    public void speed(double value){submit(()->{if(ready){clearHold();if(mode==MediaMode.TTS){sampleNarration();userSpeed=speed=value;narrationClock.anchor(position,value,SystemClock.elapsedRealtime(),media.duration);}else if(mpv!=null&&mpv.setPropertyDouble("speed",value)>=0){userSpeed=value;speed=value;}}});}
    void volumeChanged(){submit(this::applyVideoVolume);}
    void mediaCommand(String action){
        if(closed)return;
        if("STOP".equals(action))serviceStopped();
        else if(PlayerSessionPort.AUDIO_ONLY.equals(action)){Listener observer=listener.get();if(observer!=null)observer.audioOnlyRequested();}
        else if("PLAY".equals(action))setPlaying(true);
        else if("PAUSE".equals(action))setPlaying(false);
        else if("BACK10".equals(action))relativeSeek(-10);
        else if("FORWARD10".equals(action))relativeSeek(10);
        else if("TOGGLE".equals(action))togglePlayback();
    }
    @Override public void close(){
        if(closed)return;saveHistory();closing=true;closed=true;listener.clear();
        if(preferences!=null)preferences.unsubscribe(prefsListener);
        BiliSource b=qualityRefresh;if(b!=null)b.close();qualityWorker.shutdownNow();transcriptWorker.shutdownNow();
        pauseSampling();ui.removeCallbacksAndMessages(null);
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
    private String suspendedVideoTrack; // worker-owned exact DASH video track
    public long surfaceCreated(Surface value){
        long generation=surfaces.created(value);diagnostics.surface("created",generation);scheduleSurface();return generation;
    }
    public void surfaceDestroyed(){surfaceDestroyed(surfaces.snapshot().generation);}
    public void surfaceDestroyed(long generation){
        if(!surfaces.destroyed(generation))return;
        diagnostics.surface("destroyed",generation);
        // Invalidate immediately; retire only this generation on the MPV worker.
        // The callback never waits behind native VO calls on the main thread.
        // MPV owns the old native window until it processes the detach.
        try{worker.execute(()->{
            try{if(attachedGeneration==generation)detach();}
            catch(RuntimeException e){BridgeLog.add("Perf · Surface retire "+e.getClass().getSimpleName());}
        });}catch(RejectedExecutionException ignored){}
        scheduleSurface();
    }
    public void surfaceSize(long generation,int w,int h){if(surfaces.resize(generation,w,h))scheduleSurface();}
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
        if(m==null||outputMode()!=MediaMode.VIDEO)return;
        try{
            if(s==null||!s.isValid()){detach();return;}
            // SurfaceCreated precedes SurfaceChanged. Never initialize a new GPU output
            // at unknown geometry and immediately reconfigure it a second time.
            if(!target.hasGeometry()){if(attachedGeneration!=target.generation)detach();return;}
            if(s!=attachedSurface||target.generation!=attachedGeneration){
                detach();
                if(surfaces.snapshot().generation!=target.generation||!s.isValid())return;
                m.attachSurface(s);
                attachedSurface=s;attachedGeneration=target.generation;
                if(surfaces.snapshot().generation!=target.generation||!s.isValid()){detach();return;}
                // Geometry before GPU reconfiguration avoids another resize/reinit.
                updateSurfaceSize(m,target);
                if(suspendedVideoTrack!=null){
                    // The audio was left running with the video track deselected.
                    // The existing GPU driver creates a fresh video chain on track selection,
                    // avoiding UPDATE_VO's global relative seek.
                    String track=suspendedVideoTrack;
                    boolean restored=videoProperty(m,"vid",track);
                    if(!restored)restored=videoProperty(m,"vid","auto");
                    restoreVideoTrack=!restored;
                    if(restored){suspendedVideoTrack=null;videoProperty(m,"force-window","yes");}
                    if(trace.enabled())BridgeLog.add("Perf · DASH video track resume "+restored);
                }else{
                    videoProperty(m,"force-window","yes");videoProperty(m,"vo","gpu");
                    // Restore selection only if MPV actually disabled the video track.
                    if(restoreVideoTrack||"no".equals(m.getPropertyString("vid")))restoreVideoTrack=!videoProperty(m,"vid","auto");
                }
                outputTransition();
                diagnostics.surface("attached",attachedGeneration);
            }else updateSurfaceSize(m,target);
        }catch(RuntimeException e){BridgeLog.add("Perf · Surface attach "+e.getClass().getSimpleName());}
    }
    private void updateSurfaceSize(MPV m,VideoSurfaceState.Snapshot<Surface> target){
        if(target.width>0&&target.height>0&&(attachedWidth!=target.width||attachedHeight!=target.height)){
            if(videoProperty(m,"android-surface-size",target.width+"x"+target.height)){attachedWidth=target.width;attachedHeight=target.height;outputTransition();}
        }
    }
    private void detach(){
        MPV m=mpv;
        if(m==null||attachedSurface==null)return;
        long generation=attachedGeneration,began=trace.enabled()?SystemClock.elapsedRealtime():0;
        try{
            // On independently demuxed DASH audio, deselect only video before releasing
            // the window. Switching --vo with video selected queues a global seek in MPV.
            if(outputMode()!=MediaMode.VIDEO||!suspendIndependentVideo(m)){
                videoProperty(m,"vo","null");videoProperty(m,"force-window","no");
            }
        }finally{
            try{m.detachSurface();}finally{
                attachedSurface=null;attachedGeneration=-1;attachedWidth=attachedHeight=0;
                outputTransition();diagnostics.surface("detached",generation);
                if(trace.enabled())diagnostics.surfaceTransition(SystemClock.elapsedRealtime()-began);
            }
        }
    }
    private boolean suspendIndependentVideo(MPV m){
        if(closed||closing||!ready||changingQuality||!audioAdded||selected==null||selected.audio.isEmpty()||!hasAudio(m))return false;
        String track=m.getPropertyString("vid");
        if(suspendedVideoTrack!=null&&"no".equals(track))return true;
        if(track==null||!track.matches("[0-9]+"))return false;
        // No forced blank VO: MPV destroys the existing output when video is deselected.
        if(!videoProperty(m,"force-window","no")||!videoProperty(m,"vid","no"))return false;
        suspendedVideoTrack=track;
        if(trace.enabled())BridgeLog.add("Perf · DASH video track suspended; audio unchanged");
        return true;
    }
    String videoDecoder(){return decoderPreference(preferences.get(PreferenceStore.DECODER));}
    private static String decoderPreference(String value){return "mediacodec-copy".equals(value)||"no".equals(value)?value:"auto-safe";}
    private void applyVideoDecoder(){
        if(mpv!=null&&this.mode==MediaMode.VIDEO){videoProperty(mpv,"hwdec",videoDecoder());restoreVideoOutput("decoder");}
    }
    public void restoreVideo(){submit(()->restoreVideoOutput("manual"));}
    private void restoreVideoOutput(String reason){
        Surface s=surfaces.snapshot().surface;
        if(mode!=MediaMode.VIDEO||mpv==null||s==null||!s.isValid()||!started||changingQuality){
            if("manual".equals(reason))emit(l->l.message("Hình ảnh chưa sẵn sàng để khôi phục"));
            return;
        }
        trace.inc(SessionTrace.Count.OUTPUT_RECOVERY);BridgeLog.add("Perf · video output recovery · "+reason);
        try{
            // Explicit recovery only: rebuild the video decoder, not the audio track/file.
            if(hasAudio(mpv))restoreVideoTrack=videoProperty(mpv,"vid","no")||restoreVideoTrack;
            suspendedVideoTrack=null;
            detach();attach();
        }catch(RuntimeException e){BridgeLog.add("Perf · video recovery "+e.getClass().getSimpleName());}
    }
    private BackgroundPolicy.Presentation observedPresentation=presentation;
    private void checkVideoOutput(MPV m,long now,double time,boolean run,boolean jumped){
        VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();
        BackgroundPolicy.Presentation current=presentation;
        if(current!=observedPresentation){observedPresentation=current;outputTransition();return;}
        if(reconfigEvent!=observedReconfig){observedReconfig=reconfigEvent;outputTransition();return;}
        if(!run||jumped||surfacePending.get()||!current.canCheckOutput()||target.surface==null||!target.surface.isValid()||target.generation!=attachedGeneration){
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
    private boolean timelineRetried,timelineRefreshPending;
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
    private volatile Playback playback;
    public boolean canTranslateComments(){Playback p=playback;return p==null||p.canTranslateComments();}
    private ScheduledFuture<?> sampler;
    private boolean audioAdded,started,verified;
    private final PlaybackController playbackController=new PlaybackController();
    private boolean resumeSeekIssued;

    private volatile int lastMpvHttp;
    private volatile boolean lastMpvTls;
    private volatile boolean mpvEndError,mpvFileLoaded,mpvAudioError,mpvStartSeen;
    private volatile Long mpvEntry;
    private static final int VIDEO_RECONFIG=17, SEEK=20, PLAYBACK_RESTART=21;
    private final java.util.concurrent.atomic.AtomicLong eventOrder=new java.util.concurrent.atomic.AtomicLong();
    private volatile long seekEvent,restartEvent,reconfigEvent;
    private long observedReconfig;
    private void outputTransition(){
        videoHealth.resetObservation();
        nextVideoCheck=0;
    }
    private final MPV.EventObserver mpvEvents=new MPV.EventObserver(){
        public void eventProperty(String p){}
        public void eventProperty(String p,long v){}
        public void eventProperty(String p,boolean v){}
        public void eventProperty(String p,String v){}
        public void eventProperty(String p,double v){}
        public void eventProperty(String p,MPVNode v){}
        public void event(int event,MPVNode data){
            if(event==VIDEO_RECONFIG){reconfigEvent=eventOrder.incrementAndGet();diagnostics.mpvEvent("VIDEO_RECONFIG");}
            else if(event==SEEK){seekEvent=eventOrder.incrementAndGet();diagnostics.mpvEvent("SEEK");}
            else if(event==PLAYBACK_RESTART){restartEvent=eventOrder.incrementAndGet();diagnostics.mpvEvent("PLAYBACK_RESTART");}
            else if(event==6){mpvEndError=false;mpvFileLoaded=false;mpvStartSeen=true;MPVNode n=data==null?null:data.get("playlist_entry_id");mpvEntry=n==null?null:n.asInt();}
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
    private volatile double speed=1,userSpeed=1;
    private final PlaybackStatePublisher statePublisher=new PlaybackStatePublisher();
    private HistoryRecorder historyRecorder;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean focused;
    public void togglePlayback(){
        submit(()->{
            if(ready&&mode==MediaMode.TTS){setNarrationPlaying(!playbackController.intent());return;}
            if(ready&&mpv!=null){
                boolean paused=Boolean.TRUE.equals(mpv.getPropertyBoolean("pause"));
                if(Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached"))){seekCommand(mpv,"0","absolute");paused=true;}
                boolean nextPlay=paused&&mayPlay()&&requestFocus();playbackController.setIntent(nextPlay);
                mpv.setPropertyBoolean("pause",!nextPlay);
            }
        });
    }
    private void setNarrationPlaying(boolean value){
        if(value&&position>=media.duration)seekNarration(0);
        playbackController.setIntent(value&&mayPlay()&&requestFocus());
        narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);sampleNarration();
    }
    public void setPlaying(boolean value){
        submit(()->{if(ready&&mode==MediaMode.TTS){setNarrationPlaying(value);return;}if(!value){playbackController.setIntent(false);restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);return;}if(mpv==null||!ready)return;
            boolean next=value&&mayPlay()&&requestFocus();
            if(next&&Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached")))seekCommand(mpv,"0","absolute");
            playbackController.setIntent(next);mpv.setPropertyBoolean("pause",!next);
        });
    }
    public void relativeSeek(int seconds){
        submit(()->{
            if(!ready)return;if(mode==MediaMode.TTS){seekNarration(GesturePolicy.seekTarget(position,seconds,media.duration));emit(l->l.gesture((seconds>0?"+":"")+seconds+" giây",850));return;}if(mpv==null)return;
            Double at=mpv.getPropertyDouble("time-pos");if(at==null)return;
            double target=GesturePolicy.seekTarget(at,seconds,media.duration);
            if(seekCommand(mpv,Double.toString(target),"absolute+exact")>=0)
                emit(l->l.gesture((seconds>0?"+":"")+seconds+" giây",850));
        });
    }
    public void startHold(){
        submit(()->{
            if(ready&&mode==MediaMode.TTS&&!holdActive&&playbackController.intent()&&position<media.duration){sampleNarration();restoreSpeed=userSpeed;holdActive=true;speed=GesturePolicy.HOLD_SPEED;narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);emit(l->l.holdSpeed(true));return;}
            if(!ready||mpv==null||holdActive||Boolean.TRUE.equals(mpv.getPropertyBoolean("pause"))
                ||Boolean.TRUE.equals(mpv.getPropertyBoolean("eof-reached")))return;
            restoreSpeed=userSpeed;
            if(mpv.setPropertyDouble("speed",GesturePolicy.HOLD_SPEED)>=0){
                holdActive=true;speed=2.0;emit(l->l.holdSpeed(true));
            }
        });
    }
    private void clearHold(){if(holdActive){holdActive=false;emit(l->l.holdSpeed(false));}}
    public void endHold(){
        submit(()->{
            if(!holdActive)return;
            clearHold();
            if(mode==MediaMode.TTS){speed=restoreSpeed;narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);}else if(mpv!=null){mpv.setPropertyDouble("speed",restoreSpeed);speed=restoreSpeed;}
        });
    }
    public void seekAbsolute(double t){submit(()->{if(ready&&mode==MediaMode.TTS)seekNarration(t);else if(ready&&mpv!=null)seekCommand(mpv,Double.toString(Math.max(0,Math.min(media.duration,t))),"absolute+exact");});}
    private void pauseIfHidden(){submit(()->{if(!mayPlay())pauseHiddenWorker();});}
    private void pauseHiddenWorker(){playbackController.setIntent(false);restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);abandonFocus();}
    private boolean requestFocus(){
        if(focused)return true;if(audioManager==null)return true;
        if(focusRequest==null)focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(change->{if(change<0)submit(()->{focused=false;playbackController.setIntent(false);restorePlay=false;if(mpv!=null)mpv.setPropertyBoolean("pause",true);});},ui).build();
        focused=audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return focused;
    }
    private void abandonFocus(){if(audioManager!=null&&focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);focused=false;}
    public void refreshQualityMenu(){
        if(media.isWeb||media.isX||mode!=MediaMode.VIDEO||!ready||changingQuality||qualityRequest)return;
        qualityRequest=true;emit(l->l.gesture("Đang làm mới chất lượng…",1800));
        try{qualityWorker.execute(()->{
            try(BiliSource source=new BiliSource(app,trace)){
                qualityRefresh=source;if(closed||closing)return;
                java.util.List<StreamQuality> fresh=StreamQuality.read(source.refreshMedia(media,StreamQuality.AUTO));
                submit(()->{qualityRequest=false;qualities=fresh;emit(Listener::qualityList);});
            }catch(Exception e){qualityRequest=false;emit(l->l.message("Không làm mới được danh sách chất lượng"));}finally{qualityRefresh=null;}
        });}catch(RejectedExecutionException e){qualityRequest=false;}
    }
    public void requestQuality(int pref){submit(()->requestQualityWorker(pref));}
    private void requestQualityWorker(int pref){
        if(media.isWeb||media.isX){emit(l->l.message("Dùng chất lượng nguồn có sẵn"));return;}
        if(mode!=MediaMode.VIDEO||!ready||changingQuality||qualityRequest){emit(l->l.message("Trình phát chưa sẵn sàng"));return;}
        if(pref==qualityPreference&&selected.qn==StreamQuality.requestQn(pref))return;
        qualityRequest=true;emit(l->l.gesture("Đang lấy nguồn theo chất lượng…",1800));
        try{qualityWorker.execute(()->{
            try(BiliSource source=new BiliSource(app,trace)){
                qualityRefresh=source;if(closed||closing)return;
                JSONObject response=source.refreshMedia(media,pref);
                List<StreamQuality> fresh=StreamQuality.read(response);
                StreamQuality candidate=StreamQuality.exact(fresh,response.optInt("qn",0));
                if(candidate==null)throw new IOException("Không có nguồn được cấp");
                submit(()->{
                    qualityRequest=false;if(!ready||closing||closed)return;
                    qualities=fresh;
                    if(pref!=StreamQuality.AUTO&&candidate.qn!=pref){emit(l->l.message("Bilibili chỉ cấp "+candidate.label()));return;}
                    if(candidate.qn==selected.qn){qualityPreference=pref;preferences.edit().put(PreferenceStore.VIDEO_QUALITY,pref).apply();emit(l->l.ready(selected.label(),false));return;}
                    beginQuality(candidate,pref);
                });
            }catch(Exception e){qualityRequest=false;emit(l->l.message("Không lấy được nguồn chất lượng đã chọn"));}finally{qualityRefresh=null;}
        });}catch(RejectedExecutionException e){qualityRequest=false;}
    }
    private void beginQuality(StreamQuality next,int pref){
        if(closed||!ready||mpv==null||changingQuality)return;
        MPV m=mpv;Double t=m.getPropertyDouble("time-pos");switchAt=t==null?position:t;
        if(!Double.isFinite(switchAt))switchAt=0;
        switchAt=Math.max(0,Math.min(switchAt,Math.max(0,media.duration-.2)));
        restorePlay=!Boolean.TRUE.equals(m.getPropertyBoolean("pause"))&&!Boolean.TRUE.equals(m.getPropertyBoolean("eof-reached"));
        switchRate=userSpeed;clearHold();rollbackMode=mode;loadingMode=mode;rollbackQuality=selected;requestedPreference=pref;
        trace.inc(SessionTrace.Count.QUALITY);restoringQuality=false;changingQuality=true;ready=false;
        loadQuality(next);
    }
    private void loadQuality(StreamQuality next){
        loadingQuality=next;switchStarted=SystemClock.elapsedRealtime();switchSeekIssued=false;resetLoadState();
        BridgeLog.add("Phát · mở "+loadingMode.label+" · "+next.label());
        try{
            mpv.setPropertyBoolean("pause",true);
            pausedQualityClock();
            if(suspendedVideoTrack!=null){
                suspendedVideoTrack=null;restoreVideoTrack=false;
                if(!videoProperty(mpv,"vo","null")||!videoProperty(mpv,"vid","auto")){qualityFailed();return;}
            }
            if(mode!=loadingMode||rollbackMode!=loadingMode||restoringQuality)configureOutput(loadingMode);
            String path=loadingMode==MediaMode.AUDIO?next.audio:next.video;
            trace.inc(SessionTrace.Count.VIDEO_LOAD);if(path.isEmpty()||mpv.command("loadfile",path,"replace")<0){qualityFailed();return;}
            String label=loadingMode==MediaMode.VIDEO?next.label():loadingMode.label;emit(l->l.loading(label,"Đang đổi "+label+"…"));
        }catch(Exception e){qualityFailed();}
    }
    private int seekCommand(MPV m,String target,String mode){
        trace.inc(SessionTrace.Count.SEEK);
        long event=eventOrder.get();
        int result=m.command("seek",target,mode);
        // Startup and quality restore use their own phase deadlines and must retain cue state.
        if(result>=0&&started&&ready&&!changingQuality){
            long now=SystemClock.elapsedRealtime();timing.request(Double.parseDouble(target),event,now,now+StartupDeadline.SEEK_MS);
        }
        return result;
    }
    private void pausedQualityClock()throws Exception{
        playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",switchAt).put("rate",switchRate)
            .put("native",true).put("playing",false).put("intentPlaying",restorePlay).put("visible",presentation.showsVideo()));
    }
    private void sampleQuality(MPV m)throws Exception{
        pausedQualityClock();
        if(mpvEndError||(!audioAdded&&accessDenied())){qualityFailed();return;}
        long now=SystemClock.elapsedRealtime();
        Double duration=m.getPropertyDouble("duration"),t=m.getPropertyDouble("time-pos");
        if(!mpvFileLoaded||!(loadingMode==MediaMode.AUDIO?loadingQuality.audio:loadingQuality.video).equals(m.getPropertyString("path"))||duration==null||!media.matches(duration)){
            if(StartupDeadline.expired(now,switchStarted,StartupDeadline.VIDEO_MS)){lastMpvIssue="Timeout video";qualityFailed();}return;
        }
        if(!audioAdded){
            audioAdded=true;mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";switchStarted=now;
            if(loadingMode==MediaMode.VIDEO&&!loadingQuality.audio.isEmpty()){trace.inc(SessionTrace.Count.AUDIO_ADD);if(m.command("audio-add",loadingQuality.audio,"select")<0){qualityFailed();return;}}
            return;
        }
        String aid=m.getPropertyString("aid");
        if(aid==null||!aid.matches("[0-9]+")||(!switchSeekIssued&&t==null)){
            if(mpvAudioError||accessDenied()||StartupDeadline.expired(now,switchStarted,StartupDeadline.AUDIO_MS)){
                if(!mpvAudioError&&!accessDenied())lastMpvIssue="Timeout audio/timeline";
                qualityFailed();
            }return;
        }
        if(!switchSeekIssued){
            if(seekCommand(m,Double.toString(switchAt),"absolute+exact")<0){qualityFailed();return;}
            switchSeekIssued=true;switchStarted=now;return;
        }
        if(Boolean.TRUE.equals(m.getPropertyBoolean("seeking"))||t==null||Math.abs(t-switchAt)>.75){
            if(StartupDeadline.expired(now,switchStarted,StartupDeadline.SEEK_MS)){lastMpvIssue="Timeout seek";qualityFailed();}return;
        }
        selected=loadingQuality;mode=loadingMode;position=t;timing.anchor(t,switchRate,now);speed=switchRate;userSpeed=switchRate;m.setPropertyDouble("speed",switchRate);
        playbackController.setIntent(restorePlay&&mayPlay());m.setPropertyBoolean("pause",!restorePlay||!mayPlay()||!requestFocus());
        changingQuality=false;ready=true;
        if(!restoringQuality){saveMode();qualityPreference=requestedPreference;preferences.edit().put(PreferenceStore.VIDEO_QUALITY,qualityPreference).apply();}
        boolean recovered=restoringQuality;restoringQuality=false;
        BridgeLog.add("Chất lượng · "+selected.label()+(recovered?" · khôi phục":""));
        emit(l->l.ready(playbackLabel(),recovered));
    }
    private void qualityFailed(){
        if(rollbackMode==MediaMode.TTS){enterNarration(switchAt,restorePlay,switchRate,true);return;}
        if(restoringQuality||rollbackQuality==null){changingQuality=false;fail("MPV · không mở được chất lượng video");return;}
        if(closed||closing)return;
        BridgeLog.add("Chất lượng · "+loadingQuality.label()+" lỗi · "+(lastMpvHttp>0?"HTTP "+lastMpvHttp:lastMpvIssue.isEmpty()?"không sẵn sàng":lastMpvIssue));
        restoringQuality=true;loadingMode=rollbackMode;loadQuality(rollbackQuality);
    }
    private void applyVideoVolume(){if(mpv==null||preferences==null)return;int v=preferences.get(PreferenceStore.ORIGINAL_VOLUME);if(preferences.get(PreferenceStore.DUCK_VIDEO)&&playback.speechActive())v=Math.round(v*.35f);if(v!=appliedVolume){mpv.setPropertyDouble("volume",v);appliedVolume=v;}}
    private void submit(Runnable task){if(!closed&&!worker.isShutdown())try{long queued=SystemClock.elapsedRealtime();worker.execute(()->{if(!closed)try{if(trace.enabled())diagnostics.commandDelay(SystemClock.elapsedRealtime()-queued);task.run();}catch(Throwable t){fail("MPV · "+t.getClass().getSimpleName());}});}catch(RejectedExecutionException ignored){}}
    private void option(MPV m,String key,String value){int result=m.setOptionString(key,value);if(result<0)BridgeLog.add("MPV · option "+key+" · "+m.errorString(result));}
    private void requiredOption(MPV m,String key,String value)throws IOException{
        int result=m.setOptionString(key,value);if(result<0){String why="MPV · option "+key+" · "+m.errorString(result);BridgeLog.add(why);throw new IOException(why);}
    }
    private File caFile()throws IOException{
        File file=new File(app.getCacheDir(),"mpv-ca.pem");
        if(!file.isFile()||file.length()<1024)try(InputStream in=app.getAssets().open("cacert.pem");OutputStream out=new FileOutputStream(file)){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        return file;
    }
    private void openMpv()throws Exception{
        File config=new File(app.getFilesDir(),"mpv"),cache=new File(app.getCacheDir(),"mpv");config.mkdirs();cache.mkdirs();
        MpvRuntime.ensureLoaded(app);
        trace.inc(SessionTrace.Count.MPV_INIT);MPV m=new MPV(app,config.getPath(),cache.getPath());mpv=m;m.addLogObserver(mpvLogs);m.addObserver(mpvEvents);
        option(m,"vo","gpu");option(m,"vid","auto");option(m,"gpu-context","android");option(m,"hwdec",videoDecoder());option(m,"msg-level","all=warn");
        option(m,"volume",Integer.toString(new AndroidPreferenceStore(app).get(PreferenceStore.ORIGINAL_VOLUME)));option(m,"audio-display","no");option(m,"ytdl","no");option(m,"load-scripts","no");option(m,"autoload-files","no");
        option(m,"idle","yes");option(m,"keep-open","yes");option(m,"network-timeout","5");
        // Leave cache and demuxer buffer options unset: libmpv chooses its own defaults.
        if(media.isWeb){requiredOption(m,"user-agent",WebStreamResolver.UA);requiredOption(m,"referrer",media.webReferrer);option(m,"demuxer-lavf-o","protocol_whitelist=https,tls,tcp,crypto");}
        else {requiredOption(m,"user-agent",BiliPlaySession.PLAYBACK_UA);if(media.isX)requiredOption(m,"referrer","https://x.com/");else requiredOption(m,"referrer",BiliPlaySession.REFERER);}requiredOption(m,"cookies","no");
        // The pinned Android AAR has FFmpeg 9.0.2 with bounded HTTP requests.
        // Select one backend deterministically; never set a fixed Range header (seeks must change the offset).
        requiredOption(m,"curl-enabled","no");
        requiredOption(m,"stream-lavf-o","initial_request_size=1048576,request_size=1048576,multiple_requests=1,short_seek_size=1048576,reconnect=0");
        requiredOption(m,"http-header-fields","Accept-Encoding: identity");
        BridgeLog.add(media.isWeb?"MPV · Web công khai · không cookie · Referer "+(media.webReferrer.isEmpty()?"không có":"origin công khai"):"MPV · FFmpeg trực tiếp · Safari UA · Referer trang chủ");
        BridgeLog.add("MPV · cache mặc định · tùy chọn Range hữu hạn 1 MiB đã nhận");
        if(m.setOptionString("tls-verify","yes")<0||m.setOptionString("tls-ca-file",caFile().getAbsolutePath())<0)throw new IOException("Không cấu hình được TLS MPV");
        m.setPropertyBoolean("pause",true);
        if(outputMode()==MediaMode.VIDEO)attach();else configureOutput(outputMode());
    }
    private void init()throws Exception{
        openMpv();if(!loadStartup(selected))fail("MPV · không mở được nguồn");
    }
    private boolean retryTimeline(){
        if(timelineRetried||media.isWeb||media.isX||mode!=MediaMode.VIDEO||started||startupExpired()||accessDenied())return false;
        timelineRetried=true;timelineRefreshPending=true;
        StreamCache.invalidate(BiliAccountStore.feedScope(app),media.videoId);
        final int pref=qualityPreference;
        BridgeLog.add("MPV · timeline nguồn thiếu · yêu cầu lại playurl một lần");
        emit(l->l.loading(playbackLabel(),"Đang lấy lại nguồn video đầy đủ…"));
        try{qualityWorker.execute(()->{
            try(BiliSource source=new BiliSource(app,trace)){
                qualityRefresh=source;if(closed||closing)return;
                JSONObject response=source.refreshMedia(media,pref);List<StreamQuality> fresh=StreamQuality.read(response);
                StreamQuality candidate=StreamQuality.exact(fresh,response.optInt("qn",0));if(candidate==null)throw new IOException("Nguồn không khả dụng");
                submit(()->{timelineRefreshPending=false;if(closed||closing||failed)return;qualities=fresh;media.refreshedAudio(candidate);PlaybackService.refreshAsr();if(!loadStartup(candidate))fail("MPV · không mở lại được nguồn đầy đủ");});
            }catch(Exception e){submit(()->{timelineRefreshPending=false;if(!closed&&!closing&&!failed)fail("MPV · không lấy được nguồn đúng timeline");});}
            finally{qualityRefresh=null;}
        });return true;}catch(RejectedExecutionException e){timelineRefreshPending=false;return false;}
    }
    private boolean hasAudio(MPV m){String aid=m.getPropertyString("aid");return aid!=null&&aid.matches("[0-9]+");}
    private boolean startupExpired(){return startupBegan>=0&&StartupDeadline.expired(SystemClock.elapsedRealtime(),startupBegan,StartupDeadline.TOTAL_MS);}
    private void resetLoadState(){audioAdded=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";mpvEndError=false;mpvFileLoaded=false;mpvAudioError=false;mpvStartSeen=false;mpvEntry=null;}
    private boolean loadStartup(StreamQuality source){
        if(closed||closing||startupExpired())return false;
        if(startupBegan<0)startupBegan=SystemClock.elapsedRealtime();
        selected=source;
        verified=false;started=false;ready=false;resumeSeekIssued=false;resetLoadState();
        mpv.setPropertyBoolean("pause",true);
        loadStarted=SystemClock.elapsedRealtime();
        trace.inc(SessionTrace.Count.VIDEO_LOAD);if(mode==MediaMode.AUDIO){if(source.audio.isEmpty()||mpv.command("loadfile",source.audio,"replace")<0)return false;}else if(mpv.command("loadfile",source.video,"replace")<0)return false;
        BridgeLog.add("MPV · đang mở nguồn "+source.label()+" · audio "+source.audioLabel()+" · "+NativeMedia.cdnHost(source.video));
        int cap=qualityPreference==StreamQuality.AUTO?apiQuality:qualityPreference;
        boolean reduced=source.qn<cap&&source.qn>0;
        emit(l->l.loading(playbackLabel(),mode==MediaMode.AUDIO?"Đang mở âm thanh…":reduced?"Đang mở "+source.label()+" · chất lượng khả dụng":"Đang mở video…"));
        return true;
    }
    private boolean accessDenied(){int h=lastMpvHttp;return h==401||h==403||h==404||h==410;}
    private TranscriptItem project(int index,Playback.Row row){
        return new TranscriptItem(index,row==null?null:new TranscriptRow(row.start,row.original,row.text,row.failed,row.music,row.marks),row);
    }
    public boolean transcriptMusic(TranscriptItem item){return playback!=null&&item.backendRow instanceof Playback.Row&&playback.rowMusic(id,item.index,(Playback.Row)item.backendRow);}
    public void transcript(String query,Consumer<List<TranscriptItem>> done){
        if(closed||playback==null)return;
        try{transcriptWorker.execute(()->{
            Playback owner=playback;String sessionId=id;
            if(owner==null||closed)return;
            int count=owner.rowCount(sessionId);
            if(query.isEmpty()){
                // A revision need not mark and copy every cue just to show a few visible lines.
                List<TranscriptItem> visible=new java.util.AbstractList<TranscriptItem>(){
                    public int size(){return count;}
                    public TranscriptItem get(int i){return project(i,owner.rowForSearch(sessionId,i));}
                };
                ui.post(()->{if(!closed&&owner==playback)done.accept(visible);});
                return;
            }
            List<TranscriptItem> rows=new ArrayList<>();
            for(int i=0;i<count&&!closed&&!Thread.currentThread().isInterrupted();i++){
                Playback.Row row=owner.rowForSearch(sessionId,i);if(row==null)continue;
                if(row.original.toLowerCase(Locale.ROOT).contains(query)||
                   row.text!=null&&row.text.toLowerCase(Locale.ROOT).contains(query)||MediaClock.format((long)row.start).contains(query))
                    rows.add(project(i,row));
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
            if(PlaybackService.nativePlayback(id)!=playback){emit(Listener::closeRequested);return;}
            if(timelineRefreshPending)return;
            if(mode==MediaMode.TTS&&!changingQuality){if(!ready){if(!mayPlay())return;enterNarration(resumeAt,playbackController.intent(),userSpeed,false);}sampleNarration();return;}
            if(mpv==null){if(!mayPlay())return;if(mode==MediaMode.AUDIO&&selected.audio.isEmpty()){fail("Nguồn không có DASH audio riêng");return;}VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();Surface s=target.surface;if(mode==MediaMode.VIDEO&&(s==null||!s.isValid()||!target.hasGeometry()))return;init();if(failed||closed||closing)return;}
            attach();MPV m=mpv;
            if(changingQuality){sampleQuality(m);return;}
            if(started&&(mpvEndError||(!selected.audio.isEmpty()&&!hasAudio(m)&&mpvAudioError))){
                fail("MPV · phát video/audio lỗi");return;
            }
            if(!verified){
                Double duration=m.getPropertyDouble("duration");
                if(mpvEndError||accessDenied()){fail(media.isWeb&&(lastMpvHttp==401||lastMpvHttp==403)?"Web · nguồn từ chối truy cập (HTTP "+lastMpvHttp+") · hãy phát trên trang gốc":"MPV · không mở được nguồn video");return;}
                if(!mpvFileLoaded||duration==null||duration<=0||!(mode==MediaMode.AUDIO?selected.audio:selected.video).equals(m.getPropertyString("path"))){
                    if(StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.VIDEO_MS)){
                        lastMpvIssue="Timeout video";fail("MPV · video quá hạn");
                    }
                    return;
                }
                if(!media.matches(duration)){if(retryTimeline())return;fail(String.format(Locale.ROOT,"MPV · thời lượng luồng %.2fs không khớp metadata %.2fs",duration,media.duration));return;}
                if(media.isWeb){if(!playback.adoptWebDuration(id,duration)){fail("MPV · timeline web không hợp lệ");return;}PlaybackService.webTimelineReady(media);}
                // A paused video-only DASH file may expose duration before time-pos. Audio is attached first.
                verified=true;
                BridgeLog.add(String.format(Locale.ROOT,"MPV · timeline hợp lệ · %.2fs",duration));
            }
            if(!audioAdded){
                if(mode==MediaMode.VIDEO&&!selected.audio.isEmpty()){
                    mpvAudioError=false;lastMpvHttp=0;lastMpvTls=false;lastMpvIssue="";
                    BridgeLog.add("MPV · mở audio "+selected.audioLabel()+" · "+NativeMedia.cdnHost(selected.audio));
                    loadStarted=SystemClock.elapsedRealtime();
                    trace.inc(SessionTrace.Count.AUDIO_ADD);int result=m.command("audio-add",selected.audio,"select");
                    if(result<0){fail("MPV · không mở được DASH audio");return;}
                }
                audioAdded=true;
                if(selected.audio.isEmpty())loadStarted=SystemClock.elapsedRealtime();
            }
            if(!started){
                if(mpvEndError){fail("MPV · lỗi luồng video");return;}
                // Never start narration until mpv has a verified timeline and an audio track.
                String aid=m.getPropertyString("aid");
                if(aid==null||!aid.matches("[0-9]+")){
                    boolean timeout=StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.AUDIO_MS);
                    if(mpvAudioError||accessDenied()||timeout){
                        if(timeout&&!mpvAudioError&&!accessDenied())lastMpvIssue="Timeout audio";
                        fail("MPV · audio không sẵn sàng");
                    }
                    return;
                }
                if(resumeAt>0&&resumeAt<media.duration-.1){
                    Double at=m.getPropertyDouble("time-pos");
                    if(!resumeSeekIssued&&(at==null||Math.abs(at-resumeAt)>.75)){
                        loadStarted=SystemClock.elapsedRealtime();
                        if(seekCommand(m,Double.toString(resumeAt),"absolute+exact")<0){lastMpvIssue="Lỗi seek";fail("MPV · không khôi phục được vị trí");return;}
                        resumeSeekIssued=true;
                        BridgeLog.add("MPV · khôi phục vị trí");return;
                    }
                    if(Boolean.TRUE.equals(m.getPropertyBoolean("seeking"))||at==null||Math.abs(at-resumeAt)>.75){
                        if(StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.SEEK_MS)){
                            lastMpvIssue="Timeout seek";fail("MPV · không khôi phục được vị trí");
                        }
                        return;
                    }
                }
                started=true;ready=true;everReady=true;startupBegan=-1;
                Double t=m.getPropertyDouble("time-pos");double target=resumeAt>0?resumeAt:(t==null?0:t);position=target;resumeAt=0;resumeSeekIssued=false;
                double rate=1;timing.anchor(target,rate,SystemClock.elapsedRealtime());
                playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",target).put("rate",rate)
                    .put("native",true).put("playing",false).put("intentPlaying",false).put("visible",presentation.showsVideo()));
                boolean intended=playbackController.intent();
                playbackController.setIntent(intended&&mayPlay());
                m.setPropertyBoolean("pause",!mayPlay()||!intended||!requestFocus());

                trace.ready();BridgeLog.add("MPV · video + audio sẵn sàng");
                emit(l->l.ready(playbackLabel(),false));
                if(openStarted>0){BridgeLog.add("Mở video · MPV sẵn sàng sau "+(SystemClock.elapsedRealtime()-openStarted)+" ms");openStarted=0;}
            }
            Double real=m.getPropertyDouble("time-pos"),r=m.getPropertyDouble("speed");
            Boolean paused=m.getPropertyBoolean("pause"),buffering=m.getPropertyBoolean("paused-for-cache"),
                seeking=m.getPropertyBoolean("seeking"),ended=m.getPropertyBoolean("eof-reached");
            if(real==null||r==null||paused==null||!Double.isFinite(real)||!Double.isFinite(r)||r<=0){
                playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",position).put("rate",speed)
                    .put("native",true).put("userRate",holdActive?GesturePolicy.HOLD_SPEED:userSpeed).put("hold",holdActive).put("allowSlow",preferences.get(PreferenceStore.ADAPTIVE_SLOW))
                    .put("playing",false).put("intentPlaying",playbackController.intent()).put("visible",presentation.showsVideo()));
                running=false;
                int mediaState=android.media.session.PlaybackState.STATE_BUFFERING;
                if(statePublisher.shouldPublish(mediaState,position,speed,false,SystemClock.elapsedRealtime()))
                    PlaybackService.playerState(id,mediaState,position,speed);
                return;
            }
            playbackController.setIntent(!paused&&!Boolean.TRUE.equals(ended));
            boolean seekNow=Boolean.TRUE.equals(seeking);long now=SystemClock.elapsedRealtime();
            PlaybackTiming.Result clock=timing.sample(real,r,now,seekNow,seekEvent,restartEvent);
            boolean waiting=clock==PlaybackTiming.Result.WAITING;
            boolean jumped=clock==PlaybackTiming.Result.USER_SEEK||clock==PlaybackTiming.Result.NATIVE_JUMP;
            if(jumped)diagnostics.timeline(clock.name(),timing.position());
            boolean eof=!waiting&&Boolean.TRUE.equals(ended);
            boolean run=mayPlay()&&!paused&&!Boolean.TRUE.equals(buffering)&&!waiting&&!eof;
            position=timing.position();speed=r;
            long syncAt=trace.enabled()?SystemClock.elapsedRealtime():0;
            playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",position).put("rate",r)
                .put("native",true).put("userRate",holdActive?GesturePolicy.HOLD_SPEED:userSpeed).put("hold",holdActive).put("allowSlow",preferences.get(PreferenceStore.ADAPTIVE_SLOW)).put("playing",run).put("intentPlaying",!paused&&!Boolean.TRUE.equals(ended))
                .put("visible",presentation.showsVideo()).put("seek",jumped).put("ended",eof));
            if(trace.enabled())diagnostics.syncDelay(SystemClock.elapsedRealtime()-syncAt,playback.speechActive());
            double targetSpeed=holdActive?GesturePolicy.HOLD_SPEED:userSpeed*(run&&!jumped?playback.videoFactor():1);
            if(Math.abs(r-targetSpeed)>.015&&m.setPropertyDouble("speed",targetSpeed)>=0)speed=targetSpeed;
            applyVideoVolume();
            if(mode==MediaMode.VIDEO)checkVideoOutput(m,now,position,run,jumped);
            if(trace.enabled())diagnostics.sample(m,real,r,run,!paused&&!Boolean.TRUE.equals(ended),Boolean.TRUE.equals(buffering),Boolean.TRUE.equals(seeking));
            int mediaState=eof?android.media.session.PlaybackState.STATE_STOPPED:paused?android.media.session.PlaybackState.STATE_PAUSED:run?android.media.session.PlaybackState.STATE_PLAYING:android.media.session.PlaybackState.STATE_BUFFERING;
            if(statePublisher.shouldPublish(mediaState,position,r,jumped,SystemClock.elapsedRealtime()))PlaybackService.playerState(id,mediaState,position,r);
            if(changingQuality)return;
            if(historyRecorder!=null)historyRecorder.observe(app,position,now,run,!waiting&&(paused||eof));
            running=run;if(!presentation.showsVideo())return;
            Playback.Row row=playback.currentRow(id);
            final String text=row==null?"":MusicCue.display(row.original,row.text,row.music)+(row.failed?" · Lỗi dịch/TTS":"");
            Frame next=new Frame(position,run,paused||eof,eof,Boolean.TRUE.equals(buffering),waiting&&timing.requested(),text,ready,playback.retryStatus(),playback.renderError(),playback.activeRow(id),playback.transcriptRevision(id),playback.translating(),playback.synthesizing(),playback.translatingRange());
            latestFrame=next;postFrame();
        }catch(Throwable e){fail("MPV · "+e.getClass().getSimpleName()+": "+safe(e.getMessage()));}finally{if(trace.enabled())diagnostics.workerEnd(SystemClock.elapsedRealtime()-tickStart);}
    }
    private static String safe(String s){
        if(s==null)return "";
        return s.replaceAll("https?://\\S+","[URL]").substring(0,Math.min(160,s.replaceAll("https?://\\S+","[URL]").length()));
    }
    private void fail(String reason){
        if(failed||closed)return;if(!media.isX&&!media.isWeb&&(lastMpvHttp>0||mpvEndError||mpvAudioError||!everReady))StreamCache.invalidate(BiliAccountStore.feedScope(app),media.videoId);saveHistory();failed=true;ready=false;pauseSampling();BridgeLog.add(reason);if(selected!=null)BridgeLog.add("MPV · chẩn đoán cuối · host "+NativeMedia.cdnHost(selected.video)+" · HTTP "+lastMpvHttp+" · TLS "+lastMpvTls+" · file "+mpvFileLoaded+" · timeline "+verified+" · audio "+audioAdded+" · "+lastMpvIssue);trace.failed();BridgeLog.flushNow();
        try{if(mpv!=null)mpv.setPropertyBoolean("pause",true);}catch(Throwable ignored){}
        HistoryRecorder.afterPending(()->PlaybackService.closeMedia(id));
        emit(l->l.failed(reason));
    }
    public void saveHistory(){if(everReady&&historyRecorder!=null)historyRecorder.enqueue(app,position,SystemClock.elapsedRealtime(),true);}

}


