package io.nmd29.wvttsbridge;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class PlaybackService extends Service {
    static volatile String status="Sẵn sàng mở link";
    private volatile boolean running,ready,serviceReady;
    private volatile TextToSpeech engine;
    private PiperRuntime piper;
    private DiskCache disk;
    private volatile Pending pending;
    private volatile Softsub softsub;
    private Playback playback;
    private static volatile PlaybackService activeService;
    private static final Object SERVICE_READY=new Object();
    static boolean awaitReady(java.util.function.BooleanSupplier canceled,long timeoutMs)throws InterruptedException{
        long end=SystemClock.elapsedRealtime()+timeoutMs;
        synchronized(SERVICE_READY){while(!canAcceptShared()&&!canceled.getAsBoolean()){long left=end-SystemClock.elapsedRealtime();if(left<=0)return false;SERVICE_READY.wait(left);}return !canceled.getAsBoolean()&&canAcceptShared();}
    }
    static void wakeOpenWaiters(){synchronized(SERVICE_READY){SERVICE_READY.notifyAll();}}
    private static final java.util.concurrent.atomic.AtomicInteger uses=new java.util.concurrent.atomic.AtomicInteger();
    static void acquireUse(){uses.incrementAndGet();}
    static boolean playbackInUse(){return uses.get()>0||currentMedia()!=null||RuntimeAccess.busy();}
    static void releaseUse(){
        uses.decrementAndGet();
        PlaybackService s=activeService;if(s!=null)s.mainHandler.post(s::stopIfIdle);
    }
    private void stopIfIdle(){
        if(running&&uses.get()==0&&nativeMedia==null){PiperRuntime.resumeMigration(this);stopSelf();}
    }
    static void refreshSettings(android.content.Context c)throws Exception{
        Settings cfg=Settings.load(c.getFilesDir());
        AppEvents.publish(AppEvents.Change.TITLES);
        PlaybackService s=activeService;if(s==null)return;
        synchronized(s.nativeLock){synchronized(s.playback){
            String language=s.playback.language();if(language!=null&&!"none".equals(language))cfg.language(language);
            Softsub old=s.softsub;s.softsub=s.translator(cfg);
            if(old!=null)old.stop();
            BridgeLog.add("Áp dụng · "+cfg.translationLabel());
            s.playback.refreshRenderer();
        }}
    }
    static boolean retryCurrent(String id){
        Playback p=nativePlayback(id);return p!=null&&p.retryCurrent();
    }
    private AudioOutput audioOutput;
    private android.media.session.MediaSession mediaSession;
    private int notificationState=android.media.session.PlaybackState.STATE_NONE;
    private String notificationMedia="",notificationTitle="";
    private android.graphics.Bitmap notificationArt;private int artworkGeneration;
    private static final long MEDIA_ACTIONS=android.media.session.PlaybackState.ACTION_PLAY|android.media.session.PlaybackState.ACTION_PAUSE|android.media.session.PlaybackState.ACTION_PLAY_PAUSE|android.media.session.PlaybackState.ACTION_STOP|android.media.session.PlaybackState.ACTION_SEEK_TO;
    static void playerState(String id,int state,double seconds,double speed){
        PlaybackService s=activeService;if(s==null)return;
        s.mainHandler.post(()->{NativeMedia m=s.nativeMedia;if(m==null||!m.id.equals(id)||!s.running)return;
            if(!id.equals(s.notificationMedia))s.refreshNotification(false);
            if(s.mediaSession!=null)s.mediaSession.setPlaybackState(new android.media.session.PlaybackState.Builder()
                .setActions(MEDIA_ACTIONS)
                .setState(state,(long)(seconds*1000),state==android.media.session.PlaybackState.STATE_PLAYING?(float)speed:0f,SystemClock.elapsedRealtime()).build());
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
    static String retainedId(){
        PlaybackService service=activeService;
        NativeMedia m=currentMedia();
        return service!=null&&m!=null&&service.ownedSession!=null&&service.ownedSession.belongsTo(m.id)?m.id:null;
    }
    static PlaybackSession connect(NativeMedia media,PlaybackSession.Listener listener,double at,long opened){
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
    static void disconnect(PlaybackSession session,PlaybackSession.Listener listener,boolean retain){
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
    private android.content.SharedPreferences preferences;
    private volatile SpeechTextRules speechRules=SpeechTextRules.create(false,"","");
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener volumeListener=(prefs,key)->{
        if("voiceVolume".equals(key)&&audioOutput!=null)audioOutput.setVolume(prefs.getInt(key,100)/100f);
        if("ttsEngine".equals(key)||"ttsVoice".equals(key)||"piperSpeaker".equals(key))scheduleTts();
        if(SpeechTextOptions.isRuleKey(key)||"skipMusicTts".equals(key))scheduleSpeechRules();
    };
    private void scheduleSpeechRules(){mainHandler.removeCallbacks(applySpeechRules);mainHandler.post(applySpeechRules);}
    private final Runnable applySpeechRules=()->{if(!running)return;speechRules=SpeechTextOptions.read(preferences);if(playback!=null)playback.setTextRules(speechRules,preferences.getBoolean("skipMusicTts",true));BridgeLog.add("Văn bản · cập nhật quy tắc");};
    private volatile CountDownLatch engineInit=new CountDownLatch(1);
    private int engineGeneration;
    private String enginePackage="";
    private void scheduleTts(){mainHandler.removeCallbacks(applyTts);mainHandler.post(applyTts);}
    private final Runnable applyTts=()->{if(!running)return;String selected=preferences.getString("ttsEngine","");if(!selected.equals(enginePackage))initEngine();if(usingPiper())piper.warm();if(playback!=null)playback.refreshRenderer(true);};
    private boolean usingPiper(){return PiperModels.ENGINE.equals(preferences.getString("ttsEngine",""));}
    private volatile NativeMedia nativeMedia;
    private SubtitlePrefetch subtitleJob;
    private AsrJob asrJob;
    private final Object nativeLock=new Object();
    private final Handler mainHandler=new Handler(Looper.getMainLooper());
    static NativeMedia currentMedia(){PlaybackService s=activeService;return s==null?null:s.nativeMedia;}
    static Playback nativePlayback(String id){
        PlaybackService s=activeService;NativeMedia m=s==null?null:s.nativeMedia;
        return m!=null&&m.id.equals(id)?s.playback:null;
    }
    static void closeMedia(String id){
        PlaybackService s=activeService;if(s!=null)s.closeNative(id);
    }
    private void closeNative(String id){synchronized(nativeLock){
        if(nativeMedia==null||!nativeMedia.id.equals(id))return;
        cancelSubtitleJob();nativeMedia=null;
        mainHandler.post(()->{if(nativeMedia==null&&mediaSession!=null){holdBuffer(false);mediaSession.setActive(false);notificationMedia="";notificationTitle="";notificationArt=null;artworkGeneration++;mediaSession.setMetadata(null);refreshNotification(false);}});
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
    static void updateTitle(String session,String title){
        PlaybackService s=activeService;if(s==null)return;
        s.mainHandler.post(()->{NativeMedia m=s.nativeMedia;if(m==null||!m.id.equals(session)||!s.running||Objects.equals(m.displayTitle,title))return;
            m.displayTitle=title;s.refreshNotification(false);
        });
    }
    private void publishMetadata(NativeMedia m){
        if(mediaSession==null)return;
        android.media.MediaMetadata.Builder metadata=new android.media.MediaMetadata.Builder()
            .putString(android.media.MediaMetadata.METADATA_KEY_MEDIA_ID,m.id)
            .putString(android.media.MediaMetadata.METADATA_KEY_TITLE,m.displayTitle)
            .putString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE,m.displayTitle)
            .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST,m.author)
            .putString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,m.author)
            .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION,(long)(m.duration*1000));
        if(notificationArt!=null)metadata.putBitmap(android.media.MediaMetadata.METADATA_KEY_ART,notificationArt)
            .putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART,notificationArt)
            .putBitmap(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON,notificationArt);
        mediaSession.setMetadata(metadata.build());notificationTitle=m.displayTitle;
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
                publishMetadata(m);refreshNotification(false);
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
                mediaSession.setPlaybackState(new android.media.session.PlaybackState.Builder().setActions(MEDIA_ACTIONS).setState(notificationState,0,0).build());mediaSession.setActive(true);publishMetadata(m);loadNotificationArt(m);
            }
            if(!Objects.equals(notificationTitle,m.displayTitle))publishMetadata(m);
            if(notificationArt!=null)builder.setLargeIcon(notificationArt);
            boolean playing=notificationState==android.media.session.PlaybackState.STATE_PLAYING||notificationState==android.media.session.PlaybackState.STATE_BUFFERING;
            String action=playing?"PAUSE":"PLAY";
            PendingIntent control=PendingIntent.getService(this,2,new Intent(this,PlaybackService.class).setAction(action).putExtra("session",m.id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            builder.addAction(new Notification.Action.Builder(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"Tạm dừng":"Phát",control).build())
                .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Dừng",stop).build())
                .setStyle(new Notification.MediaStyle().setMediaSession(mediaSession.getSessionToken()).setShowActionsInCompactView(0,1));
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
        cancelSubtitleJob();
        // Clear the previous session only after the media URL and identity have passed validation.
        synchronized(playback){
            String id=playback.source(new JSONObject().put("state","searching").put("route",route)).getString("id");
            try{
                if(config!=null&&(softsub==null||!config.same(softsub.settings))){
                    Softsub old=softsub;softsub=translator(config);if(old!=null)old.stop();BridgeLog.add("Bộ dịch · "+config.translationLabel());
                }
                playback.setTrace(trace);playback.load(id,language,cues,metadata);
                nativeMedia=new NativeMedia(id,route,metadata,stream);nativeMedia.trace=trace;nativeMedia.historyScope=nativeMedia.isWeb?"web-public":HistoryRepository.mediaScope(this,nativeMedia.isX);nativeMedia.subtitlePending=pendingTrack;
            }catch(Exception e){
                nativeMedia=null;playback.source(new JSONObject().put("state","close").put("id",id));throw e;
            }
        }
        BridgeLog.add("MPV · nguồn "+(validated.audio.isEmpty()?"MP4":"DASH video + audio"));
        mainHandler.post(()->refreshNotification(launch));
        if(pendingTrack)startSubtitleJob(nativeMedia,body,prefetch);
        else if(cues.length()==0&&!validated.hasSubtitles&&!validated.isWeb)startAsr(nativeMedia);
        return new JSONObject().put("id",nativeMedia.id).put("direct",false);
    }}
    // All ownership checks and writes are scoped to the exact native session.
    private void cancelSubtitleJob(){
        AsrJob asr=asrJob;asrJob=null;if(asr!=null)asr.close();
        SubtitlePrefetch job=subtitleJob;subtitleJob=null;if(job!=null)job.close();
    }
    private void startSubtitleJob(NativeMedia expected,JSONObject initial,SubtitlePrefetch prefetch){
        final SubtitlePrefetch job=prefetch!=null?prefetch:new SubtitlePrefetch(this,BiliAccountStore.feedScope(this),expected.trace);subtitleJob=job;
        job.start(initial,""); // stream-cache/legacy path; start is idempotent
        new Thread(()->{
            try{
                JSONObject resolved=job.await();
                synchronized(nativeLock){
                    if(!running||nativeMedia!=expected||subtitleJob!=job)return;
                    if(!job.sameAccount())throw new IOException("Tài khoản đã thay đổi");
                    if(!expected.route.equals(resolved.getString("route")))throw new IOException("Phụ đề không khớp route");
                    TrackInfo track=new TrackInfo(resolved.getJSONObject("metadata"),expected.route);
                    if(!expected.cid.equals(track.cid)||!expected.aid.equals(track.aid)||!expected.bvid.equals(track.bvid)||
                        Math.abs(expected.duration-track.duration)>.01)throw new IOException("Phụ đề không khớp CID");
                    JSONArray cues=resolved.getJSONArray("cues");String language=resolved.getString("source");
                    if(cues.length()>0&&!"none".equals(language)){
                        Settings config=Settings.load(getFilesDir());config.language(language);
                        synchronized(playback){
                            if(softsub==null||!config.same(softsub.settings)){
                                Softsub old=softsub;softsub=translator(config);if(old!=null)old.stop();
                            }
                            playback.attachDeferred(expected.id,language,cues,resolved.getJSONObject("metadata"));
                        }
                        expected.hasSubtitles=true;
                        BridgeLog.add("Phụ đề · đã gắn "+cues.length()+" cue vào MPV đang phát");
                    }else {BridgeLog.add("Phụ đề · không có track khả dụng");startAsr(expected);}
                    if(asrJob==null)expected.subtitlePending=false;
                }
            }catch(Exception e){
                synchronized(nativeLock){
                    if(nativeMedia==expected&&subtitleJob==job){
                        expected.subtitleError="Lỗi tải phụ đề · video vẫn phát";
                        expected.subtitlePending=false;
                        BridgeLog.add("Phụ đề · "+BiliSubtitle.error(e));
                        if(running&&job.sameAccount()&&e instanceof BiliSubtitle.Status&&!expected.hasSubtitles)
                            startAsr(expected);
                    }
                }
            }finally{
                synchronized(nativeLock){if(subtitleJob==job)subtitleJob=null;}
                job.close();
            }
        },"bili-subtitles").start();
    }
    // Called under nativeLock. ASR is a fallback, never replaces a validated subtitle track.
    static void webTimelineReady(NativeMedia media){
        PlaybackService service=activeService;if(service==null||!media.isWeb)return;
        service.mainHandler.post(()->{if(service.nativeMedia==media&&service.mediaSession!=null)service.publishMetadata(media);});
        // Only unencrypted progressive media gets the existing extractor fallback; manifests may not be supported by MediaExtractor.
        if("file".equals(media.webFormat))new Thread(()->{synchronized(service.nativeLock){if(service.nativeMedia==media&&service.asrJob==null)service.startAsr(media);}},"web-asr-ready").start();
    }
    static void retryAsr(NativeMedia media){
        PlaybackService s=activeService;
        if(s==null||media.isWeb&&!"file".equals(media.webFormat))return;
        new Thread(()->{
            synchronized(s.nativeLock){
                if(!s.running||s.nativeMedia!=media||s.subtitleJob!=null||media.subtitlePending)return;
                AsrJob old=s.asrJob;
                if(old==null){
                    if(!media.hasSubtitles&&media.asrRetryable)s.startAsr(media);
                }else if(old.failed()){
                    old.close();
                    if(!media.hasSubtitles){s.asrJob=null;s.startAsr(media);}
                    else{
                        // Retain the language/cache identity of cues already attached.
                        media.asrRetryable=false;media.subtitlePending=true;media.subtitleError="";
                        s.asrJob=old.restart();s.asrJob.start();
                    }
                }
            }
        },"asr-retry").start();
    }
    private void startAsr(NativeMedia expected){
        AsrConfig cfg=AsrConfig.read(this);
        if("off".equals(cfg.mode)||!AsrConfig.language(cfg.language)||expected.hasSubtitles){if(expected.asrRetryable){expected.asrRetryable=false;expected.subtitleError="ASR · đang tắt hoặc ngôn ngữ không hợp lệ";}if(expected.isX)BridgeLog.add("ASR · "+("off".equals(cfg.mode)?"đang tắt":"không đủ điều kiện"));return;}
        expected.asrRetryable=true;
        if("offline".equals(cfg.mode)&&!AsrRuntime.installed(this)){expected.subtitleError="Chưa cài runtime ASR · video vẫn phát";BridgeLog.add("ASR · chưa cài runtime");return;}
        try{
            if("offline".equals(cfg.mode)){
                boolean installed=false;for(AsrModels.Pack p:AsrModels.list(this))if(p.id.equals(cfg.model)&&AsrConfig.compatible(p,cfg.language)&&AsrModels.installed(AsrModels.root(this),p))installed=true;
                if(!installed){expected.subtitleError="Chưa chọn model ASR phù hợp · video vẫn phát";BridgeLog.add("ASR · chưa cài/chọn model phù hợp");return;}
            }else if(!"api".equals(cfg.mode)||cfg.url.isEmpty()){expected.subtitleError="ASR · thiếu URL API";return;}
            Settings config=Settings.load(getFilesDir());config.language(cfg.language);
            if(config.translate&&!config.translates(cfg.language)&&!"vi".equals(cfg.language))BridgeLog.add("ASR · ngôn ngữ này cần bộ dịch API đa ngôn ngữ");
            synchronized(playback){
                if(!playback.beginAsr(expected.id,cfg.language,"offline".equals(cfg.mode)?cfg.model:AsrConfig.endpoint(cfg.url)+":"+cfg.apiModel))return;
                if(softsub==null||!config.same(softsub.settings)){Softsub old=softsub;softsub=translator(config);if(old!=null)old.stop();}
            }
            expected.asrRetryable=false;expected.subtitleError="";expected.subtitlePending=true;asrJob=new AsrJob(this,expected,playback,cfg);asrJob.start();
        }catch(Exception e){expected.subtitlePending=false;expected.subtitleError="ASR · cấu hình không hợp lệ";BridgeLog.add(expected.subtitleError);}
    }
    private Softsub translator(Settings config){
        String key="";if(config.isApi())try{key=ApiSecret.read(this,config);}catch(Exception e){BridgeLog.add("API key không đọc được · nhập lại trong Bộ dịch");}
        return new Softsub(config,key);
    }
    private String translateCue(Softsub translator,String language,JSONArray items)throws Exception{return translateCue(translator,language,items,null);}
    private String translateCue(Softsub translator,String language,JSONArray items,CueContext ctx)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        Settings config=translator.settings;SessionTrace trace=ctx==null?SessionTrace.OFF:ctx.trace;
        long start=SystemClock.elapsedRealtime();
        String text;
        String label=config.translates(language)?config.translationLabel():"Không dịch";
        try{
            String original=items.getString(0);
            if(MusicCue.onlyNotes(original)||!config.translates(language))text=original;
            else if(ctx==null)text=translator.first(language,items);
            else {
                String legacy=DiskCache.scope(config,ctx.track);
                String scope=DiskCache.cueScope(config,ctx.group);
                boolean stable=ctx.keys.length>0&&!ctx.group.isEmpty();
                String hit=ctx.force?null:ctx.existing!=null?ctx.existing:stable?disk.cueOrLegacy(scope,ctx.keys[0],legacy,ctx.index):disk.translation(legacy,ctx.index);
                if(hit!=null){trace.inc(SessionTrace.Count.TRANSLATE_HIT);BridgeLog.add("Cache dịch · cue "+(ctx.index+1));return hit;}
                JSONArray batch=new JSONArray();int remaining=4000;
                for(int i=0;i<Math.min(ctx.force?1:config.batch,items.length());i++){
                    if(i>0&&(stable?disk.cueOrLegacy(scope,ctx.keys[i],legacy,ctx.index+i):disk.translation(legacy,ctx.index+i))!=null)break;
                    String row=items.getString(i).trim();remaining-=row.length()+6;
                    if(remaining<0&&batch.length()>0)break;
                    batch.put(row);
                }
                StringBuilder following=new StringBuilder();
                for(int i=batch.length();i<Math.min(items.length(),batch.length()+4);i++)following.append(CueContext.bounded(items.getString(i),300)).append('\n');
                following.append(ctx.following);
                CueContext bounded=ctx.withFollowing(CueContext.bounded(following.toString(),1200));
                trace.inc(SessionTrace.Count.TRANSLATE_REQUEST);JSONArray output=translator.batchLanguage(language,batch,bounded,ctx.force);
                // A completed translation belongs to this immutable context even if playback was closed.
                trace.inc(SessionTrace.Count.TRANSLATE_WRITE);if(stable)disk.cues(scope,ctx.keys,output);else disk.translations(legacy,ctx.index,output);
                text=output.getString(0);
            }
        }
        catch(Exception e){BridgeLog.add(label+" · lỗi · "+(SystemClock.elapsedRealtime()-start)+" ms");throw new Playback.RenderFailure("Lỗi dịch · "+label+" · "+e.getMessage(),e);}
        BridgeLog.add(label+" · "+(SystemClock.elapsedRealtime()-start)+" ms");
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        return text;
    }
    private byte[] render(String language,JSONArray items,java.util.function.Consumer<String> translated)throws Exception{return render(language,items,null,translated,speechRules);}
    private byte[] render(String language,JSONArray items,CueContext ctx,java.util.function.Consumer<String> translated,SpeechTextRules rules)throws Exception{
        Softsub translator=softsub;
        Settings config=translator.settings;
        SessionTrace trace=ctx==null?SessionTrace.OFF:ctx.trace;
        String text=translateCue(translator,language,items,ctx);
        translated.accept(text);
        text=rules.apply(text);
        return synthesizeSpoken(language,text,ctx,config);
    }
    private byte[] synthesizeSpoken(String language,String text,CueContext ctx,Settings config)throws Exception{
        if(text.trim().isEmpty())return Playback.SILENT_AUDIO;
        SessionTrace trace=ctx==null?SessionTrace.OFF:ctx.trace;
        long start;
        boolean nativePiper=usingPiper();
        String provider=nativePiper?"Sherpa · Piper":"Android TTS";
        start=SystemClock.elapsedRealtime();
        try{
            byte[] audio;
            if(nativePiper){
                PiperModels.Model model=PiperModels.selected(this);int speaker=preferences.getInt("piperSpeaker",0);
                text=PiperRuntime.spoken(model,text);
                String key=CueContext.hash("sherpa-piper-v1",model.id,String.valueOf(speaker),text);
                audio=ctx!=null&&ctx.force?null:disk.audio(key);
                if(audio==null){trace.inc(SessionTrace.Count.TTS_SYNTH);audio=piper.synthesize(model,text,speaker);if(!Thread.currentThread().isInterrupted()&&disk.audio(key,audio))trace.inc(SessionTrace.Count.TTS_WRITE);}
                else{trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · Piper");}
            }
            else{if(!ready)engineInit.await(8,TimeUnit.SECONDS);
            if(!ready)throw new IOException("Android TTS not ready");
            audio=synthesize(text,preferences.getString("ttsVoice",""),config.language(language),true,ctx!=null&&ctx.force,trace);}
            BridgeLog.add(provider+" · "+(SystemClock.elapsedRealtime()-start)+" ms · "+audio.length+" byte");
            return audio;
        }catch(InterruptedException e){
            BridgeLog.add(provider+" · đã hủy tác vụ · "+(SystemClock.elapsedRealtime()-start)+" ms");
            throw e;
        }catch(Exception e){
            BridgeLog.add(provider+" · lỗi · "+(SystemClock.elapsedRealtime()-start)+" ms");
            throw new Playback.RenderFailure("Lỗi TTS · "+provider+" · "+e.getMessage(),e);
        }
    }
    private static final class Pending {
        final String id=UUID.randomUUID().toString();
        final CountDownLatch done=new CountDownLatch(1);
        volatile boolean success;volatile int errorCode;
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        BridgeLog.add("Khởi tạo trình phát");
        preferences=getSharedPreferences("bridge",MODE_PRIVATE);
        speechRules=SpeechTextOptions.read(preferences);
        piper=PiperRuntime.get(this);disk=DiskCache.get(this);
        audioOutput=new AudioOutput(this);audioOutput.setVolume(preferences.getInt("voiceVolume",100)/100f);
        preferences.registerOnSharedPreferenceChangeListener(volumeListener);
        playback=new Playback(new Playback.Renderer(){
            public byte[] render(String source,JSONArray items,java.util.function.Consumer<String> translated)throws Exception{return PlaybackService.this.render(source,items,translated);}
            public void translateOnly(String source,JSONArray items,java.util.function.Consumer<String> translated)throws Exception{translated.accept(translateCue(softsub,source,items));}
            public byte[] renderContext(String source,JSONArray items,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{return PlaybackService.this.render(source,items,ctx,translated,speechRules);}
            public byte[] renderContext(String source,JSONArray items,CueContext ctx,java.util.function.Consumer<String> translated,SpeechTextRules rules)throws Exception{return PlaybackService.this.render(source,items,ctx,translated,rules);}
            public void translateContext(String source,JSONArray items,CueContext ctx,java.util.function.Consumer<String> translated)throws Exception{translated.accept(translateCue(softsub,source,items,ctx));}
            public boolean deferRestore(){return true;}
            public int batchSize(){Softsub s=softsub;return s==null?8:s.settings.batch;}
            public boolean supportsMergedSpeech(){return true;}
            public byte[] synthesizeSpoken(String source,String spoken,CueContext ctx)throws Exception{return PlaybackService.this.synthesizeSpoken(source,spoken,ctx,softsub.settings);}
            public Map<Integer,String> restore(String track,String source,String group,String[] keys){Softsub s=softsub;return s==null||!s.settings.translates(source)?Collections.emptyMap():disk.restoreCues(DiskCache.cueScope(s.settings,group),keys,DiskCache.scope(s.settings,track));}
            public void cancel(){Softsub s=softsub;if(s!=null)s.cancelPending();}
        },audioOutput,SystemClock::elapsedRealtime,null,BridgeLog::add);
        playback.setTextRules(speechRules,preferences.getBoolean("skipMusicTts",true));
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
        mediaSession=new android.media.session.MediaSession(this,"BiliDub");
        mediaSession.setCallback(new android.media.session.MediaSession.Callback(){
            @Override public void onPlay(){mediaCommand("PLAY");}
            @Override public void onPause(){mediaCommand("PAUSE");}
            @Override public void onStop(){mediaCommand("STOP");stopSelf();}
            @Override public void onSeekTo(long position){PlaybackSession session=ownedSession;NativeMedia m=nativeMedia;if(session!=null&&m!=null&&session.belongsTo(m.id))session.seekAbsolute(position/1000.0);}
        },mainHandler);
        activeService=this;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("bridge","BiliDub",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,PlaybackService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n=new Notification.Builder(this,"bridge").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("BiliDub").setContentText("Đang chuẩn bị trình phát").setContentIntent(open).addAction(new Notification.Action.Builder(null,"Dừng",stop).build()).setOngoing(true).build();
        startForeground(1,n);
        running=true;status="Đang khởi tạo TTS…";
        initEngine();
        try{softsub=translator(Settings.load(getFilesDir()));}
        catch(Exception e){status="Lỗi settings.json";BridgeLog.add(status);}
        serviceReady=true;wakeOpenWaiters();
    }
    private void initEngine(){
        int gen=++engineGeneration;ready=false;engineInit.countDown();engineInit=new CountDownLatch(1);
        TextToSpeech old=engine;engine=null;
        Pending p=pending;if(p!=null)p.done.countDown();
        if(old!=null){old.stop();old.shutdown();}
        enginePackage=preferences.getString("ttsEngine","");
        if(PiperModels.ENGINE.equals(enginePackage)&&!PiperRuntime.available(this)){status="Thiếu Sherpa hoặc dữ liệu eSpeak · mở Quản lý runtime";BridgeLog.add(status);engineInit.countDown();return;}
        if(PiperModels.ENGINE.equals(enginePackage)){ready=true;engineInit.countDown();status="Sherpa · Piper · offline";BridgeLog.add(status);piper.warm();return;}
        // Piper is process-owned; an explicit engine switch releases it in TtsChoices.
        TextToSpeech.OnInitListener listener=result->mainHandler.post(()->{
            if(!running||gen!=engineGeneration||engine==null)return;
            if(result!=TextToSpeech.SUCCESS){status="Android TTS lỗi";BridgeLog.add(status);engineInit.countDown();return;}
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){complete(id,true);}
                @Override public void onError(String id){complete(id,false);}
                @Override public void onError(String id,int code){Pending p=pending;if(p!=null&&p.id.equals(id))p.errorCode=code;complete(id,false);}
                @Override public void onStop(String id,boolean interrupted){complete(id,false);}
            });
            ready=true;engineInit.countDown();status="Android TTS sẵn sàng";BridgeLog.add(status+" · "+(enginePackage.isEmpty()?"Hệ thống":enginePackage));
        });
        engine=enginePackage.isEmpty()?new TextToSpeech(getApplicationContext(),listener):new TextToSpeech(getApplicationContext(),listener,enginePackage);
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null&&"STOP".equals(intent.getAction())){mediaCommand("STOP");stopSelf();}
        else if(intent!=null&&("BACK10".equals(intent.getAction())||"FORWARD10".equals(intent.getAction())||"PLAY".equals(intent.getAction())||"PAUSE".equals(intent.getAction())||PictureControls.AUDIO_ONLY.equals(intent.getAction()))){
            NativeMedia m=nativeMedia;if(m!=null&&m.id.equals(intent.getStringExtra("session")))mediaCommand(intent.getAction());
        }else mainHandler.post(this::stopIfIdle);
        return START_NOT_STICKY;
    }
    private void complete(String id,boolean success){Pending p=pending;if(p!=null&&p.id.equals(id)){p.success=success;p.done.countDown();}}
    private synchronized byte[] synthesize(String text,String id,String language,boolean cache,boolean force,SessionTrace trace)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        TextToSpeech t=engine;if(t==null||!running)throw new IOException("TTS not ready");
        AndroidTtsFiles.configure(t,id,language);
        String audioKey=cache?AndroidTtsFiles.cacheKey(t,enginePackage,id,language,text):null;
        if(audioKey!=null&&!force&&t==engine){byte[] hit=disk.audio(audioKey);if(hit!=null){trace.inc(SessionTrace.Count.TTS_HIT);BridgeLog.add("Cache TTS · Android");return hit;}}
        File file=File.createTempFile("tts-",".wav",getCacheDir());Pending p=new Pending();pending=p;
        try{
            trace.inc(SessionTrace.Count.TTS_SYNTH);if(t.synthesizeToFile(text,new Bundle(),file,p.id)!=TextToSpeech.SUCCESS)throw new IOException("Engine refused synthesis");
            if(!p.done.await(20,TimeUnit.SECONDS)){t.stop();throw new IOException("Synthesis timeout");}
            if(!p.success||!running||t!=engine)throw new IOException("Engine synthesis failed · "+p.errorCode);
            byte[] bytes=AndroidTtsFiles.readWav(file);
            if(audioKey!=null&&!Thread.currentThread().isInterrupted()&&disk.audio(audioKey,bytes))trace.inc(SessionTrace.Count.TTS_WRITE);
            return bytes;
        }catch(InterruptedException e){t.stop();throw e;}finally{pending=null;file.delete();}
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
        holdBuffer(false);artworkGeneration++;notificationArt=null;if(mediaSession!=null){mediaSession.setActive(false);mediaSession.release();mediaSession=null;}
        serviceReady=false;running=ready=false;wakeOpenWaiters();synchronized(nativeLock){cancelSubtitleJob();}engineGeneration++;mainHandler.removeCallbacks(applyTts);mainHandler.removeCallbacks(applySpeechRules);engineInit.countDown();if(preferences!=null)preferences.unregisterOnSharedPreferenceChangeListener(volumeListener);nativeMedia=null;activeService=null;playback.close();if(audioOutput!=null)audioOutput.close();if(timelineLock!=null&&timelineLock.isHeld())timelineLock.release();BridgeLog.add("Đóng trình phát");if(softsub!=null)softsub.stop();status="Sẵn sàng mở link";
        Pending p=pending;if(p!=null)p.done.countDown();
        TextToSpeech t=engine;engine=null;if(t!=null){t.stop();t.shutdown();}
        // Keep Piper warm across preview/video service lifetimes.
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}



