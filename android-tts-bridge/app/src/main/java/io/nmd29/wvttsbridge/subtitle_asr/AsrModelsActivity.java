package io.nmd29.wvttsbridge.subtitle_asr;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.ModelManager;
import io.nmd29.wvttsbridge.runtime.ModelEntry;
import io.nmd29.wvttsbridge.runtime.ModelCard;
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
    public static boolean enabled(android.content.Context c){return !"off".equals(TtsChoices.prefs(c).getString("asrMode","offline"));}
    /** Explicit ASR source selection may enable the engine without restarting the old source. */
    public static void enableForSelection(android.content.Context c){
        android.content.SharedPreferences p=TtsChoices.prefs(c);
        if("off".equals(p.getString("asrMode","offline"))){
            String last=p.getString("asrLastMode","offline");
            p.edit().putString("asrMode","api".equals(last)?"api":"offline").apply();
            ModelMemory.asrSettingsChanged(c);
        }
    }
    private static void changed(android.content.Context c){PlaybackService.refreshAsr();ModelMemory.asrSettingsChanged(c);}
    public static void toggle(Activity a,Runnable done){
        android.content.SharedPreferences p=TtsChoices.prefs(a);String mode=p.getString("asrMode","offline");
        if("off".equals(mode))p.edit().putString("asrMode",p.getString("asrLastMode","offline")).apply();
        else p.edit().putString("asrLastMode",mode).putString("asrMode","off").apply();
        changed(a);done.run();
    }
    public static void quick(Activity a,Runnable done){
        AsrConfig config=AsrConfig.read(a);
        LinearLayout body=SettingsUi.column(a);SettingsUi.contentPadding(body,0);ScrollView scroll=new ScrollView(a);scroll.addView(body);
        com.google.android.material.bottomsheet.BottomSheetDialog sheet=UiDialogs.sheet(a,"Nhận dạng âm thanh",scroll,null);
        SettingsUi.menuCard(body,"Ngôn ngữ nhận dạng",config.languageLabel(),"asr",false,false,()->{sheet.dismiss();
            UiDialogs.menu(a).setTitle("Ngôn ngữ ASR").setSingleChoiceItems(AsrConfig.LANGUAGE_LABELS,Arrays.asList(AsrConfig.LANGUAGES).indexOf(config.language),(dialog,k)->{TtsChoices.prefs(a).edit().putString("asrLanguage",AsrConfig.LANGUAGES[k]).apply();changed(a);dialog.dismiss();done.run();}).show();
        });
        SettingsUi.menuCard(body,"Model offline đã cài",config.model,"runtime",false,false,()->{sheet.dismiss();
            try{List<AsrModels.Pack> packs=new ArrayList<>();for(AsrModels.Pack p:AsrModels.list(a))if(AsrConfig.compatible(p,config.language)&&AsrModels.installed(AsrModels.root(a),p))packs.add(p);
                if(packs.isEmpty()){a.startActivity(ModelManager.intent(a,ModelManager.Page.ASR));return;}
                String[] names=new String[packs.size()];int selected=-1;for(int k=0;k<names.length;k++){names[k]=packs.get(k).name;if(packs.get(k).id.equals(config.model))selected=k;}
                UiDialogs.menu(a).setTitle("Model ASR đã cài").setSingleChoiceItems(names,selected,(dialog,k)->{TtsChoices.prefs(a).edit().putString("asrModel",packs.get(k).id).putString("asrMode","offline").apply();changed(a);dialog.dismiss();done.run();}).show();
            }catch(Exception e){Toast.makeText(a,"Không đọc được model",Toast.LENGTH_SHORT).show();}
        });
        SettingsUi.section(body,"Bộ lọc âm thanh");LinearLayout filters=SettingsUi.card(body);
        com.google.android.material.materialswitch.MaterialSwitch classifier=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(a));SettingsUi.decorateSwitch(classifier);classifier.setText("CED-mini"+(AsrClassifier.installed(a)?"":" · Chưa cài"));classifier.setChecked(config.classifier);classifier.setEnabled(AsrClassifier.installed(a));filters.addView(classifier);
        classifier.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(a).edit().putBoolean("asrClassifier",on).apply();changed(a);done.run();});
        com.google.android.material.materialswitch.MaterialSwitch vad=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(a));SettingsUi.decorateSwitch(vad);vad.setText("VAD · phát hiện tiếng nói");vad.setChecked(config.vad);filters.addView(vad);
        vad.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(a).edit().putBoolean("asrVad",on).apply();changed(a);done.run();});
        SettingsUi.menuCard(body,"Quản lý model / API","","settings",false,false,()->{sheet.dismiss();a.startActivity(ModelManager.intent(a,ModelManager.Page.ASR));});
        UiDialogs.show(a,sheet);
    }
    private final Map<String,Runnable> modelActions=new HashMap<>();
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final PiperCatalog.JobSlot slot=new PiperCatalog.JobSlot();
    private AlertDialog loading;
    private TextView message;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setTextSize(size);t.setText(s);return t;}
    private Button button(String s,Runnable r){Button b=UiStyle.action(this);b.setAllCaps(false);b.setMinHeight(dp(48));b.setText(s);b.setOnClickListener(v->r.run());return b;}
    @Override protected void onCreate(Bundle b){super.onCreate(b);UiStyle.window(this);render("");if(b==null){Runnable action=modelActions.get(getIntent().getStringExtra("modelId"));if(action!=null)getWindow().getDecorView().post(()->{if(!isFinishing()&&!isDestroyed())action.run();});}}
    private void render(String note){
        modelActions.clear();
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(UiStyle.bg(this));LinearLayout screenRoot=SettingsUi.column(this);scroll.addView(screenRoot);SettingsUi.screen(this,scroll,"Nhận dạng âm thanh");
        AsrConfig config=AsrConfig.read(this);
        SettingsUi.section(screenRoot,"Nguồn và ngôn ngữ");LinearLayout body=SettingsUi.card(screenRoot);
        body.addView(text(config.summary(this),15));
        body.addView(button("ASR · "+("api".equals(config.mode)?"API tùy chỉnh":"offline".equals(config.mode)?"Sherpa-ONNX offline":"Tắt"),this::configure));
        body.addView(button("Ngôn ngữ · "+config.languageLabel(),this::chooseLanguage));
        body.addView(text("Tự nhận dạng khi video không có phụ đề",13));
        SettingsUi.section(screenRoot,"Runtime");body=SettingsUi.card(screenRoot);
        boolean runtime=AsrRuntime.installed(this);boolean staticRuntime=AsrRuntime.staticInstalled(this);
        Button sherpaButton=button( "Sherpa TTS / ASR / VAD "+AsrRuntime.VERSION+" · "+(staticRuntime?"Đã cài (static)":runtime?"Đang dùng chung ONNX · tải static dự phòng":"Tải riêng (40 MiB)"),()->{if(staticRuntime)UiDialogs.alert(this).setTitle("Runtime đã cài").setMessage("Xóa runtime sẽ dừng cả giọng Piper, ASR offline và VAD. Các model vẫn được giữ lại.").setPositiveButton("Xóa",(d,w)->{if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa runtime");return;}if(!ModelMemory.removeSherpa(this,ok->{if(!isDestroyed())render(ok?"Đã xóa runtime":"Không xóa được runtime");}))render("Dừng video trước khi xóa runtime");}).setNegativeButton("Đóng",null).show();else downloadRuntime();});body.addView(sherpaButton);modelActions.put("sherpa",sherpaButton::performClick);
        SettingsUi.section(screenRoot,"VAD và bộ lọc");body=SettingsUi.card(screenRoot);
        android.widget.CompoundButton vad=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(this));SettingsUi.decorateSwitch(vad);vad.setText("VAD · chỉ nhận dạng đoạn có tiếng nói");vad.setChecked(config.vad);body.addView(vad);
        vad.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(this).edit().putBoolean("asrVad",on).apply();changed(this);});
        boolean vadInstalled=AsrVad.installed(this);
        Button vadButton=button("Silero VAD · "+(vadInstalled?"Đã cài":"Tải model (629 KiB)"),()->{
            if(slot.busy())return;
            if(vadInstalled)UiDialogs.alert(this).setTitle("Model Silero VAD").setMessage("Xóa riêng model VAD, giữ ASR và Piper.").setPositiveButton("Xóa",(d,i)->{if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa model");return;}changeFiles(()->AsrVad.file(this).delete(),"Đã xóa model VAD");}).setNegativeButton("Đóng",null).show();
            else UiDialogs.alert(this).setTitle("Tải Silero VAD?").setMessage("Model 629 KiB, chạy offline bằng Sherpa đã cài. Không tách nhạc khỏi lời thoại.").setPositiveButton("Tải",(d,i)->downloadVad()).setNegativeButton("Hủy",null).show();
        });body.addView(vadButton);modelActions.put("vad",vadButton::performClick);
        body.addView(text(vadInstalled?(runtime?"VAD dùng khi bật · áp dụng từ video tiếp theo":"Cần cài Sherpa runtime để dùng VAD"):"Chưa tải VAD · nhận dạng như trước, không chặn phát video.",13));
        boolean cedInstalled=AsrClassifier.installed(this);
        android.widget.CompoundButton ced=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(this));
        SettingsUi.decorateSwitch(ced);ced.setText("CED-mini INT8 · lọc âm thanh phi ngôn ngữ");ced.setChecked(config.classifier);ced.setEnabled(cedInstalled);body.addView(ced);
        ced.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(this).edit().putBoolean("asrClassifier",on).apply();changed(this);});
        Button cedButton=button("CED-mini · "+(cedInstalled?"Đã cài":"Tải model (10 MB)"),()->{
            if(slot.busy())return;
            if(cedInstalled)UiDialogs.alert(this).setTitle("Xóa CED-mini?").setPositiveButton("Xóa",(d,i)->changeFiles(()->{AsrClassifier.file(this).delete();TtsChoices.prefs(this).edit().putBoolean("asrClassifier",false).apply();},"Đã xóa CED-mini")).setNegativeButton("Đóng",null).show();
            else downloadCed();
        });body.addView(cedButton);modelActions.put("classifier",cedButton::performClick);
        body.addView(text("Chạy offline bằng cùng Sherpa. Có thể bỏ sót lời nói; tắt bộ lọc nếu cần.",13));
        SettingsUi.section(screenRoot,"Model nhận dạng");body=SettingsUi.card(screenRoot);
        message=text(note,14);body.addView(message);
        try{
            List<AsrModels.Pack> packs=AsrModels.list(this);File root=AsrModels.root(this);long used=0;int count=0;
            for(AsrModels.Pack p:packs)if(AsrModels.installed(root,p)){used+=p.size;count++;}
            body.addView(text(count+" gói đã cài · "+(used/1048576)+" MiB",14));
            for(AsrModels.Pack p:packs){
                ModelEntry item=AsrModels.entry(this,p,config);
                Runnable action=()->packActions(p);
                modelActions.put(p.id,action);
                ModelCard.add(body,item,"asr",action);
            }
        }catch(Exception e){message.setText("Lỗi danh mục ASR · "+e.getMessage());}
    }
    private void packActions(AsrModels.Pack p){
        if(slot.busy())return;
        File root=AsrModels.root(this);
        if(!AsrModels.installed(root,p)){confirm(p);return;}
        AsrConfig config=AsrConfig.read(this);
        List<String> labels=new ArrayList<>();
        boolean compatible=AsrConfig.compatible(p,config.language);
        if(compatible)labels.add("Chọn model");
        labels.add("Xóa model");
        UiDialogs.menu(this).setTitle(p.name).setItems(labels.toArray(new String[0]),(d,i)->{
            if("Chọn model".equals(labels.get(i))){
                TtsChoices.prefs(this).edit().putString("asrModel",p.id).apply();changed(this);render("Đã chọn "+p.name);
            }else UiDialogs.alert(this).setTitle("Xóa "+p.name+"?").setMessage("Chỉ xóa file ASR đã tải, không ảnh hưởng TTS.").setPositiveButton("Xóa",(x,y)->{
                if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa model");return;}
                changeFiles(()->AsrModels.delete(root,p),"Đã xóa "+p.name);
            }).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Đóng",null).show();
    }
    private void changeFiles(Runnable change,String note){
        if(!ModelMemory.changeAsrFiles(change,()->{if(!isDestroyed()&&!isFinishing())render(note);}))render("Dừng video trước khi thay đổi model");
    }
    private void configure(){
        AsrConfig c=AsrConfig.read(this);
        String[] labels={"Sherpa-ONNX offline (ưu tiên)","API tương thích OpenAI","Tắt ASR"},values={"offline","api","off"};
        UiDialogs.menu(this).setTitle("Nguồn ASR").setSingleChoiceItems(labels,java.util.Arrays.asList(values).indexOf(c.mode),(d,i)->{
            d.dismiss();if(i==1){editApi();return;}TtsChoices.prefs(this).edit().putString("asrMode",values[i]).apply();changed(this);render("");
        }).setNegativeButton("Đóng",null).show();
    }
    private void chooseLanguage(){
        String[] langs=AsrConfig.LANGUAGES;
        UiDialogs.menu(this).setTitle("Ngôn ngữ âm thanh").setSingleChoiceItems(AsrConfig.LANGUAGE_LABELS,java.util.Arrays.asList(langs).indexOf(AsrConfig.read(this).language),(d,i)->{
            TtsChoices.prefs(this).edit().putString("asrLanguage",langs[i]).apply();changed(this);d.dismiss();render("");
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
        AlertDialog d=UiDialogs.form(this).setTitle("API nhận dạng").setView(box).setPositiveButton("Lưu và chọn",null).setNegativeButton("Hủy",null).create();if(!UiDialogs.show(this,d))return;
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            String u=url.getText().toString().trim(),m=model.getText().toString().trim();AsrConfig.endpoint(u);if(!Settings.validModel(m))throw new IllegalArgumentException("Model không hợp lệ");
            ApiSecret.saveAsr(this,u,key.getText().toString().trim());
            TtsChoices.prefs(this).edit().putString("asrMode","api").putString("asrUrl",u).putString("asrApiModel",m).apply();changed(this);d.dismiss();render("Đã lưu API ASR");
        }catch(Exception e){url.setError("Kiểm tra URL, model và key");}});
    }
    private com.google.android.material.progressindicator.LinearProgressIndicator downloadIndicator(){
        com.google.android.material.progressindicator.LinearProgressIndicator bar=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(this));
        UiStyle.tintWidget(bar);bar.setMax(1000);bar.setIndeterminate(false);return bar;
    }
    private AlertDialog showDownload(String title,PiperCatalog.Job task,com.google.android.material.progressindicator.LinearProgressIndicator bar){
        LinearLayout box=new LinearLayout(UiStyle.material(this));box.setOrientation(1);box.setPadding(dp(22),dp(12),dp(22),dp(12));
        TextView status=text("Đang tải…",14);box.addView(status);box.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=UiDialogs.alert(this).setTitle(title).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        loading=dialog;if(!UiDialogs.show(this,dialog))task.cancel();else dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{task.cancel();status.setText("Đang hủy…");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        return dialog;
    }
    private void downloadVad(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        com.google.android.material.progressindicator.LinearProgressIndicator bar=downloadIndicator();AlertDialog d=showDownload("Silero VAD",task,bar);
        worker.execute(()->{String result;try{AsrVad.install(getApplicationContext(),task,(bytes,total)->runOnUiThread(()->{if(d.isShowing()&&!task.canceled)bar.setProgress((int)(bytes*1000/AsrVad.SIZE));}));result="Đã cài Silero VAD · có thể dùng từ video tiếp theo";}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi tải model VAD";}final String note=result;runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;d.dismiss();loading=null;if(note.startsWith("Đã cài"))changed(this);render(note);});});
    }
    private void downloadCed(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        com.google.android.material.progressindicator.LinearProgressIndicator bar=downloadIndicator();AlertDialog d=showDownload("CED-mini INT8",task,bar);
        worker.execute(()->{String result;try{AsrClassifier.install(getApplicationContext(),task,(bytes,total)->runOnUiThread(()->{if(d.isShowing()&&!task.canceled)bar.setProgress((int)(bytes*1000/AsrClassifier.SIZE));}));result="Đã cài CED-mini";}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi tải CED-mini";}final String note=result;runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;d.dismiss();loading=null;if(note.startsWith("Đã cài")){TtsChoices.prefs(this).edit().putBoolean("asrClassifier",true).apply();changed(this);}render(note);});});
    }
    private void downloadRuntime(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        com.google.android.material.progressindicator.LinearProgressIndicator bar=downloadIndicator();AlertDialog d=showDownload("Runtime Sherpa-ONNX",task,bar);
        worker.execute(()->{String result;try{AsrRuntime.install(getApplicationContext(),task,(bytes,total)->runOnUiThread(()->{if(d.isShowing()&&!task.canceled)bar.setProgress((int)(bytes*1000/AsrRuntime.AAR_SIZE));}));result="Đã cài runtime";ModelMemory.preload(getApplicationContext());PiperRuntime.migrateInstalled(getApplicationContext());}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi cài runtime";}final String note=result;runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;d.dismiss();loading=null;render(note);});});
    }
    private void confirm(AsrModels.Pack p){
        UiDialogs.alert(this).setTitle("Tải "+p.name+"?").setMessage(p.languages+"\n"+p.parts.size()+" file · "+(p.size/1048576)+" MiB. Chỉ lưu trên máy, dùng khi chọn Sherpa offline.").setPositiveButton("Tải",(d,i)->download(p)).setNegativeButton("Hủy",null).show();
    }
    private void download(AsrModels.Pack p){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(22),dp(12),dp(22),dp(12));
        TextView status=text("Đang chuẩn bị tải…",14);box.addView(status);
        ProgressBar bar=new com.google.android.material.progressindicator.LinearProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(this));bar.setMax(1000);box.addView(bar);
        AlertDialog progress=UiDialogs.alert(this).setTitle(p.name).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        loading=progress;progress.show();progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{task.cancel();status.setText("Đang hủy…");progress.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        File root=AsrModels.root(getApplicationContext());BridgeLog.add("ASR · bắt đầu tải "+p.name);
        worker.execute(()->{
            try{
                AsrModels.install(root,p,task,(part,i,n,bytes,total)->runOnUiThread(()->{if(task.canceled||!progress.isShowing())return;bar.setProgress((int)(bytes*1000/total));status.setText("File "+i+"/"+n+" · "+part+"\n"+String.format(Locale.US,"%.1f / %.1f MiB",bytes/1048576.0,total/1048576.0));}));
                runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;changed(this);render("Đã cài "+p.name);BridgeLog.add("ASR · đã cài "+p.name);});
            }catch(Exception e){runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;String error=task.canceled?"Đã hủy tải":"Lỗi tải ASR · "+e.getMessage();render(error);BridgeLog.add(error);if(!task.canceled&&!isFinishing())UiDialogs.alert(this).setTitle("Không tải được model").setMessage(error).setPositiveButton("Thử lại",(d,i)->download(p)).setNegativeButton("Đóng",null).show();});}
        });
    }
    @Override protected void onDestroy(){slot.cancel();if(loading!=null)loading.dismiss();worker.shutdownNow();super.onDestroy();}
}
