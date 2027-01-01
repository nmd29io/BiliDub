package io.nmd29.wvttsbridge.player_ui;
import io.nmd29.wvttsbridge.settings.SettingsUi;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.catalog.AuthorPanel;
import io.nmd29.wvttsbridge.playback.BackgroundPolicy;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.shell.BrowsePanel;
import io.nmd29.wvttsbridge.catalog.CommunityPanel;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.infrastructure.HomePanel;
import io.nmd29.wvttsbridge.shell.MainActivity;
import io.nmd29.wvttsbridge.shared.MediaClock;
import io.nmd29.wvttsbridge.playback.MediaOpenAccess;
import io.nmd29.wvttsbridge.narration.MusicCue;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.subtitle_asr.AsrModelOptions;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.shell.NativeMotion;
import io.nmd29.wvttsbridge.catalog.PlatformVideoPanel;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.playback.PlayerSessionAccess;
import io.nmd29.wvttsbridge.playback.PlayerSessionPort;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.catalog.SeriesInfo;
import io.nmd29.wvttsbridge.catalog.SeriesTitles;
import io.nmd29.wvttsbridge.catalog.SocialControls;
import io.nmd29.wvttsbridge.catalog.SocialProvider;
import io.nmd29.wvttsbridge.narration.SpeechTextOptions;
import io.nmd29.wvttsbridge.narration.SpeechTextRules;
import io.nmd29.wvttsbridge.shell.TextActions;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;
import io.nmd29.wvttsbridge.playback.VideoSurfaceState;
import io.nmd29.wvttsbridge.catalog.WebStreamDialog;
import io.nmd29.wvttsbridge.R;

