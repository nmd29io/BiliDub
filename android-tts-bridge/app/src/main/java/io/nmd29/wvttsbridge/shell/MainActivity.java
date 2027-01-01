package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.playback.AndroidMediaOpenAccess;
import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.HomePanel;
import io.nmd29.wvttsbridge.playback.MediaOpenAccess;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.player_ui.PlayerOverlay;
import io.nmd29.wvttsbridge.playback.PlayerSessionAccess;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.runtime.RuntimeManagerActivity;
import io.nmd29.wvttsbridge.playback.ServicePlayerSessionAccess;
import io.nmd29.wvttsbridge.narration.TranslationTest;
import io.nmd29.wvttsbridge.narration.TtsPreview;
import io.nmd29.wvttsbridge.playback.VideoOpenPolicy;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;
import io.nmd29.wvttsbridge.catalog.WebStreamDialog;
import io.nmd29.wvttsbridge.R;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public final class MainActivity extends androidx.activity.ComponentActivity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    static final String ACTION_RETURN_HOME="io.nmd29.bilidub.RETURN_HOME";
    private HomePanel home;
    private BrowsePanel browse;
    private android.widget.FrameLayout root;
    private PlayerOverlay player;
    private final java.util.ArrayDeque<VideoOpenRequest> previousVideos=new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<VideoOpenRequest> forwardVideos=new java.util.ArrayDeque<>();
    private int navigationDirection;
    public boolean hasPreviousVideo(){return !previousVideos.isEmpty();}
    public boolean hasForwardVideo(){return !forwardVideos.isEmpty();}
    public void openAdjacentVideo(PlayerOverlay expected,VideoOpenRequest request){
        if(player==expected)openLink(request,expected.captureMiniPresentation(),true);
    }
    public void openPreviousVideo(PlayerOverlay expected){
        if(player!=expected||previousVideos.isEmpty())return;
        VideoOpenRequest request=previousVideos.peekLast();
        navigationDirection=-1;
        try{openLink(request,expected.captureMiniPresentation(),true);}finally{navigationDirection=0;}
    }
    public void openForwardVideo(PlayerOverlay expected){
        if(player!=expected||forwardVideos.isEmpty())return;
        navigationDirection=1;
        try{openLink(forwardVideos.peekLast(),expected.captureMiniPresentation(),true);}finally{navigationDirection=0;}
    }
    private boolean started;
    private final PlayerSessionAccess<android.view.Surface> playerSessions=new ServicePlayerSessionAccess();
    private MediaOpenAccess mediaOpen;
    private boolean resumed;
    private final java.util.ArrayList<android.app.Dialog> uiDialogs=new java.util.ArrayList<>();
    public boolean canShowUiDialog(){return resumed&&!isFinishing()&&!isInPictureInPictureMode()&&(player==null||player.allowsDialogs());}
    public void trackUiDialog(android.app.Dialog dialog){uiDialogs.removeIf(d->!d.isShowing());uiDialogs.add(dialog);}
    public void dismissUiDialogs(){
        java.util.ArrayList<android.app.Dialog> pending=new java.util.ArrayList<>(uiDialogs);uiDialogs.clear();
        for(android.app.Dialog d:pending)if(d.isShowing())d.dismiss();
    }
    private void receiveShare(Intent intent){
        if(intent==null)return;
        PlayerMediaView media=playerSessions.currentMedia();
        String session=intent.getStringExtra("session");
        if(session!=null&&media!=null&&session.equals(media.id())){
            if(player!=null&&player.matches(session))player.reveal(intent);
            else openPlayer(intent);
            return;
        }
        if(intent.getStringExtra("raw")!=null){openLink(intent.hasExtra("resumeAt")?VideoOpenRequest.resume(intent.getStringExtra("raw"),intent.getDoubleExtra("resumeAt",0)):VideoOpenRequest.open(intent.getStringExtra("raw")));return;}
        if(ACTION_RETURN_HOME.equals(intent.getAction())){
            setIntent(new Intent(this,MainActivity.class));if(intent.hasExtra("browsePage"))browse.select(intent.getIntExtra("browsePage",BrowsePanel.EXPLORE));if(resumed)browse.active(true);return;
        }
        CharSequence text=null;
        if(Intent.ACTION_SEND.equals(intent.getAction())&&"text/plain".equals(intent.getType())){
            text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        }else if(Intent.ACTION_VIEW.equals(intent.getAction())){
            android.net.Uri uri=intent.getData();
            if(uri==null||!"bilidub".equals(uri.getScheme())||!"video".equals(uri.getHost())
                ||!uri.isHierarchical()||!(uri.getPath()==null||uri.getPath().isEmpty())
                ||uri.getQueryParameters("url").size()!=1)return;
            text=uri.getQueryParameter("url");
        }else return;
        setIntent(new Intent(this,MainActivity.class));
        if(text!=null)openLink(intent.hasExtra("resumeAt")?VideoOpenRequest.resume(text.toString(),intent.getDoubleExtra("resumeAt",0)):VideoOpenRequest.open(text.toString()));
    }
    public void openLink(VideoOpenRequest request){openLink(request,null);}
    public void retryPlayer(PlayerOverlay expected,VideoOpenRequest request){
        if(player==expected)openLink(request,expected.captureMiniPresentation());
    }
    private void openLink(VideoOpenRequest request,PlayerOverlay.MiniPresentation presentation){openLink(request,presentation,false);}
    private void openLink(VideoOpenRequest request,PlayerOverlay.MiniPresentation presentation,boolean transport){
        final VideoOpenPolicy.Destination destination;
        try{destination=VideoOpenPolicy.decide(request.raw,()->player!=null&&player.matches(request),mediaOpen);}
        catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return;}
        if(destination==VideoOpenPolicy.Destination.CURRENT){player.reveal(request);return;}
        if(destination==VideoOpenPolicy.Destination.WEB_SELECTION){WebStreamDialog.show(this,mediaOpen.webPage(request.raw),this::openLink);return;}
        Intent target=new Intent().putExtra("raw",request.raw);
        if(request.action!=VideoOpenRequest.Action.OPEN)target.putExtra("resumeAt",request.at);
        if(destination==VideoOpenPolicy.Destination.RUNTIME_SETUP){
            startActivity(target.setClass(this,RuntimeManagerActivity.class));return;
        }
        if(player!=null&&(presentation==null||transport)){
            VideoOpenRequest previous=player.navigationRequest();
            if(navigationDirection<0){
                previousVideos.pollLast();
                if(previous!=null){forwardVideos.addLast(previous);while(forwardVideos.size()>64)forwardVideos.removeFirst();}
            }else{
                if(navigationDirection>0)forwardVideos.pollLast();else forwardVideos.clear();
                if(previous!=null){previousVideos.addLast(previous);while(previousVideos.size()>64)previousVideos.removeFirst();}
            }
        }
        openPlayer(target,presentation);
    }
    private void openPlayer(Intent intent){openPlayer(intent,null);}
    private void openPlayer(Intent intent,PlayerOverlay.MiniPresentation presentation){
        stopVoicePreview();
        if(player!=null)closePlayer(player);
        browse.active(false);browse.view.setVisibility(android.view.View.INVISIBLE);
        player=new PlayerOverlay(this,home,browse,playerSessions,mediaOpen);
        player.restoreMiniPresentation(presentation);player.open(intent,started,resumed);
    }
    public void mountPlayer(android.view.View view){
        if(view.getParent()!=root)root.addView(view,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    public void closePlayer(PlayerOverlay expected){
        if(player!=expected)return;
        dismissUiDialogs();stopVoicePreview();player=null;expected.onDestroy(false);browse.inset(0);
        while(root.getChildCount()>1)root.removeViewAt(1);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(android.os.Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(true);
            android.view.WindowInsetsController c=getWindow().getInsetsController();if(c!=null)c.show(android.view.WindowInsets.Type.systemBars());
        }else getWindow().getDecorView().setSystemUiVisibility(0);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        browse.view.setVisibility(android.view.View.VISIBLE);browse.active(resumed);
    }
    public void appearanceChanged(){UiStyle.window(this);if(player!=null)player.refreshAppearance();if(browse!=null)browse.refreshAppearance();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(!UiAppearance.result(this,request,result,data))io.nmd29.wvttsbridge.narration.SpeechTextOptions.dictionaryResult(this,request,result,data);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShare(intent);}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){@Override public void handleOnBackPressed(){if(player!=null)player.onBackPressed();else if(!browse.back()){setEnabled(false);try{getOnBackPressedDispatcher().onBackPressed();}finally{setEnabled(true);}}}});
        UiStyle.window(this);
        mediaOpen=new AndroidMediaOpenAccess(this);
        voicePreview=new TtsPreview(this);
        home=new HomePanel(this,this::preview,()->TranslationTest.run(this,home),this::togglePreview);
        voicePreview.onState(previewState->home.previewState(previewState!=TtsPreview.State.IDLE,previewState==TtsPreview.State.SYNTHESIZING));
        browse=new BrowsePanel(this,home,this::openLink);browse.onChromeChanged(()->{if(player!=null)player.onBrowseChromeChanged();});root=new android.widget.FrameLayout(this);root.addView(browse.view,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(root);
        if(state!=null)home.restoreSettingsRoute(state.getString("settingsRoute"));

        String retained=playerSessions.retainedId();
        lifecycleTrace("create restored="+(state!=null)+" retained="+(retained!=null));
        if(retained!=null){openPlayer(new Intent().putExtra("session",retained));if(player!=null&&state!=null)player.restorePresentation(state.getBoolean("playerMini"),state.getInt("playerContent",0));}
        if(state==null)receiveShare(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle state){String route=home.settingsRoute();if(route!=null)state.putString("settingsRoute",route);if(player!=null){state.putBoolean("playerMini",player.isMini());state.putInt("playerContent",player.currentContentPage());}super.onSaveInstanceState(state);}
    private TtsPreview voicePreview;
    public void stopVoicePreview(){if(voicePreview!=null)voicePreview.cancel();}
    public void runVoicePreview(String text,java.util.function.BiConsumer<String,Boolean> message){if(voicePreview!=null)voicePreview.start(text,message);}
    private void togglePreview(String text){
        if(voicePreview.active()){stopVoicePreview();home.message("Đã dừng thử TTS");return;}
        preview(text);
    }
    private void preview(){preview(home.previewText());}
    private void preview(String text){
        if(text.trim().isEmpty()){home.message("Nhập văn bản thử TTS");return;}
        if(player!=null){player.previewFromSettings(text);return;}
        runVoicePreview(text,(message,done)->{home.message(message);if(done)BridgeLog.add(message);});
    }
    private void lifecycleTrace(String event){
        if(new AndroidPreferenceStore(this).get(PreferenceStore.DEEP_DIAGNOSTICS))BridgeLog.add("Perf · Activity #"+Integer.toHexString(System.identityHashCode(this))+" · "+event+" pip="+isInPictureInPictureMode());
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
        if(player!=null){
            int handled=player.portraitTouch(e);
            if(handled==2){
                android.view.MotionEvent cancel=android.view.MotionEvent.obtain(e);
                cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
            }
            if(handled!=0)return true;
        }
        return super.dispatchTouchEvent(e);
    }
    @Override protected void onDestroy(){lifecycleTrace("destroy config="+isChangingConfigurations()+" finishing="+isFinishing());dismissUiDialogs();if(player!=null){player.onDestroy(!isFinishing()||player.retainOnAudioExit());player=null;}browse.close();if(voicePreview!=null)voicePreview.close();super.onDestroy();}
    @Override protected void onStart(){super.onStart();started=true;if(player!=null)player.onStart();}
    @Override protected void onResume(){super.onResume();resumed=true;root.post(()->ModelMemory.startup(getApplicationContext()));home.refresh();if(player!=null)player.onResume();else browse.active(true);}
    @Override protected void onPause(){resumed=false;dismissUiDialogs();if(player!=null)player.onPause();browse.active(false);stopVoicePreview();super.onPause();}
    @Override protected void onStop(){started=false;if(player!=null)player.onStop();super.onStop();}
    @Override protected void onUserLeaveHint(){super.onUserLeaveHint();if(player!=null)player.onUserLeaveHint();}
    @Override public void onConfigurationChanged(android.content.res.Configuration cfg){super.onConfigurationChanged(cfg);if(player!=null)player.onConfigurationChanged(cfg);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(player!=null)player.onWindowFocusChanged(focus);}
    @Override public void onPictureInPictureModeChanged(boolean pip,android.content.res.Configuration cfg){super.onPictureInPictureModeChanged(pip,cfg);if(pip)dismissUiDialogs();lifecycleTrace("PiP callback "+pip);if(player!=null)player.onPictureInPictureModeChanged(pip,cfg);}
    @Override public void startActivity(Intent intent){if(player!=null)player.suspendAutoPip();if(intent.getComponent()!=null&&getPackageName().equals(intent.getComponent().getPackageName()))intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION);try{super.startActivity(intent);}
        catch(android.content.ActivityNotFoundException|SecurityException e){
            if(player!=null)player.restorePipAfterLaunchFailure();
            throw e;
        }
    }
}

