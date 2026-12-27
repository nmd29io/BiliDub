package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.subtitle_asr.AsrModelsActivity;
import io.nmd29.wvttsbridge.shell.MainActivity;
import io.nmd29.wvttsbridge.playback.PlayerSessionAccess;
import io.nmd29.wvttsbridge.playback.ServicePlayerSessionAccess;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.R;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Single runtime screen. One operation at a time, shared lifecycle and status. */
public final class RuntimeManagerActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    private final EnumMap<RuntimeModule,Card> cards=new EnumMap<>(RuntimeModule.class);
    private final PlayerSessionAccess<android.view.Surface> sessions=new ServicePlayerSessionAccess();
    private PiperCatalog.Job task;
    private Button cancel,continueButton,asr,models;
    private ProgressBar progress;
    private TextView status;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(LinearLayout parent,String value,int size){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,dp(4),0,dp(4));parent.addView(t);return t;
    }
    private Button button(LinearLayout parent,String name,Runnable action,boolean row){
        Button b=UiStyle.action(this);b.setText(name);b.setAllCaps(false);b.setMinHeight(dp(UiStyle.uiNumber(this,"managerButtonDp")));b.setOnClickListener(v->action.run());
        parent.addView(b,row?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void divider(LinearLayout root){View line=new View(this);line.setBackgroundColor(0x33777777);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(0,dp(12),0,dp(12));root.addView(line,p);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);UiStyle.window(this);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(UiStyle.bg(this));LinearLayout root=new LinearLayout(this);root.setOrientation(1);int pad=dp(UiStyle.uiNumber(this,"managerPaddingDp"));root.setPadding(pad,dp(12),pad,dp(16));scroll.addView(root);setContentView(scroll);
        label(root,"Quản lý runtime",24);
        label(root,"Cài một lần, giữ lại khi cập nhật BiliDub.",14);
        status=label(root,"",14);status.setVisibility(View.GONE);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);root.addView(progress);
        cancel=button(root,"Hủy tác vụ",()->{if(task!=null){task.cancel();cancel.setEnabled(false);status.setText("Đang hủy…");}},false);
        View[] moduleNodes=new View[3];
        for(RuntimeModule module:RuntimeModule.values()){
            LinearLayout group=new LinearLayout(this);group.setOrientation(1);root.addView(group);moduleNodes[module.ordinal()]=group;
            divider(group);cards.put(module,new Card(group,module));
            if(module==RuntimeModule.PIPER)models=button(group,"Quản lý model Piper",()->TtsChoices.piperModels(this),false);
        }
        LinearLayout sherpa=new LinearLayout(this);sherpa.setOrientation(1);root.addView(sherpa);moduleNodes[2]=sherpa;
        divider(sherpa);label(sherpa,"Sherpa-ONNX · TTS / ASR / VAD",18);asr=button(sherpa,"Runtime dùng chung và model ASR",()->startActivity(new Intent(this,AsrModelsActivity.class)),false);
        UiStyle.orderViews(root,"runtime.modules",moduleNodes);
        continueButton=button(root,"Mở video",this::continueVideo,false);
        button(root,"Quay lại",this::onBackPressed,false);refresh();
        if("PIPER".equals(getIntent().getStringExtra("module")))scroll.post(()->scroll.smoothScrollTo(0,((View)cards.get(RuntimeModule.PIPER).heading.getParent()).getTop()+cards.get(RuntimeModule.PIPER).heading.getTop()));
    }
    public static Intent piperIntent(Context c){return new Intent(c,RuntimeManagerActivity.class).putExtra("module","PIPER");}
    @Override protected void onResume(){super.onResume();refresh();}
    private final class Card {
        final RuntimeModule module;
        final TextView heading,state;
        final Button primary,more;
        Card(LinearLayout root,RuntimeModule module){
            this.module=module;heading=label(root,module.title+" · "+module.version,18);state=label(root,"",14);
            LinearLayout actions=new LinearLayout(RuntimeManagerActivity.this);root.addView(actions);
            primary=button(actions,"",()->primaryAction(this),true);
            more=button(actions,"Tùy chọn ⋮",()->options(this),true);UiStyle.orderViews(actions,"runtime.actions",primary,more);
        }
        void refresh(){
            boolean installed=module.installed(RuntimeManagerActivity.this),bundled=module.bundled(RuntimeManagerActivity.this),supported=MpvRuntime.supported();
            state.setText(!supported?"Không hỗ trợ ARM64":bundled?"Đã tích hợp":module.damaged()?"Runtime lỗi · cần sửa":installed&&module==RuntimeModule.MPV&&MpvRuntime.restartRequired()?"Đã cài · buộc dừng app rồi mở lại":installed?String.format(Locale.US,"Đã cài · %.1f MiB",module.bytes(RuntimeManagerActivity.this)/1048576d):"Chưa cài");
            primary.setText(bundled?"Đã tích hợp":module.damaged()?"Sửa runtime":installed?"Kiểm tra":"Tải · "+module.downloadSize);
            primary.setEnabled(task==null&&supported&&!bundled);more.setEnabled(task==null&&supported&&!bundled);
        }
    }
    private void refresh(){
        if(cancel==null)return;
        for(Card c:cards.values())c.refresh();
        boolean busy=task!=null;models.setEnabled(!busy);asr.setEnabled(!busy);
        cancel.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setEnabled(busy);progress.setVisibility(busy?View.VISIBLE:View.GONE);
        continueButton.setVisibility(MpvRuntime.available(this)&&getIntent().getStringExtra("raw")!=null?View.VISIBLE:View.GONE);continueButton.setEnabled(!busy&&MpvRuntime.usable(this));
    }
    private void primaryAction(Card c){
        if(c.module.damaged()||!c.module.installed(this)){
            if(!safeMutation())return;
            new AlertDialog.Builder(this).setTitle("Tải "+c.module.title+"?").setMessage("Dung lượng tải "+c.module.downloadSize+". Xác minh SHA-256 trước khi cài.").setPositiveButton("Tải",(d,i)->download(c)).setNegativeButton("Hủy",null).show();
        }else run(c,"Đang kiểm tra…",j->c.module.verify(this),"Runtime hợp lệ",true,false);
    }
    private boolean safeMutation(){
        if(task!=null)return false;
        if(sessions.currentMedia()!=null||RuntimeAccess.busy()){status.setText("Đóng video hoặc đợi tác vụ hiện tại trước khi thay đổi runtime.");status.setVisibility(View.VISIBLE);Toast.makeText(this,status.getText(),Toast.LENGTH_SHORT).show();return false;}return true;
    }
    private void options(Card c){
        ArrayList<String> choices=new ArrayList<>();choices.add("Nhập gói ZIP");if(c.module.directory(this).exists())choices.add("Xóa runtime");
        new AlertDialog.Builder(this).setTitle(c.module.title).setItems(choices.toArray(new String[0]),(d,i)->{
            if(!safeMutation())return;
            if(i==0){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),20+c.module.ordinal());}catch(Exception e){status.setText("Không mở được trình chọn tệp");status.setVisibility(View.VISIBLE);}}
            else new AlertDialog.Builder(this).setTitle("Xóa "+c.module.title+"?").setMessage("Giữ nguyên model, lịch sử và cache. Cần cài lại runtime để sử dụng.").setPositiveButton("Xóa",(x,y)->{if(safeMutation())run(c,"Đang xóa…",j->c.module.remove(this),"Đã xóa runtime",false,false);}).setNegativeButton("Hủy",null).show();
        }).show();
    }
    private void download(Card c){
        if(!safeMutation())return;
        run(c,"Đang tải…",j->c.module.download(this,j,(n,t)->runOnUiThread(()->{
            if(task!=j||isDestroyed()||j.canceled)return;progress.setIndeterminate(false);progress.setProgress((int)(100*n/Math.max(1,t)));status.setText(String.format(Locale.US,"%s · %.1f / %.1f MiB",c.module.title,n/1048576d,t/1048576d));
        })),"Đã sẵn sàng",false,true);
    }
    public interface Work {void run(PiperCatalog.Job j)throws Exception;}
    private void run(Card c,String message,Work work,String success,boolean verification,boolean resumeVideo){
        if(task!=null)return;boolean mutation=!verification;if(mutation&&!RuntimeAccess.beginMutation(sessions.currentMedia()!=null)){status.setText("Runtime đang được sử dụng");status.setVisibility(View.VISIBLE);return;}PiperCatalog.Job j=new PiperCatalog.Job();task=j;status.setText(c.module.title+" · "+message);status.setVisibility(View.VISIBLE);refresh();progress.setIndeterminate(true);
        new Thread(()->{
            String result;boolean ok=false;
            try{j.check();work.run(j);ok=true;result=success;}catch(Exception|LinkageError e){result=j.canceled?"Đã hủy":"Lỗi: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage().replaceAll("https?://\\S+","[URL]"));}
            if(ok)c.module.setDamaged(false);else if(verification&&!j.canceled)c.module.setDamaged(true);
            if(mutation)RuntimeAccess.endMutation();
            if(ok&&mutation&&c.module==RuntimeModule.PIPER&&PiperRuntime.available(this))PiperRuntime.migrateInstalled(this);
            final boolean done=ok;final String note=result;
            runOnUiThread(()->{if(isDestroyed()||isFinishing()||task!=j)return;
                task=null;
                status.setText(c.module.title+" · "+note);Toast.makeText(this,status.getText(),Toast.LENGTH_SHORT).show();refresh();
                if(done&&resumeVideo&&c.module==RuntimeModule.MPV)continueVideo();
            });
        },"runtime-"+c.module.name().toLowerCase(Locale.ROOT)).start();
    }
    private void continueVideo(){
        String raw=getIntent().getStringExtra("raw");if(raw!=null&&task==null&&MpvRuntime.usable(this)){Intent next=new Intent(this,MainActivity.class).putExtra("raw",raw);double at=getIntent().getDoubleExtra("resumeAt",-1);if(at>=0)next.putExtra("resumeAt",at);startActivity(next);overridePendingTransition(0,0);finish();}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);int index=code-20;
        if(index<0||index>=RuntimeModule.values().length||result!=RESULT_OK||data==null||data.getData()==null||!safeMutation())return;
        Card c=cards.get(RuntimeModule.values()[index]);Uri uri=data.getData();
        run(c,"Đang xác minh…",j->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Không đọc được ZIP");c.module.install(this,in,j);}},"Đã sẵn sàng",false,true);
    }
    @Override public void onBackPressed(){if(task!=null){Toast.makeText(this,"Hủy tác vụ trước khi quay lại",Toast.LENGTH_SHORT).show();return;}super.onBackPressed();}
    @Override protected void onDestroy(){if(task!=null)task.cancel();super.onDestroy();}
}