import android.app.Activity;
import android.content.Intent;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Thin Java SurfaceView front end; the mpv clock is the only video clock. */
public final class PlayerOverlay {
    private final MainActivity host;
    private PlayerSessionPort<Surface> session;
    private final PlayerSessionAccess<Surface> playerSessions;
    private String raw,id;
    private PlayerMediaView media;
    private long openStarted;
    private boolean closing,closed,dragging,showCaptions=true,foreground,videoPlaying,pipMode,pipRequest,pipDismissed,manualAudio,pipWasVisible,pipPreparing,pipSuspended,pipExiting,audioExit;
    private final PlayerSessionPort.Listener observer=new PlayerSessionPort.Listener(){
        public void frame(PlayerSessionPort.Frame f){renderFrame(f);}
        public void loading(String quality,String message){if(closed)return;refreshPipParams();videoPlaying=false;openingSpinner.setVisibility(pipChromeHidden()?View.GONE:View.VISIBLE);cancelSeekGesture();showControls(true);seek.setEnabled(false);play.setEnabled(false);qualityLabel.setValue(quality);status.setVisibility(mini||pipChromeHidden()?View.GONE:View.VISIBLE);status.setText("");status.setContentDescription(message);updateMiniTransport();}
        public void ready(String quality,boolean recovered){if(closed)return;refreshPipParams();qualityLabel.setValue(quality);qualityLabel.setContentDescription("Chất lượng video · "+quality+(media.preview()?" · Xem thử":""));openingSpinner.setVisibility(View.GONE);showControls(controlsVisible);seek.setEnabled(true);play.setEnabled(true);status.setOnClickListener(null);updateMiniTransport();if(recovered)message("Không đổi được nguồn, đã khôi phục chất lượng trước");}
        public void failed(String reason){if(closed||status==null)return;refreshPipParams();if(!foreground&&!inSystemPip()){returnHome();return;}videoPlaying=false;openingSpinner.setVisibility(View.GONE);showControls(true);status.setVisibility(mini||pipChromeHidden()?View.GONE:View.VISIBLE);status.setText(reason+" · Chạm để thử lại hoặc đổi chất lượng");status.setOnClickListener(v->playerSettings());play.setEnabled(false);cancelSeekGesture();seek.setEnabled(false);updateMiniTransport();}
        public void closeRequested(){returnHome();}
        public void audioOnlyRequested(){if(inSystemPip())listenInBackground();}
        public void gesture(String text,int duration){if(text.isEmpty())clearGesture.run();else showGesture(text,duration);}
        public void holdSpeed(boolean active){if(!active)holdLocked=false;if(speedHint!=null){speedHint.setText(holdLocked?"🔒 2×  ×":"2×");speedHint.setClickable(holdLocked);speedHint.setVisibility(active&&!closed&&foreground&&browseResumed&&!mini&&!pipChromeHidden()?View.VISIBLE:View.GONE);}}
        public void qualityList(){qualityMenu();}
        public void message(String text){Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
    };
    private void presentation(){if(session!=null)session.presentation(foreground,inSystemPip(),pipRequest,pipDismissed,pipPreparing||pipRequest||pipExiting||pipBoundsPending);}
    private void togglePlayback(){
        host.stopVoicePreview();
        if(mini&&session.failed()){retryWithQuality(session.qualityPreference());return;}
        session.togglePlayback();
    }
    private void updateMiniTransport(){
        if(miniPlay==null||floatPlay==null||miniProgress==null)return;
        boolean failed=session.failed(),ready=session.ready();
        int glyph=failed?PlayerIconButton.REFRESH:videoPlaying?PlayerIconButton.PAUSE:PlayerIconButton.PLAY;
        String label=failed?"Thử lại nguồn phát":ready?(videoPlaying?"Tạm dừng":"Phát"):"Đang mở nguồn";
        for(PlayerIconButton button:new PlayerIconButton[]{miniPlay,floatPlay}){
            button.icon(glyph);button.setEnabled(failed||ready);UiStyle.describe(button,label,false);
        }
        miniProgress.setEnabled(ready&&!failed);if(!ready||failed)miniDragging=false;
        if(!ready||failed)miniTime.setText(failed?"Lỗi nguồn · Thử lại":"Đang mở nguồn…");
    }
    private void setPlaying(boolean value){session.setPlaying(value);}
    private void relativeSeek(int seconds){session.relativeSeek(seconds);}
    private void startHold(){if(!holdLocked)session.startHold();}
    private void unlockHold(){holdLocked=false;endHold();}
    private void lockHold(){holdLocked=true;if(speedHint!=null){speedHint.setText("🔒 2×  ×");speedHint.setClickable(true);}}
    private void endHold(){holdLocked=false;if(speedHint!=null){speedHint.setText("2×");speedHint.setClickable(false);}if(session!=null)session.endHold();}
    private void seekAbsolute(double time){session.seekAbsolute(time);}
    private void requestQuality(int quality){host.stopVoicePreview();if(session.failed())retryWithQuality(quality);else session.requestQuality(quality);}
    private void retryWithQuality(int quality){
        new AndroidPreferenceStore(host).edit().put(PreferenceStore.VIDEO_QUALITY,quality).apply();
        if(session==null){host.retryPlayer(this,automaticResume?VideoOpenRequest.open(raw):VideoOpenRequest.resume(raw,resumeAt));return;}
        double at=session.position();
        host.retryPlayer(this,VideoOpenRequest.resume(media.videoId().url(),at>0?at:resumeAt));
    }
    private void openingQualityMenu(){
        int[] values={PlayerSessionPort.AUTO,80,64,32,16};
        String[] items={"Tự động · tốt nhất theo tài khoản","Yêu cầu 1080p","Yêu cầu 720p","Yêu cầu 480p","Yêu cầu 360p"};
        int pref=new AndroidPreferenceStore(host).get(PreferenceStore.VIDEO_QUALITY),checked=0;
        for(int i=0;i<values.length;i++)if(values[i]==pref)checked=i;
        UiDialogs.menu(host).setTitle("Yêu cầu lại chất lượng (chưa có danh sách API)").setSingleChoiceItems(items,checked,(d,i)->{d.dismiss();retryWithQuality(values[i]);}).setNegativeButton("Đóng",null).show();
    }
    private void refreshQualityMenu(){if(session.failed())requestQuality(session.qualityPreference());else session.refreshQualityMenu();}
    private void saveHistory(){if(session!=null)session.saveHistory();}

    public PlayerOverlay(MainActivity host, HomePanel home, BrowsePanel browse,PlayerSessionAccess<Surface> playerSessions,MediaOpenAccess mediaOpen){this.mediaOpen=mediaOpen;this.playerSessions=playerSessions;this.host=host;this.home=home;this.browse=browse;}
    private final Handler ui=new Handler(Looper.getMainLooper());

    private float zoom;
    private LinearLayout panel;
    private FrameLayout shell,videoRoot;
    private StableVideoArea videoArea;
    private HomePanel home;private BrowsePanel browse;private boolean browseResumed;
    private LinearLayout miniBar,transcriptBody,seriesBody;
    private FrameLayout transcript;private PlayerContentTabs contentTabs;private boolean contentExpanded,miniContentFade;private int contentDragTop=-1;private boolean seriesActive;private SeriesTitles seriesTitles;private PlayerSheetHost sheet;private LinearLayout quickActions,stickyActions;private enum SheetMode{NONE,CHANNEL,PAGE,DETAILS}private SheetMode sheetMode=SheetMode.NONE;
    private PlatformVideoPanel relatedPanel;
    private CommunityPanel commentsPanel;
    private SocialControls social;private AuthorPanel authorPanel;
    private int contentPage;

    private TextView detailTitle,seriesOrder;private final ArrayList<TextView> transcriptCounts=new ArrayList<>();private ListView episodeList;private java.util.Map<String,io.nmd29.wvttsbridge.history_storage.WatchEntry> episodeHistory=Collections.emptyMap();private boolean ascending=true;private final ArrayList<SeriesInfo.Episode> episodeRows=new ArrayList<>();
    private TextView miniTime,miniTitle;
    private PlayerIconButton miniPlay;
    private SeekBar miniProgress;
    private View floatControls,edgeHandle;private PlayerIconButton floatPlay;
    private boolean floatRight=true,floatHidden;private float floatY=1,miniScale=1;
    private boolean openingPortrait;
    public static final class MiniPresentation {
        private final boolean mini,right,hidden,portrait,fullscreen,landscape;
        private final float y,scale;
        private MiniPresentation(PlayerOverlay owner){
            mini=owner.mini;right=owner.floatRight;hidden=owner.floatHidden;portrait=owner.portraitMini();fullscreen=!mini&&(owner.playerInitialized?owner.portraitVideoFullscreen():owner.openingPortraitFullscreen);
            landscape=!mini&&(owner.playerInitialized?owner.immersive()&&owner.host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE:owner.openingLandscapeFullscreen);
            y=owner.floatY;scale=owner.miniScale;
        }
    }
    public MiniPresentation captureMiniPresentation(){return new MiniPresentation(this);}
    public void restoreMiniPresentation(MiniPresentation state){
        if(state==null)return;
        mini=state.mini;transcriptShown=!mini;floatRight=state.right;floatHidden=state.hidden;
        floatY=state.y;miniScale=state.scale;openingPortrait=state.portrait;openingPortraitFullscreen=state.fullscreen;openingLandscapeFullscreen=state.landscape;
    }
    private boolean openingPortraitFullscreen,openingLandscapeFullscreen;
    public VideoOpenRequest navigationRequest(){return playerInitialized&&session!=null&&session.ready()&&!session.failed()?VideoOpenRequest.resume(raw,session.position()):null;}
    private boolean portraitMini(){return media!=null?media.portraitVideo():openingPortrait;}
    private boolean floatingMini(){return preferences!=null&&preferences.get(PreferenceStore.FLOATING_MINI);}
    private int miniInset(){return floatingMini()?0:dp(88);}
    private boolean miniDragging;
    private int miniMotionGeneration;
    private ListView linesList;
    private EditText search;private TextView transcriptNotice,titleSwitch;private PlayerIconButton transcriptSource,transcriptTranslation,transcriptAsr;
    private String translatedTitle="";
    private boolean originalTitle,translationEnabled;
    public void refreshAppearance(){if(!playerInitialized)return;if(sheet!=null)sheet.refreshAppearance();if(linesList!=null){linesList.setBackgroundColor(UiStyle.bg(host));if(linesAdapter!=null)linesAdapter.notifyDataSetChanged();}if(transcriptSync!=null)UiStyle.tintWidget(transcriptSync);if(openingSpinner!=null)UiStyle.tintWidget(openingSpinner);if(thinProgress!=null)thinProgress.setIndicatorColor(UiStyle.accent(host));if(seek!=null)UiStyle.tintWidget(seek);if(miniProgress!=null)UiStyle.tintWidget(miniProgress);if(rateLabel!=null)rateLabel.refreshAppearance();if(qualityLabel!=null)qualityLabel.refreshAppearance();if(previousVideo!=null){previousVideo.rebindDefaultAccent();nextVideo.rebindDefaultAccent();}refreshDynamicState();}
    private void refreshQuickSettings(){translationEnabled=TtsChoices.translationEnabled(host);refreshDynamicState();}
    private final boolean[] transcriptLayers={true,true,false};
    private final TranscriptPinyin pinyin=new TranscriptPinyin();
    private void showDetailTitle(){
        boolean available=!translatedTitle.isEmpty()&&!translatedTitle.equals(media.title());
        detailTitle.setText(available&&!originalTitle?translatedTitle:media.title());
        titleSwitch.setVisibility(available||TitleRepository.needsTranslation(media)?View.VISIBLE:View.GONE);
        FrameLayout.LayoutParams titleParams=(FrameLayout.LayoutParams)detailTitle.getLayoutParams();
        int inset=titleSwitch.getVisibility()==View.VISIBLE?dp(46):0;
        if(titleParams.getMarginEnd()!=inset){titleParams.setMarginEnd(inset);detailTitle.setLayoutParams(titleParams);}
        boolean busy=playerTitle!=null&&playerTitle.loading();PlayerIconButton titleIcon=(PlayerIconButton)titleSwitch;
        titleIcon.busy(busy);titleIcon.crossed(!busy&&(!available||originalTitle));titleIcon.setTextColor(busy||available&&!originalTitle?UiStyle.accent(host):UiStyle.inactive(host));String label=busy?"Đang dịch tiêu đề":available?(originalTitle?"Xem bản dịch":"Xem bản gốc"):"Dịch tiêu đề";titleIcon.setContentDescription(label);titleIcon.setTooltipText(label);titleSwitch.setEnabled(!busy);
    }
    private TranscriptAdapter linesAdapter;
    private Button transcriptSync;
    private boolean syncShown;
    private void setFollow(boolean enabled){
        follow=enabled;lastActive=-2;if(follow)updateTranscript();updateSyncButton();
    }
    private boolean hasActiveTranscriptCue(){
        return latestFrame!=null&&latestFrame.active>=0&&(latestFrame.cueCount<0||latestFrame.active<latestFrame.cueCount);
    }
    private int activeTranscriptOffset(){
        if(!hasActiveTranscriptCue()||linesAdapter==null)return -1;
        return PlayerUiState.activeCueOffset(latestFrame.active,linesAdapter.items.size(),linesAdapter.asrIndex,
            !transcriptQuery().isEmpty(),i->linesAdapter.items.get(i).index);
    }
    private int syncTranscriptOffset(){
        int active=activeTranscriptOffset();
        if(active>=0||hasActiveTranscriptCue()||latestFrame==null||linesAdapter==null||lastRevision!=latestFrame.revision||!transcriptQuery().isEmpty())return active;
        int index=PlayerUiState.cueAtOrBefore(linesAdapter.actual.size(),latestFrame.position,i->{PlayerSessionPort.TranscriptRow row=linesAdapter.actual.get(i).row;return row==null?Double.NaN:row.start;});
        return PlayerUiState.asrOffset(index,linesAdapter.asrIndex);
    }
    private void updateSyncButton(){
        if(transcriptSync==null||linesList==null)return;
        int offset=syncTranscriptOffset(),first=linesList.getFirstVisiblePosition();
        View child=offset>=first&&offset-first<linesList.getChildCount()?linesList.getChildAt(offset-first):null;
        android.graphics.Rect visibleRect=new android.graphics.Rect();
        boolean visible=child!=null&&child.getLocalVisibleRect(visibleRect)&&visibleRect.height()>0;
        boolean hasCue=offset>=0||(hasActiveTranscriptCue()&&!transcriptQuery().isEmpty());
        boolean show=PlayerUiState.showTranscriptSync(transcriptActive()&&linesList.isShown(),transcriptSelection!=null,hasCue,visible);
        if(show==syncShown)return;syncShown=show;NativeMotion.fade(transcriptSync,show,false,io.nmd29.wvttsbridge.shell.UiAppearance.fadeMs(host));
    }
    private void syncTranscript(){
        if(!hasActiveTranscriptCue()&&syncTranscriptOffset()<0)return;
        follow=true;lastActive=-2;
        if(!transcriptQuery().isEmpty()){
            // Restore the complete transcript, then scroll after the new adapter projection.
            search.setText("");search.clearFocus();updateTranscript();return;
        }
        int offset=syncTranscriptOffset();if(offset<0){updateTranscript();return;}
        int y=Math.max(0,linesList.getHeight()/3);
        if(NativeMotion.enabled())linesList.smoothScrollToPositionFromTop(offset,y,300);else linesList.setSelectionFromTop(offset,y);
        lastActive=latestFrame.active;linesList.post(this::updateSyncButton);
    }
    private boolean mini,transcriptShown=true,follow=true,portraitFullscreen,portraitCompact;
    private boolean preferPortraitFullscreen;
    private PlayerIconButton minimize; private double resumeAt;
    private int lastActive=-2;
    private long lastRevision=-2;
    private boolean transcriptPending;private PlayerSessionPort.Frame latestFrame;
    private String retryShown="";
    private PlayerTitle playerTitle;
    private PreferenceStore preferences;
    private int insetTop,insetBottom,insetLeft,insetRight;
    private final Runnable autoHide=this::hideIfPlaying;
    private void hideIfPlaying(){if(!mini&&videoPlaying&&!dragging&&!session.failed())showControls(false);}
    private TextView caption,status,time;
    private ProgressBar openingSpinner;
    private final MediaOpenAccess mediaOpen;
    private MediaOpenAccess.Job opening;
    private boolean playerInitialized;
    private TextView openingStatus;
    private PlayerIconButton openingBack,openingClose;
    private boolean automaticResume,openingFailed;
    private PlayerIconButton play,rotate,subIcon,settingsIcon,previousVideo,nextVideo;
    private LinearLayout videoTransport;private int originalPlayIndex=-1;
    private LinearLayout progressRow;private AppearanceTextButton qualityLabel,rateLabel;
    private PlayerUiConfig playerUi=PlayerUiConfig.defaults(),rendererConfig;
    private PlayerUiRenderer uiRenderer;
    private final java.text.NumberFormat countFormatter=java.text.NumberFormat.getIntegerInstance(new Locale("vi","VN"));
    private double displayedRate=Double.NaN;
    private String displayedRateText="";
    private long framePositionSecond=-1,frameDurationSecond=-1;
    private String frameClock="";
    private final Map<String,View> mainUi=new LinkedHashMap<>(),miniUi=new LinkedHashMap<>(),floatingUi=new LinkedHashMap<>();
    private LinearLayout topLeft,topRight;private View topShade;
    private String appliedProfile="";
    private int previousVoiceVolume=100;
    private TextView gestureHint,speedHint,fullscreenTitle;
    private com.google.android.material.progressindicator.LinearProgressIndicator thinProgress;private boolean holdLocked,fullscreenPanel;private boolean sidePanelHidden;private int sideDragOffset=-1;private float sideVisualOffset;private boolean sideOriginOpen;private final NativeMotion.Spring sideSettle=new NativeMotion.Spring();
    private boolean controlsVisible=true;
    // Only the MPV worker reads/writes these session.speed() values.
    private final SeekFeedback seekFeedback=new SeekFeedback();
    private boolean seekHintActive;
    private android.view.ActionMode transcriptSelection;private boolean transcriptTouch;
    private final Runnable clearGesture=this::hideGesture;
    private void hideGesture(){
        ui.removeCallbacks(clearGesture);
        seekFeedback.reset();seekHintActive=false;
        if(gestureHint!=null){gestureHint.animate().cancel();NativeMotion.fade(gestureHint,false,false);}
    }
    private SeekBar seek;
    private final SeekDrag seekDrag=new SeekDrag();
    private boolean inlineRailSuppressed;
    private static final String UA="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36";
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    public void open(Intent intent, boolean started, boolean resumed){
        foreground=started;browseResumed=resumed;pipMode=host.isInPictureInPictureMode();pipWasVisible=pipMode;
        automaticResume=!intent.hasExtra("resumeAt");resumeAt=intent.getDoubleExtra("resumeAt",0);openStarted=intent.getLongExtra("openStarted",0);
        raw=intent.getStringExtra("raw");
        preferences=new AndroidPreferenceStore(host);preferences.subscribe(playerPrefsListener);
        if(raw!=null){
            showOpening();
            opening=mediaOpen.create(new MediaOpenAccess.Listener(){
                public void available(String id){completeOpening();}
                public void failed(Exception error){openingError(error);}
            });
            openStarted=opening.started();opening.start(raw,automaticResume?-1:resumeAt);
        }else if(!initializePlayer(intent.getStringExtra("session")))returnHome();
    }
    public boolean isMini(){return mini;}
    public int currentContentPage(){return contentPage;}
    public void restorePresentation(boolean minimized,int page){if(playerInitialized){if(minimized)setMini(true);else if(page>0&&page<4&&contentTabs!=null)openDynamicPage(page);}}
    public boolean matches(String incoming){return incoming!=null&&incoming.equals(id);}
    public boolean matches(VideoOpenRequest request){return playerInitialized?!session.failed()&&request.same(media.videoId(),media.aid()):!openingFailed&&raw!=null&&raw.equals(request.raw)&&request.action==VideoOpenRequest.Action.OPEN;}
    public void reveal(Intent intent){if(intent.getBooleanExtra("seekCurrent",false))seekAbsolute(intent.getDoubleExtra("resumeAt",0));if(mini)setMini(false);}
    public void reveal(VideoOpenRequest request){if(request.seekCurrent())seekAbsolute(request.at);if(mini)setMini(false);}
    private FrameLayout videoFrame(){
        return new LoadingVideoFrame(host,()->!closed&&!mini&&!pipChromeHidden()&&(session==null||!session.ready()),new LoadingVideoFrame.Drag(){
            final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
            public void begin(MotionEvent event){finger.begin(event);}
            public void sample(MotionEvent event){finger.sample(event);}
            public void cancel(){finger.cancel();}
            public void finish(MotionEvent event,boolean commit){
                finger.finish(event,videoRoot,true);
                if(commit)setMini(true,finger.x,finger.y);
            }
        });
    }
    private void showOpening(){
        shell=new PlayerShell();shell.setBackgroundColor(UiStyle.bg(host));
        videoRoot=videoFrame();videoRoot.setBackgroundColor(Color.BLACK);
        int height=host.getResources().getDisplayMetrics().widthPixels*9/16;
        shell.addView(videoRoot,new FrameLayout.LayoutParams(-1,height));
        openingSpinner=new com.google.android.material.progressindicator.CircularProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));openingSpinner.setIndeterminate(true);UiStyle.tintWidget(openingSpinner);
        videoRoot.addView(openingSpinner,new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER));
        videoRoot.setOnClickListener(v->{if(mini)setMini(false);});
        videoRoot.setOnTouchListener(miniTouch());
        PlayerIconButton back=openingBack=miniIcon(PlayerIconButton.DOWN,"Thu nhỏ",()->setMini(true));
        videoRoot.addView(back,new FrameLayout.LayoutParams(dp(44),dp(42),Gravity.TOP|Gravity.LEFT));
        openingStatus=UiStyle.textView(host);openingStatus.setText("");openingStatus.setContentDescription("Đang mở video");openingStatus.setTextSize(14);openingStatus.setPadding(dp(12),dp(10),dp(12),dp(10));
        FrameLayout.LayoutParams info=new FrameLayout.LayoutParams(-1,-2);info.topMargin=height;shell.addView(openingStatus,info);
        openingClose=miniIcon(PlayerIconButton.CLOSE,"Hủy mở video",this::returnHome);
        shell.addView(openingClose,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.RIGHT));
        makeEdgeHandle();
        openingStatus.setOnTouchListener(miniTouch());
        openingStatus.setOnClickListener(v->{
            if(mini)setMini(false);
            else if(openingFailed){if(mediaOpen.isX(raw))host.retryPlayer(this,automaticResume?VideoOpenRequest.open(raw):VideoOpenRequest.resume(raw,resumeAt));else openingQualityMenu();}
        });
        shell.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(!playerInitialized&&(r-l!=or-ol||b-t!=ob-ot))layoutOpening();});
        host.mountPlayer(shell);
        if(mini)browse.inset(miniInset());
        layoutOpening();
    }
    private String openingMessage="";
    private void layoutPresentation(){if(playerInitialized)layoutMode();else if(openingStatus!=null)layoutOpening();}
    private void layoutOpening(){
        if(closed||playerInitialized)return;
        int w=shell.getWidth(),h=shell.getHeight();
        if(w<=0)w=host.getResources().getDisplayMetrics().widthPixels;
        if(h<=0)h=host.getResources().getDisplayMetrics().heightPixels;
        int height=w*9/16,nav=browse.navHeight();
        boolean floating=mini&&floatingMini();
        browse.view.setVisibility(mini?View.VISIBLE:View.INVISIBLE);
        browse.active(browseResumed&&mini);
        int bg=UiStyle.bg(host);
        shell.setBackgroundColor(mini?Color.TRANSPARENT:bg);
        openingBack.setVisibility(mini?View.GONE:View.VISIBLE);
        FrameLayout.LayoutParams video=mini?miniVideoParams(w,h):new FrameLayout.LayoutParams(-1,height);
        setFrameBounds(videoRoot,video);
        // Keep the existing status and close controls attached to the floating card.
        ViewGroup parent=floating?videoRoot:shell;
        FrameLayout.LayoutParams info=new FrameLayout.LayoutParams(-1,floating?-2:mini?dp(88):-2,(mini?Gravity.BOTTOM:Gravity.TOP));
        FrameLayout.LayoutParams close=new FrameLayout.LayoutParams(dp(floating?36:44),dp(floating?36:44),(mini&&!floating?Gravity.BOTTOM:Gravity.TOP)|Gravity.RIGHT);
        if(mini&&!floating){info.bottomMargin=nav;info.leftMargin=dp(132);close.bottomMargin=nav+dp(22);}
        else if(!mini)info.topMargin=height;
        openingStatus.setBackgroundColor(floating?0xb0000000:bg);
        openingStatus.setTextColor(floating?Color.WHITE:UiStyle.text(host));
        openingStatus.setGravity(Gravity.CENTER_VERTICAL);
        openingStatus.setPadding(dp(floating?6:10),dp(6),dp(floating?6:46),dp(6));
        openingStatus.setMaxLines(floating?2:mini?3:Integer.MAX_VALUE);
        openingStatus.setEllipsize(mini?android.text.TextUtils.TruncateAt.END:null);
        openingStatus.setText(openingFailed?(floating?"Lỗi nguồn · Chạm để mở":openingMessage):mini?"Đang mở video…":"");
        openingStatus.setContentDescription(openingFailed?openingMessage:"Đang mở video");
        moveOpeningControl(openingStatus,parent,info);moveOpeningControl(openingClose,parent,close);
        edgeHandle.setVisibility(floating&&floatHidden?View.VISIBLE:View.GONE);
        if(floating){bringFrontIfNeeded(videoRoot);layoutEdgeHandle(w,h,floatingBounds(w,h));}
    }
    private void moveOpeningControl(View view,ViewGroup parent,FrameLayout.LayoutParams bounds){
        if(view.getParent()!=parent){((ViewGroup)view.getParent()).removeView(view);parent.addView(view,bounds);}
        else setFrameBounds(view,bounds);
    }
    private void openingError(Exception error){
        if(closed||closing||host.isFinishing())return;
        openingFailed=true;
        openingMessage="Không mở được video · "+BridgeLog.shortError(error.getMessage())+(mediaOpen.isX(raw)?" · Chạm để thử lại":" · Chạm để chọn lại chất lượng");
        openingSpinner.setVisibility(View.GONE);layoutOpening();
        BridgeLog.add(openingMessage);
    }
    private void completeOpening(){
        if(opening==null||playerInitialized||!browseResumed||closing||closed||host.isFinishing()||opening.session()==null)return;
        resumeAt=opening.position();
        if(!initializePlayer(opening.session())){opening.close();opening=null;openingError(new IllegalStateException("Phiên video đã thay đổi"));return;}
        opening.transfer();opening.close();opening=null;
    }
    private boolean initializePlayer(String mediaSession){
        media=playerSessions.currentMedia();
        if(media==null||!media.id().equals(mediaSession))return false;
        session=playerSessions.connect(media,observer,resumeAt,openStarted);
        if(session==null)return false;
        android.graphics.RectF previous=miniBounds();
        id=mediaSession;cancelMiniMotion();playerInitialized=true;
        host.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showCaptions=preferences.get(PreferenceStore.CAPTIONS);
        try{playerUi=PlayerUiConfig.migrated(preferences.get(PreferenceStore.key(PlayerUiConfig.KEY,PlayerUiConfig.DEFAULT)));}
        catch(Exception e){playerUi=PlayerUiConfig.defaults();BridgeLog.add("Giao diện · dùng mặc định do cấu hình không hợp lệ");}
        presentation();
        host.setVolumeControlStream(AudioManager.STREAM_MUSIC);
        if(mini)browse.inset(miniInset());
        buildUi();
        if(mini){showControls(false);layoutMode();}
        animateMini(previous);updateMiniTransport();
        session.start();if(session.ready())observer.ready(session.playbackLabel(),false);
        playerTitle.refresh();
        return true;
    }
    private PlayerIconButton miniIcon(int glyph,String label,Runnable action){
        PlayerIconButton b=new PlayerIconButton(host,glyph,label);b.videoChrome(true);b.setOnClickListener(v->action.run());b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(0,0,0,0);b.setBackground(new android.graphics.drawable.InsetDrawable(UiStyle.ripple(host,0x66000000,24),dp(3)));return b;
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private void buildUi(){
        if(openingPortraitFullscreen&&media.portraitVideo()){portraitFullscreen=true;preferPortraitFullscreen=true;host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);}
        else if(openingLandscapeFullscreen&&!mini)host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        FrameLayout root=videoRoot!=null?videoRoot:videoFrame();root.removeAllViews();root.setOnClickListener(null);root.setClickable(false);videoRoot=root;root.setBackgroundColor(Color.BLACK);
        StableVideoArea area=new StableVideoArea(host);videoArea=area;
        updateSurfaceBuffer();root.addView(area,new FrameLayout.LayoutParams(-1,-1));
        SurfaceView video=area.surface;
        video.getHolder().addCallback(new SurfaceHolder.Callback(){
            private long generation=-1;
            public void surfaceCreated(SurfaceHolder h){if(!closed&&session.observes(observer))generation=session.surfaceCreated(h.getSurface());}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int height){
                if(!closed&&session.observes(observer))session.surfaceSize(generation,w,height);
            }
            public void surfaceDestroyed(SurfaceHolder h){
                session.surfaceDestroyed(generation);
            }
        });
        caption=UiStyle.textView(host);caption.setTextColor(Color.WHITE);caption.setTextSize(preferences.get(PreferenceStore.CAPTION_SIZE));caption.setMaxLines(2);caption.setEllipsize(android.text.TextUtils.TruncateAt.END);caption.setShadowLayer(dp(2),0,1,Color.BLACK);caption.setGravity(Gravity.CENTER);
        caption.setPadding(dp(8),dp(3),dp(8),dp(3));caption.setBackground(shape(0xb0000000,8));
        FrameLayout.LayoutParams cap=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);cap.bottomMargin=dp(16);cap.leftMargin=cap.rightMargin=dp(12);area.addView(caption,cap);
        gestureHint=UiStyle.textView(host);gestureHint.setTextColor(Color.WHITE);gestureHint.setTextSize(20);
        gestureHint.setGravity(Gravity.CENTER);gestureHint.setBackground(shape(0xcc111111,16));
        gestureHint.setPadding(dp(18),dp(10),dp(18),dp(10));gestureHint.setVisibility(View.GONE);
        area.addView(gestureHint,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        installGestures(area);
        minimize=miniIcon(PlayerIconButton.DOWN,"Thu nhỏ",()->setMini(true));minimize.setContentDescription("Thu nhỏ");minimize.setTooltipText("Thu nhỏ · nhấn giữ để mở cửa sổ nổi");minimize.setOnLongClickListener(v->{enterFloating(true);return true;});root.addView(minimize,new FrameLayout.LayoutParams(dp(44),dp(42),Gravity.TOP|Gravity.LEFT));
        panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(10),dp(8),dp(10),dp(4));
        panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xee000000}));
        root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        panel.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateCaptionPosition());
        play=miniIcon(PlayerIconButton.PLAY,"Phát hoặc tạm dừng",this::togglePlayback);
        if(openingSpinner==null)openingSpinner=new com.google.android.material.progressindicator.CircularProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));openingSpinner.setIndeterminate(true);UiStyle.tintWidget(openingSpinner);root.addView(openingSpinner,new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER));
        settingsIcon=miniIcon(PlayerIconButton.SETTINGS,"Cài đặt trình phát",this::playerSettings);root.addView(settingsIcon,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.RIGHT));
        subIcon=miniIcon(PlayerIconButton.CAPTIONS,"Bật/tắt phụ đề",this::toggleCaptions);subIcon.crossed(!showCaptions);
        FrameLayout.LayoutParams cc=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.RIGHT);cc.rightMargin=dp(44);root.addView(subIcon,cc);
        fullscreenTitle=UiStyle.textView(host);fullscreenTitle.setText(media.displayTitle()+" ▾");fullscreenTitle.setTextColor(Color.WHITE);fullscreenTitle.setTextSize(14);fullscreenTitle.setSingleLine(true);fullscreenTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);fullscreenTitle.setGravity(Gravity.CENTER_VERTICAL);fullscreenTitle.setOnClickListener(v->toggleFullscreenPanel());
        FrameLayout.LayoutParams titleParams=new FrameLayout.LayoutParams(-1,dp(42),Gravity.TOP);titleParams.leftMargin=dp(44);titleParams.rightMargin=dp(92);root.addView(fullscreenTitle,titleParams);fullscreenTitle.setVisibility(View.GONE);
        status=UiStyle.textView(host);status.setText("");status.setContentDescription("Đang mở video");status.setTextColor(0xffb9b9b9);status.setTextSize(12);status.setMaxLines(3);status.setTextColor(Color.WHITE);status.setGravity(Gravity.CENTER);status.setPadding(dp(8),dp(3),dp(8),dp(3));
        status.setBackground(shape(0xb0000000,6));
        FrameLayout.LayoutParams note=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        note.topMargin=dp(48);note.leftMargin=note.rightMargin=dp(10);root.addView(status,note);
        speedHint=UiStyle.textView(host);speedHint.setText("2×");speedHint.setTextSize(13);speedHint.setTextColor(Color.WHITE);
        speedHint.setGravity(Gravity.CENTER);speedHint.setBackground(shape(0x99000000,8));
        speedHint.setPadding(dp(8),dp(3),dp(8),dp(3));speedHint.setVisibility(View.GONE);speedHint.setOnClickListener(v->{if(holdLocked)unlockHold();});speedHint.setClickable(false);
        FrameLayout.LayoutParams speedBadge=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        speedBadge.topMargin=dp(8);root.addView(speedHint,speedBadge);
        seek=new SeekBar(host){
            // Hidden controls retain the thin rail underneath, but the real seek hit area stays active.
            @Override protected synchronized void onDraw(android.graphics.Canvas c){
                if(getParent()!=shell||controlsVisible)super.onDraw(c);
            }
        };seek.setMax(10000);seek.setContentDescription("Tiến trình video");seek.setEnabled(false);seek.setProgress((int)Math.max(0,Math.min(10000,10000*session.position()/Math.max(1,media.duration()))));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int p,boolean user){
                // Touch is owned by installPreciseSeek. Keyboard/accessibility actions commit directly.
                if(user&&!dragging){seekAbsolute(media.duration()*p/10000.0);showControls(true);}
            }
            public void onStopTrackingTouch(SeekBar b){}
        });
        installPreciseSeek(seek);
        panel.addView(seek,new LinearLayout.LayoutParams(-1,dp(36)));
        thinProgress=new com.google.android.material.progressindicator.LinearProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));thinProgress.setMax(10000);thinProgress.setIndicatorColor(UiStyle.accent(host));thinProgress.setTrackThickness(dp(2));root.addView(thinProgress,new FrameLayout.LayoutParams(-1,dp(2),Gravity.BOTTOM));thinProgress.setVisibility(View.GONE);
        progressRow=new LinearLayout(host);progressRow.setGravity(Gravity.CENTER_VERTICAL);panel.addView(progressRow,new LinearLayout.LayoutParams(-1,dp(40)));
        progressRow.addView(play,new LinearLayout.LayoutParams(dp(44),-1));
        videoTransport=new LinearLayout(host);videoTransport.setGravity(Gravity.CENTER);
        previousVideo=miniIcon(PlayerIconButton.PREVIOUS,"Video trước",()->openAdjacent(-1));
        nextVideo=miniIcon(PlayerIconButton.NEXT,"Video tiếp theo",()->openAdjacent(1));
        videoTransport.addView(previousVideo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        videoTransport.addView(nextVideo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        FrameLayout.LayoutParams transportBounds=new FrameLayout.LayoutParams(-2,dp(56),Gravity.CENTER);
        root.addView(videoTransport,transportBounds);videoTransport.setVisibility(View.GONE);
        time=UiStyle.textView(host);time.setTextColor(Color.WHITE);time.setTextSize(13);time.setText(stamp(session.position())+" / "+stamp(media.duration()));time.setTypeface(android.graphics.Typeface.MONOSPACE);time.setMinWidth((int)Math.ceil(time.getPaint().measureText(stamp(media.duration())+" / "+stamp(media.duration()))));progressRow.addView(time,new LinearLayout.LayoutParams(-2,-2));
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(UiStyle.accent(host)));
        UiStyle.tintWidget(seek);
        seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff85828c));
        progressRow.addView(new View(host),new LinearLayout.LayoutParams(0,1,1));
        qualityLabel=new AppearanceTextButton(host,"video_quality");qualityLabel.setTextSize(13);qualityLabel.videoChrome(true);qualityLabel.setGravity(Gravity.CENTER);qualityLabel.setPadding(dp(8),0,dp(8),0);qualityLabel.setBackground(new android.graphics.drawable.InsetDrawable(UiStyle.ripple(host,0x66000000,24),dp(3)));qualityLabel.setValue(session.playbackLabel());qualityLabel.setContentDescription("Chất lượng video · "+session.playbackLabel());qualityLabel.setOnClickListener(v->qualityMenu());progressRow.addView(qualityLabel,new LinearLayout.LayoutParams(-2,-1));
        rotate=miniIcon(PlayerIconButton.EXPAND,"Toàn màn hình hoặc xoay màn hình",this::rotateScreen);progressRow.addView(rotate,new LinearLayout.LayoutParams(dp(44),-1));
        rotate.setOnLongClickListener(v->{fullscreenMenu();return true;});
        rotate.setTooltipText("Toàn màn hình · nhấn giữ để chọn dọc/ngang");
        preferPortraitFullscreen=media.portraitVideo();
        play.setEnabled(false);
        caption.setVisibility(showCaptions&&caption.length()>0?View.VISIBLE:View.GONE);
        boolean newShell=shell==null;if(newShell)shell=new PlayerShell();else shell.removeAllViews();shell.setBackgroundColor(Color.BLACK);
        shell.addView(root,new FrameLayout.LayoutParams(-1,-1));
        makeSecondaryViews();
        initializeDynamicUi();
        playerTitle=new PlayerTitle(host,media,value->{miniTitle.setText(value);translatedTitle=value;if(detailTitle!=null)showDetailTitle();if(fullscreenTitle!=null)fullscreenTitle.setText(value+" ▾");session.updateTitle(value);});playerTitle.settled(()->{if(detailTitle!=null)showDetailTitle();});
        shell.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());insetTop=i.top;insetBottom=i.bottom;insetLeft=i.left;insetRight=i.right;}
            else {insetTop=insets.getSystemWindowInsetTop();insetBottom=insets.getSystemWindowInsetBottom();insetLeft=insets.getSystemWindowInsetLeft();insetRight=insets.getSystemWindowInsetRight();}
            if(!immersive()){insetTop=insetBottom=insetLeft=insetRight=0;}
            layoutDynamicInsets();
            FrameLayout.LayoutParams hint=(FrameLayout.LayoutParams)speedHint.getLayoutParams();if(hint.topMargin!=dp(immersive()?46:8)+insetTop){hint.topMargin=dp(immersive()?46:8)+insetTop;speedHint.setLayoutParams(hint);}
            layoutTransport(!mini&&!immersive());updateCaptionPosition();
            return insets;
        });
        shell.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)layoutMode();});
        videoArea.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->refreshPipParams());
        videoRoot.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->refreshPipParams());
        status.setText("");status.setContentDescription(session.ready()?null:"Đang mở video");
        if(session.ready()){status.setVisibility(View.GONE);openingSpinner.setVisibility(View.GONE);}
        // Recreated Activity can already be in PiP before its first mode callback.
        if(pipChromeHidden())hidePipChrome();
        if(newShell)host.mountPlayer(shell);
        applyOrientation();
    }
    private void initializeDynamicUi(){
        mainUi.put("minimize",minimize);mainUi.put("settings",settingsIcon);mainUi.put("captions",subIcon);
        for(String id:new String[]{"background","ttsMute","asrToggle","translateToggle"}){
            int glyph=id.equals("background")?PlayerIconButton.HEADPHONES:id.equals("ttsMute")?PlayerIconButton.VOLUME:id.equals("asrToggle")?PlayerIconButton.MIC:PlayerIconButton.TRANSLATE;
            PlayerIconButton icon=miniIcon(glyph,id,()->{});if(id.equals("ttsMute"))icon.appearanceId("tts");mainUi.put(id,icon);if(id.equals("background")){icon.setContentDescription("Nghe nền");icon.setTooltipText("Nghe nền");}
        }
        translationEnabled=TtsChoices.translationEnabled(host);
        rateLabel=new AppearanceTextButton(host,"playback_speed");rateLabel.videoChrome(true);rateLabel.setTextSize(13);rateLabel.setGravity(Gravity.CENTER);rateLabel.setPadding(dp(4),0,dp(4),0);rateLabel.setValue(rateText());UiDialogs.quickSwitch(rateLabel,delta->{double[] rates={.5,.75,1,1.25,1.5,1.75,2};int at=0;for(int i=1;i<rates.length;i++)if(Math.abs(session.speed()-rates[i])<Math.abs(session.speed()-rates[at]))at=i;session.speed(rates[Math.max(0,Math.min(rates.length-1,at+delta))]);rateLabel.setValue(rateText());});mainUi.put("speed",rateLabel);
        mainUi.put("play",play);mainUi.put("time",time);mainUi.put("quality",qualityLabel);mainUi.put("fullscreen",rotate);mainUi.put("space",new View(host));
        topShade=new View(host);topShade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xb0000000,0x00000000}));videoRoot.addView(topShade,new FrameLayout.LayoutParams(-1,dp(84),Gravity.TOP));topShade.setClickable(false);
        topLeft=new LinearLayout(host);topRight=new LinearLayout(host);
        videoRoot.addView(topLeft,new FrameLayout.LayoutParams(-2,dp(44),Gravity.TOP|Gravity.LEFT));
        videoRoot.addView(topRight,new FrameLayout.LayoutParams(-2,dp(44),Gravity.TOP|Gravity.RIGHT));
        // Scroll only the transport controls, not the seek rail or the MPV surface.
        int index=panel.indexOfChild(progressRow);panel.removeView(progressRow);
        HorizontalScrollView scroller=new HorizontalScrollView(host);scroller.setFillViewport(true);scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(progressRow,new FrameLayout.LayoutParams(-2,-1));panel.addView(scroller,index,new LinearLayout.LayoutParams(-1,dp(40)));
        applyDynamicProfile();
    }
    private PlayerUiRenderer renderer(){
        if(uiRenderer==null||rendererConfig!=playerUi){
            rendererConfig=playerUi;
            uiRenderer=new PlayerUiRenderer(host,playerUi,mainUi,miniUi,floatingUi,this::runUiAction);
        }
        return uiRenderer;
    }
    private void applyDynamicProfile(){
        if(topLeft==null||topRight==null)return;
        String name=immersive()?"fullscreen":"portrait";
        if(name.equals(appliedProfile))return;appliedProfile=name;
        renderer().apply(name,topLeft,topRight,progressRow,miniBar,(FrameLayout)floatControls);
        layoutDynamicInsets();syncVideoTransport();refreshDynamicState();
        fadeUi(topShade,controlsVisible&&!mini&&!pipChromeHidden(),true);fadeUi(topLeft,controlsVisible&&!mini&&!pipChromeHidden(),true);fadeUi(topRight,controlsVisible&&!mini&&!pipChromeHidden(),true);
    }
    private void layoutDynamicInsets(){
        if(topLeft==null)return;topInset(topLeft,insetLeft,insetTop,true);topInset(topRight,insetRight,insetTop,false);
        PlayerUiConfig.Profile p=playerUi.profiles.get(appliedProfile.isEmpty()?"portrait":appliedProfile);
        FrameLayout.LayoutParams title=(FrameLayout.LayoutParams)fullscreenTitle.getLayoutParams();
        boolean portrait=portraitVideoFullscreen();
        int left=dp(portrait?14:p.left.size()*playerUi.buttonDp)+insetLeft,right=dp(portrait?14:p.right.size()*playerUi.buttonDp+4)+insetRight;
        int top=insetTop+(portrait?dp(48):0),height=dp(portrait?52:42);
        if(title.leftMargin!=left||title.rightMargin!=right||title.topMargin!=top||title.height!=height){
            title.leftMargin=left;title.rightMargin=right;title.topMargin=top;title.height=height;fullscreenTitle.setLayoutParams(title);
            fullscreenTitle.setSingleLine(!portrait);fullscreenTitle.setMaxLines(portrait?2:1);fullscreenTitle.setTextSize(portrait?16:14);
        }
        FrameLayout.LayoutParams shade=(FrameLayout.LayoutParams)topShade.getLayoutParams();int shadeHeight=dp(portrait?152:84)+insetTop;
        if(shade.height!=shadeHeight){shade.height=shadeHeight;topShade.setLayoutParams(shade);}
        FrameLayout.LayoutParams note=(FrameLayout.LayoutParams)status.getLayoutParams();int noteTop=insetTop+dp(portrait?102:48);
        if(note.topMargin!=noteTop){note.topMargin=noteTop;status.setLayoutParams(note);}
        if(videoRoot.indexOfChild(fullscreenTitle)<videoRoot.indexOfChild(topShade))fullscreenTitle.bringToFront();
        if(videoRoot.indexOfChild(status)<videoRoot.indexOfChild(topShade))status.bringToFront();
    }
    private void syncVideoTransport(){
        if(videoTransport==null||progressRow==null)return;
        boolean expanded=!mini&&!pipChromeHidden();
        if(expanded&&play.getParent()==progressRow){
            originalPlayIndex=progressRow.indexOfChild(play);progressRow.removeView(play);
            videoTransport.addView(play,1,new LinearLayout.LayoutParams(dp(56),dp(56)));
        }else if(!expanded&&play.getParent()==videoTransport){
            videoTransport.removeView(play);
            progressRow.addView(play,Math.max(0,Math.min(originalPlayIndex,progressRow.getChildCount())),new LinearLayout.LayoutParams(dp(playerUi.buttonDp),-1));
        }
        syncAdjacentButtons();
        videoTransport.setVisibility(expanded&&controlsVisible?View.VISIBLE:View.GONE);
    }
    private int adjacentEpisode(int delta){
        if(media==null)return -1;
        int current=media.series().current(media.route(),media.cid()),index=current+delta;
        return current>=0&&index>=0&&index<media.series().episodes.size()?index:-1;
    }
    private String adjacentRelated(){
        return relatedPanel==null?"":relatedPanel.nextRelatedUrl();
    }
    private void syncAdjacentButtons(){
        if(previousVideo==null||media==null)return;
        boolean back=adjacentEpisode(-1)>=0||host.hasPreviousVideo();
        boolean next=adjacentEpisode(1)>=0||host.hasForwardVideo()||!adjacentRelated().isEmpty();
        previousVideo.setEnabled(back);previousVideo.setAlpha(back?1f:.4f);
        nextVideo.setEnabled(next);nextVideo.setAlpha(next?1f:.4f);
    }
    private void openAdjacent(int delta){
        int index=adjacentEpisode(delta);
        if(index>=0){
            SeriesInfo.Episode e=media.series().episodes.get(index);
            if(media.isWeb())WebStreamDialog.showEpisode(host,media,e,request->host.openAdjacentVideo(this,request));
            else host.openAdjacentVideo(this,VideoOpenRequest.open("https://www.bilibili.com"+e.route));
        }else if(delta<0)host.openPreviousVideo(this);
        else if(host.hasForwardVideo())host.openForwardVideo(this);
        else {String url=adjacentRelated();if(!url.isEmpty())host.openAdjacentVideo(this,VideoOpenRequest.open(url));}
    }
    private void refreshDynamicState(){
        if(session==null)return;
        boolean asrVisible=PlayerUiState.showAsr(media.originalSubtitleState(),media.asrSelected());
        boolean asrEnabled=AsrModelOptions.enabled(host)&&(media.originalSubtitleState()==2||media.asrSelected()||media.asrSelectionPending()),asrBusy=media.asrProcessing()||media.asrSelectionPending();
        renderer().refresh(new PlayerUiState(session.ready(),videoPlaying,true,showCaptions,
            preferences.get(PreferenceStore.VOICE_VOLUME)==0,commentsPanel!=null,!media.series().episodes.isEmpty(),
            !media.isWeb()&&!(media.authorId()).isEmpty(),!media.isWeb()&&!media.isX(),asrVisible||media.asrSelectionPending()));
        if(subIcon!=null){
            boolean ccPending=!media.asrSelectionPending()&&(media.subtitleSwitching()||media.subtitlePending()&&!media.asrSelected());
            boolean sourceActive=media.hasSubtitles()||ccPending;
            boolean crossed=!showCaptions||!sourceActive;
            subIcon.crossed(crossed);subIcon.busy(showCaptions&&ccPending);
            String label=(media.subtitleSwitching()?"Đang đổi nguồn":!sourceActive?(media.originalSubtitleState()==0?"Chưa xác minh CC":"Không có phụ đề"):showCaptions?"Ẩn phụ đề":"Hiện phụ đề")+" · giữ để chọn nguồn";
            UiStyle.describe(subIcon,label,true);
            if(transcriptSource!=null){
                boolean layer=transcriptLayers[0];transcriptSource.crossed(!layer||!sourceActive);
                UiStyle.tintText(transcriptSource,layer&&sourceActive?UiStyle.accent(host):UiStyle.inactive(host));
                transcriptSource.busy(ccPending);
                UiStyle.describe(transcriptSource,"Lời gốc · "+label,true);
            }
        }
        quickState("asrToggle",asrEnabled,asrBusy,"ASR","ngôn ngữ / model ASR");
        if(transcriptAsr!=null){
            int visibility=asrVisible||media.asrSelectionPending()?View.VISIBLE:View.GONE;
            if(transcriptAsr.getVisibility()!=visibility)transcriptAsr.setVisibility(visibility);
            transcriptAsr.crossed(!asrEnabled);transcriptAsr.busy(asrEnabled&&asrBusy);
            UiStyle.tintText(transcriptAsr,asrEnabled?UiStyle.accent(host):UiStyle.inactive(host));
            UiStyle.describe(transcriptAsr,(asrEnabled?"Tắt":"Bật")+" ASR · giữ để chỉnh model",true);
        }
        quickState("ttsMute",preferences.get(PreferenceStore.VOICE_VOLUME)>0,latestFrame!=null&&latestFrame.synthesizing,"TTS","bộ máy TTS");
        quickState("translateToggle",translationEnabled,latestFrame!=null&&latestFrame.translating,"Dịch","bộ dịch / ngôn ngữ đích");
        if(transcriptTranslation!=null)transcriptTranslation.busy(transcriptLayers[1]&&translationEnabled&&latestFrame!=null&&latestFrame.translating);
    }
    private void quickState(String key,boolean enabled,boolean busy,String label,String option){
        View view=mainUi.get(key);if(!(view instanceof PlayerIconButton))return;PlayerIconButton icon=(PlayerIconButton)view;
        icon.crossed(!enabled);icon.busy(enabled&&busy);String desc=(busy&&enabled?"Đang xử lý "+label+" · ":"")+(enabled?"Tắt ":"Bật ")+label+" · giữ để chỉnh "+option;UiStyle.describe(icon,desc,true);
    }
    private void fadeUi(View v,boolean show,boolean immediate){if(v!=null)NativeMotion.fade(v,show,immediate,playerUi.fadeMs);}
    private void dispatchUi(List<String> actions){PlayerUiConfig.dispatch(actions,this::runUiAction);}
    private boolean runUiAction(String action){
        if(closed||closing||!playerInitialized||pipChromeHidden()||session==null)return false;
        // A terminal MPV failure tears down its listener. Keep only local presentation
        // and recovery actions usable on the still-mounted error screen.
        if(!session.observes(observer)){
            if(!session.failed())return false;
            switch(action){
                case "play":case "close":case "expand":case "minimize":case "settings":case "quality":case "recovery":break;
                default:return false;
            }
        }
        switch(action){
            case "play":if(!session.ready()&&!(mini&&session.failed()))return false;togglePlayback();break;
            case "back10":case "forward10":if(!session.ready())return false;relativeSeek(action.equals("back10")?-10:10);break;
            case "minimize":if(portraitVideoFullscreen())settlePortraitViewport(false,portraitCompact,0);else setMini(true);break;
            case "expand":setMini(false);break;
            case "close":returnHome();break;
            case "controls":showControls(!controlsVisible);break;
            case "settings":playerSettings();break;
            case "captions":toggleCaptions();break;
            case "quality":qualityMenu();break;
            case "fullscreen":if(mini)return false;rotateScreen();break;
            case "fullscreenMenu":if(mini)return false;fullscreenMenu();break;
            case "speed":speedMenu();break;
            case "volume":audioMenu();break;
            case "pip":enterFloating(true);break;
            case "background":listenInBackground();break;
            case "transcript":if(mini)return false;openTranscript();break;
            case "recovery":recoveryMenu();break;
            case "general":openGeneralSettings();break;
            case "comments":if(commentsPanel==null)return false;openDynamicPage(PlayerContentTabs.COMMENTS);break;
            case "related":openDynamicPage(PlayerContentTabs.INFO);break;
            case "series":if(media.series().episodes.isEmpty())return false;openDynamicPage(PlayerContentTabs.SERIES);break;
            case "author":if(media.isWeb()||(media.authorId()).isEmpty())return false;openAuthor();break;
            case "subtitleTracks":if(allowsDialogs()){ui.removeCallbacks(autoHide);SubtitleApiDialog.tracks(host,media,AsrModelOptions.enabled(host),track->{if("ASR".equals(track))AsrModelOptions.enableForSelection(host);session.selectSubtitle(track);refreshDynamicState();});}break;
            case "subtitleApi":if(media.isWeb()||media.isX())return false;SubtitleApiDialog.show(host,media);break;
            case "textRules":if(transcriptSelection!=null)transcriptSelection.finish();SpeechTextOptions.show(host,home::refresh);break;
            case "ttsVoice":if(allowsDialogs())audioMenu();break;
            case "asrToggle":
                if(media.subtitleSwitching())break;
                if(media.originalSubtitleState()==1){
                    if(media.asrSelected())session.selectSubtitle("");
                }else if(media.originalSubtitleState()==0&&!media.asrSelected()){
                    AsrModelOptions.enableForSelection(host);session.selectSubtitle("ASR");
                }else AsrModelOptions.toggle(host,this::refreshQuickSettings);
                break;
            case "asrOptions":if(allowsDialogs())AsrModelOptions.quick(host,this::refreshQuickSettings);break;
            case "translateToggle":TtsChoices.toggleTranslation(host,this::refreshQuickSettings);break;
            case "translationOptions":if(allowsDialogs())TtsChoices.quickTranslation(host,this::refreshQuickSettings);break;
            case "ttsMute":int volume=preferences.get(PreferenceStore.VOICE_VOLUME);if(volume>0)previousVoiceVolume=volume;else previousVoiceVolume=preferences.get(PreferenceStore.LAST_VOICE_VOLUME);
                preferences.edit().put(PreferenceStore.LAST_VOICE_VOLUME,previousVoiceVolume).put(PreferenceStore.VOICE_VOLUME,volume>0?0:previousVoiceVolume).apply();refreshDynamicState();break;
            case "share":host.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,media.videoId().url()),"Chia sẻ video"));break;
            default:return false;
        }return !closed&&!closing;
    }
    private void openDynamicPage(int page){
        if(mini)setMini(false);
        // In portrait video, these are the same inline content panels, not a second fullscreen player layout.
        if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0,()->openDynamicPage(page));return;}
        if(page==PlayerContentTabs.INFO){if(sheetMode!=SheetMode.NONE)closeSheet();if(relatedPanel!=null)relatedPanel.scrollTop();return;}
        View body=page==PlayerContentTabs.COMMENTS&&commentsPanel!=null?commentsPanel.view:page==PlayerContentTabs.TRANSCRIPT?transcriptBody:page==PlayerContentTabs.SERIES?seriesBody:null;
        if(body==null)return;
        if(sheetMode!=SheetMode.NONE)closeSheet();
        if(immersive()){fullscreenPanel=true;sidePanelHidden=false;}
        transcriptShown=true;sheetMode=SheetMode.PAGE;contentTabs.sheetOpen(true);
        sheet.setHeadingAction(page==PlayerContentTabs.TRANSCRIPT?()->runUiAction("textRules"):null);
        sheet.show(page==PlayerContentTabs.COMMENTS?"Bình luận":page==PlayerContentTabs.TRANSCRIPT?"Bản chép lời · "+cueCountText(latestFrame):"Danh sách tập",body);
        selectContentPage(page);layoutMode();
    }
    private void applyPlayerUi(JSONObject root){
        try{
            PlayerUiConfig next=PlayerUiConfig.parse(root.toString());
            if(!preferences.edit().put(PreferenceStore.key(PlayerUiConfig.KEY,PlayerUiConfig.DEFAULT),next.json).commit())throw new IOException("Không lưu được cấu hình");
            playerUi=next;appliedProfile="";applyDynamicProfile();showControls(true);
        }catch(Exception e){Toast.makeText(host,"Cấu hình: "+BridgeLog.shortError(e.getMessage()),Toast.LENGTH_LONG).show();}
    }
    private void editPlayerUi(){
        if(!allowsDialogs())return;
        UiDialogs.menu(host).setTitle("Giao diện trình phát").setItems(new String[]{"Vị trí và thứ tự nút","Cử chỉ","Hành động nút","Kích thước và chuyển động","Nhập JSON từ clipboard","Xuất JSON ra clipboard","Khôi phục mặc định"},(d,i)->{
            try{
                JSONObject root=new JSONObject(playerUi.json);
                switch(i){
                    case 0: playerLayoutEditor(root);break;
                    case 1: playerGestureEditor(root);break;
                    case 2: playerBindingEditor(root);break;
                    case 3: playerMetrics(root);break;
                    case 4:
                        android.content.ClipboardManager clip=(android.content.ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);
                        if(clip==null||!clip.hasPrimaryClip())throw new IllegalArgumentException("Clipboard trống");
                        JSONObject incoming=new JSONObject(clip.getPrimaryClip().getItemAt(0).coerceToText(host).toString());
                        PlayerUiConfig.parse(incoming.toString());UiDialogs.alert(host).setTitle("Nhập giao diện?").setMessage("Chỉ thay đổi cấu hình điều khiển.").setPositiveButton("Nhập",(x,y)->applyPlayerUi(incoming)).setNegativeButton("Hủy",null).show();break;
                    case 5:
                        ((android.content.ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("BiliDub layout",playerUi.json));Toast.makeText(host,"Đã sao chép JSON",Toast.LENGTH_SHORT).show();break;
                    case 6: UiDialogs.alert(host).setTitle("Khôi phục bố cục mặc định?").setPositiveButton("Khôi phục",(x,y)->{try{applyPlayerUi(new JSONObject(PlayerUiConfig.DEFAULT));}catch(Exception ignored){}}).setNegativeButton("Hủy",null).show();break;
                }
            }catch(Exception e){Toast.makeText(host,BridgeLog.shortError(e.getMessage()),Toast.LENGTH_LONG).show();}
        }).setNegativeButton("Đóng",null).show();
    }
    private void playerLayoutEditor(JSONObject root){
        UiDialogs.menu(host).setTitle("Chế độ hiển thị").setItems(new String[]{"Dọc","Toàn màn hình","Thu nhỏ","Cửa sổ nổi"},(d,i)->{
            String mode=PlayerUiConfig.MODES[i];JSONObject profile=root.optJSONObject("profiles").optJSONObject(mode);
            String[] groups=i<2?new String[]{"left","right","bottom"}:new String[]{"bottom"};
            String[] labels=i<2?new String[]{"Trên trái","Trên phải","Dưới"}:new String[]{"Dưới"};
            UiDialogs.menu(host).setTitle("Vị trí nút").setItems(labels,(x,n)->arrayEditor(root,profile,groups[n],i<2?PlayerUiConfig.MAIN:PlayerUiConfig.MINI,i<2?(n==0?4:n==1?3:8):i==2?3:2,labels[n])).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Hủy",null).show();
    }
    private void arrayEditor(JSONObject root,JSONObject parent,String key,Set<String> choices,int limit,String label){
        org.json.JSONArray array=parent.optJSONArray(key);if(array==null)array=new org.json.JSONArray();
        final org.json.JSONArray entries=array;
        ArrayList<String> rows=new ArrayList<>();for(int i=0;i<entries.length();i++)rows.add((i+1)+". "+entries.optString(i));
        if(entries.length()<limit)rows.add("Thêm mục");
        UiDialogs.menu(host).setTitle(label).setItems(rows.toArray(new String[0]),(d,i)->{
            if(i==entries.length()){chooseArrayItem(root,parent,key,entries,choices,i,limit,label);return;}
            UiDialogs.menu(host).setTitle(entries.optString(i)).setItems(new String[]{"Đổi","Di chuyển lên","Di chuyển xuống","Xóa"},(x,n)->{
                if(n==0){chooseArrayItem(root,parent,key,entries,choices,i,limit,label);return;}
                try{if(n==3)entries.remove(i);else{int other=i+(n==1?-1:1);if(other>=0&&other<entries.length()){String value=entries.getString(i);entries.put(i,entries.getString(other));entries.put(other,value);}}parent.put(key,entries);arrayEditor(root,parent,key,choices,limit,label);}catch(Exception ignored){}
            }).setNegativeButton("Hủy",null).show();
        }).setPositiveButton("Áp dụng",(d,i)->applyPlayerUi(root)).setNegativeButton("Hủy",null).show();
    }
    private void chooseArrayItem(JSONObject root,JSONObject parent,String key,org.json.JSONArray entries,Set<String> choices,int index,int limit,String label){
        ArrayList<String> values=new ArrayList<>(choices);Collections.sort(values);
        UiDialogs.menu(host).setTitle("Chọn chức năng").setItems(values.toArray(new String[0]),(d,i)->{try{entries.put(index,values.get(i));parent.put(key,entries);arrayEditor(root,parent,key,choices,limit,label);}catch(Exception ignored){}}).setNegativeButton("Hủy",null).show();
    }
    private void playerGestureEditor(JSONObject root){
        JSONObject gesture=root.optJSONObject("gesture");String[] ids={"tap","doubleLeft","doubleRight","doubleCenter","hold","swipe","pinch"};
        String[] names={"Chạm","Chạm đôi trái","Chạm đôi phải","Chạm đôi giữa","Nhấn giữ","Vuốt","Chụm ngón"};
        for(int i=4;i<ids.length;i++)names[i]+=" · "+(gesture.optBoolean(ids[i])?"Bật":"Tắt");
        UiDialogs.menu(host).setTitle("Cử chỉ").setItems(names,(d,i)->{
            if(i<4){arrayEditor(root,gesture,ids[i],PlayerUiConfig.ACTIONS,4,names[i]);return;}
            try{gesture.put(ids[i],!gesture.optBoolean(ids[i]));playerGestureEditor(root);}catch(Exception ignored){}
        }).setPositiveButton("Áp dụng",(d,i)->applyPlayerUi(root)).setNegativeButton("Hủy",null).show();
    }
    private void playerBindingEditor(JSONObject root){
        ArrayList<String> ids=new ArrayList<>(PlayerUiConfig.MAIN);for(String id:PlayerUiConfig.MINI)if(!ids.contains(id))ids.add(id);ids.remove("time");ids.remove("space");Collections.sort(ids);
        UiDialogs.menu(host).setTitle("Chọn nút").setItems(ids.toArray(new String[0]),(d,i)->{
            String id=ids.get(i);JSONObject buttons=root.optJSONObject("buttons"),binding=buttons.optJSONObject(id);
            if(binding==null){binding=new JSONObject();try{buttons.put(id,binding);}catch(Exception ignored){}}
            final JSONObject selected=binding;PlayerUiConfig.Binding current=playerUi.buttons.get(id);
            UiDialogs.menu(host).setTitle(id).setItems(new String[]{"Chạm","Nhấn giữ","Điều kiện hiển thị","Khôi phục chức năng mặc định"},(x,n)->{
                try{
                    if(n==3){buttons.remove(id);applyPlayerUi(root);return;}
                    if(n==2){ArrayList<String> conditions=new ArrayList<>(PlayerUiConfig.CONDITIONS);Collections.sort(conditions);UiDialogs.menu(host).setTitle("Hiện khi").setItems(conditions.toArray(new String[0]),(y,v)->{try{selected.put("when",conditions.get(v));applyPlayerUi(root);}catch(Exception ignored){}}).setNegativeButton("Hủy",null).show();return;}
                    String key=n==0?"click":"hold";if(!selected.has(key)){List<String> defaults=current==null?(n==0?PlayerUiConfig.defaultClick(id):PlayerUiConfig.defaultHold(id)):(n==0?current.click:current.hold);selected.put(key,new org.json.JSONArray(defaults));}
                    arrayEditor(root,selected,key,PlayerUiConfig.ACTIONS,4,n==0?"Chạm":"Nhấn giữ");
                }catch(Exception e){Toast.makeText(host,BridgeLog.shortError(e.getMessage()),Toast.LENGTH_LONG).show();}
            }).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Hủy",null).show();
    }
    private void playerMetrics(JSONObject root){
        LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(16),0,dp(16),0);
        String[] keys={"buttonDp","fadeMs","hideMs"},labels={"Kích thước nút (dp)","Chuyển cảnh (ms)","Tự ẩn (ms)"};int[] min={40,0,0},max={56,500,15000};
        for(int i=0;i<keys.length;i++){final String key=keys[i],label=labels[i];TextView title=UiStyle.textView(host);title.setText(label+" · "+root.optInt(key));box.addView(title);com.google.android.material.slider.Slider slider=UiStyle.slider(host,min[i],max[i],root.optInt(key));box.addView(slider);slider.addOnChangeListener((v,n,user)->{title.setText(label+" · "+Math.round(n));try{root.put(key,Math.round(n));}catch(Exception ignored){}});}
        UiDialogs.alert(host).setTitle("Bố cục trình phát").setView(box).setPositiveButton("Áp dụng",(d,i)->applyPlayerUi(root)).setNegativeButton("Hủy",null).show();
    }
    private void showGesture(String text,int duration){
        if(closed||gestureHint==null)return;
        ui.removeCallbacks(clearGesture);if(mini||pipChromeHidden())return;
        int delta=SeekFeedback.delta(text);seekHintActive=delta!=0;
        if(seekHintActive){
            int total=seekFeedback.add(delta,SystemClock.elapsedRealtime());
            text=(total>0?"+":"")+total+" giây";
            gestureHint.setTextSize(16);gestureHint.setMaxWidth(Math.max(dp(70),videoArea.getWidth()/2-dp(12)));
            gestureHint.setTranslationX((total>0?1:-1)*videoArea.getWidth()/4f);
        }else{
            seekFeedback.reset();gestureHint.setTextSize(20);gestureHint.setMaxWidth(Integer.MAX_VALUE);gestureHint.setTranslationX(0);
        }
        gestureHint.setText(text);NativeMotion.fade(gestureHint,true,false);
        if(duration>0)ui.postDelayed(clearGesture,duration);
    }
    private void showControls(boolean visible){
        boolean immediate=mini||pipChromeHidden();if(immediate)visible=false;controlsVisible=visible;
        fadeUi(topShade,visible,immediate);fadeUi(topLeft,visible,immediate);fadeUi(topRight,visible,immediate);fadeUi(panel,visible,immediate);fadeUi(fullscreenTitle,visible&&immersive(),immediate);if(videoTransport!=null)fadeUi(videoTransport,visible&&!mini&&!pipChromeHidden(),immediate);if(thinProgress!=null)thinProgress.setVisibility(!immediate&&!visible&&!immersive()?View.VISIBLE:View.GONE);syncInlineRail();updateCaptionPosition();
        ui.removeCallbacks(autoHide);if(visible&&videoPlaying&&!dragging&&playerUi.hideMs>0)ui.postDelayed(autoHide,playerUi.hideMs);
    }
    private void updateCaptionPosition(){
        if(caption==null||panel==null||mini||pipChromeHidden())return;
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)caption.getLayoutParams();
        int inset=immersive()?insetBottom:0;
        int height=videoArea.getHeight();
        int offset=height*preferences.get(PreferenceStore.CAPTION_OFFSET)/100;
        int bottom=Math.max(dp(6),offset)+inset;
        if(controlsVisible)bottom=Math.max(bottom,panel.getHeight()+dp(5));
        int left=dp(12)+insetLeft,right=dp(12)+insetRight;
        if(p.bottomMargin!=bottom||p.leftMargin!=left||p.rightMargin!=right){p.bottomMargin=bottom;p.leftMargin=left;p.rightMargin=right;caption.setLayoutParams(p);}
    }
    private void installGestures(FrameLayout area){
        final int[] mode={0},lastSide={0};final float[] x={0},y={0};final long[] lastTap={0};
        final int slop=ViewConfiguration.get(host).getScaledTouchSlop();
        GestureDetector detector=new GestureDetector(host,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapConfirmed(MotionEvent e){
                int side=GesturePolicy.doubleTapSeconds(e.getX(),area.getWidth());
                if(side!=0&&side==lastSide[0]&&e.getEventTime()-lastTap[0]<650){dispatchUi(playerUi.gestures.get(side<0?"doubleLeft":"doubleRight"));lastTap[0]=e.getEventTime();}
                else{lastSide[0]=0;lastTap[0]=0;dispatchUi(playerUi.gestures.get("tap"));}return true;
            }
            public boolean onDoubleTap(MotionEvent e){
                int side=GesturePolicy.doubleTapSeconds(e.getX(),area.getWidth());
                if(side!=0){List<String> binding=playerUi.gestures.get(side<0?"doubleLeft":"doubleRight");dispatchUi(binding);lastSide[0]=binding.equals(Collections.singletonList(side<0?"back10":"forward10"))?side:0;lastTap[0]=e.getEventTime();}
                else{lastSide[0]=0;lastTap[0]=0;if(session.ready()&&!mini&&!pipChromeHidden()){hideGesture();dispatchUi(playerUi.gestures.get("doubleCenter"));}}return true;
            }
            public boolean onDoubleTapEvent(MotionEvent e){return true;}
            public void onLongPress(MotionEvent e){
                if(mode[0]==0&&caption.isShown()){
                    android.graphics.Rect hit=new android.graphics.Rect();
                    if(caption.getGlobalVisibleRect(hit)&&hit.contains((int)e.getRawX(),(int)e.getRawY())){
                        TextActions.show(host,caption.getText().toString());return;
                    }
                }
                if(playerUi.hold&&mode[0]==0&&session.ready()&&!holdLocked&&videoPlaying){mode[0]=5;startHold();}}
        });
        ScaleGestureDetector scale=new ScaleGestureDetector(host,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d){
                if(!playerUi.pinch||mini||!session.ready())return false;zoom=Math.max(0,Math.min(1.5f,zoom+(float)(Math.log(d.getScaleFactor())/Math.log(2))));
                session.zoom(zoom);showGesture("Zoom "+Math.round(100*Math.pow(2,zoom))+"%",0);return true;
            }
        });
        scale.setQuickScaleEnabled(false);
        final View.OnTouchListener miniTouch=miniTouch();
        final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
        final boolean[] interrupted={false},resumeDrag={false};
        final float[] fullscreenBase={0};
        final int[] portraitStart={0};final boolean[] viewportDrag={false};final float[] portraitDragSign={-1f};
        area.setOnTouchListener((v,e)->{
            int action=e.getActionMasked();
            if(mini){finger.cancel();return miniTouch.onTouch(v,e);}
            if(action==MotionEvent.ACTION_DOWN){
                interrupted[0]=pauseMiniMotionForTouch();resumeDrag[0]=interrupted[0]&&dragStart!=null;
                if(resumeDrag[0])dragBaseFraction=dragFraction;
                fullscreenBase[0]=interrupted[0]&&videoRoot!=null?videoRoot.getScaleX()-1:0;
                finger.begin(e);mode[0]=0;x[0]=e.getRawX();y[0]=e.getRawY();
                portraitStart[0]=renderedPortraitHeight();viewportDrag[0]=false;portraitDragSign[0]=-1f;
            }else if(action==MotionEvent.ACTION_MOVE)finger.sample(e);
            float dx=e.getRawX()-x[0],dy=e.getRawY()-y[0];
            if(action==MotionEvent.ACTION_POINTER_DOWN){
                finger.cancel();
                if(mode[0]==6||resumeDrag[0])abortPlayerDrag(0);
                else if(viewportDrag[0]){resetPortraitDrag();settlePortraitViewport(portraitSpringFull,portraitCompact,0);}
                else if(mode[0]==8||mode[0]==9)cancelFullscreenDrag(0);else if(interrupted[0])resumeCommittedMiniPose();
                resumeDrag[0]=interrupted[0]=false;
                mode[0]=4;endHold();cancelDetector(detector,e);
            }
            if(action==MotionEvent.ACTION_MOVE&&mode[0]==0){
                boolean portraitFull=portraitVideoFullscreen();
                int direction=GesturePolicy.playerSwipe(dx,dy,slop,immersive(),portraitFull);
                if(resumeDrag[0]&&!immersive()&&Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx)*1.35f)direction=6;
                if(playerUi.swipe&&direction!=0){
                    if(media.portraitVideo()&&!fullscreenPanel&&host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT
                        &&(direction==8&&preferPortraitFullscreen||portraitVideoFullscreen()||portraitSpringHeight>=0)){
                        viewportDrag[0]=true;boolean target=portraitSpringHeight>=0?portraitSpringFull:portraitVideoFullscreen();
                        portraitDragSign[0]=GesturePolicy.portraitVideoDragSign(portraitFull,dy);
                        cancelMiniMotion();portraitSpringFull=target;portraitViewportPreview=true;direction=portraitFull||dy>0?9:8;
                    }
                    mode[0]=direction;cancelDetector(detector,e);
                    if(direction==6){if(!resumeDrag[0])beginPlayerDrag();}
                    else if(!viewportDrag[0]&&(direction==8||direction==9)&&!interrupted[0])cancelMiniMotion();
                }
                else if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy)){mode[0]=7;cancelDetector(detector,e);}
            }
            if(mode[0]==5&&action==MotionEvent.ACTION_MOVE&&dy>dp(40)&&dy>Math.abs(dx)){lockHold();mode[0]=10;cancelDetector(detector,e);}
            if(mode[0]==6&&action==MotionEvent.ACTION_MOVE)dragPlayer(dy);
            else if(viewportDrag[0]&&(mode[0]==8||mode[0]==9)&&action==MotionEvent.ACTION_MOVE)dragPortraitViewport(portraitStart[0],dy*portraitDragSign[0]);
            else if((mode[0]==8||mode[0]==9)&&action==MotionEvent.ACTION_MOVE)dragFullscreen(mode[0],dy,fullscreenBase[0]);
            scale.onTouchEvent(e);
            if(mode[0]==0||mode[0]==5)detector.onTouchEvent(e);
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                boolean up=action==MotionEvent.ACTION_UP;finger.finish(e,v,up);
                if(mode[0]==6){if(up)dragPlayer(dy);settleMinimize(up&&dy>dp(55),finger.y);}
                else if(viewportDrag[0]&&(mode[0]==8||mode[0]==9)){
                    if(up)dragPortraitViewport(portraitStart[0],dy*portraitDragSign[0]);
                    boolean full=up?GesturePolicy.portraitFullscreenCommit(portraitSpringFull,portraitStart[0],resizeLogicalHeight,finger.y*portraitDragSign[0],dp(55)):portraitSpringFull;
                    resetPortraitDrag();settlePortraitViewport(full,portraitCompact,finger.y*portraitDragSign[0]);
                }else if(mode[0]==8||mode[0]==9){
                    if(up&&GesturePolicy.commitFullscreen(mode[0],dy,dp(55))){
                        final int token=miniMotionGeneration;
                        rotateScreen();ui.postDelayed(()->{if(!closed&&token==miniMotionGeneration)cancelFullscreenDrag(0);},600);
                    }else cancelFullscreenDrag(finger.y);
                }else if(resumeDrag[0])settleMinimize(false,0);
                else if(interrupted[0])resumeCommittedMiniPose();
                resumeDrag[0]=interrupted[0]=false;
                if(!holdLocked||action==MotionEvent.ACTION_CANCEL)endHold();
                if(mode[0]==4){ui.removeCallbacks(clearGesture);ui.postDelayed(clearGesture,700);}
                mode[0]=0;
            }
            return true;
        });
    }
    private static void cancelDetector(GestureDetector detector,MotionEvent e){
        MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);detector.onTouchEvent(cancel);cancel.recycle();
    }
    private android.graphics.RectF dragStart,dragEnd;
    private float dragFraction,dragBaseFraction;
    private final NativeMotion.Spring minimizeSettle=new NativeMotion.Spring(),miniTransition=new NativeMotion.Spring(),fullscreenSpring=new NativeMotion.Spring(),panelSpring=new NativeMotion.Spring();
    private final NativeMotion.Spring floatingDockX=new NativeMotion.Spring(),floatingDockY=new NativeMotion.Spring();
    private boolean portraitResizing,miniTransitionPending,miniMotionPaused,pausedFullscreenMotion,panelMotionPaused;
    private void beginPlayerDrag(){
        android.graphics.RectF previous=miniBounds();cancelMiniMotion();
        if(shell==null||pipChromeHidden()||(playerInitialized&&(immersive()&&!portraitVideoFullscreen())))return;
        dragStart=previous;if(dragStart==null)return;
        int w=shell.getWidth(),h=shell.getHeight(),nav=browse.navHeight();
        dragEnd=mini?new android.graphics.RectF(0,0,w,playerInitialized?inlineVideoHeight(w,h):w*9/16):
            floatingMini()?floatingBounds(w,h):new android.graphics.RectF(dp(4),h-nav-dp(86),dp(130),h-nav-dp(22));
        if(!mini){suppressInlineRail(true);browse.view.setVisibility(View.VISIBLE);shell.setBackgroundColor(Color.TRANSPARENT);videoRoot.bringToFront();}
    }
    private void dragPlayer(float dy){
        if(dragStart==null||dragEnd==null)return;
        float travel=dragTravel();
        drawPlayerDrag(GesturePolicy.elastic(dragBaseFraction+(mini?-dy:dy)/travel,Math.min(0,dragBaseFraction),Math.max(1,dragBaseFraction),.14f));
    }
    private float dragTravel(){return dragStart==null||dragEnd==null?dp(100):Math.max(dp(100),Math.abs(dragEnd.top-dragStart.top));}
    private void drawPlayerDrag(float t){
        if(dragStart==null||dragEnd==null)return;
        t=Math.max(-.14f,Math.min(1.14f,t));dragFraction=t;
        float left=GesturePolicy.lerp(dragStart.left,dragEnd.left,t),top=GesturePolicy.lerp(dragStart.top,dragEnd.top,t);
        float width=Math.max(1,GesturePolicy.lerp(dragStart.width(),dragEnd.width(),t)),height=Math.max(1,GesturePolicy.lerp(dragStart.height(),dragEnd.height(),t));
        videoRoot.setPivotX(0);videoRoot.setPivotY(0);
        videoRoot.setTranslationX(left-videoRoot.getLeft());videoRoot.setTranslationY(top-videoRoot.getTop());
        videoRoot.setScaleX(width/videoRoot.getWidth());videoRoot.setScaleY(height/videoRoot.getHeight());
        float alpha=1-GesturePolicy.unit(t);
        if(mini){for(View view:miniMotionViews())if(view!=null&&view!=videoRoot)view.setAlpha(alpha);}
        else if(transcript!=null){transcript.setTranslationY(GesturePolicy.tabOffset(top,height,transcript.getTop()));transcript.setAlpha(alpha);}
    }
    private void settleMinimize(boolean commit,float vy){
        miniMotionPaused=pausedFullscreenMotion=false;
        if(dragStart==null||mini||!NativeMotion.enabled()){
            if(commit)setMini(true);else abortPlayerDrag(0);return;
        }
        final int token=miniMotionGeneration;
        float velocity=Math.max(-8,Math.min(8,vy/dragTravel()));
        minimizeSettle.start(dragFraction,commit?1:0,velocity,.002f,t->{if(token==miniMotionGeneration)drawPlayerDrag(t);},()->{
            if(token!=miniMotionGeneration)return;
            if(closed||pipChromeHidden()){cancelMiniMotion();return;}
            if(commit)setMini(true);else resumeCommittedMiniPose();
        });
    }
    private void abortPlayerDrag(float vy){
        if(dragStart==null)return;
        if(!mini&&NativeMotion.enabled()){settleMinimize(false,vy);return;}
        android.graphics.RectF previous=miniBounds();cancelMiniMotion();layoutPresentation();animateMini(previous,Float.NaN,0,vy);
    }
    // Preview on the existing video view only. Android orientation changes once, on commit.
    private void dragFullscreen(int direction,float dy,float baseScale){
        if(!playerInitialized||mini||pipChromeHidden()||!NativeMotion.enabled()||videoRoot.getHeight()==0)return;
        suppressInlineRail(true);
        float travel=Math.max(dp(100),videoRoot.getHeight()),step=direction==8?.18f:-.28f;
        float base=baseScale/step;
        float progress=GesturePolicy.elastic(base+(direction==8?-dy:dy)/travel,Math.min(0,base),Math.max(1,base),.14f);
        videoRoot.setPivotX(videoRoot.getWidth()/2f);videoRoot.setPivotY(videoRoot.getHeight()/2f);
        float scale=1+step*progress;
        videoRoot.setScaleX(scale);videoRoot.setScaleY(scale);
        videoRoot.setTranslationY(direction==8?-progress*videoRoot.getHeight()*.20f:progress*videoRoot.getHeight()*.40f);
    }
    private void cancelFullscreenDrag(float vy){
        miniMotionPaused=pausedFullscreenMotion=false;
        if(videoRoot==null)return;
        if(!NativeMotion.enabled()){NativeMotion.reset(videoRoot);suppressInlineRail(false);return;}
        final int token=miniMotionGeneration;
        float tx=videoRoot.getTranslationX(),ty=videoRoot.getTranslationY(),sx=videoRoot.getScaleX(),sy=videoRoot.getScaleY();
        if(Math.abs(tx)<.5f&&Math.abs(ty)<.5f&&Math.abs(sx-1)<.002f&&Math.abs(sy-1)<.002f){drawPose(videoRoot,tx,ty,sx,sy,1);suppressInlineRail(false);return;}
        fullscreenSpring.start(0,1,GesturePolicy.springVelocity(0,vy,-tx,-ty),.002f,t->{
            if(token==miniMotionGeneration)drawPose(videoRoot,tx,ty,sx,sy,t);
        },()->{if(token==miniMotionGeneration)suppressInlineRail(false);});
    }
    private void drawPose(View target,float tx,float ty,float sx,float sy,float t){
        target.setTranslationX(GesturePolicy.lerp(tx,0,t));target.setTranslationY(GesturePolicy.lerp(ty,0,t));
        target.setScaleX(Math.max(.05f,GesturePolicy.lerp(sx,1,t)));target.setScaleY(Math.max(.05f,GesturePolicy.lerp(sy,1,t)));
    }
    private void previewSeek(int p){
        seek.setProgress(p);time.setText(stamp(media.duration()*p/(double)seek.getMax())+" / "+stamp(media.duration()));
    }
    private void cancelSeekGesture(){
        if(!seekDrag.active())return;
        seekDrag.cancel();dragging=false;
        if(seek.getParent()!=null)seek.getParent().requestDisallowInterceptTouchEvent(false);
        restoreSeekPreview();
    }
    private void restoreSeekPreview(){
        previewSeek((int)Math.max(0,Math.min(seek.getMax(),seek.getMax()*session.position()/Math.max(1,media.duration()))));
    }
    private void installPreciseSeek(SeekBar bar){
        bar.setOnTouchListener((v,e)->{
            int action=e.getActionMasked();
            if(!bar.isEnabled()||closed||mini||pipChromeHidden()){
                cancelSeekGesture();return true;
            }
            if(action==MotionEvent.ACTION_DOWN){
                cancelSeekGesture();
                int width=bar.getWidth()-bar.getPaddingLeft()-bar.getPaddingRight();
                if(width<=0)return true;
                dragging=true;bar.getParent().requestDisallowInterceptTouchEvent(true);
                showControls(true);
                previewSeek(seekDrag.begin(e.getRawX(),e.getRawY(),bar.getProgress(),width,bar.getMax(),ViewConfiguration.get(host).getScaledTouchSlop()));
            }else if(action==MotionEvent.ACTION_MOVE&&seekDrag.active()){
                previewSeek(seekDrag.move(e.getRawX(),e.getRawY(),dp(30)));
            }else if(action==MotionEvent.ACTION_UP){
                Integer target=seekDrag.finish(e.getRawX(),e.getRawY(),dp(30));
                dragging=false;bar.getParent().requestDisallowInterceptTouchEvent(false);
                if(target!=null){previewSeek(target);seekAbsolute(media.duration()*target/(double)bar.getMax());}else restoreSeekPreview();
                showControls(true);
            }else if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                cancelSeekGesture();showControls(true);
            }
            return true;
        });
    }
    private void rotateScreen(){
        if(media.portraitVideo()&&!fullscreenPanel&&sheetMode==SheetMode.NONE&&!contentExpanded&&contentDragTop<0&&
            host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT&&(portraitVideoFullscreen()||!immersive()&&preferPortraitFullscreen)){
            settlePortraitViewport(!portraitVideoFullscreen(),portraitCompact,0);return;
        }
        if(immersive()){exitFullscreen();return;}
        enterFullscreen(preferPortraitFullscreen);
    }
    private void enterFullscreen(boolean portrait){
        if(mini||pipChromeHidden())return;
        if(portraitSpringHeight>=0){cancelMiniMotion();resetPortraitDrag();}
        endHold();hideTranscriptInput();preferPortraitFullscreen=portrait;portraitFullscreen=portrait;
        if(sheetMode!=SheetMode.NONE)closeSheet();fullscreenPanel=false;
        host.setRequestedOrientation(portrait?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        applyOrientation();
    }
    private void exitFullscreen(){
        if(portraitSpringHeight>=0){cancelMiniMotion();resetPortraitDrag();}
        endHold();cancelSideMotion();sidePanelHidden=false;portraitFullscreen=false;fullscreenPanel=false;
        host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        applyOrientation();
    }
    private void fullscreenMenu(){
        UiDialogs.menu(host).setTitle("Toàn màn hình")
            .columns(3).setSingleChoiceItems(new String[]{"Dọc","Ngang","Xoay tự động"},host.getRequestedOrientation()==ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED?2:portraitFullscreen?0:host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE?1:-1,(d,i)->{
                d.dismiss();
                if(i<2)enterFullscreen(i==0);else{if(portraitSpringHeight>=0){cancelMiniMotion();resetPortraitDrag();}portraitFullscreen=false;host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);applyOrientation();}
            }).setNegativeButton("Đóng",null).show();
    }
    private boolean portraitVideoFullscreen(){return media.portraitVideo()&&portraitFullscreen&&host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT&&!fullscreenPanel;}
    private boolean immersive(){return !pipChromeHidden()&&!mini&&(portraitFullscreen||host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE);}
    private void applyOrientation(){
        if(shell==null||!playerInitialized)return;
        if(pipChromeHidden()){layoutMode();return;}
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(host.getWindow(),!immersive());
        androidx.core.view.WindowInsetsControllerCompat controller=androidx.core.view.WindowCompat.getInsetsController(host.getWindow(),host.getWindow().getDecorView());
        controller.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if(immersive())controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());else controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars());
        updateCaptionPosition();layoutMode();
    }
    public void onConfigurationChanged(Configuration cfg){cancelSideMotion();if(cfg.orientation!=Configuration.ORIENTATION_LANDSCAPE)sidePanelHidden=false;resetPortraitDrag();cancelSeekGesture();cancelMiniMotion();if(!playerInitialized&&openingStatus!=null){layoutOpening();return;}endHold();applyOrientation();}
    public void onWindowFocusChanged(boolean focus){if(focus&&panel!=null){if(pipExiting&&browseResumed&&!inSystemPip()){pipExiting=false;pipWasVisible=false;presentation();restoreNormalChrome();}else applyOrientation();}}
    private boolean inSystemPip(){return pipMode||host.isInPictureInPictureMode();}
    public boolean allowsDialogs(){return !closed&&!closing&&!pipChromeHidden();}
    private boolean pipChromeHidden(){return inSystemPip()||pipRequest||pipPreparing||pipExiting||audioExit;}
    private boolean autoPipArmed,pipBoundsPending;
    private android.graphics.Rect lastPipRect;
    private Boolean lastPipAuto,lastPipPlaying,lastPipActionPlaying;
    private boolean autoPipEligible(){
        return playerInitialized&&!closed&&!closing&&!pipSuspended&&!manualAudio&&foreground&&
            session!=null&&session.ready()&&!session.failed()&&preferences!=null&&
            preferences.get(PreferenceStore.AUTO_PIP)&&playbackIntent()&&pipAvailable();
    }
    // Source bounds must be available before the system's gesture animation starts.
    private void refreshPipParams(){
        if(Build.VERSION.SDK_INT<31||closed||!playerInitialized||!pipAvailable()||videoArea==null||pipChromeHidden()||pipBoundsPending)return;
        android.graphics.Rect rect=new android.graphics.Rect();
        if(!videoArea.getGlobalVisibleRect(rect)||rect.isEmpty())return;
        boolean auto=autoPipEligible()&&!pipMode&&!pipRequest;
        boolean playing=latestFrame==null?session.intent():!latestFrame.stopped;
        if(rect.equals(lastPipRect)&&Objects.equals(lastPipAuto,auto)&&Objects.equals(lastPipPlaying,playing))return;
        try{
            host.setPictureInPictureParams(pipParams(rect,auto));
            lastPipRect=rect;lastPipAuto=auto;lastPipPlaying=playing;lastPipActionPlaying=playing;autoPipArmed=auto;
        }catch(RuntimeException ignored){autoPipArmed=false;lastPipAuto=null;}
    }
    private void refreshPipActions(){
        if(closed||audioExit||!playerInitialized||!inSystemPip())return;
        boolean playing=latestFrame==null?session.intent():!latestFrame.stopped;
        if(Objects.equals(lastPipActionPlaying,playing))return;
        try{
            android.app.PictureInPictureParams.Builder b=new android.app.PictureInPictureParams.Builder();
            PictureControls.apply(b,host,id,playing);host.setPictureInPictureParams(b.build());lastPipActionPlaying=playing;
        }catch(RuntimeException ignored){lastPipActionPlaying=null;}
    }
    public void restorePipAfterLaunchFailure(){
        if(!closed&&foreground&&!manualAudio){pipSuspended=false;refreshPipParams();}
    }
    public void suspendAutoPip(){
        pipSuspended=true;autoPipArmed=false;lastPipAuto=null;
        if(Build.VERSION.SDK_INT>=31&&playerInitialized&&pipAvailable()){
            try{if(!inSystemPip())host.setPictureInPictureParams(pipParams(lastPipRect,false));}catch(RuntimeException ignored){}
        }
    }
    private void hidePipChrome(){
        cancelSeekGesture();
        if(relatedPanel!=null)relatedPanel.active(false);if(commentsPanel!=null)commentsPanel.active(false);if(transcriptSelection!=null)transcriptSelection.finish();
        host.dismissUiDialogs();
        showControls(false);
        for(View v:new View[]{caption,status,openingSpinner,gestureHint,speedHint,transcript,miniBar,miniProgress,floatControls,edgeHandle,fullscreenTitle,thinProgress}){
            if(v!=null)NativeMotion.fade(v,false,true);
        }
        browse.active(false);browse.view.setVisibility(View.INVISIBLE);
    }
    private boolean pipAvailable(){return host.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE);}
    private android.app.PictureInPictureParams pipParams(android.graphics.Rect rect,boolean auto){
        android.app.PictureInPictureParams.Builder b=new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(media.portraitVideo()?9:16,media.portraitVideo()?16:9));
        if(rect!=null&&!rect.isEmpty())b.setSourceRectHint(rect);
        if(Build.VERSION.SDK_INT>=31)b.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(true);
        PictureControls.apply(b,host,id,latestFrame==null?session.intent():!latestFrame.stopped);
        return b.build();
    }
    private void enterFloating(boolean explicit){
        if(closed||closing||session==null||session.failed()||!session.ready()||pipChromeHidden()||!pipAvailable()){
            if(explicit)Toast.makeText(host,"Cửa sổ nổi chưa khả dụng",Toast.LENGTH_SHORT).show();return;
        }
        endHold();cancelMiniMotion();android.graphics.Rect rect=new android.graphics.Rect();videoArea.getGlobalVisibleRect(rect);
        pipRequest=true;android.app.PictureInPictureParams params=pipParams(rect,false);
        presentation();hidePipChrome();
        boolean entered=false;
        try{entered=host.enterPictureInPictureMode(params);}catch(RuntimeException ignored){}
        if(!entered){pipRequest=false;pipPreparing=false;presentation();applyOrientation();showControls(true);refreshPipParams();
            if(explicit)Toast.makeText(host,"Bật quyền hình trong hình cho BiliDub trong cài đặt Android",Toast.LENGTH_LONG).show();}
    }
    private void listenInBackground(){
        if(session==null||!session.ready()||closed||closing||audioExit)return;
        session.enableBackgroundAudio();
        manualAudio=true;host.dismissUiDialogs();suspendAutoPip();
        if(inSystemPip()){
            // Finish only the pinned Activity, not the media service or its MPV/TTS.
            audioExit=true;session.retainAudioAfterPip();host.finish();
        }else host.moveTaskToBack(true);
    }
    private void startActivity(Intent intent){
        if(intent.getComponent()!=null&&host.getPackageName().equals(intent.getComponent().getPackageName()))intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        host.startActivity(intent);
    }
    public void onUserLeaveHint(){

        if(!autoPipEligible())return;
        if(Build.VERSION.SDK_INT>=31&&autoPipArmed){pipPreparing=true;presentation();hidePipChrome();}
        else enterFloating(false);
    }
    private boolean playbackIntent(){return session.intent();}
    public void onPictureInPictureModeChanged(boolean inPip,Configuration cfg){if(portraitSpringHeight>=0)cancelMiniMotion();resetPortraitDrag();
        pipMode=inPip;pipRequest=false;pipPreparing=false;lastPipAuto=null;
        if(inPip){autoPipArmed=false;pipWasVisible=true;pipExiting=false;lastPipActionPlaying=null;presentation();if(playerInitialized){hidePipChrome();layoutMode();refreshPipActions();}}
        else{
            // Dismissal can also deliver false; leave chrome hidden until an actual resume.
            pipExiting=pipWasVisible&&!browseResumed;
            presentation();restoreNormalChrome();
        }
    }
    private void restoreNormalChrome(){
        if(!playerInitialized||!browseResumed||inSystemPip()||pipExiting||audioExit)return;
        if(!pipBoundsPending){
            pipBoundsPending=true;presentation();
            videoArea.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    ViewTreeObserver tree=videoArea.getViewTreeObserver();if(tree.isAlive())tree.removeOnPreDrawListener(this);
                    pipBoundsPending=false;presentation();refreshPipParams();return true;
                }
            });
            videoArea.invalidate();
        }
        applyOrientation();openingSpinner.setVisibility(session.ready()||session.failed()?View.GONE:View.VISIBLE);
        showControls(true);if(latestFrame!=null)renderFrame(latestFrame);
        // The layout callback refreshes the destination bounds, not the tiny PiP rect.
    }
    public void onStart(){foreground=true;pipDismissed=false;presentation();}
    public void onResume(){
        if(playerInitialized)refreshQuickSettings();
        manualAudio=false;pipSuspended=false;browseResumed=true;
        if(!host.isInPictureInPictureMode()){pipWasVisible=false;pipMode=false;pipRequest=false;pipPreparing=false;pipExiting=false;}
        presentation();completeOpening();
        if(browse!=null)browse.active(!pipChromeHidden()&&mini&&!transcriptShown);
        restoreNormalChrome();
        if(playerInitialized&&!mini&&!pipChromeHidden()){if(sheetMode==SheetMode.CHANNEL&&authorPanel!=null)authorPanel.active(true);else if(!immersive()||fullscreenPanel)selectContentPage(contentPage);}

    }
    public void onPause(){
        boolean restoreDragLayout=sideDragOffset>=0||resizeHeight>=0||portraitSpringHeight>=0;cancelSideMotion();resetPortraitDrag();if(portraitSpringHeight>=0)cancelMiniMotion();if(restoreDragLayout)layoutMode();
        cancelSeekGesture();
        if(autoPipArmed&&!pipSuspended&&!inSystemPip()){pipPreparing=true;presentation();hidePipChrome();}
        if(transcriptSelection!=null)transcriptSelection.finish();if(commentsPanel!=null)commentsPanel.active(false);if(seekHintActive)hideGesture();cancelMiniMotion();
        if(speedHint!=null)speedHint.setVisibility(View.GONE);browseResumed=false;updateContentPanels();if(browse!=null)browse.active(false);saveHistory();endHold();host.stopVoicePreview();
    }
    public void onStop(){
        foreground=false;
        if(host.isInPictureInPictureMode()){pipMode=true;pipWasVisible=true;pipRequest=false;pipPreparing=false;pipExiting=false;presentation();if(playerInitialized){hidePipChrome();layoutMode();}return;}
        pipPreparing=false;pipRequest=false;pipMode=false;pipExiting=false;suspendAutoPip();
        PowerManager power=(PowerManager)host.getSystemService(android.content.Context.POWER_SERVICE);
        if(BackgroundPolicy.stopOnHidden(pipWasVisible,power==null||power.isInteractive(),audioExit)){
            pipDismissed=true;presentation();returnHome();
        }else presentation();
    }
    private void playerSettings(){
        ui.removeCallbacks(autoHide);playbackMenu();
    }
    private void playbackMenu(){
        String speedText=java.math.BigDecimal.valueOf(session.speed()).stripTrailingZeros().toPlainString()+"×";
        Context c=UiStyle.material(host);LinearLayout box=SettingsUi.column(c);SettingsUi.contentPadding(box,0);
        ScrollView scroll=new ScrollView(c);scroll.addView(box);
        com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(host,"Cài đặt trình phát",scroll,null);
        SettingsUi.section(box,"Phát video");
        ArrayList<String> names=new ArrayList<>(),details=new ArrayList<>(),symbols=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
        names.add("Tốc độ");details.add(speedText);symbols.add("playback_speed");actions.add(this::speedMenu);
        if(!media.isX()&&!media.isWeb()){names.add("Chất lượng");details.add(session.selectedQuality().label());symbols.add("video_quality");actions.add(this::qualityMenu);}
        names.add("Âm lượng");details.add("Video và TTS");symbols.add("volume");actions.add(this::audioMenu);
        names.add("Cửa sổ nổi");details.add("PiP hệ thống");symbols.add("pip");actions.add(()->enterFloating(true));
        for(int i=0;i<names.size();i+=2){
            LinearLayout row=new LinearLayout(c);box.addView(row);
            for(int j=i;j<Math.min(i+2,names.size());j++){final int k=j;SettingsUi.MenuCard card=new SettingsUi.MenuCard(c,true);card.bind(names.get(j),details.get(j),symbols.get(j),false,false,()->{dialog.dismiss();actions.get(k).run();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),0,dp(4),dp(8));row.addView(card,lp);}
        }
        SettingsUi.section(box,"Giao diện");
        SettingsUi.menuCard(box,"Giao diện động","Trình phát","appearance",false,false,()->{dialog.dismiss();editPlayerUi();});
        SettingsUi.menuCard(box,"Chủ đề và icon","","icon_pack",false,false,()->{dialog.dismiss();io.nmd29.wvttsbridge.shell.UiAppearance.show(host);});
        SettingsUi.section(box,"Công cụ");
        SettingsUi.menuCard(box,"Thử lại / khôi phục","","refresh",false,false,()->{dialog.dismiss();recoveryMenu();});
        if(!media.isX()&&!media.isWeb())SettingsUi.menuCard(box,"Kiểm tra API phụ đề","","diagnostics",false,false,()->{dialog.dismiss();SubtitleApiDialog.show(host,media);});
        SettingsUi.menuCard(box,"Cài đặt chung","","settings",false,false,()->{dialog.dismiss();openGeneralSettings();});
        UiStyle.show(host,dialog);
    }
    private void recoveryMenu(){
        if(session.failed()){
            UiDialogs.menu(host).setTitle("Thử lại / khôi phục").setItems(new String[]{"Mở lại video"},(d,i)->retryWithQuality(session.qualityPreference())).setNegativeButton("Quay lại",(d,i)->playbackMenu()).show();return;
        }
        UiDialogs.menu(host).setTitle("Thử lại / khôi phục").setItems(new String[]{"Thử lại câu thoại hiện tại","Khôi phục hình ảnh"},(d,i)->{if(i==0)retryCurrent();else session.restoreVideo();}).setNegativeButton("Quay lại",(d,i)->playbackMenu()).show();
    }
    private void openGeneralSettings(){
        setMini(true);browse.select(BrowsePanel.SETTINGS);home.refresh();home.showSettings();
    }
    private void toggleCaptions(){
        preferences.edit().put(PreferenceStore.CAPTIONS,!showCaptions).apply();
        showControls(true);
    }
    private final PreferenceStore.Listener playerPrefsListener=(prefs,key)->{
        if(closed)return;
        if(PreferenceStore.FLOATING_MINI.matches(key)&&mini&&shell!=null&&!pipChromeHidden()){
            android.graphics.RectF previous=miniBounds();
            cancelMiniMotion();floatHidden=false;browse.inset(miniInset());layoutPresentation();animateMini(previous);
        }
        if(!playerInitialized||caption==null||subIcon==null)return;
        if(PreferenceStore.CAPTIONS.matches(key)){
            showCaptions=prefs.get(PreferenceStore.CAPTIONS);subIcon.crossed(!showCaptions);refreshDynamicState();
            caption.setVisibility(showCaptions&&!mini&&!pipChromeHidden()&&caption.length()>0?View.VISIBLE:View.GONE);
        }
        if(PreferenceStore.VOICE_VOLUME.matches(key))refreshDynamicState();
        if(PreferenceStore.CAPTION_SIZE.matches(key)){caption.setTextSize(prefs.get(PreferenceStore.CAPTION_SIZE));updateCaptionPosition();}
        if(PreferenceStore.CAPTION_OFFSET.matches(key))updateCaptionPosition();
    };
    private void qualityMenu(){
        if(!session.failed()&&(session.changingQuality()||session.qualityRequest())){Toast.makeText(host,"Đang đổi chất lượng…",Toast.LENGTH_SHORT).show();return;}
        java.util.TreeMap<Integer,String> choices=new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        for(PlayerSessionPort.Quality q:session.qualityChoices())choices.put(q.qn,q.label()+(q.codec.isEmpty()?"":" · "+codecLabel(q)));
        if(session.ready()&&!choices.containsKey(session.selectedQuality().qn))choices.put(session.selectedQuality().qn,session.selectedQuality().label()+" · đang phát");
        java.util.List<Integer> available=new java.util.ArrayList<>(choices.keySet());
        String[] items=new String[available.size()+1];
        items[0]="Tự động · tốt nhất theo tài khoản";
        int checked=session.qualityPreference()==PlayerSessionPort.AUTO?0:-1;
        for(int i=0;i<available.size();i++){
            int qn=available.get(i);items[i+1]=choices.get(qn);
            if(session.qualityPreference()!=PlayerSessionPort.AUTO&&session.selectedQuality().qn==qn)checked=i+1;
        }
        ui.removeCallbacks(autoHide);
        UiDialogs.menu(host).setTitle("Chất lượng video").setSingleChoiceItems(items,checked,(d,i)->{
            d.dismiss();int pref=i==0?PlayerSessionPort.AUTO:available.get(i-1);requestQuality(pref);
        }).refreshAction(session.failed()?"Thử lại":"Làm mới danh sách",(d,i)->refreshQualityMenu()).setNegativeButton("Đóng",null).setOnDismissListener(d->showControls(true)).show();
    }
    private String codecLabel(PlayerSessionPort.Quality q){
        String c=q.codec;return c.startsWith("avc")?"H.264":c.startsWith("hev")||c.startsWith("hvc")?"HEVC":c.startsWith("av01")?"AV1":c;
    }
    private void updateStatus(String label,String retry,String error){
        boolean loading=label.startsWith("Đang ");String text=loading?"":label;
        String subStatus=controlsVisible?media.subtitleLabel():"";
        // CC availability belongs to the source controls and transcript, not over the video.
        if(subStatus.startsWith("Đang ")||subStatus.startsWith("ASR · Đang ")||
            subStatus.equals("Không có phụ đề")||subStatus.equals("Chưa xác minh CC")||
            subStatus.equals("Chưa xác minh CC · ASR chưa bật"))subStatus="";
        if(!subStatus.isEmpty())text+=(text.isEmpty()?"":" · ")+subStatus;
        if(retry.startsWith("Đang"))status.setContentDescription(retry);
        if(controlsVisible&&!error.isEmpty())text+=(text.isEmpty()?"":"\n")+BridgeLog.shortError(error);
        if(mini||pipChromeHidden())return;
        openingSpinner.setVisibility(loading||!session.ready()&&!session.failed()?View.VISIBLE:View.GONE);openingSpinner.setContentDescription(label);
        if(!text.contentEquals(status.getText()))status.setText(text);int vis=text.isEmpty()?View.GONE:View.VISIBLE;if(status.getVisibility()!=vis)status.setVisibility(vis);
    }
    private String rateText(){
        double rate=session.speed();
        if(Double.compare(rate,displayedRate)!=0){
            displayedRateText=java.math.BigDecimal.valueOf(rate).stripTrailingZeros().toPlainString()+"×";
            displayedRate=rate;
        }
        return displayedRateText;
    }
    private void speedMenu(){
        String[] names={"0.5×","0.75×","1× · Bình thường","1.25×","1.5×","1.75×","2×"};
        double[] values={.5,.75,1,1.25,1.5,1.75,2};int checked=-1;for(int i=0;i<values.length;i++)if(Math.abs(session.speed()-values[i])<.01)checked=i;
        ui.removeCallbacks(autoHide);UiDialogs.menu(host).setTitle("Tốc độ phát").columns(4).setSingleChoiceItems(names,checked,(d,i)->{session.speed(values[i]);rateLabel.setValue(rateText());d.dismiss();}).setOnDismissListener(d->showControls(true)).show();
    }
    private void audioMenu(){
        Context context=UiStyle.material(host);LinearLayout box=new LinearLayout(context);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(20),dp(8),dp(20),0);
        settingSlider(box,"Âm video gốc",PreferenceStore.ORIGINAL_VOLUME,0,100,v->{});
        settingSlider(box,"Giọng đọc",PreferenceStore.VOICE_VOLUME,0,100,v->{});
        SettingsUi.section(box,"Bộ máy TTS");
        final SettingsUi.MenuCard[] voice=new SettingsUi.MenuCard[1];
        Runnable pickVoice=new Runnable(){public void run(){TtsChoices.voices(host,()->{refreshQuickSettings();voice[0].bind("Giọng đọc",TtsChoices.voiceLabel(host),"tts",false,false,this);});}};
        TtsChoices.engineControls(host,box,()->{refreshQuickSettings();if(voice[0]!=null)voice[0].bind("Giọng đọc",TtsChoices.voiceLabel(host),"tts",false,false,pickVoice);});
        voice[0]=SettingsUi.menuCard(box,"Giọng đọc",TtsChoices.voiceLabel(host),"tts",false,false,pickVoice);
        ScrollView scroll=new ScrollView(context);scroll.addView(box);
        ui.removeCallbacks(autoHide);com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(host,"TTS và âm lượng",scroll,null);dialog.setOnDismissListener(d->showControls(true));
        UiStyle.show(host,dialog);

    }
    private void settingSlider(LinearLayout box,String label,PreferenceStore.Key<Integer> key,int min,int max,java.util.function.IntConsumer change){
        PreferenceStore prefs=new AndroidPreferenceStore(host);
        int value=prefs.get(key);TextView t=UiStyle.textView(host);t.setTextColor(UiStyle.text(host));t.setText(label+" · "+value+"%");box.addView(t);com.google.android.material.slider.Slider b=UiStyle.slider(box.getContext(),min,max,value);box.addView(b);
        b.addOnChangeListener((x,p,user)->{if(!user)return;int v=Math.round(p);t.setText(label+" · "+v+"%");prefs.edit().put(key,v).apply();change.accept(v);});
    }

    private void retryCurrent(){
        if(!media.hasSubtitles()){Toast.makeText(host,media.subtitlePending()?media.subtitleLabel():"Video không có phụ đề để thử lại",Toast.LENGTH_SHORT).show();return;}
        if(!session.ready()||!session.retryCurrent()){Toast.makeText(host,"Chưa có câu thoại gần vị trí đang xem",Toast.LENGTH_SHORT).show();return;}
        showControls(true);retryShown="";Toast.makeText(host,"Đang tạo lại dịch và giọng đọc · giữ nguyên vị trí",Toast.LENGTH_SHORT).show();
    }
    private void openOther(VideoOpenRequest request){
        try{mediaOpen.validate(request.raw);}catch(Exception e){Toast.makeText(host,e.getMessage(),Toast.LENGTH_LONG).show();return;}
        if(request.same(media.videoId(),media.aid())){if(request.seekCurrent())seekAbsolute(request.at);if(sheetMode!=SheetMode.NONE)closeSheet();setMini(false);return;}
        saveHistory();
        host.openLink(request);
    }
    private View.OnTouchListener miniTouch(){
        return new View.OnTouchListener(){float x,y;boolean tracking,expanding,interrupted;int dismissAxis;
            final float[] startX=new float[3],startY=new float[3];
            final View.OnTouchListener floating=floatingTouch();
            final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
            public boolean onTouch(View v,MotionEvent e){
            if(!mini){finger.cancel();tracking=false;return false;}
            if(floatingMini()){finger.cancel();return floating.onTouch(v,e);}int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                interrupted=pauseMiniMotionForTouch();finger.begin(e);
                x=e.getRawX();y=e.getRawY();
                View[] views=miniMotionViews();
                for(int i=0;i<views.length;i++){startX[i]=views[i]==null?0:views[i].getTranslationX();startY[i]=views[i]==null?0:views[i].getTranslationY();}
                tracking=true;expanding=false;dismissAxis=0;return true;
            }
            float dx=e.getRawX()-x,dy=e.getRawY()-y;
            if(action==MotionEvent.ACTION_MOVE&&tracking){
                finger.sample(e);
                if(!expanding&&dismissAxis==0){
                    if(dy<-dp(8)&&Math.abs(dy)>Math.abs(dx)*1.4f){expanding=true;beginPlayerDrag();}
                    else dismissAxis=GesturePolicy.miniDismissAxis(dx,dy,dp(8));
                }
                if(expanding)dragPlayer(dy);else if(dismissAxis!=0)dragMiniDismiss(dismissAxis,dx,dy,startX,startY);return true;
            }
            if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                finger.cancel();tracking=false;if(expanding)abortPlayerDrag(0);else if(dismissAxis!=0||interrupted)settleMiniDismiss(false,dismissAxis,dx,0,0);
                expanding=interrupted=false;dismissAxis=0;return true;
            }
            if(action==MotionEvent.ACTION_UP&&tracking){tracking=false;finger.finish(e,v,true);
                if(expanding){dragPlayer(dy);if(dy<-dp(55))setMini(false,finger.x,finger.y);else abortPlayerDrag(finger.y);}
                else if(dismissAxis!=0){dragMiniDismiss(dismissAxis,dx,dy,startX,startY);settleMiniDismiss(GesturePolicy.dismissMini(dx,dy,dp(45))&&GesturePolicy.miniDismissAxis(dx,dy,dp(8))==dismissAxis,dismissAxis,dx,finger.x,finger.y);}
                else if(GesturePolicy.dismissMini(dx,dy,dp(45)))returnHome();
                else if(Math.abs(dx)<dp(12)&&Math.abs(dy)<dp(12))setMini(false,finger.x,finger.y);
                else if(interrupted)resumeCommittedMiniPose();
                expanding=interrupted=false;dismissAxis=0;return true;
            }
            return true;
        }};
    }
    private android.graphics.RectF floatingBounds(int w,int h){
        int base=Math.max(dp(96),Math.min(dp(220),w*48/100));
        int width=FloatingMiniPolicy.scaledWidth(base,miniScale,w-dp(12),h-browse.navHeight()-dp(8),portraitMini());
        int height=Math.max(1,width*9/16);
        if(portraitMini()){int tmp=width;width=height;height=tmp;}
        width=Math.min(w,width);height=Math.min(Math.max(1,h-browse.navHeight()),height);
        float top=floatY*Math.max(0,h-browse.navHeight()-height-dp(8));
        float left=floatHidden?(floatRight?w:-width):(floatRight?w-width-dp(6):dp(6));
        return new android.graphics.RectF(left,top,left+width,top+height);
    }
    private FrameLayout.LayoutParams miniVideoParams(int w,int h){
        if(floatingMini()){
            android.graphics.RectF f=floatingBounds(w,h);
            FrameLayout.LayoutParams vp=new FrameLayout.LayoutParams((int)f.width(),(int)f.height(),Gravity.TOP|Gravity.LEFT);
            vp.leftMargin=(int)f.left;vp.topMargin=(int)f.top;return vp;
        }
        FrameLayout.LayoutParams vp=new FrameLayout.LayoutParams(dp(126),dp(64),Gravity.BOTTOM|Gravity.LEFT);
        vp.leftMargin=dp(4);vp.bottomMargin=dp(22)+browse.navHeight();return vp;
    }
    private void layoutEdgeHandle(int w,int h,android.graphics.RectF f){
        if(!floatHidden)return;
        FrameLayout.LayoutParams grip=new FrameLayout.LayoutParams(dp(24),dp(64),Gravity.TOP|Gravity.LEFT);
        grip.leftMargin=floatRight?w-dp(24):0;grip.topMargin=(int)Math.max(0,Math.min(h-browse.navHeight()-dp(64),f.centerY()-dp(32)));
        setFrameBounds(edgeHandle,grip);((TextView)edgeHandle).setText(floatRight?"‹":"›");bringFrontIfNeeded(edgeHandle);
    }
    private View[] miniMotionViews(){
        if(playerInitialized)return new View[]{videoRoot,miniBar,miniProgress};
        return floatingMini()?new View[]{videoRoot,null,null}:new View[]{videoRoot,openingStatus,openingClose};
    }
    private void showFloating(){
        if(!mini||!floatHidden)return;
        android.graphics.RectF previous=miniBounds();cancelMiniMotion();floatHidden=false;layoutPresentation();animateMini(previous);
    }
    private View.OnTouchListener floatingTouch(){return new View.OnTouchListener(){
        float x,y,left,top,initialScale;boolean tracking,moved,pinching;
        final ScaleGestureDetector pinch=new ScaleGestureDetector(host,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){
                if(!pinching||!tracking||!mini||pipChromeHidden())return false;
                miniScale=FloatingMiniPolicy.clamp(miniScale*detector.getScaleFactor(),.75f,2f);
                android.graphics.RectF bounds=floatingBounds(shell.getWidth(),shell.getHeight());
                FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams((int)bounds.width(),(int)bounds.height(),Gravity.TOP|Gravity.LEFT);
                lp.leftMargin=(int)bounds.left;lp.topMargin=(int)bounds.top;setFrameBounds(videoRoot,lp);
                return true;
            }
        });
        {pinch.setQuickScaleEnabled(false);pinch.setStylusScaleEnabled(false);}
        final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
        void move(float dx,float dy){
            float width=videoRoot.getWidth(),screen=shell.getWidth();
            videoRoot.setTranslationX(GesturePolicy.elastic(left+dx,Math.min(-width,left),Math.max(screen,left),dp(48))-videoRoot.getLeft());
            // Follow the finger past the dock; only the original window-edge threshold closes playback.
            videoRoot.setTranslationY(GesturePolicy.elastic(top+dy,Math.min(0,top),Math.max(shell.getHeight(),top),dp(48))-videoRoot.getTop());
        }
        public boolean onTouch(View v,MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){pauseMiniMotionForTouch();finger.cancel();if(floatHidden)return false;finger.begin(e);pinching=false;initialScale=miniScale;pinch.onTouchEvent(e);tracking=true;moved=false;x=e.getRawX();y=e.getRawY();left=videoRoot.getX();top=videoRoot.getY();return true;}
            if(!tracking)return true;
            if(action==MotionEvent.ACTION_POINTER_DOWN&&!pinching){
                pinching=true;cancelMiniMotion();finger.cancel();
            }
            pinch.onTouchEvent(e);
            if(pinching){
                if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){
                    if(action==MotionEvent.ACTION_CANCEL)miniScale=initialScale;
                    tracking=false;pinching=false;layoutPresentation();
                }
                return true;
            }
            float dx=e.getRawX()-x,dy=e.getRawY()-y;
            if(action==MotionEvent.ACTION_MOVE){finger.sample(e);
                if(Math.abs(dx)>dp(6)||Math.abs(dy)>dp(6))moved=true;
                if(moved)move(dx,dy);
                return true;
            }
            if(action==MotionEvent.ACTION_UP){
                tracking=false;
                finger.finish(e,v,true);float vx=finger.x,vy=finger.y;
                if(!moved){setMini(false,vx,vy);return true;}
                move(dx,dy);
                if(FloatingMiniPolicy.dismissDown(dx,dy,videoRoot.getY(),videoRoot.getHeight(),shell.getHeight(),dp(6))){
                    settleMiniDismiss(true,2,0,vx,vy);return true;
                }
                android.graphics.RectF previous=miniBounds();
                float nextX=FloatingMiniPolicy.clamp(left+dx,-videoRoot.getWidth(),shell.getWidth());
                floatHidden=FloatingMiniPolicy.hide(nextX,videoRoot.getWidth(),shell.getWidth());
                floatRight=FloatingMiniPolicy.flingRight(nextX,videoRoot.getWidth(),shell.getWidth(),floatHidden?0:vx);
                floatY=FloatingMiniPolicy.flingFraction(top+dy,shell.getHeight()-browse.navHeight()-videoRoot.getHeight()-dp(8),vy);
                cancelMiniMotion();layoutPresentation();animateMini(previous,Float.NaN,vx,vy);return true;
            }
            if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                tracking=false;finger.cancel();android.graphics.RectF previous=miniBounds();cancelMiniMotion();layoutPresentation();animateMini(previous);
            }
            return true;
        }
    };}
    private void dragMiniDismiss(int axis,float dx,float dy,float[] startX,float[] startY){
        if(!NativeMotion.enabled()||pipChromeHidden())return;
        float baseX=startX[0],baseY=startY[0];
        float x=GesturePolicy.elastic(baseX+(axis==1?dx:0),Math.min(-shell.getWidth(),baseX),Math.max(shell.getWidth(),baseX),dp(48));
        float y=GesturePolicy.elastic(baseY+(axis==2?dy:0),Math.min(0,baseY),Math.max(dp(88)+browse.navHeight(),baseY),dp(48));
        View[] views=miniMotionViews();
        for(int i=0;i<views.length;i++)if(views[i]!=null){views[i].setTranslationX(startX[i]+x-baseX);views[i].setTranslationY(startY[i]+y-baseY);}
    }
    private void settleMiniDismiss(boolean commit,int axis,float dx,float vx,float vy){
        miniMotionPaused=pausedFullscreenMotion=false;
        if(pipChromeHidden()||!NativeMotion.enabled()||videoRoot==null){cancelMiniMotion();if(commit&&!pipChromeHidden())returnHome();return;}
        float x=commit&&axis==1?(dx<0?-shell.getWidth():shell.getWidth()):0;
        float y=commit&&axis==2?(floatingMini()?shell.getHeight()-videoRoot.getTop():dp(88)+browse.navHeight()):0;
        final int token=++miniMotionGeneration;
        final View[] views=miniMotionViews();
        final float[][] from=new float[views.length][4];
        for(int i=0;i<views.length;i++)if(views[i]!=null){View v=views[i];from[i][0]=v.getTranslationX();from[i][1]=v.getTranslationY();from[i][2]=v.getScaleX();from[i][3]=v.getScaleY();}
        final float videoX=floatingMini()?from[0][0]:x;
        miniTransition.start(0,1,GesturePolicy.springVelocity(vx,vy,videoX-from[0][0],y-from[0][1]),.002f,t->{
            if(token!=miniMotionGeneration)return;
            t=Math.max(-.14f,Math.min(1.14f,t));
            for(int i=0;i<views.length;i++)if(views[i]!=null){
                View v=views[i];v.setTranslationX(GesturePolicy.lerp(from[i][0],i==0?videoX:x,t));v.setTranslationY(GesturePolicy.lerp(from[i][1],y,t));
                v.setScaleX(Math.max(.05f,GesturePolicy.lerp(from[i][2],1,t)));v.setScaleY(Math.max(.05f,GesturePolicy.lerp(from[i][3],1,t)));
                v.setAlpha(1);
            }
        },()->{
            if(token==miniMotionGeneration&&!closed&&!pipChromeHidden()&&mini){
                if(commit)returnHome();else{cancelMiniMotion();layoutPresentation();}
            }
        });
    }
    private void makeEdgeHandle(){
        TextView handle=UiStyle.textView(host);handle.setTextSize(24);handle.setTextColor(Color.WHITE);handle.setGravity(Gravity.CENTER);handle.setBackground(shape(0xdd263238,8));handle.setContentDescription("Hiện trình thu nhỏ");handle.setOnClickListener(v->showFloating());edgeHandle=handle;shell.addView(handle,new FrameLayout.LayoutParams(dp(24),dp(64),Gravity.TOP));handle.setVisibility(View.GONE);
    }
    private void makeSecondaryViews(){
        browse.view.setBackgroundColor(UiStyle.bg(host));
        FrameLayout buttons=new FrameLayout(host);floatControls=buttons;
        floatPlay=miniIcon(PlayerIconButton.PLAY,"Phát hoặc tạm dừng",this::togglePlayback);floatPlay.setBackground(shape(0x99000000,8));
        buttons.addView(floatPlay,new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.TOP|Gravity.LEFT));
        PlayerIconButton floatingClose=miniIcon(PlayerIconButton.CLOSE,"Đóng video",this::returnHome);floatingClose.setBackground(shape(0x99000000,8));buttons.addView(floatingClose,new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.TOP|Gravity.RIGHT));floatingUi.put("play",floatPlay);floatingUi.put("close",floatingClose);
        videoRoot.addView(buttons,new FrameLayout.LayoutParams(-1,dp(36),Gravity.TOP));buttons.setVisibility(View.GONE);
        makeEdgeHandle();
        miniBar=new LinearLayout(host);miniBar.setGravity(Gravity.CENTER_VERTICAL);miniBar.setPadding(dp(132),dp(0),dp(4),dp(18));miniBar.setBackgroundColor(UiStyle.bg(host));shell.addView(miniBar);
        LinearLayout meta=new LinearLayout(host);meta.setOrientation(LinearLayout.VERTICAL);miniBar.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
        miniTitle=UiStyle.textView(host);miniTitle.setText(media.title());miniTitle.setSingleLine(true);miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);miniTitle.setTextSize(14);meta.addView(miniTitle);
        miniTime=UiStyle.textView(host);miniTime.setText("0:00 / "+stamp(media.duration()));miniTime.setTextSize(12);meta.addView(miniTime);
        miniProgress=new SeekBar(host);UiStyle.tintWidget(miniProgress);miniProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff85828c));miniProgress.setMax(10000);miniProgress.setContentDescription("Tua video");miniProgress.setPadding(dp(8),0,dp(8),0);miniProgress.setBackgroundColor(UiStyle.bg(host));shell.addView(miniProgress,new FrameLayout.LayoutParams(-1,dp(22),Gravity.BOTTOM));miniProgress.setVisibility(View.GONE);
        miniProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){miniDragging=true;}
            public void onProgressChanged(SeekBar b,int p,boolean fromUser){if(fromUser)miniTime.setText(stamp(media.duration()*p/10000.0)+" / "+stamp(media.duration()));}
            public void onStopTrackingTouch(SeekBar b){boolean commit=miniDragging;miniDragging=false;if(commit&&session.ready()&&!session.failed())seekAbsolute(media.duration()*b.getProgress()/10000.0);}
        });
        miniBar.setOnTouchListener(miniTouch());
        miniTitle.setOnClickListener(v->setMini(false));miniTime.setOnClickListener(v->setMini(false));miniTitle.setOnTouchListener(miniTouch());miniTime.setOnTouchListener(miniTouch());
        miniPlay=miniIcon(PlayerIconButton.PLAY,"Phát hoặc tạm dừng",this::togglePlayback);miniPlay.setContentDescription("Phát hoặc tạm dừng");miniBar.addView(miniPlay,new LinearLayout.LayoutParams(dp(44),dp(48)));
        Button close=miniIcon(PlayerIconButton.CLOSE,"Đóng video",this::returnHome);close.setContentDescription("Đóng video");miniBar.addView(close,new LinearLayout.LayoutParams(dp(42),dp(48)));miniUi.put("play",miniPlay);miniUi.put("close",close);
        transcript=new FrameLayout(host);transcript.setBackgroundColor(UiStyle.bg(host));shell.addView(transcript);
        transcriptCounts.clear();
        LinearLayout about=new LinearLayout(host);about.setOrientation(1);about.setPadding(dp(4),0,dp(4),dp(4));
        LinearLayout details=new LinearLayout(host);details.setOrientation(1);details.setPadding(dp(2),dp(8),dp(2),dp(4));about.addView(details);
        detailTitle=UiStyle.textView(host);detailTitle.setText(media.displayTitle());detailTitle.setTextSize(17);detailTitle.setTextColor(UiStyle.text(host));detailTitle.setTypeface(null,android.graphics.Typeface.BOLD);detailTitle.setMaxLines(2);detailTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);detailTitle.setOnClickListener(v->openVideoDetails());
        FrameLayout titleRow=new FrameLayout(host);details.addView(titleRow,new LinearLayout.LayoutParams(-1,-2));titleRow.addView(detailTitle,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.START));TextActions.bind(host,detailTitle);
        titleSwitch=new PlayerIconButton(host,PlayerIconButton.TRANSLATE,"Dịch tiêu đề");titleSwitch.setTextColor(UiStyle.accent(host));titleSwitch.setBackground(new android.graphics.drawable.InsetDrawable(UiStyle.ripple(host,UiStyle.surface(host),24),dp(3)));
        titleSwitch.setOnClickListener(v->{if(translatedTitle.isEmpty()||translatedTitle.equals(media.title())){if(playerTitle!=null){originalTitle=false;playerTitle.manual();}}else originalTitle=!originalTitle;showDetailTitle();});titleRow.addView(titleSwitch,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.TOP|Gravity.END));
        translatedTitle=media.displayTitle();showDetailTitle();
        TextView info=UiStyle.textView(host);info.setTextSize(12);info.setTextColor(UiStyle.secondary(host));info.setMaxLines(2);info.setEllipsize(android.text.TextUtils.TruncateAt.END);info.setPadding(0,dp(3),0,dp(5));
        String detail=media.author().isEmpty()?"":media.author()+" · ";
        detail+=countText(media.views())+" lượt xem";if(media.published()>0)detail+=" · "+relativePublished(media.published());detail+=" · Xem thêm";
        if(media.exclusive())detail=(media.preview()?"Xem thử "+stamp(media.duration())+" / "+stamp(media.fullDuration())+" · ":"Độc quyền · ")+detail;
        info.setText(detail);info.setOnClickListener(v->openVideoDetails());details.addView(info,new LinearLayout.LayoutParams(-1,-2));
        PlayerIconButton share=miniIcon(PlayerIconButton.SHARE,"Chia sẻ video",()->host.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,media.videoId().url()),"Chia sẻ video")));share.videoChrome(false);share.setTextColor(UiStyle.text(host));share.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,12));
        if(!media.isWeb()){
            final String authorId=media.authorId();View avatar=null;
            if(!authorId.isEmpty()){
                if(media.authorAvatar().isEmpty()){
                    TextView initial=UiStyle.textView(host);initial.setText(media.author().isEmpty()?"?":media.author().substring(0,media.author().offsetByCodePoints(0,1)));initial.setGravity(Gravity.CENTER);initial.setBackground(UiStyle.rounded(host,UiStyle.surface(host),100));avatar=initial;
                }else{
                    ImageView image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.avatar(image);CoverLoader.bind(image,media.authorAvatar());avatar=image;
                }
                avatar.setContentDescription("Trang tác giả");avatar.setOnClickListener(v->openAuthor());
            }
            final SocialProvider provider=media.isX()?SocialProvider.x(host):SocialProvider.bili(host);
            social=new SocialControls(host,provider,media.postId(),authorId,null);social.compact(avatar,share,media.likes());
            HorizontalScrollView actions=new HorizontalScrollView(host);actions.setHorizontalScrollBarEnabled(false);actions.setFillViewport(true);actions.addView(social.view,new FrameLayout.LayoutParams(-2,-2));details.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        }else details.addView(share,new LinearLayout.LayoutParams(dp(44),dp(48)));
        quickActions=contentActions(false);about.addView(quickActions);
        TextView relatedLabel=UiStyle.textView(host);relatedLabel.setText("Video liên quan");relatedLabel.setTextSize(16);relatedLabel.setTypeface(null,android.graphics.Typeface.BOLD);relatedLabel.setPadding(dp(2),dp(10),0,dp(4));LinearLayout relatedHeading=new LinearLayout(host);relatedHeading.setGravity(Gravity.CENTER_VERTICAL);relatedHeading.addView(relatedLabel,new LinearLayout.LayoutParams(0,-2,1));if(!media.isWeb())about.addView(relatedHeading);
        if(media.isWeb()){TextView desc=UiStyle.textView(host);desc.setText(media.description());desc.setPadding(dp(6),dp(8),dp(6),dp(8));about.addView(desc);TextActions.bind(host,desc);}
        else {relatedPanel=new PlatformVideoPanel(host,media,about,relatedHeading,raw->openOther(VideoOpenRequest.open(raw)));relatedPanel.onNavigationChanged(this::syncAdjacentButtons);commentsPanel=new CommunityPanel(host,media);}
        boolean hasSeries=!media.series().episodes.isEmpty();
        if(hasSeries)makeSeries();
        int current=media.series().current(media.route(),media.cid());
        String seriesLabel="Tập "+(current<0?"":(current+1)+"/")+media.series().episodes.size();
        if(commentsPanel!=null)commentsPanel.setTranslationAllowed(()->session.canTranslateComments());
        transcriptBody=new LinearLayout(host);transcriptBody.setOrientation(1);transcriptBody.setPadding(dp(4),0,dp(4),dp(4));transcriptBody.setFocusableInTouchMode(true);
        search=UiStyle.input(host);UiStyle.field(search);search.setSingleLine(true);search.setTextSize(14);search.setHint("Tìm lời thoại");LinearLayout transcriptHeader=new LinearLayout(host);UiStyle.searchToggle(host,transcriptHeader,search);
        transcriptBody.addView(transcriptHeader);
        View transcriptDivider=new View(host);transcriptDivider.setBackgroundColor(UiStyle.outline(host));transcriptBody.addView(transcriptDivider,new LinearLayout.LayoutParams(-1,dp(1)));
        String[] labels={"Gốc","Dịch","Py"};
        int[] icons={PlayerIconButton.CAPTIONS,PlayerIconButton.TRANSLATE,PlayerIconButton.TEXT_EDIT};
        for(int i=0;i<labels.length;i++){
            final int k=i;PreferenceStore.Key<Boolean> key=PreferenceStore.transcriptLayer(k);
            Button toggle=k==2?new AppearanceTextButton(host,"pinyin"):new PlayerIconButton(host,icons[k],labels[k]);
            toggle.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,24));toggle.setMinWidth(0);toggle.setMinimumWidth(0);toggle.setPadding(0,0,0,0);toggle.setAllCaps(false);
            if(k==2){((AppearanceTextButton)toggle).setValue("Py");toggle.setContentDescription("Pinyin");}
            boolean supported=k!=2||Build.VERSION.SDK_INT>=29;
            transcriptLayers[k]=supported&&preferences.get(key);toggle.setEnabled(supported);
            renderLayer(toggle,k);
            toggle.setOnClickListener(v->{if(transcriptSelection!=null)transcriptSelection.finish();
                boolean on=transcriptLayers[k]=!transcriptLayers[k];preferences.edit().put(key,on).apply();
                if(k==2&&!on)pinyin.cancel();renderLayer(toggle,k);if(linesAdapter!=null)linesAdapter.notifyDataSetChanged();
            });
            if(k==0){transcriptSource=(PlayerIconButton)toggle;toggle.setOnLongClickListener(v->runUiAction("subtitleTracks"));}else if(k==1)transcriptTranslation=(PlayerIconButton)toggle;
            transcriptHeader.addView(toggle,k,new LinearLayout.LayoutParams(k==2?-2:dp(48),dp(48)));
        }
        transcriptAsr=new PlayerIconButton(host,PlayerIconButton.MIC,"ASR");transcriptAsr.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,24));
        transcriptAsr.setOnClickListener(v->runUiAction("asrToggle"));transcriptAsr.setOnLongClickListener(v->runUiAction("asrOptions"));
        transcriptAsr.setVisibility(View.GONE);transcriptHeader.addView(transcriptAsr,1,new LinearLayout.LayoutParams(dp(48),dp(48)));
        transcriptNotice=UiStyle.textView(host);transcriptNotice.setTextSize(13);transcriptBody.addView(transcriptNotice);
        transcriptNotice.setOnClickListener(v->{if(media.asrRetryable())session.retryAsr();});
        linesList=new ListView(host);linesList.setBackgroundColor(UiStyle.bg(host));linesList.setVerticalFadingEdgeEnabled(false);linesList.setOverScrollMode(View.OVER_SCROLL_NEVER);linesList.setDividerHeight(dp(1));linesAdapter=new TranscriptAdapter();linesList.setAdapter(linesAdapter);FrameLayout transcriptViewport=new FrameLayout(host);transcriptViewport.addView(linesList,new FrameLayout.LayoutParams(-1,-1));
        transcriptSync=UiStyle.primaryAction(host);transcriptSync.setText("Đồng bộ với video");transcriptSync.setAllCaps(false);transcriptSync.setTextSize(14);transcriptSync.setContentDescription("Đồng bộ với câu đang phát");transcriptSync.setOnClickListener(v->syncTranscript());transcriptSync.setVisibility(View.GONE);syncShown=false;
        FrameLayout.LayoutParams syncLp=new FrameLayout.LayoutParams(-2,dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);syncLp.bottomMargin=dp(12);transcriptViewport.addView(transcriptSync,syncLp);
        transcriptBody.addView(transcriptViewport,new LinearLayout.LayoutParams(-1,0,1));
        linesList.setNestedScrollingEnabled(true);linesList.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateSyncButton());
        linesList.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScroll(AbsListView v,int first,int count,int total){updateSyncButton();}
            public void onScrollStateChanged(AbsListView v,int state){
                if(state==SCROLL_STATE_TOUCH_SCROLL&&follow)setFollow(false);updateSyncButton();
            }
        });
        linesList.setOnItemClickListener((parent,v,i,item)->{if(i<0||i>=linesAdapter.items.size())return;PlayerSessionPort.TranscriptRow row=linesAdapter.items.get(i).row;if(row!=null)seekAbsolute(row.start);});
        View infoPage;
        if(media.isWeb()){ScrollView scroller=new ScrollView(host);scroller.addView(about);infoPage=scroller;infoContentList=scroller;}else {infoPage=relatedPanel.view;infoContentList=relatedPanel.contentList();}
        contentTabs=new PlayerContentTabs(host,new View[]{infoPage},new String[]{"Thông tin"},()->{},this::selectContentPage);
        transcript.addView(contentTabs,new FrameLayout.LayoutParams(-1,-1));
        contentTabs.fullscreenHandle(this::closeFullscreenPanel,fullscreenPanelTouch());
        stickyActions=contentActions(true);stickyActions.setBackgroundColor(UiStyle.bg(host));stickyActions.setElevation(dp(3));stickyActions.setVisibility(View.GONE);
        transcript.addView(stickyActions,new FrameLayout.LayoutParams(-1,dp(44),Gravity.TOP));
        if(relatedPanel!=null){
            View scroller=relatedPanel.contentList();
            if(scroller instanceof androidx.recyclerview.widget.RecyclerView)((androidx.recyclerview.widget.RecyclerView)scroller).addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener(){
                @Override public void onScrolled(androidx.recyclerview.widget.RecyclerView v,int dx,int dy){updateStickyActions();}
            });
        }else infoPage.setOnScrollChangeListener((v,x,y,ox,oy)->updateStickyActions());
        transcript.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateStickyActions());
        sheet=new PlayerSheetHost(host,this::closeSheet);shell.addView(sheet,new FrameLayout.LayoutParams(-1,-1));

        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){lastRevision=-2;updateTranscript();}public void afterTextChanged(android.text.Editable e){}});
        browse.view.setVisibility(View.INVISIBLE);miniBar.setVisibility(View.GONE);transcript.setVisibility(View.GONE);
    }
    private void renderLayer(Button toggle,int k){
        toggle.setTextColor(transcriptLayers[k]?UiStyle.accent(host):UiStyle.inactive(host));
        if(toggle instanceof PlayerIconButton)((PlayerIconButton)toggle).crossed(!transcriptLayers[k]);
        else toggle.setPaintFlags(transcriptLayers[k]?toggle.getPaintFlags()&~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG:toggle.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        toggle.setSelected(transcriptLayers[k]);if(toggle instanceof AppearanceTextButton)((AppearanceTextButton)toggle).refreshAppearance();
    }
    private String countText(long value){return value<0?"—":countFormatter.format(value);}
    private static String relativePublished(long seconds){
        long age=Math.max(0,System.currentTimeMillis()/1000-seconds);
        if(age<60)return "vừa xong";if(age<3600)return age/60+" phút trước";if(age<86400)return age/3600+" giờ trước";
        if(age<2592000)return age/86400+" ngày trước";if(age<31536000)return age/2592000+" tháng trước";return age/31536000+" năm trước";
    }
    private LinearLayout contentActions(boolean sticky){
        LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
        if(sticky)addContentAction(row,PlayerIconButton.UP,"Đầu trang","",true,()->openDynamicPage(PlayerContentTabs.INFO));
        if(!media.isWeb())addContentAction(row,PlayerIconButton.COMMENTS,"Bình luận",countText(media.replies()),sticky,()->openDynamicPage(PlayerContentTabs.COMMENTS));
        addContentAction(row,PlayerIconButton.TRANSCRIPT,"Chép lời",cueCountText(latestFrame),sticky,this::openTranscript);
        if(!media.series().episodes.isEmpty()){int current=media.series().current(media.route(),media.cid());addContentAction(row,PlayerIconButton.LAYOUT,"Tập",(current<0?"—":String.valueOf(current+1))+"/"+media.series().episodes.size(),sticky,()->openDynamicPage(PlayerContentTabs.SERIES));}
        return row;
    }
    private String cueCountText(PlayerSessionPort.Frame frame){
        if(frame!=null&&frame.cueCount>0)return countText(frame.cueCount);
        if(frame!=null&&frame.cueCount==0&&!media.subtitlePending()&&!media.subtitleSwitching()&&!media.asrSelected()&&media.originalSubtitleState()==2)return "0";
        return "—";
    }
    private void updateCueCount(PlayerSessionPort.Frame f){
        String value=cueCountText(f);
        if(sheet!=null&&transcriptActive())sheet.setHeading("Bản chép lời · "+value);
        for(TextView count:transcriptCounts)if(!value.contentEquals(count.getText())){count.setText(value);((View)count.getParent().getParent()).setContentDescription("Chép lời · "+value);}
    }
    private void addContentAction(LinearLayout row,int icon,String label,String count,boolean sticky,Runnable action){
        LinearLayout item=new LinearLayout(host);item.setGravity(Gravity.CENTER);item.setBackground(UiStyle.ripple(host,UiStyle.surface(host),12));
        PlayerIconButton b=new PlayerIconButton(host,icon,label);b.setTextColor(UiStyle.text(host));b.setBackgroundColor(Color.TRANSPARENT);b.setOnClickListener(v->action.run());
        item.addView(b,new LinearLayout.LayoutParams(dp(34),dp(40)));
        if(icon!=PlayerIconButton.UP){
            LinearLayout labels=new LinearLayout(host);labels.setOrientation(1);labels.setGravity(Gravity.CENTER_VERTICAL);labels.setPadding(0,0,dp(3),0);item.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView value=UiStyle.textView(host);value.setText(count);value.setTextSize(13);value.setTypeface(null,android.graphics.Typeface.BOLD);value.setTextColor(UiStyle.text(host));value.setMaxLines(1);value.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(value,new LinearLayout.LayoutParams(-1,-2));
            if(icon==PlayerIconButton.TRANSCRIPT)transcriptCounts.add(value);
            TextView name=UiStyle.textView(host);name.setText(label);name.setTextSize(11);name.setTextColor(UiStyle.secondary(host));name.setMaxLines(1);name.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(name,new LinearLayout.LayoutParams(-1,-2));name.setVisibility(sticky?View.GONE:View.VISIBLE);
        }
        item.setContentDescription(label+(count.isEmpty()?"":" · "+count));item.setOnClickListener(v->action.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(sticky?40:52),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(item,lp);
    }
    private void openVideoDetails(){
        if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0,this::openVideoDetails);return;}
        if(mini||pipChromeHidden()||sheet==null)return;
        if(sheetMode!=SheetMode.NONE)closeSheet();
        ScrollView scroll=new ScrollView(host);LinearLayout body=new LinearLayout(host);body.setOrientation(1);body.setPadding(dp(16),dp(8),dp(16),dp(24));scroll.addView(body);
        TextView fullTitle=UiStyle.textView(host);fullTitle.setText(detailTitle.getText());fullTitle.setTextSize(19);fullTitle.setTextColor(UiStyle.text(host));fullTitle.setTypeface(null,android.graphics.Typeface.BOLD);body.addView(fullTitle,new LinearLayout.LayoutParams(-1,-2));TextActions.bind(host,fullTitle);
        LinearLayout stats=new LinearLayout(host);stats.setPadding(0,dp(12),0,dp(12));body.addView(stats);
        String date=media.published()>0?new java.text.SimpleDateFormat("d/M/yyyy",Locale.ROOT).format(new Date(media.published()*1000)):"—";
        String[] data={countText(media.likes()),countText(media.views()),date};String[] labels={"Lượt thích","Lượt xem","Ngày đăng"};
        for(int i=0;i<data.length;i++){LinearLayout cell=new LinearLayout(host);cell.setOrientation(1);cell.setGravity(Gravity.CENTER);stats.addView(cell,new LinearLayout.LayoutParams(0,-2,1));TextView value=UiStyle.textView(host);value.setText(data[i]);value.setTextSize(16);value.setTypeface(null,android.graphics.Typeface.BOLD);value.setTextColor(UiStyle.text(host));cell.addView(value);TextView label=UiStyle.textView(host);label.setText(labels[i]);label.setTextSize(12);label.setTextColor(UiStyle.secondary(host));cell.addView(label);}
        String description=media.isX()?media.fullText():media.description();String full=detailTitle.getText().toString();
        if(!full.equals(media.title()))description="Bản gốc: "+media.title()+(description.isEmpty()?"":"\n\n"+description);
        if(!description.isEmpty()){TextView text=UiStyle.textView(host);text.setText(description);text.setTextColor(UiStyle.text(host));text.setTextSize(14);text.setPadding(dp(12),dp(12),dp(12),dp(12));text.setBackground(UiStyle.rounded(host,UiStyle.surface(host),12));body.addView(text,new LinearLayout.LayoutParams(-1,-2));TextActions.bind(host,text);}
        if(!media.author().isEmpty()){TextView author=infoTab(media.author()+(media.authorId().isEmpty()?"":" ›"),()->{if(!media.authorId().isEmpty())openAuthor();});author.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);body.addView(author,new LinearLayout.LayoutParams(-1,dp(48)));}
        transcriptShown=true;sheetMode=SheetMode.DETAILS;contentTabs.cancel();contentTabs.sheetOpen(true);sheet.setHeadingAction(null);sheet.show("Thông tin video",scroll);layoutMode();
    }
    private void updateStickyActions(){
        if(stickyActions==null||quickActions==null)return;
        float fraction=0;
        if(!mini&&!immersive()&&sheetMode==SheetMode.NONE&&transcript.isShown()){
            View list=relatedPanel==null?contentTabs.body:relatedPanel.contentList();int[] top=new int[2],anchor=new int[2];list.getLocationOnScreen(top);
            if(quickActions.isAttachedToWindow()){quickActions.getLocationOnScreen(anchor);fraction=Math.max(0,Math.min(1,(top[1]-anchor[1])/(float)Math.max(1,quickActions.getHeight())));}
            else if(list.canScrollVertically(-1))fraction=1;
        }
        stickyActions.setAlpha(fraction);stickyActions.setVisibility(fraction>.02f?View.VISIBLE:View.GONE);
    }
    private TextView infoTab(String text,Runnable click){
        TextView t=UiStyle.textView(host);t.setText(text);t.setTextSize(14);t.setGravity(Gravity.CENTER);t.setPadding(dp(4),0,dp(4),0);
        t.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,8));t.setOnClickListener(v->click.run());return t;
    }
    private void openAuthor(){
        if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0,this::openAuthor);return;}
        String id=media.authorId();
        if(id.isEmpty()||mini||pipChromeHidden())return;
        if(sheetMode!=SheetMode.NONE)closeSheet();
        authorPanel=new AuthorPanel(host,media.isX()?SocialProvider.x(host):SocialProvider.bili(host),id,media.author(),media.authorAvatar(),raw->openOther(VideoOpenRequest.open(raw)));
        transcriptShown=true;sheetMode=SheetMode.CHANNEL;contentTabs.cancel();contentTabs.sheetOpen(true);sheet.setHeadingAction(null);
        sheet.show("Tác giả",authorPanel.view);authorPanel.active(true);layoutMode();
    }
    private final class TranscriptAdapter extends BaseAdapter {
        java.util.List<PlayerSessionPort.TranscriptItem> items=java.util.Collections.emptyList(),actual=java.util.Collections.emptyList();
        double[] asrWindow=new double[0];int[] translatingRange=new int[0];int asrIndex=-1;
        void activity(double[] asr,int[] range){
            if(java.util.Arrays.equals(asrWindow,asr)&&java.util.Arrays.equals(translatingRange,range))return;
            asrWindow=asr;translatingRange=range;project();notifyDataSetChanged();
        }
        void project(){
            asrIndex=-1;items=actual;
            if(asrWindow.length!=2||!transcriptQuery().isEmpty())return;
            int lo=0,hi=actual.size();while(lo<hi){int mid=(lo+hi)/2;PlayerSessionPort.TranscriptRow r=actual.get(mid).row;if(r==null||r.start<asrWindow[0])lo=mid+1;else hi=mid;}
            final int insert=lo;asrIndex=insert;final double start=asrWindow[0];
            final PlayerSessionPort.TranscriptItem marker=new PlayerSessionPort.TranscriptItem(-1,new PlayerSessionPort.TranscriptRow(start,"",null,false,false,java.util.Collections.emptyList()),null);
            final java.util.List<PlayerSessionPort.TranscriptItem> source=actual;
            items=new java.util.AbstractList<PlayerSessionPort.TranscriptItem>(){public int size(){return source.size()+1;}public PlayerSessionPort.TranscriptItem get(int i){return i==insert?marker:source.get(i<insert?i:i-1);}};
        }
        int current=-1;
        public int getCount(){return items.size();}
        public Object getItem(int i){return items.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View view,android.view.ViewGroup parent){
            LinearLayout row;if(view==null){row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(7),dp(12),dp(7),dp(12));
                TextView at=UiStyle.textView(host);at.setTextSize(12);at.setTextColor(UiStyle.accent(host));at.setGravity(Gravity.CENTER_VERTICAL);at.setMinHeight(dp(30));LinearLayout timestamp=new LinearLayout(host);timestamp.setOrientation(LinearLayout.VERTICAL);timestamp.addView(at,new LinearLayout.LayoutParams(-1,-2));
                PlayerIconButton activity=new PlayerIconButton(host,PlayerIconButton.MIC,"Đang xử lý");activity.setBackgroundColor(Color.TRANSPARENT);activity.setTextColor(UiStyle.accent(host));activity.setClickable(false);activity.setFocusable(false);activity.setVisibility(View.GONE);timestamp.addView(activity,new LinearLayout.LayoutParams(dp(24),dp(24)));row.addView(timestamp,new LinearLayout.LayoutParams(dp(68),-2));
                TextView text=UiStyle.textView(host);text.setTextSize(16);text.setLineSpacing(dp(4),1f);configureTranscriptSelection(text);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            }else row=(LinearLayout)view;
            PlayerSessionPort.TranscriptItem entry=items.get(i);int index=entry.index;PlayerSessionPort.TranscriptRow item=entry.row;
            LinearLayout timeBox=(LinearLayout)row.getChildAt(0);TextView at=(TextView)timeBox.getChildAt(0),text=(TextView)row.getChildAt(1);
            PlayerIconButton indicator=(PlayerIconButton)timeBox.getChildAt(1);
            boolean asr=index<0,tr=translatingRange.length==2&&index>=translatingRange[0]&&index<translatingRange[1];
            indicator.busy(false);indicator.setVisibility(View.GONE);
            at.setText(item==null?"":stamp(item.start)+(item.failed?"\nLỗi":""));at.setOnClickListener(v->{if(item!=null)seekAbsolute(item.start);});
            if(asr&&asrWindow.length==2)at.setText(stamp(asrWindow[0])+" –\n"+stamp(asrWindow[1]));
            boolean music=item!=null&&(session!=null?session.transcriptMusic(entry):item.music||MusicCue.isMusic(item.original));StringBuilder lines=new StringBuilder();
            if(item!=null&&transcriptLayers[0])lines.append(item.original);
            int pyStart=-1,pyEnd=-1;
            if(item!=null&&transcriptLayers[2]){
                String py=pinyin.get(item.original,()->{
                    if(!closed&&transcriptActive()&&transcriptSelection==null&&!transcriptTouch&&transcriptLayers[2])notifyDataSetChanged();
                });
                if(!py.isEmpty()){if(lines.length()>0)lines.append('\n');pyStart=lines.length();lines.append(py);pyEnd=lines.length();}
            }
            int prefix=-1;
            if(item!=null&&transcriptLayers[1]&&item.text!=null){
                String shown=MusicCue.display(item.original,item.text,music);
                if(lines.length()>0)lines.append('\n');
                prefix=lines.length()+shown.length()-item.text.length();
                lines.append(shown);
            }
            if(item!=null&&prefix<0&&transcriptLayers[0]&&item.text==null)prefix=0;
            String value=asr?"Đang nhận dạng":lines.toString();android.text.SpannableString rich=new android.text.SpannableString(value);
            if(pyStart>=0&&pyEnd>pyStart){
                rich.setSpan(new android.text.style.RelativeSizeSpan(.88f),pyStart,pyEnd,33);
                rich.setSpan(new android.text.style.ForegroundColorSpan(UiStyle.accent(host)),pyStart,pyEnd,33);
            }
            java.util.List<SpeechTextRules.Mark> marks=new java.util.ArrayList<>();
            if(item!=null&&prefix>=0){
                for(SpeechTextRules.Mark m:item.marks){SpeechTextRules.Mark shifted=new SpeechTextRules.Mark(m.start+prefix,m.end+prefix,m.key,m.value,m.omission);
                    if(shifted.start>=0&&shifted.end<=rich.length()&&shifted.start<shifted.end){marks.add(shifted);rich.setSpan(new android.text.style.BackgroundColorSpan(m.omission?0x55E5AD42:0x5551C5AD),shifted.start,shifted.end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}}}
            text.setTag(marks);text.setText(rich);text.setOnClickListener(v->{if(item!=null)seekAbsolute(item.start);});text.setContentDescription(item!=null&&item.failed?value+" · Lỗi":null);
            at.setTypeface(null,index>=0&&index==current?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
            text.setAlpha(index==current?1f:.85f);
            row.setBackground(index>=0&&index==current?UiStyle.rounded(host,UiStyle.surface(host),20):null);
            return row;
        }
    }
    @SuppressWarnings("unchecked") private SpeechTextRules.Mark markAt(TextView text,int offset){
        Object tag=text.getTag();if(tag instanceof java.util.List){java.util.List<SpeechTextRules.Mark> marks=(java.util.List<SpeechTextRules.Mark>)tag;for(int i=marks.size()-1;i>=0;i--){SpeechTextRules.Mark m=marks.get(i);if(offset>=m.start&&offset<m.end)return m;}}return null;
    }
    private void configureTranscriptSelection(TextView text){
        text.setTextIsSelectable(true);
        // Selectable TextView consumes its own clicks; preserve native long press
        // selection and dispatch a short tap explicitly to the bound seek action.
        text.setOnTouchListener(new View.OnTouchListener(){
            float x,y;long down;boolean moved;
            public boolean onTouch(View view,MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){x=event.getX();y=event.getY();down=event.getEventTime();moved=false;transcriptTouch=true;}
                else if(action==MotionEvent.ACTION_MOVE){int slop=ViewConfiguration.get(host).getScaledTouchSlop();if(Math.abs(event.getX()-x)>slop||Math.abs(event.getY()-y)>slop)moved=true;}
                else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                    transcriptTouch=false;
                    if(action==MotionEvent.ACTION_UP&&!moved&&transcriptSelection==null&&event.getEventTime()-down<ViewConfiguration.getLongPressTimeout()){
                        MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);text.onTouchEvent(cancel);cancel.recycle();text.performClick();return true;
                    }
                    ui.post(()->{if(!closed)updateTranscript();});
                }
                return false;
            }
        });
        text.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback(){
            public boolean onCreateActionMode(android.view.ActionMode mode,android.view.Menu menu){
                if(!transcriptActive())return false;
                transcriptSelection=mode;updateSyncButton();if(sheet!=null)sheet.setSelectionActive(true);
                menu.add(0,101,0,"Thay thế").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);menu.add(0,102,1,"Bỏ đọc").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);menu.add(0,103,2,"Hủy quy tắc");menu.add(0,104,3,"Tra từ");return true;
            }
            public boolean onPrepareActionMode(android.view.ActionMode mode,android.view.Menu menu){return false;}
            public boolean onActionItemClicked(android.view.ActionMode mode,android.view.MenuItem item){
                int id=item.getItemId();if(id<101||id>104)return false;
                int a=Math.min(text.getSelectionStart(),text.getSelectionEnd()),b=Math.max(text.getSelectionStart(),text.getSelectionEnd());
                if(a<0||b<=a||b>text.length())return false;
                String phrase=text.getText().subSequence(a,b).toString();SpeechTextRules.Mark mark=markAt(text,a);
                String key=mark==null?SpeechTextRules.norm(phrase):mark.key;mode.finish();
                if(id==104){TextActions.lookup(host,phrase);return true;}
                if(id==102||id==103){SpeechTextOptions.editMarked(host,key,"",id==102||mark!=null&&mark.omission,id==103,mark,home::refresh);return true;}
                EditText replacement=UiStyle.input(host);replacement.setSingleLine(true);replacement.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(250)});replacement.setHint("Thay bằng…");if(mark!=null&&!mark.omission)replacement.setText(mark.value);
                androidx.appcompat.app.AlertDialog dialog=UiDialogs.alert(host).setTitle(key).setView(replacement).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
                if(UiDialogs.show(host,dialog))dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(SpeechTextOptions.editMarked(host,key,replacement.getText().toString(),false,false,mark,home::refresh))dialog.dismiss();});return true;
            }
            public void onDestroyActionMode(android.view.ActionMode mode){if(transcriptSelection==mode)transcriptSelection=null;if(sheet!=null)sheet.setSelectionActive(false);lastRevision=-2;lastActive=-2;ui.post(()->{if(!closed)updateTranscript();});}
        });
    }
    private void closeSheet(){
        sidePanelHidden=false;
        if(transcriptSelection!=null)transcriptSelection.finish();
        if(authorPanel!=null){authorPanel.close();authorPanel=null;}sheetMode=SheetMode.NONE;updateSyncButton();sheet.hide();sheet.setHeadingAction(null);contentTabs.sheetOpen(false);search.clearFocus();selectContentPage(PlayerContentTabs.INFO);
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        if(immersive()&&!mini)transcriptShown=fullscreenPanel;
        layoutMode();
    }
    private void makeSeries(){
        seriesBody=new LinearLayout(host);seriesBody.setOrientation(1);seriesBody.setPadding(dp(8),0,dp(8),0);
        Button sort=UiStyle.textAction(host);sort.setAllCaps(false);sort.setTextSize(13);sort.setOnClickListener(v->{ascending=!ascending;refreshEpisodes();});LinearLayout seriesActions=new LinearLayout(host);seriesActions.addView(sort,new LinearLayout.LayoutParams(0,dp(40),1));seriesActions.addView(io.nmd29.wvttsbridge.catalog.VideoRows.autoTranslate(host,"SERIES",()->{if(seriesTitles!=null)seriesTitles.settingsChanged();}),new LinearLayout.LayoutParams(dp(44),dp(40)));PlayerIconButton reload=new PlayerIconButton(host,PlayerIconButton.REFRESH,"Làm mới danh sách tập đã tải");reload.setBackgroundColor(Color.TRANSPARENT);reload.setTextColor(UiStyle.accent(host));reload.setOnClickListener(v->{refreshEpisodes();if(seriesTitles!=null)seriesTitles.settingsChanged();});seriesActions.addView(reload,new LinearLayout.LayoutParams(dp(44),dp(40)));seriesBody.addView(seriesActions);seriesOrder=sort;
        episodeList=new ListView(host);episodeList.setBackgroundColor(UiStyle.bg(host));episodeList.setVerticalFadingEdgeEnabled(false);episodeList.setOverScrollMode(View.OVER_SCROLL_NEVER);episodeList.setDividerHeight(dp(1));seriesBody.addView(episodeList,new LinearLayout.LayoutParams(-1,0,1));
        episodeList.setOnItemClickListener((p,v,i,id)->openEpisode(i));
        seriesTitles=new SeriesTitles(host,episodeList,episodeRows,(v,e)->{});
        episodeList.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView v,int state){if(state==SCROLL_STATE_IDLE)seriesTitles.visible();}
            public void onScroll(AbsListView v,int first,int count,int total){if(seriesActive)seriesTitles.visible();}
        });
        refreshEpisodes();
    }
    private boolean currentEpisode(SeriesInfo.Episode e){return e.route.equals(media.route())||(!media.cid().isEmpty()&&media.cid().equals(e.cid));}
    private void refreshEpisodes(){
        episodeRows.clear();episodeRows.addAll(media.series().episodes);if(!ascending)Collections.reverse(episodeRows);
        seriesOrder.setText(ascending?"Thứ tự ↑":"Thứ tự ↓");
        episodeList.setAdapter(new io.nmd29.wvttsbridge.catalog.VideoRows(host,VideoLayout.LIST,144,81,3,15,false,this::openEpisode,null){
            @Override protected boolean optionsAllowed(int i){return seriesActive&&!closed&&super.optionsAllowed(i);}
            public int size(){return episodeRows.size();}
            public Object entry(int i){return episodeRows.get(i);}
            public long stableId(int i){return episodeRows.get(i).route.hashCode();}
            public String title(int i){SeriesInfo.Episode e=episodeRows.get(i);return (currentEpisode(e)?"▶ ":"")+(seriesTitles==null?e.title:seriesTitles.display(e));}
            public String detail(int i){SeriesInfo.Episode e=episodeRows.get(i);return seriesTitles==null?e.detail():seriesTitles.detail(e);}
            protected boolean selected(int i){return currentEpisode(episodeRows.get(i));}
            protected int watchedPercent(int i){SeriesInfo.Episode ep=episodeRows.get(i);if(currentEpisode(ep))return (int)(100*session.position()/Math.max(1,media.duration()));io.nmd29.wvttsbridge.history_storage.WatchEntry w=episodeHistory.get(ep.route);return w!=null&&w.duration>0&&ep.cid.equals(w.cid)?(int)(100*w.position/w.duration):0;}
            protected void bindToggle(int i,TextView link){if(seriesTitles!=null)seriesTitles.bindAction(link,episodeRows.get(i));}
            public void cover(int i,ImageView image){String cover=episodeRows.get(i).cover;if(cover.isEmpty())cover=media.cover();if(seriesActive)CoverLoader.bind(image,cover);else CoverLoader.bindCachedBili(image,cover);}
        });
        int current=media.series().current(media.route(),media.cid());
        if(current>=0)episodeList.setSelection(ascending?current:episodeRows.size()-1-current);
        if(seriesTitles!=null)episodeList.post(seriesTitles::visible);
    }
    private void openEpisode(int i){
        if(i<0||i>=episodeRows.size())return;
        SeriesInfo.Episode e=episodeRows.get(i);if(currentEpisode(e))return;
        if(media.isWeb())WebStreamDialog.showEpisode(host,media,e,host::openLink);
        else openOther(VideoOpenRequest.open("https://www.bilibili.com"+e.route));
    }
    private void selectContentPage(int page){
        boolean leavingTranscript=contentPage==PlayerContentTabs.TRANSCRIPT&&page!=contentPage;
        if(leavingTranscript)hideTranscriptInput();
        contentPage=page;updateContentPanels();seriesActive=page==PlayerContentTabs.SERIES;
        if(page==PlayerContentTabs.TRANSCRIPT){lastActive=-2;updateTranscript();}

        if(seriesTitles!=null)seriesTitles.active(seriesActive);
        if(seriesActive&&episodeList!=null){
            final String scope=io.nmd29.wvttsbridge.history_storage.HistoryRepository.scope(host);
            new Thread(()->{Map<String,io.nmd29.wvttsbridge.history_storage.WatchEntry> saved=new HashMap<>();for(io.nmd29.wvttsbridge.history_storage.WatchEntry w:io.nmd29.wvttsbridge.history_storage.HistoryRepository.entries(host,scope))if(w.videoId!=null)saved.put(w.videoId.route(),w);ui.post(()->{if(!closed&&seriesActive&&scope.equals(io.nmd29.wvttsbridge.history_storage.HistoryRepository.scope(host))){episodeHistory=saved;((BaseAdapter)episodeList.getAdapter()).notifyDataSetChanged();}});},"series-history").start();
            int first=episodeList.getFirstVisiblePosition();
            View child=episodeList.getChildAt(0);int top=child==null?0:child.getTop();
            ((BaseAdapter)episodeList.getAdapter()).notifyDataSetChanged();
            if(child!=null)episodeList.setSelectionFromTop(first,top);
            episodeList.post(seriesTitles::visible);
        }
    }
    private boolean transcriptActive(){return !closed&&!mini&&!pipChromeHidden()&&transcriptShown&&sheetMode==SheetMode.PAGE
        &&contentPage==PlayerContentTabs.TRANSCRIPT&&(!immersive()||fullscreenPanel);}
    private void hideTranscriptInput(){
        transcriptTouch=false;if(transcriptSelection!=null)transcriptSelection.finish();
        if(search!=null&&search.hasFocus()){search.clearFocus();((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);}
    }
    private void openTranscript(){
        if(mini)return;openDynamicPage(PlayerContentTabs.TRANSCRIPT);
        lastActive=-2;updateTranscript();
    }
    private String transcriptQuery(){return search.getText().toString().trim().toLowerCase(Locale.ROOT);}
    private void updateTranscript(){
        if(!transcriptActive()||linesAdapter==null||latestFrame==null)return;
        String notice=media.subtitleLabel();
        if(media.asrProcessing()||media.subtitlePending()||notice.startsWith("Đang ")||notice.startsWith("ASR · Đang "))notice="";
        if(!notice.isEmpty()&&!media.subtitlePending()&&media.canRetryAsr())notice+=" · Chạm để thử lại ASR";
        UiStyle.status(transcriptNotice,notice);
        transcriptNotice.setVisibility(notice.isEmpty()?View.GONE:View.VISIBLE);
        int active=latestFrame.active;long rev=latestFrame.revision;
        if(transcriptSelection!=null||transcriptTouch){updateSyncButton();return;}
        linesAdapter.activity(media.asrWindow(),latestFrame.translatingRange);
        if(rev!=lastRevision&&!transcriptPending){
            transcriptPending=true;String query=transcriptQuery();
            session.transcript(query,rows->{
                transcriptPending=false;
                if(!transcriptActive()||!query.equals(transcriptQuery())||transcriptSelection!=null||transcriptTouch)return;
                linesAdapter.actual=rows;linesAdapter.project();lastRevision=rev;lastActive=-2;linesAdapter.notifyDataSetChanged();updateTranscript();linesList.post(this::updateSyncButton);
            });
        }
        if(active!=lastActive){
            linesAdapter.current=active;
            for(int i=0;i<linesList.getChildCount();i++){int row=linesList.getFirstVisiblePosition()+i;if(row>=0&&row<linesAdapter.items.size())linesList.getChildAt(i).setBackground(active>=0&&linesAdapter.items.get(row).index==active?UiStyle.rounded(host,UiStyle.surface(host),14):null);}
            if(active>=0&&follow&&transcriptQuery().isEmpty()){
                int offset=activeTranscriptOffset(); // transient ASR row is not a cue
                if(offset>=0&&offset<linesAdapter.items.size()){int middle=(linesList.getFirstVisiblePosition()+linesList.getLastVisiblePosition())/2;
                    if(offset<linesList.getFirstVisiblePosition()||offset>linesList.getLastVisiblePosition()||Math.abs(offset-middle)>1){
                        int y=Math.max(0,linesList.getHeight()/3);
                        if(NativeMotion.enabled()&&linesList.getChildCount()>0&&Math.abs(offset-middle)<24)
                            linesList.smoothScrollToPositionFromTop(offset,y,300);
                        else linesList.setSelectionFromTop(offset,y);
                    }}
            }
            lastActive=active;
        }
        updateSyncButton();
    }
    private void setMini(boolean value){setMini(value,0,0);}
    private void setMini(boolean value,float vx,float vy){resetPortraitDrag();
        if(closed||mini==value)return;
        contentExpanded=false;contentDragTop=-1;
        cancelSeekGesture();
        android.graphics.RectF previous=miniBounds();
        boolean fadeContent=value&&playerInitialized&&previous!=null&&dragStart==null&&transcript.isShown();
        cancelMiniMotion();miniContentFade=fadeContent;
        if(!playerInitialized){
            mini=value;floatHidden=false;transcriptShown=!mini;browse.inset(mini?miniInset():0);layoutOpening();animateMini(previous,Float.NaN,vx,vy);return;
        }
        if(seekHintActive)hideGesture();endHold();miniDragging=false;mini=value;floatHidden=false;browse.inset(mini?miniInset():0);ui.removeCallbacks(autoHide);if(mini){cancelSideMotion();sidePanelHidden=false;hideTranscriptInput();if(commentsPanel!=null)commentsPanel.active(false);portraitFullscreen=false;fullscreenPanel=false;if(sheetMode!=SheetMode.NONE)closeSheet();transcriptShown=false;if(immersive()||host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE)host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);browse.view.clearFocus();caption.setVisibility(View.GONE);showControls(false);}
        else{transcriptShown=true;selectContentPage(contentPage);((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(shell.getWindowToken(),0);showControls(true);}
        applyOrientation();updateTranscript();animateMini(previous,Float.NaN,vx,vy);
        if(fadeContent){final int token=miniMotionGeneration;transcript.animate().alpha(0).setDuration(180).withEndAction(()->{
            if(token==miniMotionGeneration&&mini){miniContentFade=false;transcript.setVisibility(View.GONE);transcript.setAlpha(1);}
        }).start();}
    }
    private android.graphics.RectF miniBounds(){
        if(videoRoot==null||videoRoot.getWidth()==0||videoRoot.getHeight()==0||!NativeMotion.enabled()||pipChromeHidden()||host.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return null;
        float sx=videoRoot.getScaleX(),sy=videoRoot.getScaleY();
        float x=videoRoot.getX()+videoRoot.getPivotX()*(1-sx),y=videoRoot.getY()+videoRoot.getPivotY()*(1-sy);
        return new android.graphics.RectF(x,y,x+videoRoot.getWidth()*sx,y+videoRoot.getHeight()*sy);
    }
    /** Interrupt the current spring at its rendered pose. The new gesture owns the next settle. */
    private boolean pauseMiniMotionForTouch(){
        boolean active=minimizeSettle.running()||miniTransition.running()||floatingDockX.running()||floatingDockY.running()||fullscreenSpring.running()||miniTransitionPending;
        if(!active)return miniMotionPaused;
        pausedFullscreenMotion=fullscreenSpring.running();miniMotionPaused=true;
        miniMotionGeneration++;miniTransitionPending=false;
        minimizeSettle.cancel();miniTransition.cancel();floatingDockX.cancel();floatingDockY.cancel();fullscreenSpring.cancel();
        if(miniContentFade&&transcript!=null){transcript.animate().withEndAction(null).cancel();miniContentFade=false;transcript.setAlpha(1);if(mini)transcript.setVisibility(View.GONE);}
        return true;
    }
    private void cancelMiniMotion(){
        boolean resetPanel=panelSpring.running()||panelMotionPaused;
        boolean resetTab=dragStart!=null&&!mini||portraitResizing||resetPanel;
        if(miniContentFade&&transcript!=null){transcript.animate().withEndAction(null).cancel();miniContentFade=false;}
        portraitResizing=false;portraitViewportPreview=false;portraitSpringHeight=-1;miniMotionGeneration++;miniTransitionPending=miniMotionPaused=pausedFullscreenMotion=panelMotionPaused=false;
        minimizeSettle.cancel();miniTransition.cancel();floatingDockX.cancel();floatingDockY.cancel();fullscreenSpring.cancel();panelSpring.cancel();
        suppressInlineRail(false);dragStart=null;dragEnd=null;dragFraction=dragBaseFraction=0;
        if(transcript!=null){transcript.setAlpha(1);if(resetTab)transcript.setTranslationY(0);if(resetPanel&&!landscapePane())transcript.setTranslationX(0);}
        if(videoRoot!=null)NativeMotion.reset(videoRoot);if(miniBar!=null)NativeMotion.reset(miniBar);if(miniProgress!=null)NativeMotion.reset(miniProgress);
        if(!playerInitialized){if(openingStatus!=null)NativeMotion.reset(openingStatus);if(openingClose!=null)NativeMotion.reset(openingClose);}
    }
    private void resumeCommittedMiniPose(){
        if(pausedFullscreenMotion){cancelFullscreenDrag(0);return;}
        if(portraitSpringHeight>=0){settlePortraitViewport(portraitSpringFull,portraitCompact,0);return;}
        android.graphics.RectF previous=miniBounds();
        float tabTop=transcript!=null&&!mini&&(portraitResizing||dragStart!=null)?transcript.getY():Float.NaN;
        cancelMiniMotion();layoutPresentation();animateMini(previous,tabTop,0,0);
    }
    private void animateMini(android.graphics.RectF previous){animateMini(previous,Float.NaN,0,0);}
    private void animateMini(android.graphics.RectF previous,float tabTop,float vx,float vy){
        miniMotionPaused=pausedFullscreenMotion=false;
        if(previous==null||videoRoot==null||shell==null)return;
        portraitResizing=!Float.isNaN(tabTop);miniTransitionPending=true;
        final int token=miniMotionGeneration;final FrameLayout target=videoRoot;
        shell.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                if(shell.getViewTreeObserver().isAlive())shell.getViewTreeObserver().removeOnPreDrawListener(this);
                if(token==miniMotionGeneration)miniTransitionPending=false;
                if(closed||token!=miniMotionGeneration||target!=videoRoot||pipChromeHidden()||target.getWidth()==0||target.getHeight()==0)return true;
                target.setPivotX(0);target.setPivotY(0);
                float tx=previous.left-target.getLeft(),ty=previous.top-target.getTop(),sx=previous.width()/target.getWidth(),sy=previous.height()/target.getHeight();
                target.setTranslationX(tx);target.setTranslationY(ty);target.setScaleX(sx);target.setScaleY(sy);
                suppressInlineRail(true);
                final boolean resize=portraitResizing&&transcript!=null,reveal=mini&&!floatingMini();
                final View[] chrome=miniMotionViews();
                final float tabOffset=resize?tabTop-transcript.getTop():0;
                if(mini&&floatingMini()&&!resize&&Math.abs(sx-1)<.002f&&Math.abs(sy-1)<.002f){
                    // An ordinary floating-window move is not a scale/morph animation.
                    // Use two native spring channels so a vertical fling cannot disappear
                    // when the window is already snapped to the correct horizontal edge.
                    final int[] pending={2};
                    Runnable finish=()->{if(--pending[0]==0&&token==miniMotionGeneration)suppressInlineRail(false);};
                    target.setScaleX(1);target.setScaleY(1);
                    floatingDockX.start(tx,0,vx,.5f,value->{if(token==miniMotionGeneration)target.setTranslationX(value);},finish);
                    floatingDockY.start(ty,0,vy,.5f,value->{if(token==miniMotionGeneration)target.setTranslationY(value);},finish);
                    return true;
                }
                if(!reveal&&Math.abs(tx)<.5f&&Math.abs(ty)<.5f&&Math.abs(sx-1)<.002f&&Math.abs(sy-1)<.002f&&Math.abs(tabOffset)<.5f){
                    drawPose(target,tx,ty,sx,sy,1);if(resize)transcript.setTranslationY(0);portraitResizing=false;suppressInlineRail(false);return true;
                }
                if(resize)transcript.setTranslationY(tabOffset);
                if(reveal)for(View v:chrome)if(v!=null&&v!=target){v.setAlpha(0);v.setTranslationY(dp(12));}
                float deltaY=resize&&Math.abs(ty)<1?-tabOffset:-ty;
                float velocity=GesturePolicy.springVelocity(vx,vy,-tx,deltaY);
                miniTransition.start(0,1,velocity,.002f,t->{
                    if(token!=miniMotionGeneration)return;
                    t=Math.max(-.14f,Math.min(1.14f,t));
                    drawPose(target,tx,ty,sx,sy,t);
                    if(resize)transcript.setTranslationY(GesturePolicy.lerp(tabOffset,0,t));
                    if(reveal)for(View v:chrome)if(v!=null&&v!=target){v.setAlpha(GesturePolicy.unit(t));v.setTranslationY(GesturePolicy.lerp(dp(12),0,t));}
                },()->{if(token==miniMotionGeneration){portraitResizing=false;suppressInlineRail(false);}});
                return true;
            }
        });
    }
    private View.OnTouchListener contentTitleTouch(){return new View.OnTouchListener(){
        float down;int start;boolean moved;
        public boolean onTouch(View v,MotionEvent e){
            if(mini||immersive()||pipChromeHidden()||sheetMode!=SheetMode.NONE)return false;
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){down=e.getRawY();start=transcript.getTop();moved=false;return true;}
            int lower=videoRoot.getHeight();
            if(action==MotionEvent.ACTION_MOVE){
                moved=true;contentDragTop=Math.max(0,Math.min(lower,start+Math.round(e.getRawY()-down)));layoutMode();return true;
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                if(!moved)return false;float dy=e.getRawY()-down;
                if(action==MotionEvent.ACTION_UP&&Math.abs(dy)>dp(48))contentExpanded=dy<0;
                contentDragTop=-1;moved=false;layoutMode();return true;
            }return false;
        }
    };}
    private void toggleFullscreenPanel(){if(!immersive()||mini)return;if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0);return;}if(landscapePane()&&sidePanelHidden){setSidePanelOpen(true);return;}if(fullscreenPanel){closeFullscreenPanel();return;}fullscreenPanel=true;layoutMode();selectContentPage(contentPage);}
    private void closeFullscreenPanel(){panelSpring.cancel();panelMotionPaused=false;if(landscapePane()){setSidePanelOpen(false);return;}if(commentsPanel!=null)commentsPanel.active(false);hideTranscriptInput();fullscreenPanel=false;if(sheetMode!=SheetMode.NONE)closeSheet();transcript.setTranslationX(0);transcript.setTranslationY(0);layoutMode();}
    private View.OnTouchListener fullscreenPanelTouch(){return new View.OnTouchListener(){
        float start,offset,base;long at;boolean draggingPanel;
        final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
        public boolean onTouch(View v,MotionEvent e){
            if(!immersive()||!fullscreenPanel||landscapePane()){finger.cancel();draggingPanel=false;return false;}
            boolean vertical=host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT;
            float point=vertical?e.getRawY():e.getRawX();
            int action=e.getActionMasked();
            switch(action){
                case MotionEvent.ACTION_DOWN:
                    panelSpring.cancel();panelMotionPaused=false;transcript.animate().withEndAction(null).cancel();
                    start=point;at=e.getEventTime();offset=0;base=vertical?transcript.getTranslationY():transcript.getTranslationX();
                    draggingPanel=true;finger.begin(e);return true;
                case MotionEvent.ACTION_MOVE:
                    if(draggingPanel){
                        finger.sample(e);offset=Math.max(0,point-start);
                        float size=vertical?transcript.getHeight():transcript.getWidth();
                        float visual=GesturePolicy.elastic(base+point-start,Math.min(0,base),Math.max(size,base),dp(36));
                        if(vertical)transcript.setTranslationY(visual);else transcript.setTranslationX(visual);
                    }return true;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
                    if(!draggingPanel)return true;
                    draggingPanel=false;boolean up=action==MotionEvent.ACTION_UP;finger.finish(e,v,up);
                    float size=vertical?transcript.getHeight():transcript.getWidth();
                    boolean close=up&&(offset>size*.26f||(offset>dp(20)&&offset/Math.max(1,e.getEventTime()-at)>.5f)||offset<dp(4));
                    if(close)closeFullscreenPanel();
                    else settleFullscreenPanel(vertical,vertical?finger.y:finger.x);
                    return true;
                default:return true;
            }
        }
    };}
    private void settleFullscreenPanel(boolean vertical,float releaseVelocity){
        panelMotionPaused=false;
        float from=vertical?transcript.getTranslationY():transcript.getTranslationX(),size=vertical?transcript.getHeight():transcript.getWidth();
        panelSpring.start(from,0,releaseVelocity,.5f,t->{
            float visual=Math.max(-dp(36),Math.min(size+dp(36),t));
            if(vertical)transcript.setTranslationY(visual);else transcript.setTranslationX(visual);
        },()->{});
    }
    private boolean landscapePane(){return playerInitialized&&!mini&&!pipChromeHidden()&&host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;}
    private int sidePaneWidth(int w){return Math.min(w/2,Math.max(dp(240),w*35/100));}
    private boolean sidePanelOpen(){return !sidePanelHidden&&(fullscreenPanel||sheetMode!=SheetMode.NONE);}
    private void setSidePanelOpen(boolean open){
        sideSettle.cancel();sideDragOffset=-1;sideVisualOffset=0;sideOriginOpen=open;sidePanelHidden=!open;fullscreenPanel=open;
        if(!open)hideTranscriptInput();
        layoutMode();
    }
    private void drawSideOffset(float offset,int width){
        sideVisualOffset=Math.max(-dp(36),Math.min(width+dp(36),offset));
        sideDragOffset=Math.max(0,Math.min(width,Math.round(sideVisualOffset)));layoutMode();
    }
    private void settleSidePanel(boolean open,int width,float vx){
        sideSettle.start(sideVisualOffset,open?0:width,vx,.5f,t->drawSideOffset(t,width),()->setSidePanelOpen(open));
    }
    private void cancelSideMotion(){
        boolean active=sideSettle.running()||sideDragOffset>=0;
        sideSettle.cancel();sideDragOffset=-1;sideVisualOffset=0;
        if(active){sidePanelHidden=!sideOriginOpen;fullscreenPanel=sideOriginOpen;}
    }
    // Presentation-only horizontal gesture: one retained panel, no duplicate sheet or player.
    // Observe the shell so scrollable content, header and the right edge share the same policy.
    private final class PlayerShell extends FrameLayout{
        private float downX,downY,sideBase;private boolean candidate,dragging,wasOpen,interruptedSide;private int width;
        private final NativeMotion.TouchVelocity finger=new NativeMotion.TouchVelocity();
        PlayerShell(){super(PlayerOverlay.this.host);}
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                candidate=dragging=interruptedSide=false;finger.cancel();
                if(hit(videoRoot,e)||hit(miniBar,e)||hit(miniProgress,e)||(!playerInitialized&&(hit(openingStatus,e)||hit(openingClose,e)))||((dragStart!=null||portraitResizing)&&hit(transcript,e)))pauseMiniMotionForTouch();
                if(panelSpring.running()&&hit(transcript,e)){panelSpring.cancel();panelMotionPaused=true;}
                if(landscapePane()&&transcriptSelection==null){
                    width=sidePaneWidth(getWidth());
                    boolean settling=sideSettle.running();wasOpen=settling?sideOriginOpen:sidePanelOpen();
                    int[] xy=new int[2];getLocationOnScreen(xy);downX=e.getRawX();downY=e.getRawY();
                    float local=downX-xy[0];
                    float start=settling?Math.min(getWidth()-dp(28),getWidth()-width+sideVisualOffset):(wasOpen?getWidth()-width:getWidth()-dp(28));
                    candidate=width>0&&local>=start;
                    if(candidate){
                        sideBase=settling?sideVisualOffset:wasOpen?0:width;
                        if(settling){sideSettle.cancel();interruptedSide=true;}
                        finger.begin(e);
                    }
                }
                return super.dispatchTouchEvent(e)||candidate;
            }
            if((candidate||interruptedSide)&&!landscapePane()){candidate=dragging=interruptedSide=false;finger.cancel();cancelSideMotion();}
            if(candidate&&action==MotionEvent.ACTION_MOVE){
                finger.sample(e);
                float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                int slop=ViewConfiguration.get(host).getScaledTouchSlop();
                int decision=interruptedSide?(Math.max(Math.abs(dx),Math.abs(dy))<=slop?0:Math.abs(dx)>Math.abs(dy)*1.35f?1:-1):GesturePolicy.sidePaneAxis(dx,dy,slop,wasOpen);
                if(!dragging&&decision<0)candidate=false;
                else if(!dragging&&decision>0){
                    dragging=true;MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                    if(miniMotionPaused||fullscreenSpring.running())cancelMiniMotion();
                    sideOriginOpen=wasOpen;fullscreenPanel=true;sidePanelHidden=false;
                }
                if(dragging){drawSideOffset(GesturePolicy.elastic(sideBase+dx,Math.min(0,sideBase),Math.max(width,sideBase),dp(36)),width);return true;}
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                boolean up=action==MotionEvent.ACTION_UP;finger.finish(e,this,up);
                if(candidate||interruptedSide){
                    candidate=false;
                    boolean owned=dragging;dragging=false;
                    if(owned){boolean open=up?GesturePolicy.sidePaneCommit(wasOpen,sideDragOffset,width):wasOpen;interruptedSide=false;settleSidePanel(open,width,finger.x);return true;}
                    if(interruptedSide){interruptedSide=false;settleSidePanel(wasOpen,width,0);}
                }
            }
            boolean handled=super.dispatchTouchEvent(e);
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                if(miniMotionPaused&&!closed)resumeCommittedMiniPose();
                if(panelMotionPaused&&!closed&&transcript!=null&&fullscreenPanel)settleFullscreenPanel(host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT,0);
            }
            return handled;
        }
        private boolean hit(View v,MotionEvent e){
            if(v==null||!v.isShown())return false;
            android.graphics.Rect rect=new android.graphics.Rect();
            return v.getGlobalVisibleRect(rect)&&rect.contains((int)e.getRawX(),(int)e.getRawY());
        }
    }
    private void suppressInlineRail(boolean value){inlineRailSuppressed=value;syncInlineRail();}
    private void syncInlineRail(){
        if(seek==null||shell==null||seek.getParent()!=shell)return;
        boolean visible=!mini&&!immersive()&&!pipChromeHidden()&&!inlineRailSuppressed;
        int visibility=visible?View.VISIBLE:View.INVISIBLE;
        if(seek.getVisibility()!=visibility)seek.setVisibility(visibility);
        seek.invalidate();
    }
    private void layoutTransport(boolean inline){
        if(seek==null||shell==null)return;
        if(pipChromeHidden()){syncInlineRail();return;}
        ViewGroup desired=inline?shell:panel;
        if(seek.getParent()!=desired){
            cancelSeekGesture();
            if(seek.getParent() instanceof ViewGroup)((ViewGroup)seek.getParent()).removeView(seek);
            if(inline)shell.addView(seek,new FrameLayout.LayoutParams(-1,dp(32),Gravity.TOP));
            else{panel.addView(seek,0,new LinearLayout.LayoutParams(-1,dp(36)));seek.setVisibility(View.VISIBLE);}
        }
        panel.setPadding(inline?0:dp(10)+insetLeft,inline?0:dp(8),inline?0:dp(10)+insetRight,inline?dp(20):dp(4)+insetBottom);
        int horizontal=inline?Math.max(dp(2),seek.getThumb()==null?0:(seek.getThumb().getIntrinsicWidth()+1)/2):dp(6);
        // 32dp hit region: 20dp inside the video and 12dp over the tab header.
        // With 8dp top padding the native track/thumb centre is exactly the video boundary.
        seek.setPadding(horizontal,inline?dp(8):0,horizontal,0);
        if(inline){
            FrameLayout.LayoutParams video=(FrameLayout.LayoutParams)videoRoot.getLayoutParams();
            if(video.height>0)layoutInlineRail(video.height);
        }
        syncInlineRail();
    }
    private void layoutInlineRail(int videoHeight){
        if(seek.getParent()!=shell)return;
        FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,dp(32),Gravity.TOP);
        bounds.topMargin=videoHeight-(dp(32)+dp(8))/2;
        setFrameBounds(seek,bounds);bringFrontIfNeeded(seek);syncInlineRail();
    }
    private View portraitList,infoContentList;
    private float resizeX,resizeY;
    private int resizeStart,resizeHeight=-1,resizeLogicalHeight=-1,portraitSpringHeight=-1;
    private boolean portraitSpringFull,portraitViewportPreview;
    private boolean resizeAtTop,resizeInterrupted,resizeRejected,resizeFullTarget;
    private final NativeMotion.TouchVelocity portraitFinger=new NativeMotion.TouchVelocity();
    private void resetPortraitDrag(){portraitFinger.cancel();portraitList=null;resizeHeight=resizeLogicalHeight=-1;resizeInterrupted=resizeRejected=false;}
    private View pageList(){
        if(contentPage==PlayerContentTabs.INFO)return infoContentList;
        if(contentPage==PlayerContentTabs.COMMENTS&&commentsPanel!=null)return commentsPanel.contentList();
        if(contentPage==PlayerContentTabs.TRANSCRIPT)return linesList;
        return null;
    }
    // 2 transfers the stream from the list once; 1 keeps it until release.
    public int portraitTouch(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            resetPortraitDrag();
            if(closed||mini||!playerInitialized||!media.portraitVideo()||pipChromeHidden()||!transcriptShown||
                sheetMode!=SheetMode.NONE||contentExpanded||contentDragTop>=0||immersive()&&!portraitFullscreen||
                host.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return 0;
            View list=pageList();android.graphics.Rect rect=new android.graphics.Rect();
            if(list==null||!list.getGlobalVisibleRect(rect)||!rect.contains((int)e.getRawX(),(int)e.getRawY()))return 0;
            portraitList=list;resizeAtTop=!list.canScrollVertically(-1);
            resizeInterrupted=portraitResizing&&pauseMiniMotionForTouch();resizeFullTarget=portraitSpringHeight>=0&&portraitSpringFull;portraitFinger.begin(e);
            resizeX=e.getRawX();resizeY=e.getRawY();resizeStart=renderedPortraitHeight();return 0;
        }
        if(portraitList==null)return 0;
        boolean dragging=resizeHeight>=0;
        if(action!=MotionEvent.ACTION_MOVE||mini||pipChromeHidden()||portraitList!=pageList()){
            int height=resizeLogicalHeight;boolean interrupted=resizeInterrupted,up=action==MotionEvent.ACTION_UP;
            portraitFinger.finish(e,videoRoot,up);float vy=portraitFinger.y;resetPortraitDrag();
            if(!dragging){if(interrupted)resumeCommittedMiniPose();return 0;}
            boolean full=!fullscreenPanel&&(up?GesturePolicy.portraitFullscreenCommit(resizeFullTarget,resizeStart,height,vy,dp(55)):resizeFullTarget);
            boolean compact=up?GesturePolicy.settleCompact(portraitCompact,resizeStart,height,dp(32)):portraitCompact;
            settlePortraitViewport(full,compact,vy);return 1;
        }
        if(resizeRejected)return 0;
        portraitFinger.sample(e);float dx=e.getRawX()-resizeX,dy=e.getRawY()-resizeY;
        int slop=ViewConfiguration.get(host).getScaledTouchSlop();
        if(!dragging){
            if(Math.max(Math.abs(dx),Math.abs(dy))<=slop)return 0;
            // Let ordinary content scrolling reach the top before transferring this same gesture.
            if(!resizeAtTop&&dy>slop&&dy>Math.abs(dx)*1.35f){
                if(!portraitList.canScrollVertically(-1)){resizeAtTop=true;resizeX=e.getRawX();resizeY=e.getRawY();resizeStart=renderedPortraitHeight();}
                return 0;
            }
            int direction=GesturePolicy.portraitContentResize(dx,dy,slop,resizeAtTop);
            if(portraitList==linesList&&direction!=0&&follow)setFollow(false);
            if(direction==0||!resizeInterrupted&&direction>0&&portraitCompact||fullscreenPanel&&!resizeInterrupted&&direction<0&&!portraitCompact){resizeRejected=true;return 0;}
            cancelMiniMotion();portraitViewportPreview=!fullscreenPanel;
        }
        int w=shell.getWidth(),h=shell.getHeight();
        int small=GesturePolicy.portraitHeight(w,h,dp(140),dp(160),true);
        int large=portraitTargetHeight(w,h,false);
        int ceiling=fullscreenPanel?Math.max(small,large):h;
        resizeLogicalHeight=GesturePolicy.draggedHeight(resizeStart,dy,small,ceiling);
        resizeHeight=NativeMotion.enabled()?Math.max(1,Math.min(h,Math.round(GesturePolicy.elastic(resizeStart+dy,Math.min(small,resizeStart),Math.max(ceiling,resizeStart),dp(36))))):resizeLogicalHeight;
        layoutPortraitViewport(resizeHeight);
        return dragging?1:2;
    }
    private void dragPortraitViewport(int start,float delta){
        int h=shell.getHeight(),w=shell.getWidth();
        if(h<=1)return;
        int floor=GesturePolicy.portraitHeight(w,h,dp(140),dp(160),true);
        resizeLogicalHeight=GesturePolicy.draggedHeight(start,delta,floor,h);
        resizeHeight=NativeMotion.enabled()?Math.max(1,Math.min(h,Math.round(GesturePolicy.elastic(start+delta,floor,h,dp(36))))):resizeLogicalHeight;
        layoutPortraitViewport(resizeHeight);
    }
    private int renderedPortraitHeight(){
        return Math.max(1,Math.round(videoRoot.getHeight()*videoRoot.getScaleY()));
    }
    private int portraitTargetHeight(int w,int h,boolean compact){
        return GesturePolicy.portraitViewportHeight(w,h,dp(140),dp(160),dp(240),compact,portraitFullscreen&&transcriptShown);
    }
    /** Animate the actual aspect-fit viewport and its content boundary, never stretch the video surface. */
    private void layoutPortraitViewport(int height){
        FrameLayout.LayoutParams vp=new FrameLayout.LayoutParams(-1,height);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-1);tp.topMargin=height;
        setFrameBounds(videoRoot,vp);setFrameBounds(transcript,tp);
        if(portraitViewportPreview&&immersive()&&!fullscreenPanel){
            transcript.setVisibility(height<shell.getHeight()?View.VISIBLE:View.GONE);
            if(height<shell.getHeight())bringFrontIfNeeded(transcript);
        }
        if(!immersive())layoutInlineRail(height);
    }
    private int inlineVideoHeight(int w,int h){
        if(resizeHeight>=0)return resizeHeight;
        if(portraitSpringHeight>=0)return portraitSpringHeight;
        return media.portraitVideo()?portraitTargetHeight(w,h,portraitCompact):Math.min(w*9/16,Math.max(dp(140),h-dp(160)));
    }
    private void settlePortraitViewport(boolean full,boolean value,float vy){settlePortraitViewport(full,value,vy,null);}
    private void settlePortraitViewport(boolean full,boolean value,float vy,Runnable after){
        if(closed||mini||pipChromeHidden()||!media.portraitVideo()||host.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return;
        int from=renderedPortraitHeight(),w=shell.getWidth(),h=shell.getHeight();
        boolean split=fullscreenPanel,wasFull=portraitVideoFullscreen();
        portraitCompact=value;cancelMiniMotion();portraitSpringFull=full;
        if(w<=0||h<=1||sheetMode!=SheetMode.NONE||contentExpanded||contentDragTop>=0){layoutMode();return;}
        int target=full?h:wasFull?GesturePolicy.portraitHeight(w,h,dp(140),dp(160),value):portraitTargetHeight(w,h,value);
        portraitViewportPreview=!split&&(wasFull||full);portraitResizing=true;portraitSpringHeight=from;
        layoutPortraitViewport(from);
        final int token=miniMotionGeneration;
        float velocity=Math.max(-h*8f,Math.min(h*8f,vy));
        miniTransition.start(from,target,velocity,.5f,height->{
            if(token!=miniMotionGeneration||closed||mini||pipChromeHidden())return;
            if(sheetMode!=SheetMode.NONE||contentExpanded||contentDragTop>=0){cancelMiniMotion();layoutMode();return;}
            portraitSpringHeight=Math.max(1,Math.min(h,Math.round(height)));
            layoutPortraitViewport(portraitSpringHeight);
        },()->{
            if(token!=miniMotionGeneration||closed)return;
            portraitSpringHeight=-1;portraitResizing=false;portraitViewportPreview=false;
            if(!split&&full!=wasFull){if(full)enterFullscreen(true);else exitFullscreen();}
            else layoutMode();
            if(after!=null&&!closed&&!mini&&!pipChromeHidden())after.run();
        });
    }
    private void updateContentPanels(){
        if(relatedPanel==null){updateStickyActions();return;}
        boolean visible=browseResumed&&!mini&&!pipChromeHidden()&&(!immersive()||fullscreenPanel)&&sheetMode==SheetMode.NONE;
        if(social!=null)social.active(visible&&contentPage==0);if(authorPanel!=null)authorPanel.active(browseResumed&&!mini&&!pipChromeHidden()&&sheetMode==SheetMode.CHANNEL);
        relatedPanel.active(visible&&contentPage==0||browseResumed&&!mini&&!pipChromeHidden()&&sheetMode==SheetMode.NONE&&adjacentEpisode(1)<0&&!host.hasForwardVideo());if(commentsPanel!=null)commentsPanel.active(browseResumed&&!mini&&!pipChromeHidden()&&sheetMode==SheetMode.PAGE&&contentPage==1&&(!landscapePane()||sidePanelOpen()));updateStickyActions();
    }
    /** Keep the MPV surface buffer unchanged through resize, rotation, mini and PiP.
     * SurfaceView composes the same last frame into the aspect-fit viewport, even paused. */
    private void updateSurfaceBuffer(){
        if(videoArea==null||videoArea.bufferWidth>0)return;
        android.util.DisplayMetrics metrics=new android.util.DisplayMetrics();
        host.getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
        VideoSurfaceState.Size size=VideoSurfaceState.presentationBuffer(metrics.widthPixels,metrics.heightPixels,media.portraitVideo());
        if(size.width>0&&size.height>0)videoArea.buffer(size.width,size.height);
    }
    private static final class StableVideoArea extends FrameLayout {
        final SurfaceView surface;
        private int bufferWidth,bufferHeight;
        StableVideoArea(android.content.Context context){
            super(context);surface=new SurfaceView(context);
            addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        }
        void buffer(int width,int height){
            if(bufferWidth==width&&bufferHeight==height)return;
            bufferWidth=width;bufferHeight=height;
            if(width>0&&height>0)surface.getHolder().setFixedSize(width,height);
            else surface.getHolder().setSizeFromLayout();
            requestLayout();
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            super.onMeasure(widthSpec,heightSpec);
            if(bufferWidth<=0||bufferHeight<=0)return;
            VideoSurfaceState.Size fit=VideoSurfaceState.fit(getMeasuredWidth(),getMeasuredHeight(),bufferWidth,bufferHeight);
            surface.measure(MeasureSpec.makeMeasureSpec(fit.width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(fit.height,MeasureSpec.EXACTLY));
        }
    }
    private void layoutMode(){
        if(shell==null||home==null)return;
        updateContentPanels();
        int w=shell.getWidth(),h=shell.getHeight();if(w<=0||h<=0)return;
        if(pipChromeHidden()){
            hidePipChrome();
            if(sheetMode!=SheetMode.NONE)closeSheet();
            if(!inSystemPip())return; // keep original bounds through transition
            updateSurfaceBuffer();
            shell.setBackgroundColor(Color.BLACK);FrameLayout.LayoutParams vp=(FrameLayout.LayoutParams)videoRoot.getLayoutParams();if(vp.width!=-1||vp.height!=-1||vp.gravity!=-1||vp.leftMargin!=0||vp.rightMargin!=0||vp.bottomMargin!=0||vp.topMargin!=0)videoRoot.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));bringFrontIfNeeded(videoRoot);return;
        }
        applyDynamicProfile();layoutDynamicInsets();syncVideoTransport();
        updateSurfaceBuffer();
        caption.setTextSize(preferences.get(PreferenceStore.CAPTION_SIZE));
        int miniH=dp(88);
        boolean inline=!mini&&!immersive();
        contentTabs.barVisible(false);contentTabs.fullscreenHandleVisible(!inline&&fullscreenPanel);
        fullscreenTitle.setVisibility(!mini&&immersive()&&controlsVisible?View.VISIBLE:View.GONE);
        thinProgress.setVisibility(inline&&!controlsVisible?View.VISIBLE:View.GONE);
        layoutTransport(inline);
        if(inline)transcriptShown=true;else if(!mini)transcriptShown=landscapePane()?sidePanelOpen()||sideDragOffset>=0:fullscreenPanel||sheetMode!=SheetMode.NONE;
        if(sheetMode!=SheetMode.NONE){
            int visibility=landscapePane()&&sidePanelHidden?View.INVISIBLE:View.VISIBLE;
            if(sheet.getVisibility()!=visibility)sheet.setVisibility(visibility);
        }
        rotate.icon(immersive()?PlayerIconButton.COLLAPSE:PlayerIconButton.EXPAND);
        if(mini)NativeMotion.fade(panel,false,true);
        status.setVisibility(!mini&&status.length()>0?View.VISIBLE:View.GONE);
        browse.view.setVisibility(mini&&!transcriptShown?View.VISIBLE:View.INVISIBLE);browse.active(browseResumed&&mini&&!transcriptShown);
        transcript.setVisibility(transcriptShown||miniContentFade?View.VISIBLE:View.GONE);miniBar.setVisibility(mini&&!floatingMini()?View.VISIBLE:View.GONE);miniProgress.setVisibility(mini&&!floatingMini()?View.VISIBLE:View.GONE);
        floatControls.setVisibility(mini&&floatingMini()&&!floatHidden?View.VISIBLE:View.GONE);
        edgeHandle.setVisibility(mini&&floatingMini()&&floatHidden?View.VISIBLE:View.GONE);
        shell.setBackgroundColor(mini?Color.TRANSPARENT:immersive()?Color.BLACK:UiStyle.bg(host));
        if(mini){
            transcript.setPadding(dp(10),dp(6),dp(10),dp(4));
            int navHeight=browse.navHeight();
            if(!miniContentFade){FrameLayout.LayoutParams tr=new FrameLayout.LayoutParams(-1,-1);tr.bottomMargin=miniH;setFrameBounds(transcript,tr);}
            FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,miniH,Gravity.BOTTOM);bar.bottomMargin=navHeight;setFrameBounds(miniBar,bar);
            FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(-1,dp(22),Gravity.BOTTOM);mp.bottomMargin=navHeight;setFrameBounds(miniProgress,mp);
            setFrameBounds(videoRoot,miniVideoParams(w,h));
            if(floatingMini()){
                bringFrontIfNeeded(videoRoot);layoutEdgeHandle(w,h,floatingBounds(w,h));
            }else{
                if(shell.indexOfChild(videoRoot)!=shell.getChildCount()-2||shell.indexOfChild(miniProgress)!=shell.getChildCount()-1){bringFrontIfNeeded(videoRoot);bringFrontIfNeeded(miniProgress);}
            }
            gestureHint.setVisibility(View.GONE);speedHint.setVisibility(View.GONE);
        }else{
            FrameLayout.LayoutParams vp=new FrameLayout.LayoutParams(-1,-1);
            if(inline){
                int vh=inlineVideoHeight(w,h);
                vp.height=vh;
                FrameLayout.LayoutParams tr=new FrameLayout.LayoutParams(-1,-1);tr.topMargin=contentDragTop>=0?Math.min(vh,contentDragTop):contentExpanded?0:vh;setFrameBounds(transcript,tr);
                transcript.setPadding(dp(8),0,dp(8),0);
            }else if(portraitViewportPreview&&(resizeHeight>=0||portraitSpringHeight>=0)){
                int vh=inlineVideoHeight(w,h);vp.height=vh;FrameLayout.LayoutParams tr=new FrameLayout.LayoutParams(-1,-1);tr.topMargin=vh;setFrameBounds(transcript,tr);
                transcript.setVisibility(vh<h?View.VISIBLE:View.GONE);
            }else if(transcriptShown){
                if(portraitFullscreen&&host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT){
                    int th=media.portraitVideo()&&(portraitCompact||resizeHeight>=0||portraitSpringHeight>=0)?Math.max(0,h-inlineVideoHeight(w,h)):Math.min(h*2/3,Math.max(dp(240),h/2));vp.bottomMargin=th;
                    setFrameBounds(transcript,new FrameLayout.LayoutParams(-1,th,Gravity.BOTTOM));
                    transcript.setPadding(dp(8)+insetLeft,0,dp(8)+insetRight,dp(4)+insetBottom);
                }else{
                    int tw=sidePaneWidth(w);vp.rightMargin=sideDragOffset>=0?Math.max(0,tw-sideDragOffset):tw;FrameLayout.LayoutParams tr=new FrameLayout.LayoutParams(tw,-1,Gravity.RIGHT);setFrameBounds(transcript,tr);
                    transcript.setPadding(dp(10)+insetLeft,dp(6)+insetTop,dp(10)+insetRight,dp(4)+insetBottom);
                }
            }
            setFrameBounds(videoRoot,vp);if(transcriptShown||portraitViewportPreview&&transcript.getVisibility()==View.VISIBLE){
                // Preserve stacking without toggling two siblings on every layout pass.
                if(shell.indexOfChild(transcript)<shell.indexOfChild(videoRoot))bringFrontIfNeeded(transcript);
            }else bringFrontIfNeeded(videoRoot);
            if(inline){layoutInlineRail(vp.height);if(contentExpanded||contentDragTop>=0)bringFrontIfNeeded(transcript);}
            if(sheetMode!=SheetMode.NONE){
                boolean side=!inline&&host.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
                FrameLayout.LayoutParams sheetBounds=side?new FrameLayout.LayoutParams(sidePaneWidth(w),-1,Gravity.RIGHT):new FrameLayout.LayoutParams(-1,-1);
                setFrameBounds(sheet,sheetBounds);sheet.setSidePane(side);
                sheet.setLowerTop(side?0:inline?vp.height+Math.max(dp(6),seek.getThumb()==null?0:(seek.getThumb().getIntrinsicHeight()+1)/2):Math.max(0,h/2));bringFrontIfNeeded(sheet);}else if(sheet.isSidePane()){sheet.setSidePane(false);setFrameBounds(sheet,new FrameLayout.LayoutParams(-1,-1));}
        }
        float offset=landscapePane()&&sideDragOffset>=0?sideVisualOffset:0;
        transcript.setTranslationX(offset);sheet.setTranslationX(offset);
        updateCaptionPosition();
    }
    private static void setFrameBounds(View view,FrameLayout.LayoutParams next){
        FrameLayout.LayoutParams old=(FrameLayout.LayoutParams)view.getLayoutParams();
        if(old.width!=next.width||old.height!=next.height||old.gravity!=next.gravity||old.leftMargin!=next.leftMargin||old.rightMargin!=next.rightMargin||old.topMargin!=next.topMargin||old.bottomMargin!=next.bottomMargin)view.setLayoutParams(next);
    }
    private static void bringFrontIfNeeded(View view){
        ViewGroup parent=(ViewGroup)view.getParent();if(parent.indexOfChild(view)!=parent.getChildCount()-1)view.bringToFront();
    }
    private void topInset(View view,int side,int top,boolean left){
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)view.getLayoutParams();if(p.topMargin==top&&(left?p.leftMargin:p.rightMargin)==side)return;p.topMargin=top;if(left)p.leftMargin=side;else p.rightMargin=side;view.setLayoutParams(p);
    }
    private void previewMessage(String message,boolean done){
        home.message(message);
        if(done)BridgeLog.add(message);
        if(!mini){Toast.makeText(host,message,done?Toast.LENGTH_LONG:Toast.LENGTH_SHORT).show();}
    }
    private void previewVoice(String text){
        if(closed)return;
        if(playerInitialized&&session.changingQuality()){previewMessage("Đang đổi chất lượng · thử lại sau",true);return;}
        if(playerInitialized)session.setPlaying(false);
        host.runVoicePreview(text,this::previewMessage);
    }
    public void onBackPressed(){if(transcriptSelection!=null){transcriptSelection.finish();return;}if(!playerInitialized){if(!mini)setMini(true);else if(!browse.back())returnHome();return;}if(!mini&&sheetMode!=SheetMode.NONE&&(!landscapePane()||sidePanelOpen())){if(sheet.isExpanded()&&!sheet.isSidePane())sheet.collapse();else closeSheet();return;}if(contentExpanded){contentExpanded=false;contentDragTop=-1;layoutMode();return;}if(immersive()&&fullscreenPanel){closeFullscreenPanel();return;}if(immersive()){rotateScreen();return;}if(!mini){setMini(true);return;}if(browse!=null&&browse.back())return;returnHome();}
    private void returnHome(){if(!closing&&!closed)host.closePlayer(this);}
    /** Browse chrome changes only affect mini-player presentation geometry. */
    public void onBrowseChromeChanged(){if(closed||!mini||shell==null)return;if(playerInitialized)layoutMode();else if(videoRoot!=null&&openingStatus!=null&&openingClose!=null)layoutOpening();}
    public void previewFromSettings(String text){previewVoice(text);}
    private static String stamp(double seconds){return MediaClock.format((long)seconds);}

    private void renderFrame(PlayerSessionPort.Frame f){
        if(closed||!playerInitialized)return;
        latestFrame=f;boolean was=videoPlaying;videoPlaying=f.running&&!session.failed();if(!was&&videoPlaying)host.stopVoicePreview();
        if(pipChromeHidden()){
            // MediaSession already projects play/pause; keep overlays hidden without touching layout.
            if(caption.getVisibility()!=View.GONE)caption.setVisibility(View.GONE);
            refreshPipActions();return;
        }
        if(!foreground)return;
        updateCueCount(f);refreshDynamicState();
        if(rateLabel!=null){String rate=rateText();if(!rate.contentEquals(rateLabel.value()))rateLabel.setValue(rate);}
        refreshPipParams();
        if(was!=videoPlaying&&!mini)showControls(true);
        long seconds=(long)f.position,totalSeconds=(long)media.duration();
        if(frameClock.isEmpty()||framePositionSecond!=seconds||frameDurationSecond!=totalSeconds){
            framePositionSecond=seconds;frameDurationSecond=totalSeconds;
            frameClock=MediaClock.format(seconds)+" / "+MediaClock.format(totalSeconds);
        }
        String clock=frameClock;
        int progress=(int)Math.max(0,Math.min(10000,f.position/media.duration()*10000));
        if(mini){
            if(session.failed()||!session.ready()){updateMiniTransport();return;}
            if(!miniDragging){if(miniProgress.getProgress()!=progress)miniProgress.setProgress(progress);if(!clock.contentEquals(miniTime.getText()))miniTime.setText(clock);}
            miniPlay.icon(f.stopped?PlayerIconButton.PLAY:PlayerIconButton.PAUSE);floatPlay.icon(f.stopped?PlayerIconButton.PLAY:PlayerIconButton.PAUSE);
            UiStyle.describe(miniPlay,f.stopped?"Phát":"Tạm dừng",false);UiStyle.describe(floatPlay,f.stopped?"Phát":"Tạm dừng",false);
            return;
        }
        if(thinProgress!=null&&thinProgress.getProgress()!=progress)thinProgress.setProgress(progress);if(!dragging){if(seek.getProgress()!=progress)seek.setProgress(progress);if(!clock.contentEquals(time.getText()))time.setText(clock);}
        play.icon(f.stopped?PlayerIconButton.PLAY:PlayerIconButton.PAUSE);
        UiStyle.describe(play,f.stopped?"Phát":"Tạm dừng",false);
        String retry=f.retry;if(!retry.isEmpty()&&!retry.equals(retryShown)){retryShown=retry;if(!retry.startsWith("Đang"))Toast.makeText(host,retry,Toast.LENGTH_SHORT).show();}
        if(!session.failed())updateStatus(f.ended?"Kết thúc":f.buffering?"Đang tải…":f.seeking?"Đang tua…":"",retry,f.error);
        if(!f.caption.contentEquals(caption.getText()))caption.setText(f.caption);
        int captionVisibility=showCaptions&&!f.caption.isEmpty()?View.VISIBLE:View.GONE;
        if(caption.getVisibility()!=captionVisibility)caption.setVisibility(captionVisibility);
        updateTranscript();
    }
    public boolean retainOnAudioExit(){return audioExit;}
    public void onDestroy(boolean retain){cancelSideMotion();resetPortraitDrag();
        cancelSeekGesture();
        if(transcriptSelection!=null)transcriptSelection.finish();
        if(closed)return;suspendAutoPip();closing=true;closed=true;cancelSideMotion();resetPortraitDrag();cancelMiniMotion();
        if(preferences!=null)preferences.unsubscribe(playerPrefsListener);
        pinyin.cancel();if(relatedPanel!=null)relatedPanel.close();if(playerTitle!=null)playerTitle.close();if(seriesTitles!=null)seriesTitles.close();
        if(social!=null)social.close();if(authorPanel!=null)authorPanel.close();if(commentsPanel!=null)commentsPanel.close();
        host.stopVoicePreview();ui.removeCallbacksAndMessages(null);
        if(opening!=null){opening.close();opening=null;}playerSessions.disconnect(session,observer,retain);
    }
}

