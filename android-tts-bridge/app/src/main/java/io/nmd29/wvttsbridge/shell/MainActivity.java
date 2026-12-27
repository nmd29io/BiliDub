package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.playback.AndroidMediaOpenAccess;
import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.HomePanel;
import io.nmd29.wvttsbridge.playback.MediaOpenAccess;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.player_ui.PlayerOverlay;
import io.nmd29.wvttsbridge.player_ui.PlayerUiConfig;
import io.nmd29.wvttsbridge.settings.UiStudioStore;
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

public final class MainActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    static final String ACTION_RETURN_HOME="io.nmd29.bilidub.RETURN_HOME";
    private HomePanel home;
    private BrowsePanel browse;
    private android.widget.FrameLayout root;
    private PlayerOverlay player;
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
    public void openLink(VideoOpenRequest request){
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
        openPlayer(target);
    }
    private void openPlayer(Intent intent){
        stopVoicePreview();
        if(player!=null)closePlayer(player);
        browse.active(false);browse.view.setVisibility(android.view.View.INVISIBLE);
        player=new PlayerOverlay(this,home,browse,playerSessions,mediaOpen);
        player.open(intent,started,resumed);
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
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShare(intent);}

    @Override public void onCreate(Bundle state){
        setTheme(R.style.BiliMaterial);super.onCreate(state);
        com.google.android.material.color.DynamicColors.applyToActivityIfAvailable(this);UiStyle.window(this);
        mediaOpen=new AndroidMediaOpenAccess(this);
        voicePreview=new TtsPreview(this);
        home=new HomePanel(this,this::preview,()->TranslationTest.run(this,home),this::editUiStudio);
        browse=new BrowsePanel(this,home,this::openLink);root=new android.widget.FrameLayout(this);root.addView(browse.view,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(root);
        root.post(()->ModelMemory.startup(getApplicationContext()));
        String retained=playerSessions.retainedId();
        lifecycleTrace("create restored="+(state!=null)+" retained="+(retained!=null));
        if(retained!=null)openPlayer(new Intent().putExtra("session",retained));
        if(state==null)receiveShare(getIntent());
    }
    /** Native import applies registered presentation only, without reopening media or views. */
    public void editUiStudio(){
        if(!canShowUiDialog())return;
        UiStudioStore store=new UiStudioStore(new AndroidPreferenceStore(this),PlayerUiConfig.KEY,PlayerUiConfig.defaultJson(),PlayerUiConfig::canonicalJson);
        android.widget.LinearLayout box=new android.widget.LinearLayout(this);box.setOrientation(1);box.setPadding(UiStyle.dp(this,12),0,UiStyle.dp(this,12),0);
        android.widget.TextView help=new android.widget.TextView(this);help.setText("Dán JSON v2 hoặc v1. Áp dụng thay đổi View native; không mở lại video. Sao chép để xuất hoặc lưu bản dự phòng.");box.addView(help);
        android.widget.EditText input=new android.widget.EditText(this);input.setTextSize(12);input.setTypeface(android.graphics.Typeface.MONOSPACE);input.setGravity(android.view.Gravity.TOP);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(56000)});box.addView(input,new android.widget.LinearLayout.LayoutParams(-1,UiStyle.dp(this,280)));
        android.widget.TextView error=new android.widget.TextView(this);error.setTextColor(0xffd32f2f);box.addView(error);
        try{input.setText(store.current().json);}catch(Exception e){error.setText("Không đọc được cấu hình");return;}
        android.widget.Button backup=new android.widget.Button(this);backup.setText("Khôi phục cấu hình trước");backup.setAllCaps(false);box.addView(backup);
        backup.setOnClickListener(v->{try{input.setText(store.previous().json);error.setText("");}catch(Exception e){error.setText("Chưa có cấu hình trước");}});
        androidx.appcompat.app.AlertDialog dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(UiStyle.material(this)).setTitle("BiliDub UI Studio · JSON").setView(box)
            .setPositiveButton("Áp dụng",null).setNeutralButton("Mặc định",null).setNegativeButton("Đóng",null).create();
        UiStyle.show(this,dialog);if(!dialog.isShowing())return;
        dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{try{input.setText(store.defaults().json);error.setText("");}catch(Exception e){error.setText("Không đọc được mặc định");}});
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{store.apply(store.parse(input.getText().toString()),this::applyStudioLayout);dialog.dismiss();}
            catch(Exception e){error.setText("Cấu hình lỗi: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
        });
    }
    private void applyStudioLayout(){home.applyUiLayout();browse.applyUiLayout();if(player!=null)player.reloadUiFromStudio();}
    private TtsPreview voicePreview;
    public void stopVoicePreview(){if(voicePreview!=null)voicePreview.cancel();}
    public void runVoicePreview(java.util.function.BiConsumer<String,Boolean> message){if(voicePreview!=null)voicePreview.start(message);}
    private void preview(){if(player!=null){player.previewFromSettings();return;}runVoicePreview((message,done)->{home.message(message);if(done)BridgeLog.add(message);});}
    @Override public void onBackPressed(){if(player!=null)player.onBackPressed();else if(!browse.back())super.onBackPressed();}
    private void lifecycleTrace(String event){
        if(new AndroidPreferenceStore(this).get(PreferenceStore.DEEP_DIAGNOSTICS))BridgeLog.add("Perf · Activity #"+Integer.toHexString(System.identityHashCode(this))+" · "+event+" pip="+isInPictureInPictureMode());
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){if(player!=null&&player.wordTouch(e))return true;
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
    @Override protected void onResume(){super.onResume();resumed=true;home.refresh();if(player!=null)player.onResume();else browse.active(true);}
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

