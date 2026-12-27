package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.PiperCatalog;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.R;

import android.app.*;
import android.os.Bundle;
import android.content.DialogInterface;
import android.widget.*;
import android.view.*;
import java.util.*;
import java.io.*;

public final class AsrModelsActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final PiperCatalog.JobSlot slot=new PiperCatalog.JobSlot();
    private AlertDialog loading;
    private TextView message;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setTextSize(size);t.setText(s);return t;}
    private Button button(String s,Runnable r){Button b=UiStyle.action(this);b.setAllCaps(false);b.setMinHeight(dp(UiStyle.uiNumber(this,"managerButtonDp")));b.setText(s);b.setOnClickListener(v->r.run());return b;}
    @Override protected void onCreate(Bundle b){super.onCreate(b);UiStyle.window(this);render("");}
    private void render(String note){
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(UiStyle.bg(this));LinearLayout body=new LinearLayout(this);body.setOrientation(1);int pad=dp(UiStyle.uiNumber(this,"managerPaddingDp"));body.setPadding(pad,dp(18),pad,dp(16));scroll.addView(body);setContentView(scroll);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("Nhận dạng âm thanh",24);title.setTypeface(null,android.graphics.Typeface.BOLD);head.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button close=button("Đóng",this::finish);head.addView(close);UiStyle.orderViews(head,"asr.header",title,close);body.addView(head);
        body.addView(text("Tự nhận dạng khi video không có phụ đề · cấu hình áp dụng từ video tiếp theo",14));
        AsrConfig config=AsrConfig.read(this);
        body.addView(button("ASR · "+("api".equals(config.mode)?"API tùy chỉnh":"offline".equals(config.mode)?"Sherpa-ONNX offline":"Tắt"),this::configure));
        body.addView(button("Ngôn ngữ · "+config.languageLabel(),this::chooseLanguage));
        body.addView(text(config.summary(this),14));
        boolean runtime=AsrRuntime.installed(this);
        body.addView(button( "Sherpa TTS / ASR / VAD "+AsrRuntime.VERSION+" · "+(runtime?"Đã cài":"Tải riêng (40 MiB)"),()->{if(runtime)new AlertDialog.Builder(this).setTitle("Runtime đã cài").setMessage("Xóa runtime sẽ dừng cả giọng Piper, ASR offline và VAD. Các model vẫn được giữ lại.").setPositiveButton("Xóa",(d,w)->{if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa runtime");return;}if(!ModelMemory.removeSherpa(this,ok->{if(!isDestroyed())render(ok?"Đã xóa runtime":"Không xóa được runtime");}))render("Dừng video trước khi xóa runtime");}).setNegativeButton("Đóng",null).show();else downloadRuntime();}));
        android.widget.CompoundButton vad=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(this));vad.setText("VAD · chỉ nhận dạng đoạn có tiếng nói");vad.setChecked(config.vad);body.addView(vad);
        vad.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(this).edit().putBoolean("asrVad",on).apply();ModelMemory.asrSettingsChanged(this);});
        boolean vadInstalled=AsrVad.installed(this);
        body.addView(button("Silero VAD · "+(vadInstalled?"Đã cài":"Tải model (629 KiB)"),()->{
            if(slot.busy())return;
            if(vadInstalled)new AlertDialog.Builder(this).setTitle("Model Silero VAD").setMessage("Xóa riêng model VAD, giữ ASR và Piper.").setPositiveButton("Xóa",(d,i)->{if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa model");return;}changeFiles(()->AsrVad.file(this).delete(),"Đã xóa model VAD");}).setNegativeButton("Đóng",null).show();
            else new AlertDialog.Builder(this).setTitle("Tải Silero VAD?").setMessage("Model 629 KiB, chạy offline bằng Sherpa đã cài. Không tách nhạc khỏi lời thoại.").setPositiveButton("Tải",(d,i)->downloadVad()).setNegativeButton("Hủy",null).show();
        }));
        body.addView(text(vadInstalled?(runtime?"VAD dùng khi bật · áp dụng từ video tiếp theo":"Cần cài Sherpa runtime để dùng VAD"):"Chưa tải VAD · nhận dạng như trước, không chặn phát video.",13));
        message=text(note,14);body.addView(message);
        View[] configNodes=new View[8];for(int i=0;i<8;i++)configNodes[i]=body.getChildAt(i+2);UiStyle.orderViews(body,"asr.configuration",configNodes);
        try{
            List<AsrModels.Pack> packs=AsrModels.list(this);File root=AsrModels.root(this);long used=0;int count=0;
            for(AsrModels.Pack p:packs)if(AsrModels.installed(root,p)){used+=p.size;count++;}
            body.addView(text(count+" gói đã cài · "+(used/1048576)+" MiB",14));
            for(AsrModels.Pack p:packs){
                boolean installed=AsrModels.installed(root,p),compatible=AsrConfig.compatible(p,config.language);
                LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(12),0,dp(12));
                LinearLayout info=new LinearLayout(this);info.setOrientation(1);TextView label=text(p.name,17);label.setTypeface(null,android.graphics.Typeface.BOLD);info.addView(label);
                info.addView(text(p.languages+" · "+p.mode,14));if(!compatible)info.addView(text("Không hỗ trợ ngôn ngữ đang chọn",13));info.addView(text((p.size/1048576)+" MiB · "+(installed?"Đã cài":"Chưa cài"),13));row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                Button choose=null;if(installed){choose=button(p.id.equals(config.model)?"Đang chọn":"Chọn",()->{TtsChoices.prefs(this).edit().putString("asrModel",p.id).apply();ModelMemory.asrSettingsChanged(this);render("Đã chọn "+p.name);});choose.setEnabled(compatible);row.addView(choose); }
                Button operation=button(installed?"Xóa":"Tải",()->{if(slot.busy())return;if(installed)new AlertDialog.Builder(this).setTitle("Xóa "+p.name+"?").setMessage("Chỉ xóa file ASR đã tải, không ảnh hưởng TTS.").setPositiveButton("Xóa",(d,i)->{if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa model");return;}changeFiles(()->AsrModels.delete(root,p),"Đã xóa "+p.name);}).setNegativeButton("Hủy",null).show();else confirm(p);});row.addView(operation);UiStyle.orderViews(row,"asr.modelRow",info,choose,operation);
                body.addView(row);View line=new View(this);line.setBackgroundColor(0x33777777);body.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
            }
        }catch(Exception e){message.setText("Lỗi danh mục ASR · "+e.getMessage());}
    }
    private void changeFiles(Runnable change,String note){
        if(!ModelMemory.changeAsrFiles(change,()->{if(!isDestroyed()&&!isFinishing())render(note);}))render("Dừng video trước khi thay đổi model");
    }
    private void configure(){
        AsrConfig c=AsrConfig.read(this);
        String[] labels={"Sherpa-ONNX offline (ưu tiên)","API tương thích OpenAI","Tắt ASR"},values={"offline","api","off"};
        new AlertDialog.Builder(this).setTitle("Nguồn ASR").setSingleChoiceItems(labels,java.util.Arrays.asList(values).indexOf(c.mode),(d,i)->{
            d.dismiss();if(i==1){editApi();return;}TtsChoices.prefs(this).edit().putString("asrMode",values[i]).apply();ModelMemory.asrSettingsChanged(this);render("");
        }).setNegativeButton("Đóng",null).show();
    }
    private void chooseLanguage(){
        String[] langs=AsrConfig.LANGUAGES;
        new AlertDialog.Builder(this).setTitle("Ngôn ngữ âm thanh").setSingleChoiceItems(AsrConfig.LANGUAGE_LABELS,java.util.Arrays.asList(langs).indexOf(AsrConfig.read(this).language),(d,i)->{
            TtsChoices.prefs(this).edit().putString("asrLanguage",langs[i]).apply();ModelMemory.asrSettingsChanged(this);d.dismiss();render("");
        }).setNegativeButton("Đóng",null).show();
    }
    private void editApi(){
        AsrConfig c=AsrConfig.read(this);LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),dp(8));
        box.addView(text("Âm thanh ngắn sẽ gửi đến API bạn cấu hình. Không tự chuyển từ offline sang API.",14));
        EditText url=new EditText(this),model=new EditText(this),key=new EditText(this);
        url.setSingleLine();url.setHint("HTTPS Base URL /v1");url.setText(c.url);box.addView(url);
        model.setSingleLine();model.setHint("Model ASR");model.setText(c.apiModel);box.addView(model);
        key.setSingleLine();key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setHint("API key (để trống nếu không cần)");
        try{if(!c.url.isEmpty())key.setText(ApiSecret.readAsr(this,c.url));}catch(Exception ignored){}box.addView(key);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("API nhận dạng").setView(box).setPositiveButton("Lưu và chọn",null).setNegativeButton("Hủy",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            String u=url.getText().toString().trim(),m=model.getText().toString().trim();AsrConfig.endpoint(u);if(!Settings.validModel(m))throw new IllegalArgumentException("Model không hợp lệ");
            ApiSecret.saveAsr(this,u,key.getText().toString().trim());
            TtsChoices.prefs(this).edit().putString("asrMode","api").putString("asrUrl",u).putString("asrApiModel",m).apply();ModelMemory.asrSettingsChanged(this);d.dismiss();render("Đã lưu API ASR");
        }catch(Exception e){url.setError("Kiểm tra URL, model và key");}});
    }
    private void downloadVad(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        ProgressDialog d=new ProgressDialog(this);d.setTitle("Silero VAD");d.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);d.setMax(1000);d.setCancelable(false);d.setButton(DialogInterface.BUTTON_NEGATIVE,"Hủy",(x,i)->task.cancel());loading=d;d.show();
        worker.execute(()->{String result;try{AsrVad.install(getApplicationContext(),task,(bytes,total)->runOnUiThread(()->{if(d.isShowing())d.setProgress((int)(bytes*1000/AsrVad.SIZE));}));result="Đã cài Silero VAD · có thể dùng từ video tiếp theo";}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi tải model VAD";}final String note=result;runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;d.dismiss();loading=null;if(note.startsWith("Đã cài"))ModelMemory.asrSettingsChanged(this);render(note);});});
    }
    private void downloadRuntime(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        ProgressDialog d=new ProgressDialog(this);d.setTitle("Runtime Sherpa-ONNX");d.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);d.setMax(1000);d.setCancelable(false);d.setButton(DialogInterface.BUTTON_NEGATIVE,"Hủy",(x,i)->task.cancel());loading=d;d.show();
        worker.execute(()->{String result;try{AsrRuntime.install(getApplicationContext(),task,(bytes,total)->runOnUiThread(()->{if(d.isShowing())d.setProgress((int)(bytes*1000/AsrRuntime.AAR_SIZE));}));result="Đã cài runtime";ModelMemory.preload(getApplicationContext());PiperRuntime.migrateInstalled(getApplicationContext());}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi cài runtime";}final String note=result;runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;d.dismiss();loading=null;render(note);});});
    }
    private void confirm(AsrModels.Pack p){
        new AlertDialog.Builder(this).setTitle("Tải "+p.name+"?").setMessage(p.languages+"\n"+p.parts.size()+" file · "+(p.size/1048576)+" MiB. Chỉ lưu trên máy, dùng khi chọn Sherpa offline.").setPositiveButton("Tải",(d,i)->download(p)).setNegativeButton("Hủy",null).show();
    }
    private void download(AsrModels.Pack p){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(22),dp(12),dp(22),dp(12));
        TextView status=text("Đang chuẩn bị tải…",14);box.addView(status);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);box.addView(bar);
        AlertDialog progress=new AlertDialog.Builder(this).setTitle(p.name).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        loading=progress;progress.show();progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{task.cancel();status.setText("Đang hủy…");progress.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        File root=AsrModels.root(getApplicationContext());BridgeLog.add("ASR · bắt đầu tải "+p.name);
        worker.execute(()->{
            try{
                AsrModels.install(root,p,task,(part,i,n,bytes,total)->runOnUiThread(()->{if(task.canceled||!progress.isShowing())return;bar.setProgress((int)(bytes*1000/total));status.setText("File "+i+"/"+n+" · "+part+"\n"+String.format(Locale.US,"%.1f / %.1f MiB",bytes/1048576.0,total/1048576.0));}));
                runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;ModelMemory.asrSettingsChanged(this);render("Đã cài "+p.name);BridgeLog.add("ASR · đã cài "+p.name);});
            }catch(Exception e){runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;String error=task.canceled?"Đã hủy tải":"Lỗi tải ASR · "+e.getMessage();render(error);BridgeLog.add(error);if(!task.canceled&&!isFinishing())new AlertDialog.Builder(this).setTitle("Không tải được model").setMessage(error).setPositiveButton("Thử lại",(d,i)->download(p)).setNegativeButton("Đóng",null).show();});}
        });
    }
    @Override protected void onDestroy(){slot.cancel();if(loading!=null)loading.dismiss();worker.shutdownNow();super.onDestroy();}
}
