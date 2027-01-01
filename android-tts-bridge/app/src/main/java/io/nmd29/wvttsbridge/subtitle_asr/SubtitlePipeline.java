package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.narration.CueTranslation;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.narration.Playback;
import io.nmd29.wvttsbridge.narration.Settings;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Owns the subtitle/ASR jobs. All mutations share the media handoff lock with the service. */
public final class SubtitlePipeline {
    private final Context app;
    private final Object nativeLock;
    private final BooleanSupplier running;
    private final Supplier<NativeMedia> nativeMedia;
    private final Playback playback;
    private final CueTranslation translation;
    private SubtitlePrefetch subtitleJob;private long trackGeneration;
    private AsrJob asrJob;
    public SubtitlePipeline(Context context,Object nativeLock,BooleanSupplier running,Supplier<NativeMedia> nativeMedia,Playback playback,CueTranslation translation){
        app=context.getApplicationContext();this.nativeLock=nativeLock;this.running=running;this.nativeMedia=nativeMedia;this.playback=playback;this.translation=translation;
    }
    // All ownership checks and writes are scoped to the exact native session.
    public void cancelSubtitleJob(){trackGeneration++;cancelJobs();}
    private void cancelJobs(){
        AsrJob asr=asrJob;asrJob=null;if(asr!=null)asr.close();
        SubtitlePrefetch job=subtitleJob;subtitleJob=null;if(job!=null)job.close();
    }
    public void startSubtitleJob(NativeMedia expected,JSONObject initial,SubtitlePrefetch prefetch){
        final SubtitlePrefetch job=prefetch!=null?prefetch:new SubtitlePrefetch(app,BiliAccountStore.feedScope(app),expected.trace);subtitleJob=job;
        job.start(initial,""); // stream-cache/legacy path; start is idempotent
        new Thread(()->{
            try{
                JSONObject resolved;
                try{resolved=job.await();}
                catch(Exception lookup){
                    synchronized(nativeLock){
                        if(running.getAsBoolean()&&nativeMedia.get()==expected&&subtitleJob==job&&job.sameAccount()
                            &&!expected.switchingSubtitle&&expected.selectedSubtitleChoice.isEmpty()&&!expected.hasSubtitles
                            &&!(lookup instanceof java.util.concurrent.CancellationException)&&!(lookup instanceof InterruptedException)){
                            expected.subtitlePending=false;
                            fallbackAuto(expected,lookup);
                            return;
                        }
                    }
                    throw lookup;
                }
                synchronized(nativeLock){
                    if(!running.getAsBoolean()||nativeMedia.get()!=expected||subtitleJob!=job)return;
                    if(!job.sameAccount())throw new IOException("Tài khoản đã thay đổi");
                    if(!expected.route.equals(resolved.getString("route")))throw new IOException("Phụ đề không khớp route");
                    TrackInfo track=new TrackInfo(resolved.getJSONObject("metadata"),expected.route);
                    if(!expected.cid.equals(track.cid)||!expected.aid.equals(track.aid)||!expected.bvid.equals(track.bvid)||
                        Math.abs(expected.duration-track.duration)>.01)throw new IOException("Phụ đề không khớp CID");
                    JSONArray cues=resolved.getJSONArray("cues");String language=resolved.getString("source");
                    if(cues.length()>0&&!"none".equals(language)){
                        Settings config=Settings.load(app.getFilesDir());config.language(language);
                        synchronized(playback){
                            translation.configure(config,false);
                            playback.attachDeferred(expected.id,language,cues,resolved.getJSONObject("metadata"));
                        }
                        expected.hasSubtitles=true;expected.originalSubtitleState=1;expected.selectedAsr=false;expected.activeSubtitleTrack=track.track;
                        BridgeLog.add("Phụ đề · đã gắn "+cues.length()+" cue vào MPV đang phát");
                    }else {expected.originalSubtitleState=2;expected.subtitleError="";BridgeLog.add("Phụ đề · xác nhận không có CC");startAsr(expected);}
                    if(asrJob==null)expected.subtitlePending=false;
                }
            }catch(Exception e){
                synchronized(nativeLock){
                    if(nativeMedia.get()==expected&&subtitleJob==job){
                        expected.subtitleError="Lỗi tải phụ đề · video vẫn phát";
                        expected.subtitlePending=false;
                        BridgeLog.add("Phụ đề · "+BiliSubtitle.error(e));
                        // Identity and attachment failures must not trigger recognition.
                    }
                }
            }finally{
                synchronized(nativeLock){if(subtitleJob==job)subtitleJob=null;}
                job.close();
            }
        },"bili-subtitles").start();
    }
    private void fallbackAuto(NativeMedia media,Exception error){
        media.autoCcLookupFailed=true;
        BridgeLog.add("Phụ đề · chưa xác minh CC · "+BiliSubtitle.error(error));
        if(asrJob!=null)return;
        media.subtitleError="Chưa xác minh CC · ASR chưa bật";
        if(media.canFallbackToAsr())startAsr(media);
    }
    public void selectTrack(NativeMedia media,String choice){
        final long token;final String account=BiliAccountStore.feedScope(app);
        synchronized(nativeLock){if(!running.getAsBoolean()||nativeMedia.get()!=media)return;token=++trackGeneration;media.switchingSubtitleChoice=choice;media.switchingSubtitle=true;media.subtitleError="";}
        new Thread(()->{
            try{
                if("ASR".equals(choice)&&media.isWeb&&(!"file".equals(media.webFormat)||media.duration<=0))throw new IOException("Nguồn web này chưa hỗ trợ ASR");
                if("ASR".equals(choice)&&"off".equals(AsrConfig.read(app).mode))throw new IOException("Hãy bật ASR trong cài đặt");
                JSONObject data;
                if("ASR".equals(choice)){
                    if(media.isX||media.isWeb){synchronized(nativeLock){if(token==trackGeneration&&nativeMedia.get()==media&&running.getAsBoolean()){media.selectedSubtitleChoice="ASR";media.switchingSubtitle=false;reconfigureAsr(media);}}return;}
                    JSONObject meta=new JSONObject().put("bvid",media.bvid).put("aid",media.aid).put("cid",media.cid).put("part",media.videoId.part).put("duration",media.duration).put("expected",media.duration).put("title",media.title).put("track","").put("method","none").put("verification","none").put("objectPath","");
                    if(media.route.startsWith("/bangumi/play/ep"))meta.put("ep",media.route.substring("/bangumi/play/ep".length()));
                    data=new JSONObject().put("metadata",meta).put("route",media.route).put("source","none").put("cues",new JSONArray());
                }else{try(io.nmd29.wvttsbridge.catalog.BiliSource source=new io.nmd29.wvttsbridge.catalog.BiliSource(app)){try{data=source.selectSubtitle(media,choice);}
                    catch(Exception lookup){
                        synchronized(nativeLock){
                            if(choice.isEmpty()&&token==trackGeneration&&nativeMedia.get()==media&&running.getAsBoolean()
                                &&account.equals(BiliAccountStore.feedScope(app))&&!media.hasSubtitles){
                                if(subtitleJob!=null){subtitleJob.close();subtitleJob=null;}
                                media.switchingSubtitle=false;media.selectedSubtitleChoice="";
                                if(asrJob==null)media.subtitlePending=false;
                                fallbackAuto(media,lookup);return;
                            }
                        }
                        throw lookup;
                    }}}
                synchronized(nativeLock){
                    if(token!=trackGeneration||nativeMedia.get()!=media||!running.getAsBoolean())return;if(!account.equals(BiliAccountStore.feedScope(app))){media.switchingSubtitle=false;return;}
                    String lang=data.getString("source");JSONArray cues=data.getJSONArray("cues");
                    TrackInfo track=new TrackInfo(data.getJSONObject("metadata"),media.route);
                    if(!media.cid.equals(track.cid)||!media.aid.equals(track.aid)||!media.bvid.equals(track.bvid)||media.videoId.part!=track.part||Math.abs(media.duration-track.duration)>.01)throw new IOException("Phụ đề không khớp CID");
                    Settings config=Settings.load(app.getFilesDir());
                    // "none" represents a valid empty timeline, not a speech language.
                    if(!"none".equals(lang))config.language(lang);
                    cancelJobs();media.switchingSubtitle=false;
                    synchronized(playback){playback.replaceSubtitle(media.id,lang,cues,data.getJSONObject("metadata"));if(!"none".equals(lang))translation.configure(config,false); }
                    media.hasSubtitles=cues.length()>0;media.subtitlePending=false;media.asrStage="";media.subtitleError="";media.asrRetryable=false;
                    media.autoCcLookupFailed=false;media.selectedSubtitleChoice=choice;media.activeSubtitleTrack=track.track;media.selectedAsr="ASR".equals(choice);
                    if(media.hasSubtitles){media.originalSubtitleState=1;media.selectedAsr=false;}
                    else{if(!media.selectedAsr)media.originalSubtitleState=2;startAsr(media);}
                }
            }catch(Exception e){synchronized(nativeLock){if(token==trackGeneration&&nativeMedia.get()==media){media.switchingSubtitle=false;media.subtitleError="Không đổi được nguồn phụ đề · "+BiliSubtitle.error(e);}}}
        },"subtitle-choice").start();
    }
    // Called under nativeLock. CC availability is independent of the active recognition source.
    public void retryAsr(NativeMedia media){
        if(media.isWeb&&!"file".equals(media.webFormat))return;
        new Thread(()->{
            synchronized(nativeLock){
                if(!running.getAsBoolean()||nativeMedia.get()!=media||subtitleJob!=null||media.subtitlePending)return;
                AsrJob old=asrJob;
                if(old==null){
                    if(!media.hasSubtitles&&media.asrRetryable)startAsr(media);
                }else if(old.failed()){
                    old.close();
                    if(!media.hasSubtitles){asrJob=null;startAsr(media);}
                    else{
                        // Retain the language/cache identity of cues already attached.
                        media.asrRetryable=false;media.asrStage="Đang chuẩn bị ASR…";media.subtitlePending=true;media.subtitleError="";
                        asrJob=old.restart();asrJob.start();
                    }
                }
            }
        },"asr-retry").start();
    }
    public void reconfigureAsr(NativeMedia media){
        if(media.switchingSubtitle||subtitleJob!=null||media.isWeb&&(!"file".equals(media.webFormat)||media.duration<=0))return;
        if(asrJob!=null){asrJob.close();asrJob=null;}
        if(playback.stopAsr(media.id))media.hasSubtitles=false;
        if(media.hasSubtitles)return;
        media.subtitlePending=false;media.asrRetryable=false;media.asrStage="";
        media.selectedAsr="ASR".equals(media.selectedSubtitleChoice);
        if(media.originalSubtitleState==0&&!media.selectedAsr&&!media.canFallbackToAsr())return;
        media.subtitleError="";
        startAsr(media);
    }
    public void startAsr(NativeMedia expected){
        AsrConfig cfg=AsrConfig.read(app);
        if("off".equals(cfg.mode)||!AsrConfig.language(cfg.language)||expected.hasSubtitles||expected.originalSubtitleState!=2&&!expected.selectedAsr&&!expected.canFallbackToAsr()){if(expected.asrRetryable){expected.asrRetryable=false;expected.subtitleError="ASR · đang tắt hoặc ngôn ngữ không hợp lệ";}if(expected.isX)BridgeLog.add("ASR · "+("off".equals(cfg.mode)?"đang tắt":"không đủ điều kiện"));return;}
        expected.selectedAsr=true;expected.activeSubtitleTrack="";expected.asrRetryable=true;
        boolean tiny=io.nmd29.wvttsbridge.runtime.HuggingFaceModels.isTiny(cfg.model);
        if("offline".equals(cfg.mode)&&!tiny&&!AsrRuntime.installed(app)){expected.subtitleError="Chưa cài runtime ASR · video vẫn phát";BridgeLog.add("ASR · chưa cài runtime");return;}
        try{
            if("offline".equals(cfg.mode)){
                boolean installed=tiny&&io.nmd29.wvttsbridge.runtime.HuggingFaceModels.ready(app,cfg.model)&&io.nmd29.wvttsbridge.runtime.HuggingFaceModels.tinyCompatible(cfg.model,cfg.language);if(!tiny)for(AsrModels.Pack p:AsrModels.list(app))if(p.id.equals(cfg.model)&&AsrConfig.compatible(p,cfg.language)&&AsrModels.installed(AsrModels.root(app),p))installed=true;
                if(!installed){expected.subtitleError="Chưa chọn model ASR phù hợp · video vẫn phát";BridgeLog.add("ASR · chưa cài/chọn model phù hợp");return;}
            }else if(!"api".equals(cfg.mode)||cfg.url.isEmpty()){expected.subtitleError="ASR · thiếu URL API";return;}
            Settings config=Settings.load(app.getFilesDir());config.language(cfg.language);
            if(config.translate&&!config.translates(cfg.language)&&!"vi".equals(cfg.language))BridgeLog.add("ASR · ngôn ngữ này cần bộ dịch API đa ngôn ngữ");
            synchronized(playback){
                if(!playback.beginAsr(expected.id,cfg.language,"offline".equals(cfg.mode)?cfg.model:AsrConfig.endpoint(cfg.url)+":"+cfg.apiModel))return;
                translation.configure(config,false);
            }
            expected.selectedAsr=true;expected.activeSubtitleTrack="";expected.asrRetryable=false;expected.subtitleError="";expected.asrStage="Đang chuẩn bị ASR…";expected.subtitlePending=true;asrJob=new AsrJob(app,expected,playback,cfg);asrJob.start();
        }catch(Exception e){expected.subtitlePending=false;expected.subtitleError="ASR · cấu hình không hợp lệ";BridgeLog.add(expected.subtitleError);}
    }
    public void webTimelineReady(NativeMedia media){
        // Only progressive files use the existing MediaExtractor fallback.
        if("file".equals(media.webFormat))new Thread(()->{synchronized(nativeLock){if(running.getAsBoolean()&&nativeMedia.get()==media&&asrJob==null)startAsr(media);}},"web-asr-ready").start();
    }
}
