package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.narration.AudioOutput;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.narration.CueTranslation;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.history_storage.HistoryRepository;
import io.nmd29.wvttsbridge.shell.MainActivity;
import io.nmd29.wvttsbridge.narration.NarrationRenderer;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.narration.Playback;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.runtime.RuntimeAccess;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.SpeechRuleSettings;
import io.nmd29.wvttsbridge.narration.SpeechSynthesis;
import io.nmd29.wvttsbridge.narration.SpeechTextRules;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitlePipeline;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitlePrefetch;
import io.nmd29.wvttsbridge.catalog.WebStreamResolver;
import io.nmd29.wvttsbridge.R;

import android.app.*;
import android.content.Intent;
import android.os.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class PlaybackService extends Service {
    public static volatile String status="Sẵn sàng mở link";
    private volatile boolean running,serviceReady;
    private SpeechSynthesis speech;
    private CueTranslation translation;
    private Playback playback;
    private static volatile PlaybackService activeService;
    private static final Object SERVICE_READY=new Object();
    public static boolean awaitReady(java.util.function.BooleanSupplier canceled,long timeoutMs)throws InterruptedException{
        long end=SystemClock.elapsedRealtime()+timeoutMs;
        synchronized(SERVICE_READY){while(!canAcceptShared()&&!canceled.getAsBoolean()){long left=end-SystemClock.elapsedRealtime();if(left<=0)return false;SERVICE_READY.wait(left);}return !canceled.getAsBoolean()&&canAcceptShared();}
    }
    static void wakeOpenWaiters(){synchronized(SERVICE_READY){SERVICE_READY.notifyAll();}}
    private static final java.util.concurrent.atomic.AtomicInteger uses=new java.util.concurrent.atomic.AtomicInteger();
    static void acquireUse(){uses.incrementAndGet();}
    public static boolean playbackInUse(){return uses.get()>0||currentMedia()!=null||RuntimeAccess.busy();}
    static void releaseUse(){
        uses.decrementAndGet();
        PlaybackService s=activeService;if(s!=null)s.mainHandler.post(s::stopIfIdle);
    }
    private void stopIfIdle(){
        if(running&&uses.get()==0&&nativeMedia==null){PiperRuntime.resumeMigration(this);stopSelf();}
    }
    public static void refreshSettings(android.content.Context c)throws Exception{
        Settings cfg=Settings.load(c.getFilesDir());
        io.nmd29.wvttsbridge.runtime.ModelMemory.translationSettingsChanged(c);
        AppEvents.publish(AppEvents.Change.TITLES);
        PlaybackService s=activeService;if(s==null)return;
        synchronized(s.nativeLock){synchronized(s.playback){
            String language=s.playback.language();if(language!=null&&!"none".equals(language))cfg.language(language);
            s.translation.configure(cfg,true);
            BridgeLog.add("Áp dụng · "+cfg.translationLabel());
            s.playback.refreshRenderer();
        }}
    }
    public static void refreshAsr(){
        PlaybackService s=activeService;if(s==null)return;
        new Thread(()->{synchronized(s.nativeLock){if(s.running&&s.nativeMedia!=null)s.subtitles.reconfigureAsr(s.nativeMedia);}},"asr-settings").start();
    }
    public static boolean retryCurrent(String id){
        Playback p=nativePlayback(id);return p!=null&&p.retryCurrent();
    }
    private AudioOutput audioOutput;
    private androidx.media3.session.MediaSession mediaSession;
    private SessionPlayer sessionPlayer;
    private byte[] artworkBytes;
    private int notificationState=android.media.session.PlaybackState.STATE_NONE;
    private String notificationMedia="",notificationTitle="";
    private android.graphics.Bitmap notificationArt;private int artworkGeneration;
    static void playerState(String id,int state,double seconds,double speed){
        PlaybackService s=activeService;if(s==null)return;
        s.mainHandler.post(()->{NativeMedia m=s.nativeMedia;if(m==null||!m.id.equals(id)||!s.running)return;
            if(!id.equals(s.notificationMedia))s.refreshNotification(false);
            if(s.mediaSession!=null)s.sessionPlayer.update(state,seconds,speed);
            s.holdBuffer(state==android.media.session.PlaybackState.STATE_BUFFERING);
            if(s.notificationState!=state){s.notificationState=state;s.refreshNotification(false);}
        });
    }
    private void holdBuffer(boolean value){
        if(bufferLock==null)return;
        if(value&&!bufferLock.isHeld())bufferLock.acquire(120000L);
        else if(!value&&bufferLock.isHeld())bufferLock.release();
    }
    // Session ownership and observer handoff run on the Android main thread.
    private PlaybackSession ownedSession;
    public static String retainedId(){
        PlaybackService service=activeService;
        NativeMedia m=currentMedia();
        return service!=null&&m!=null&&service.ownedSession!=null&&service.ownedSession.belongsTo(m.id)?m.id:null;
    }
    public static PlaybackSession connect(NativeMedia media,PlayerSessionPort.Listener listener,double at,long opened){
        PlaybackService service=activeService;
        if(service==null||media!=service.nativeMedia)return null;
        PlaybackSession session=service.ownedSession;
        if(session!=null&&session.belongsTo(media.id)){
            session.observe(listener);return session;
        }
        if(session!=null)session.close();
        session=new PlaybackSession(service,listener);
        session.bind(media,service.playback,at,opened);
        service.ownedSession=session;
        return session;
    }
    public static void disconnect(PlaybackSession session,PlayerSessionPort.Listener listener,boolean retain){
        if(session==null||!session.observes(listener))return;
        PlaybackService service=activeService;
        if(retain&&service!=null&&service.ownedSession==session&&!session.failed()){
            session.unobserve(listener);return;
        }
        if(service!=null&&service.ownedSession==session)service.ownedSession=null;
        session.close();
    }
    private void mediaCommand(String action){
        PlaybackSession session=ownedSession;if(session!=null)session.mediaCommand(action);
    }
    private PowerManager.WakeLock timelineLock,bufferLock;
    private PreferenceStore preferences;
    private volatile SpeechTextRules speechRules=SpeechTextRules.create(false,"","");
    private final PreferenceStore.Listener volumeListener=(prefs,key)->{
        if(PreferenceStore.VOICE_VOLUME.matches(key)&&audioOutput!=null){int volume=prefs.get(PreferenceStore.VOICE_VOLUME);audioOutput.setVolume(volume/100f);if(playback!=null)playback.setVoiceEnabled(volume>0);}
        if(PreferenceStore.TTS_ENGINE.matches(key)||PreferenceStore.TTS_VOICE.matches(key)||PreferenceStore.PIPER_SPEAKER.matches(key))scheduleTts();
        if(SpeechRuleSettings.isRuleKey(key)||PreferenceStore.SKIP_MUSIC.matches(key))scheduleSpeechRules();
    };
    private void scheduleSpeechRules(){mainHandler.removeCallbacks(applySpeechRules);mainHandler.post(applySpeechRules);}
    private final Runnable applySpeechRules=()->{if(!running)return;speechRules=SpeechRuleSettings.read(preferences);if(playback!=null)playback.setTextRules(speechRules,preferences.get(PreferenceStore.SKIP_MUSIC));BridgeLog.add("Văn bản · cập nhật quy tắc");};
    private void scheduleTts(){mainHandler.removeCallbacks(applyTts);mainHandler.post(applyTts);}
    private final Runnable applyTts=()->{if(!running)return;speech.settingsChanged();if(playback!=null)playback.refreshRenderer(true);};
    private volatile NativeMedia nativeMedia;
    private SubtitlePipeline subtitles;
    private final Object nativeLock=new Object();
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    public static NativeMedia currentMedia(){PlaybackService s=activeService;return s==null?null:s.nativeMedia;}
    static Playback nativePlayback(String id){
        PlaybackService s=activeService;NativeMedia m=s==null?null:s.nativeMedia;
        return m!=null&&m.id.equals(id)?s.playback:null;
    }
    static void closeMedia(String id){
        PlaybackService s=activeService;if(s!=null)s.closeNative(id);
    }
    private void closeNative(String id){synchronized(nativeLock){
        if(nativeMedia==null||!nativeMedia.id.equals(id))return;
        subtitles.cancelSubtitleJob();nativeMedia=null;
        mainHandler.post(()->{if(nativeMedia==null&&mediaSession!=null){holdBuffer(false);notificationMedia="";notificationTitle="";notificationArt=null;artworkGeneration++;artworkBytes=null;sessionPlayer.clearItem();refreshNotification(false);}});
        try{playback.source(new JSONObject().put("id",id).put("state","close"));}catch(Exception ignored){}
        mainHandler.post(this::stopIfIdle);
    }}
    static boolean openCurrent(android.content.Context c){return openCurrent(c,0);}
    static boolean openCurrent(android.content.Context c,double resumeAt){
        NativeMedia m=currentMedia();if(m==null)return false;
        Intent target=new Intent(c,MainActivity.class).putExtra("session",m.id).putExtra("resumeAt",resumeAt)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(!(c instanceof android.app.Activity))target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(target);
        return true;
    }
    static boolean openCurrent(android.content.Context c,VideoOpenRequest request){
        NativeMedia m=currentMedia();if(m==null)return false;
        Intent target=new Intent(c,MainActivity.class).putExtra("session",m.id).putExtra("resumeAt",request.at).putExtra("seekCurrent",request.seekCurrent())
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(!(c instanceof android.app.Activity))target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(target);return true;
    }
    public static void updateTitle(String session,String title){
        PlaybackService s=activeService;if(s==null)return;
        s.mainHandler.post(()->{NativeMedia m=s.nativeMedia;if(m==null||!m.id.equals(session)||!s.running||Objects.equals(m.displayTitle,title))return;
            m.displayTitle=title;s.refreshNotification(false);
        });
    }
    private void publishMetadata(NativeMedia m){
        if(mediaSession==null)return;
        sessionPlayer.metadata(m,artworkBytes);notificationTitle=m.displayTitle;
    }
    private void loadNotificationArt(NativeMedia m){
        final int generation=++artworkGeneration;
        // Post to avoid nested refresh on an immediate RAM-cache hit.
        mainHandler.post(()->{
            if(!running||nativeMedia!=m||artworkGeneration!=generation)return;
            CoverLoader.load(this,m.cover,FeedCache.epoch(),bitmap->{
                if(!running||nativeMedia!=m||artworkGeneration!=generation||mediaSession==null||bitmap==null)return;
                int max=Math.max(bitmap.getWidth(),bitmap.getHeight());
                notificationArt=max<=256?bitmap:android.graphics.Bitmap.createScaledBitmap(bitmap,Math.max(1,bitmap.getWidth()*256/max),Math.max(1,bitmap.getHeight()*256/max),true);
                android.graphics.Bitmap art=notificationArt;
                new Thread(()->{
                    java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                    if(!art.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,bytes))return;
                    byte[] data=bytes.toByteArray();
                    mainHandler.post(()->{
                        if(!running||nativeMedia!=m||artworkGeneration!=generation||mediaSession==null)return;
                        artworkBytes=data;publishMetadata(m);refreshNotification(false);
                    });
                },"session-cover").start();
            });
        });
    }
    private void refreshNotification(boolean launch){
        if(!running)return;
        NativeMedia m=nativeMedia;
        NotificationManager nm=getSystemService(NotificationManager.class);
        Intent target=m==null?new Intent(this,MainActivity.class):
            new Intent(this,MainActivity.class).putExtra("session",m.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(this,0,target,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,PlaybackService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder=new Notification.Builder(this,"bridge").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(m==null?"BiliDub":m.displayTitle).setContentText(m==null?"Đang chuẩn bị trình phát":m.author.isEmpty()?"BiliDub":m.author)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true);
        if(m!=null&&mediaSession!=null){
            if(!m.id.equals(notificationMedia)){
                notificationMedia=m.id;notificationState=android.media.session.PlaybackState.STATE_BUFFERING;holdBuffer(true);
                notificationTitle="";notificationArt=null;
                mediaSession.setSessionActivity(open);
                artworkBytes=null;sessionPlayer.clearItem();publishMetadata(m);
                sessionPlayer.update(notificationState,0,1);loadNotificationArt(m);
            }
            if(!Objects.equals(notificationTitle,m.displayTitle))publishMetadata(m);
            if(notificationArt!=null)builder.setLargeIcon(notificationArt);
            boolean playing=notificationState==android.media.session.PlaybackState.STATE_PLAYING||notificationState==android.media.session.PlaybackState.STATE_BUFFERING;
            String action=playing?"PAUSE":"PLAY";
            PendingIntent control=PendingIntent.getService(this,2,new Intent(this,PlaybackService.class).setAction(action).putExtra("session",m.id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            builder.addAction(new Notification.Action.Builder(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"Tạm dừng":"Phát",control).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Dừng",stop).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(mediaSession.getPlatformToken()).setShowActionsInCompactView(0,1));
        }else builder.addAction(new Notification.Action.Builder(null,"Dừng",stop).build());
        nm.notify(1,builder.build());
    }
    static boolean canAcceptShared(){
        PlaybackService s=activeService;return s!=null&&s.running&&s.serviceReady&&s.playback!=null;
    }
    static String acceptShared(JSONObject body,java.util.function.BooleanSupplier canceled,SessionTrace trace,SubtitlePrefetch prefetch)throws Exception{
        PlaybackService s=activeService;
        if(s==null||!s.running||!s.serviceReady||s.playback==null)throw new IOException("Trình phát chưa sẵn sàng");
        return s.acceptMedia(body,false,canceled,trace,prefetch).getString("id");
    }
    private JSONObject acceptMedia(JSONObject body,boolean launch,java.util.function.BooleanSupplier canceled,SessionTrace trace,SubtitlePrefetch prefetch)throws Exception{synchronized(nativeLock){
        if(canceled.getAsBoolean())throw new IOException("Đã hủy mở video");
        String route=body.getString("route"),language=body.getString("source");
        JSONObject metadata=body.getJSONObject("metadata"),stream=body.getJSONObject("media");
        NativeMedia validated=new NativeMedia("",route,metadata,stream);
        if(validated.isWeb){WebStreamResolver.Prepared p=WebStreamResolver.prepared(validated.videoId.url());if(p==null||!p.media.equals(validated.video)||!p.format.equals(validated.webFormat))throw new IOException("Web stream cần xác minh lại");}
        boolean pendingTrack=body.optBoolean("subtitlePending",false);
        if(pendingTrack&&(!"none".equals(language)||validated.hasSubtitles))throw new IOException("Invalid pending track");
        Settings config=pendingTrack?null:Settings.load(getFilesDir());if(config!=null&&!"none".equals(language))config.language(language);
        JSONArray cues=body.getJSONArray("cues");
        if(pendingTrack&&cues.length()!=0)throw new IOException("Invalid pending cues");
        if(canceled.getAsBoolean())throw new IOException("Đã hủy mở video");
        subtitles.cancelSubtitleJob();
        // Clear the previous session only after the media URL and identity have passed validation.
        synchronized(playback){
            String id=playback.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            try{
                if(config!=null&&translation.configure(config,false))BridgeLog.add("Bộ dịch · "+config.translationLabel());
                playback.setTrace(trace);playback.load(id,language,cues,metadata);
                nativeMedia=new NativeMedia(id,route,metadata,stream);nativeMedia.trace=trace;nativeMedia.historyScope=nativeMedia.isWeb?"web-public":HistoryRepository.mediaScope(this,nativeMedia.isX);nativeMedia.subtitlePending=pendingTrack;if(pendingTrack){int original=body.optInt("originalSubtitleState",0);nativeMedia.originalSubtitleState=original==1||original==2?original:0;}
            }catch(Exception e){
                nativeMedia=null;playback.source(new JSONObject().put("state","close").put("id",id));throw e;
            }
        }
        BridgeLog.add("MPV · nguồn "+(validated.audio.isEmpty()?"MP4":"DASH video + audio"));
        mainHandler.post(()->refreshNotification(launch));
        if(pendingTrack)subtitles.startSubtitleJob(nativeMedia,body,prefetch);
        else if(cues.length()==0&&!validated.hasSubtitles&&!validated.isWeb)subtitles.startAsr(nativeMedia);
        return new JSONObject().put("id",nativeMedia.id).put("direct",false);
    }}
    public static void webTimelineReady(NativeMedia media){
        PlaybackService service=activeService;if(service==null||!media.isWeb)return;
        service.mainHandler.post(()->{if(service.nativeMedia==media&&service.mediaSession!=null)service.publishMetadata(media);});
        service.subtitles.webTimelineReady(media);
    }
    public static void selectSubtitle(NativeMedia media,String track){PlaybackService service=activeService;if(service!=null)service.subtitles.selectTrack(media,track);}
    public static void retryAsr(NativeMedia media){
        PlaybackService service=activeService;if(service!=null)service.subtitles.retryAsr(media);
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        BridgeLog.add("Khởi tạo trình phát");
        preferences=new AndroidPreferenceStore(this);
        speechRules=SpeechRuleSettings.read(preferences);
        DiskCache disk=DiskCache.get(this);speech=new SpeechSynthesis(this,preferences,mainHandler,()->running,value->status=value,disk);translation=new CueTranslation(this,disk);
        audioOutput=new AudioOutput(this);audioOutput.setVolume(preferences.get(PreferenceStore.VOICE_VOLUME)/100f);
        preferences.subscribe(volumeListener);
        playback=new Playback(new NarrationRenderer(translation,speech,()->speechRules),audioOutput,SystemClock::elapsedRealtime,null,BridgeLog::add);
        playback.setVoiceEnabled(preferences.get(PreferenceStore.VOICE_VOLUME)>0);playback.setTextRules(speechRules,preferences.get(PreferenceStore.SKIP_MUSIC));
        subtitles=new SubtitlePipeline(this,nativeLock,()->running,()->nativeMedia,playback,translation);
        PowerManager pm=getSystemService(PowerManager.class);
        if(pm!=null){
            timelineLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"wvt:timeline");
            timelineLock.setReferenceCounted(false);
            bufferLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"wvt:buffering");bufferLock.setReferenceCounted(false);
            playback.onRunningChanged(run->{
                if(run&&!timelineLock.isHeld())timelineLock.acquire();
                else if(!run&&timelineLock.isHeld())timelineLock.release();
            });
        }
        sessionPlayer=new SessionPlayer(action->{
            mediaCommand(action);if("STOP".equals(action))stopSelf();
        },position->{
            PlaybackSession session=ownedSession;NativeMedia m=nativeMedia;
            if(session!=null&&m!=null&&session.belongsTo(m.id))session.seekAbsolute(position/1000.0);
        });
        mediaSession=new androidx.media3.session.MediaSession.Builder(this,sessionPlayer).setId("BiliDub").build();
        activeService=this;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("bridge","BiliDub",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,PlaybackService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"bridge").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("BiliDub").setContentText("Đang chuẩn bị trình phát").setContentIntent(open).addAction(new Notification.Action.Builder(null,"Dừng",stop).build()).setOngoing(true).build();
        startForeground(1,n);
        running=true;status="Đang khởi tạo TTS…";
        speech.initEngine();
        try{translation.configure(Settings.load(getFilesDir()),true);}
        catch(Exception e){status="Lỗi settings.json";BridgeLog.add(status);}
        serviceReady=true;wakeOpenWaiters();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null&&"STOP".equals(intent.getAction())){mediaCommand("STOP");stopSelf();}
        else if(intent!=null&&("BACK10".equals(intent.getAction())||"FORWARD10".equals(intent.getAction())||"PLAY".equals(intent.getAction())||"PAUSE".equals(intent.getAction())||PlayerSessionPort.AUDIO_ONLY.equals(intent.getAction()))){
            NativeMedia m=nativeMedia;if(m!=null&&m.id.equals(intent.getStringExtra("session")))mediaCommand(intent.getAction());
        }else mainHandler.post(this::stopIfIdle);
        return START_NOT_STICKY;
    }
    @Override public void onTaskRemoved(Intent rootIntent){
        PlaybackSession session=ownedSession;
        // Finishing the PiP Activity for explicit audio-only is not an explicit stop.
        // A newly attached Activity clears this session-scoped retention flag.
        if(session==null||!session.retainedAudioAfterPip()){mediaCommand("STOP");stopSelf();}
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onDestroy(){
        if(ownedSession!=null){ownedSession.serviceStopped();ownedSession=null;}
        holdBuffer(false);artworkGeneration++;notificationArt=null;if(mediaSession!=null){mediaSession.release();mediaSession=null;sessionPlayer.release();artworkBytes=null;}
        serviceReady=false;running=false;wakeOpenWaiters();synchronized(nativeLock){subtitles.cancelSubtitleJob();}speech.beginClose();mainHandler.removeCallbacks(applyTts);mainHandler.removeCallbacks(applySpeechRules);if(preferences!=null)preferences.unsubscribe(volumeListener);nativeMedia=null;activeService=null;playback.close();if(audioOutput!=null)audioOutput.close();if(timelineLock!=null&&timelineLock.isHeld())timelineLock.release();BridgeLog.add("Đóng trình phát");if(translation!=null)translation.close();status="Sẵn sàng mở link";
        speech.close();
        // Keep Piper warm across preview/video service lifetimes.
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}



