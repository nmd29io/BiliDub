package io.nmd29.wvttsbridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.*;
import android.os.*;
import android.view.Surface;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Native playback owner. All Media3 calls are serialized; UI observes immutable frames.
 *  Only application Context is retained, never Activity or View. */
final class PlaybackSession implements AutoCloseable {
    interface Listener {
        void frame(Frame frame);
        void loading(String quality,String message);
        void ready(String quality,boolean recovered);
        void failed(String reason);
        void closeRequested();
        void audioOnlyRequested();
        void gesture(String text,int duration);
        void holdSpeed(boolean active);
        void qualityList();
        void message(String text);
    }
    static final class Frame {
        final double position; final boolean running,stopped,ended,buffering,seeking,ready; final String caption,retry,error; final int active; final long revision;
        Frame(double p,boolean run,boolean stop,boolean end,boolean buf,boolean seek,String text,boolean ready,String retry,String error,int active,long revision){
            position=p;running=run;stopped=stop;ended=end;buffering=buf;seeking=seek;caption=text;this.ready=ready;this.retry=retry;this.error=error;this.active=active;this.revision=revision;
        }
    }
    private final Context app;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private java.lang.ref.WeakReference<Listener> listener;
    boolean belongsTo(String key){return !closed&&!failed&&Objects.equals(id,key);}
    void observe(Listener next){listener=new java.lang.ref.WeakReference<>(next);audioOnlyDetached=false;}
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
    private volatile boolean closing,closed,ready,failed,backgroundAllowed=true,running,audioOnlyDetached;
    private volatile BackgroundPolicy.Presentation presentation=new BackgroundPolicy.Presentation(false,false,false,false);
    private SharedPreferences preferences;
    private volatile MediaMode mode=MediaMode.VIDEO;
    private MediaMode loadingMode=MediaMode.VIDEO,rollbackMode=MediaMode.VIDEO;
    private final NarrationClock narrationClock=new NarrationClock();
    private boolean narrationSeek;
    private double resumeAt; private int appliedVolume=-1;
    private boolean holdActive;private double restoreSpeed=1;private final PlaybackTiming timing=new PlaybackTiming();
    private ExoPlayer player;
    private SessionTrace trace=SessionTrace.OFF;
    private volatile Frame latestFrame;
    PlaybackSession(Context context,Listener observer){app=context.getApplicationContext();listener=new java.lang.ref.WeakReference<>(observer);}
    private void emit(Consumer<Listener> event){ui.post(()->{Listener l=listener.get();if(l!=null&&!closed)event.accept(l);});}
    private void postFrame(){if(!framePending.compareAndSet(false,true))return;long queued=trace.enabled()?SystemClock.elapsedRealtime():0;
        ui.post(()->{framePending.set(false);Listener l=listener.get();Frame frame=latestFrame;if(l!=null&&!closed&&!failed&&!changingQuality&&frame!=null){if(trace.enabled())diagnostics.uiDelay(SystemClock.elapsedRealtime()-queued);l.frame(frame);}});
    }
    void bind(NativeMedia m,Playback p,double at,long opened){
        media=m;trace=m.trace;diagnostics.setTrace(trace);playback=p;id=m.id;resumeAt=at;historyRecorder=m.isWeb?null:new HistoryRecorder(m);
        preferences=TtsChoices.prefs(app);mode=m.isWeb?MediaMode.VIDEO:MediaMode.read(preferences.getString("mediaMode","VIDEO"));playback.setMergePolicy(defaultMerge());backgroundAllowed=preferences.getBoolean(BackgroundPolicy.AUDIO,true);
        audioManager=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        qualities=m.qualities;apiQuality=m.apiQuality;qualityPreference=preferences.getInt("videoQuality",StreamQuality.AUTO);selected=StreamQuality.select(qualities,StreamQuality.AUTO,apiQuality);

        preferences.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    private static final HandlerThread SERIAL=new HandlerThread("bilidub-media3");
    static { SERIAL.start(); }
    private final Handler worker=new Handler(SERIAL.getLooper());
    private volatile boolean sampling;
    private final Runnable sampler=new Runnable(){
        public void run(){
            if(!sampling)return;
            sample();
            if(sampling)worker.postDelayed(this,250);
        }
    };
    synchronized void start(){if(!closed&&!failed&&!sampling){sampling=true;worker.post(sampler);}}
    private synchronized void pauseSampling(){sampling=false;worker.removeCallbacks(sampler);}
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener=(prefs,key)->{
        if(closing||closed)return;
        if(BackgroundPolicy.AUDIO.equals(key)){backgroundAllowed=prefs.getBoolean(key,true);if(!mayPlay())pauseIfHidden();}
        if("originalVolume".equals(key)||"duckVideo".equals(key))submit(this::applyVideoVolume);
        if("cueMergeMode".equals(key)||"cueMergeGap".equals(key)||"cueMergeSpan".equals(key))applyDefaultMerge();
        if("videoHwdec".equals(key))submit(this::applyVideoDecoder);
    };
    void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed){presentation(visible,pip,requesting,dismissed,requesting);}
    void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed,boolean transitioning){
        BackgroundPolicy.Presentation before=presentation;
        BackgroundPolicy.Presentation next=new BackgroundPolicy.Presentation(visible,pip,requesting,dismissed,transitioning);
        if(!next.sameOutputState(before))presentation=next;
        if(before.showsVideo()!=presentation.showsVideo())diagnostics.presentation(presentation.showsVideo());
        if(!mayPlay())pauseIfHidden();
    }
    void enableBackgroundAudio(){
        // Publish permission before the Activity starts its background transition.
        backgroundAllowed=true;
        if(!preferences.getBoolean(BackgroundPolicy.AUDIO,true))preferences.edit().putBoolean(BackgroundPolicy.AUDIO,true).apply();
    }
    void retainAudioAfterPip(){enableBackgroundAudio();audioOnlyDetached=true;}
    boolean retainedAudioAfterPip(){return audioOnlyDetached&&!closed&&!failed;}
    private boolean mayPlay(){return presentation.mayPlay(backgroundAllowed,closing||closed);}
    boolean ready(){return ready;} boolean failed(){return failed;} boolean changingQuality(){return changingQuality;}boolean qualityRequest(){return qualityRequest;}
    private void applyDefaultMerge(){if(playback!=null)playback.setMergePolicy(defaultMerge());}
    private CueMergePolicy defaultMerge(){return new CueMergePolicy(preferences.getInt("cueMergeMode",0),preferences.getInt("cueMergeGap",400),preferences.getInt("cueMergeSpan",6));}
    double position(){return position;}double speed(){return userSpeed;}boolean intent(){return playbackController.intent();}
    StreamQuality selected(){return selected;}List<StreamQuality> qualities(){return qualities;}int qualityPreference(){return qualityPreference;}
    MediaMode mode(){return mode;}
    String playbackLabel(){return mode==MediaMode.VIDEO?selected.label():mode.label;}
    private MediaMode outputMode(){return changingQuality?loadingMode:mode;}
    void requestMode(MediaMode target){submit(()->switchMode(target));}
    private void switchMode(MediaMode target){
        if(target==mode)return;if(changingQuality||qualityRequest){emit(l->l.message("Đang đổi nguồn, thử lại sau"));return;}
        if(target==MediaMode.AUDIO&&selected.audio.isEmpty()){emit(l->l.message("Nguồn không có DASH audio riêng"));return;}
        if(target==MediaMode.TTS&&!media.hasSubtitles&&!media.subtitlePending){emit(l->l.message("Video không có phụ đề để đọc"));return;}
        if(!ready){
            // Before transport is ready, restart only its opening phase at the original resume point.
            if(target==MediaMode.TTS){mode=target;enterNarration(resumeAt,playbackController.intent(),userSpeed,false);if(ready)saveMode();}
            else if(player!=null){mode=target;try{prepare(selected,target,resumeAt,userSpeed);}catch(IOException e){fail("Media3 · không mở được nguồn");return;}saveMode();}
            else{mode=target;saveMode();}
            return;
        }
        double at=position;boolean play=playbackController.intent();
        if(target==MediaMode.TTS){mode=target;enterNarration(at,play,userSpeed,false);if(ready)saveMode();return;}
        rollbackMode=mode;rollbackQuality=selected;loadingMode=target;requestedPreference=qualityPreference;
        switchAt=Math.max(0,Math.min(at,Math.max(0,media.duration-.2)));switchRate=userSpeed;restorePlay=play;clearHold();
        restoringQuality=false;changingQuality=true;ready=false;
        loadQuality(selected);
    }
    private void saveMode(){preferences.edit().putString("mediaMode",mode.name()).apply();}
    private void enterNarration(double at,boolean play,double rate,boolean recovered){
        clearHold();
        try{playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",at).put("rate",rate).put("native",true).put("playing",false).put("intentPlaying",play));}catch(Exception e){fail("TTS · không đồng bộ được timeline");return;}
        releaseTransport();
        mode=MediaMode.TTS;changingQuality=false;started=ready=everReady=true;resumeAt=0;
        position=narrationClock.anchor(at,rate,SystemClock.elapsedRealtime(),media.duration);narrationSeek=false;
        userSpeed=speed=rate;playbackController.setIntent(play&&mayPlay()&&requestFocus());
        trace.ready();BridgeLog.add("Phát · chỉ TTS");
        emit(l->l.ready(mode.label,recovered));
    }
    private void releaseTransport(){
        if(player==null)return;
        try{detach();}finally{
            ExoPlayer old=player;player=null;appliedVolume=-1;
            old.release();trace.inc(SessionTrace.Count.PLAYER_CLOSE);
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
                .put("native",true).put("userRate",holdActive?GesturePolicy.HOLD_SPEED:userSpeed).put("hold",holdActive).put("allowSlow",preferences.getBoolean("adaptiveSlow",true))
                .put("playing",run).put("intentPlaying",!paused).put("visible",presentation.showsVideo()).put("seek",jumped).put("ended",eof));
            double next=holdActive?GesturePolicy.HOLD_SPEED:userSpeed*(run?playback.videoFactor():1);
            if(Math.abs(speed-next)>.015){speed=next;narrationClock.rate(speed);}
            int state=eof?android.media.session.PlaybackState.STATE_STOPPED:paused?android.media.session.PlaybackState.STATE_PAUSED:run?android.media.session.PlaybackState.STATE_PLAYING:android.media.session.PlaybackState.STATE_BUFFERING;
            if(statePublisher.shouldPublish(state,position,speed,jumped,now))PlaybackService.playerState(id,state,position,speed);
            if(historyRecorder!=null)historyRecorder.observe(app,position,now,run,paused);
            running=run;if(!presentation.showsVideo())return;Playback.Row row=playback.currentRow(id);
            String text=row==null?"":MusicCue.display(row.original,row.text,row.music)+(row.failed?" · Lỗi dịch/TTS":"");
            latestFrame=new Frame(position,run,paused,eof,!paused&&!media.hasSubtitles,false,text,ready,playback.retryStatus(),playback.renderError(),playback.activeRow(id),playback.transcriptRevision(id));postFrame();
        }catch(Exception e){fail("TTS · "+e.getClass().getSimpleName());}
    }
    void speed(double value){
        submit(()->{
            if(!ready||!Double.isFinite(value)||value<=0)return;
            clearHold();
            if(mode==MediaMode.TTS){sampleNarration();narrationClock.anchor(position,value,SystemClock.elapsedRealtime(),media.duration);}
            else player.setPlaybackSpeed((float)value);
            userSpeed=speed=value;
        });
    }
    void volumeChanged(){submit(this::applyVideoVolume);}
    void mediaCommand(String action){
        if(closed)return;
        if("STOP".equals(action))serviceStopped();
        else if(PictureControls.AUDIO_ONLY.equals(action)){Listener observer=listener.get();if(observer!=null)observer.audioOnlyRequested();}
        else if("PLAY".equals(action))setPlaying(true);
        else if("PAUSE".equals(action))setPlaying(false);
        else if("BACK10".equals(action))relativeSeek(-10);
        else if("FORWARD10".equals(action))relativeSeek(10);
        else if("TOGGLE".equals(action))togglePlayback();
    }
    @Override public void close(){
        if(closed)return;saveHistory();closing=true;closed=true;listener.clear();
        if(preferences!=null)preferences.unregisterOnSharedPreferenceChangeListener(prefsListener);
        BiliSource b=qualityRefresh;if(b!=null)b.close();qualityWorker.shutdownNow();transcriptWorker.shutdownNow();
        pauseSampling();ui.removeCallbacksAndMessages(null);
        if(id!=null)HistoryRecorder.afterPending(()->{try{PlaybackService.closeMedia(id);}finally{trace.closePart(false);if(trace.enabled())BridgeLog.flushNow();}});else trace.closePart(false);
        worker.removeCallbacksAndMessages(null);
        worker.post(()->{try{abandonFocus();releaseTransport();}finally{trace.closePart(true);if(trace.enabled())BridgeLog.flushNow();}});
    }
    private final VideoSurfaceState<Surface> surfaces=new VideoSurfaceState<>();
    private final java.util.concurrent.atomic.AtomicBoolean surfacePending=new java.util.concurrent.atomic.AtomicBoolean();
    private final VideoOutputHealth videoHealth=new VideoOutputHealth();
    private Surface attachedSurface;
    private long attachedGeneration=-1,nextVideoCheck;
    private int attachedWidth,attachedHeight;
    long surfaceCreated(Surface value){
        long generation=surfaces.created(value);diagnostics.surface("created",generation);scheduleSurface();return generation;
    }
    void surfaceDestroyed(){surfaceDestroyed(surfaces.snapshot().generation);}
    void surfaceDestroyed(long generation){
        if(!surfaces.destroyed(generation))return;
        diagnostics.surface("destroyed",generation);
        try{worker.post(()->{
            try{if(attachedGeneration==generation)detach();}
            catch(RuntimeException e){BridgeLog.add("Perf · Surface retire "+e.getClass().getSimpleName());}
        });}catch(RejectedExecutionException ignored){}
        scheduleSurface();
    }
    void surfaceSize(long generation,int w,int h){if(surfaces.resize(generation,w,h))scheduleSurface();}
    private void scheduleSurface(){
        if(closed||!surfacePending.compareAndSet(false,true))return;
        submit(()->{surfacePending.set(false);attach();});
    }
    private BackgroundPolicy.Presentation observedPresentation;
    private void attach(){
        if(player==null)return;
        VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();
        if(outputMode()!=MediaMode.VIDEO||target.surface==null||!target.surface.isValid()){detach();return;}
        if(!target.hasGeometry())return;
        if(attachedGeneration!=target.generation||attachedSurface!=target.surface){
            player.setVideoSurface(target.surface);
            attachedSurface=target.surface;attachedGeneration=target.generation;
            diagnostics.surface("attached",attachedGeneration);
            outputTransition();
        }
        if(target.width!=attachedWidth||target.height!=attachedHeight){
            attachedWidth=target.width;attachedHeight=target.height;outputTransition();
        }
    }
    private void detach(){
        if(attachedSurface==null)return;
        if(player!=null)player.clearVideoSurface(attachedSurface);
        diagnostics.surface("detached",attachedGeneration);
        attachedSurface=null;attachedGeneration=-1;attachedWidth=attachedHeight=0;outputTransition();
    }
    String videoDecoder(){return decoderPreference(preferences.getString("videoHwdec","auto-safe"));}
    private static String decoderPreference(String value){return "mediacodec-copy".equals(value)||"no".equals(value)?value:"auto-safe";}
    private void applyVideoDecoder(){
        if(player!=null&&mode==MediaMode.VIDEO&&ready&&!changingQuality)beginQuality(selected,qualityPreference);
    }
    void restoreVideo(){submit(()->restoreVideoOutput("manual"));}
    private void restoreVideoOutput(String reason){
        if(!ready||player==null||mode!=MediaMode.VIDEO||changingQuality)return;
        trace.inc(SessionTrace.Count.OUTPUT_RECOVERY);detach();attach();
        if("manual".equals(reason))emit(l->l.message("Đã kết nối lại màn hình"));
    }
    private void checkVideoOutput(ExoPlayer m,long now,double time,boolean run,boolean jumped){
        VideoSurfaceState.Snapshot<Surface> target=surfaces.snapshot();
        BackgroundPolicy.Presentation current=presentation;
        if(current!=observedPresentation){observedPresentation=current;outputTransition();return;}
        if(!run||jumped||surfacePending.get()||!current.canCheckOutput()||target.surface==null||!target.surface.isValid()||target.generation!=attachedGeneration){
            videoHealth.resetObservation();return;
        }
        if(now<nextVideoCheck)return;
        nextVideoCheck=now+1000;

        if(videoHealth.observe(now,target.generation,true,time,null,m.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO)))
            restoreVideoOutput("track");
    }
    private volatile java.util.List<StreamQuality> qualities;
    private volatile StreamQuality selected;
    private volatile boolean changingQuality,qualityRequest;
    private volatile int qualityPreference=StreamQuality.AUTO;
    private int apiQuality;
    private StreamQuality rollbackQuality,loadingQuality;
    private int requestedPreference;
    private boolean restoringQuality,restorePlay;
    private double switchAt,switchRate;
    private final ExecutorService qualityWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-stream-io"));
    private final ExecutorService transcriptWorker=Executors.newSingleThreadExecutor(r->new Thread(r,"bilidub-transcript"));
    private volatile BiliSource qualityRefresh;
    private volatile Playback playback;
    boolean canTranslateComments(){Playback p=playback;return p==null||p.canTranslateComments();}
    private boolean started;
    private final PlaybackController playbackController=new PlaybackController();
    private long eventOrder,seekEvent,restartEvent;
    private void outputTransition(){videoHealth.resetObservation();nextVideoCheck=0;}
    private long seq,loadStarted;
    private boolean everReady;
    private volatile double position;
    private volatile double speed=1,userSpeed=1;
    private final PlaybackStatePublisher statePublisher=new PlaybackStatePublisher();
    private HistoryRecorder historyRecorder;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean focused;
    void togglePlayback(){submit(()->play(!playbackController.intent()));}
    private void setNarrationPlaying(boolean value){
        if(value&&position>=media.duration)seekNarration(0);
        playbackController.setIntent(value&&mayPlay()&&requestFocus());
        narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);sampleNarration();
    }
    void setPlaying(boolean value){submit(()->play(value));}
    private void play(boolean value){
        if(!ready){playbackController.setIntent(value);restorePlay=value;return;}
        if(mode==MediaMode.TTS){setNarrationPlaying(value);return;}
        if(value&&player.getPlaybackState()==Player.STATE_ENDED)seek(0);
        playbackController.setIntent(value&&mayPlay()&&requestFocus());
        player.setPlayWhenReady(playbackController.intent());
    }
    private void seek(double at){
        if(!ready||!Double.isFinite(at))return;
        if(mode==MediaMode.TTS){seekNarration(at);return;}
        if(!player.isCurrentMediaItemSeekable()){emit(l->l.message("Nguồn này không hỗ trợ tua"));return;}
        long now=SystemClock.elapsedRealtime();
        timing.request(at,eventOrder,now,now+StartupDeadline.SEEK_MS);
        trace.inc(SessionTrace.Count.SEEK);player.seekTo(Math.round(at*1000));
    }
    void seekAbsolute(double t){submit(()->seek(Math.max(0,Math.min(media.duration,t))));}
    void relativeSeek(int seconds){
        submit(()->{
            if(!ready)return;
            double at=player==null?position:player.getCurrentPosition()/1000d;
            seek(GesturePolicy.seekTarget(at,seconds,media.duration));
            emit(l->l.gesture((seconds>0?"+":"")+seconds+" giây",850));
        });
    }
    void startHold(){
        submit(()->{
            if(ready&&mode==MediaMode.TTS&&!holdActive&&playbackController.intent()&&position<media.duration){sampleNarration();restoreSpeed=userSpeed;holdActive=true;speed=GesturePolicy.HOLD_SPEED;narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);emit(l->l.holdSpeed(true));return;}
            if(!ready||player==null||holdActive||!player.isPlaying())return;
            restoreSpeed=userSpeed;player.setPlaybackSpeed((float)GesturePolicy.HOLD_SPEED);
            holdActive=true;speed=GesturePolicy.HOLD_SPEED;emit(l->l.holdSpeed(true));
        });
    }
    private void clearHold(){if(holdActive){holdActive=false;emit(l->l.holdSpeed(false));}}
    void endHold(){
        submit(()->{
            if(!holdActive)return;
            clearHold();
            if(mode==MediaMode.TTS){speed=restoreSpeed;narrationClock.anchor(position,speed,SystemClock.elapsedRealtime(),media.duration);}else if(player!=null){player.setPlaybackSpeed((float)restoreSpeed);speed=restoreSpeed;}
        });
    }
    private void pauseIfHidden(){submit(()->{if(!mayPlay())pauseHiddenWorker();});}
    private void pauseHiddenWorker(){playbackController.setIntent(false);restorePlay=false;if(player!=null)player.pause();abandonFocus();}
    private boolean requestFocus(){
        if(focused)return true;if(audioManager==null)return true;
        if(focusRequest==null)focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(change->{if(change<0)submit(()->{focused=false;playbackController.setIntent(false);restorePlay=false;if(player!=null)player.pause();});},ui).build();
        focused=audioManager.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return focused;
    }
    private void abandonFocus(){if(audioManager!=null&&focusRequest!=null)audioManager.abandonAudioFocusRequest(focusRequest);focused=false;}
    void refreshQualityMenu(){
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
    void requestQuality(int pref){submit(()->requestQualityWorker(pref));}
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
                    if(candidate.qn==selected.qn){qualityPreference=pref;preferences.edit().putInt("videoQuality",pref).apply();emit(l->l.ready(selected.label(),false));return;}
                    beginQuality(candidate,pref);
                });
            }catch(Exception e){qualityRequest=false;emit(l->l.message("Không lấy được nguồn chất lượng đã chọn"));}finally{qualityRefresh=null;}
        });}catch(RejectedExecutionException e){qualityRequest=false;}
    }
    private void beginQuality(StreamQuality next,int pref){
        if(closed||!ready||player==null||changingQuality)return;
        switchAt=player.getCurrentPosition()/1000d;
        if(!Double.isFinite(switchAt))switchAt=0;
        switchAt=Math.max(0,Math.min(switchAt,Math.max(0,media.duration-.2)));
        restorePlay=playbackController.intent();
        switchRate=userSpeed;clearHold();rollbackMode=mode;loadingMode=mode;rollbackQuality=selected;requestedPreference=pref;
        trace.inc(SessionTrace.Count.QUALITY);restoringQuality=false;changingQuality=true;ready=false;
        loadQuality(next);
    }
    private void loadQuality(StreamQuality next){
        loadingQuality=next;
        try{
            pausedQualityClock();prepare(next,loadingMode,switchAt,switchRate);
            String label=loadingMode==MediaMode.VIDEO?next.label():loadingMode.label;
            emit(l->l.loading(label,"Đang đổi "+label+"…"));
        }catch(Exception e){qualityFailed();}
    }
    private void pausedQualityClock()throws Exception{
        playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",switchAt).put("rate",switchRate)
            .put("native",true).put("playing",false).put("intentPlaying",restorePlay).put("visible",presentation.showsVideo()));
    }
    private void prepared()throws Exception{
        boolean intended=changingQuality?restorePlay:playbackController.intent();
        boolean recovered=restoringQuality;
        if(changingQuality){
            selected=loadingQuality;mode=loadingMode;userSpeed=switchRate;
            if(!restoringQuality){saveMode();qualityPreference=requestedPreference;preferences.edit().putInt("videoQuality",qualityPreference).apply();}
        }
        position=player.getCurrentPosition()/1000d;speed=userSpeed;
        timing.anchor(position,speed,SystemClock.elapsedRealtime());
        playback.sync(new JSONObject().put("id",id).put("seq",++seq).put("time",position).put("rate",speed)
            .put("native",true).put("playing",false).put("intentPlaying",intended).put("visible",presentation.showsVideo()));
        started=ready=everReady=true;changingQuality=restoringQuality=false;resumeAt=0;
        play(intended);trace.ready();emit(l->l.ready(playbackLabel(),recovered));
    }
    private void qualityFailed(){
        if(rollbackMode==MediaMode.TTS){enterNarration(switchAt,restorePlay,switchRate,true);return;}
        if(restoringQuality||rollbackQuality==null){changingQuality=false;fail("Media3 · không mở được chất lượng video");return;}
        if(closed||closing)return;
        BridgeLog.add("Chất lượng · khôi phục nguồn trước");
        restoringQuality=true;loadingMode=rollbackMode;loadQuality(rollbackQuality);
    }
    private void applyVideoVolume(){if(player==null||preferences==null)return;int v=preferences.getInt("originalVolume",100);if(preferences.getBoolean("duckVideo",false)&&playback.speechActive())v=Math.round(v*.35f);if(v!=appliedVolume){player.setVolume(Math.max(0,Math.min(100,v))/100f);appliedVolume=v;}}
    private void submit(Runnable task){
        if(closed||failed)return;
        long queued=SystemClock.elapsedRealtime();
        worker.post(()->{
            if(closed||failed)return;
            try{if(trace.enabled())diagnostics.commandDelay(SystemClock.elapsedRealtime()-queued);task.run();}
            catch(RuntimeException e){fail("Media3 · "+e.getClass().getSimpleName());}
        });
    }
    private void prepare(StreamQuality source,MediaMode output,double at,double rate)throws IOException{
        if(player==null){
            player=Media3Sources.create(app,this::videoDecoder);
            trace.inc(SessionTrace.Count.PLAYER_INIT);
            player.addListener(new Player.Listener(){
                @Override public void onPositionDiscontinuity(Player.PositionInfo before,Player.PositionInfo after,int reason){
                    if(reason==Player.DISCONTINUITY_REASON_SEEK)seekEvent=++eventOrder;
                }
                @Override public void onPlaybackStateChanged(int state){if(state==Player.STATE_READY)restartEvent=++eventOrder;}
            });
        }
        player.pause();player.stop();attach();applyVideoVolume();
        player.setPlaybackSpeed((float)rate);
        loadStarted=SystemClock.elapsedRealtime();started=ready=false;
        trace.inc(SessionTrace.Count.VIDEO_LOAD);
        if(output==MediaMode.VIDEO&&!source.audio.isEmpty())trace.inc(SessionTrace.Count.AUDIO_ADD);
        long start=at>0&&at<media.duration-.1?Math.round(at*1000):0;
        player.setMediaSource(Media3Sources.build(media,source,output),start);
        player.prepare();
    }
    static final class TranscriptItem {
        final int index;final Playback.Row row;
        TranscriptItem(int index,Playback.Row row){this.index=index;this.row=row;}
    }
    boolean transcriptMusic(TranscriptItem item){return playback!=null&&playback.rowMusic(id,item.index,item.row);}
    void transcript(String query,Consumer<List<TranscriptItem>> done){
        if(closed||playback==null)return;
        try{transcriptWorker.execute(()->{
            Playback owner=playback;String sessionId=id;
            if(owner==null||closed)return;
            int count=owner.rowCount(sessionId);
            if(query.isEmpty()){
                // A revision need not mark and copy every cue just to show a few visible lines.
                List<TranscriptItem> visible=new java.util.AbstractList<TranscriptItem>(){
                    public int size(){return count;}
                    public TranscriptItem get(int i){return new TranscriptItem(i,owner.rowForSearch(sessionId,i));}
                };
                ui.post(()->{if(!closed&&owner==playback)done.accept(visible);});
                return;
            }
            List<TranscriptItem> rows=new ArrayList<>();
            for(int i=0;i<count&&!closed&&!Thread.currentThread().isInterrupted();i++){
                Playback.Row row=owner.rowForSearch(sessionId,i);if(row==null)continue;
                if(row.original.toLowerCase(Locale.ROOT).contains(query)||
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
            if(PlaybackService.nativePlayback(id)!=playback){emit(Listener::closeRequested);return;}
            if(mode==MediaMode.TTS&&!changingQuality){if(!ready){if(!mayPlay())return;enterNarration(resumeAt,playbackController.intent(),userSpeed,false);}sampleNarration();return;}
            if(player==null){
                if(!mayPlay())return;
                if(mode==MediaMode.VIDEO&&!surfaces.snapshot().hasGeometry())return;
                emit(l->l.loading(playbackLabel(),"Đang mở "+playbackLabel()+"…"));
                prepare(selected,mode,resumeAt,userSpeed);
            }
            attach();ExoPlayer m=player;
            PlaybackException error=m.getPlayerError();
            boolean expired=!started&&StartupDeadline.expired(SystemClock.elapsedRealtime(),loadStarted,StartupDeadline.TOTAL_MS);
            if(error!=null||expired){
                String issue=expired?"Quá hạn mở nguồn":Media3Sources.issue(error);
                if(changingQuality){BridgeLog.add("Media3 · "+issue);qualityFailed();return;}
                fail("Media3 · "+issue);return;
            }
            int state=m.getPlaybackState();
            if(!started){
                if(state!=Player.STATE_READY&&state!=Player.STATE_ENDED)return;
                double duration=m.getDuration()/1000d;
                if(!media.matches(duration)){
                    if(changingQuality){qualityFailed();return;}
                    fail("Media3 · thời lượng không khớp phụ đề");return;
                }
                if(media.isWeb){
                    if(!playback.adoptWebDuration(id,duration)){fail("Media3 · thời lượng web không hợp lệ");return;}
                    PlaybackService.webTimelineReady(media);
                }
                if((outputMode()==MediaMode.VIDEO&&!m.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO))
                    ||!m.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_AUDIO)){
                    if(changingQuality){qualityFailed();return;}
                    fail("Media3 · thiếu track hoặc thiết bị không hỗ trợ codec");return;
                }
                prepared();
            }
            double real=m.getCurrentPosition()/1000d,r=m.getPlaybackParameters().speed;
            boolean paused=!m.getPlayWhenReady(),ended=state==Player.STATE_ENDED;
            boolean buffering=state==Player.STATE_BUFFERING||(!paused&&!ended&&!m.isPlaying());
            boolean seeking=buffering&&timing.requested();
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
                .put("native",true).put("userRate",holdActive?GesturePolicy.HOLD_SPEED:userSpeed).put("hold",holdActive).put("allowSlow",preferences.getBoolean("adaptiveSlow",true)).put("playing",run).put("intentPlaying",!paused&&!Boolean.TRUE.equals(ended))
                .put("visible",presentation.showsVideo()).put("seek",jumped).put("ended",eof));
            if(trace.enabled())diagnostics.syncDelay(SystemClock.elapsedRealtime()-syncAt,playback.speechActive());
            double targetSpeed=holdActive?GesturePolicy.HOLD_SPEED:userSpeed*(run&&!jumped?playback.videoFactor():1);
            if(Math.abs(r-targetSpeed)>.015){m.setPlaybackSpeed((float)targetSpeed);speed=targetSpeed;}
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
            Frame next=new Frame(position,run,paused||eof,eof,Boolean.TRUE.equals(buffering),waiting&&timing.requested(),text,ready,playback.retryStatus(),playback.renderError(),playback.activeRow(id),playback.transcriptRevision(id));
            latestFrame=next;postFrame();
        }catch(Throwable e){fail("Media3 · "+e.getClass().getSimpleName());}finally{if(trace.enabled())diagnostics.workerEnd(SystemClock.elapsedRealtime()-tickStart);}
    }
    private void fail(String reason){
        if(failed||closed)return;
        if(!media.isX&&!media.isWeb)StreamCache.invalidate(BiliAccountStore.feedScope(app),media.videoId);
        saveHistory();failed=true;ready=false;pauseSampling();BridgeLog.add(reason);trace.failed();BridgeLog.flushNow();
        releaseTransport();abandonFocus();
        HistoryRecorder.afterPending(()->PlaybackService.closeMedia(id));
        emit(l->l.failed(reason));
    }
    void saveHistory(){if(everReady&&historyRecorder!=null)historyRecorder.enqueue(app,position,SystemClock.elapsedRealtime(),true);}

}

