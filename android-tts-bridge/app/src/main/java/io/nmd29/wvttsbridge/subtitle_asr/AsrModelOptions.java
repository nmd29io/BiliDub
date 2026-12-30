package io.nmd29.wvttsbridge.subtitle_asr;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.ModelManager;
import io.nmd29.wvttsbridge.runtime.PiperCatalog;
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

public final class AsrModelOptions {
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
        SettingsUi.section(body,"Phát hiện tiếng nói");LinearLayout filters=SettingsUi.card(body);
        com.google.android.material.materialswitch.MaterialSwitch vad=new com.google.android.material.materialswitch.MaterialSwitch(UiStyle.material(a));SettingsUi.decorateSwitch(vad);vad.setText("VAD · phát hiện tiếng nói");vad.setChecked(config.vad);filters.addView(vad);
        vad.setOnCheckedChangeListener((v,on)->{TtsChoices.prefs(a).edit().putBoolean("asrVad",on).apply();changed(a);done.run();});
        SettingsUi.menuCard(body,"Quản lý model / API","","settings",false,false,()->{sheet.dismiss();a.startActivity(ModelManager.intent(a,ModelManager.Page.ASR));});
        UiDialogs.show(a,sheet);
    }
    private final Activity host;
    private final java.util.function.Consumer<String> refresh;
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final PiperCatalog.JobSlot slot=new PiperCatalog.JobSlot();
    private AlertDialog loading;
    private boolean destroyed,changing;
    public AsrModelOptions(Activity host,java.util.function.Consumer<String> refresh){this.host=host;this.refresh=refresh;}
    public boolean busy(){return slot.busy()||changing;}
    public void setVad(boolean on){TtsChoices.prefs(host).edit().putBoolean("asrVad",on).apply();changed(host);render("");}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(host);t.setTextSize(size);t.setText(s);return t;}
    private void render(String note){if(!destroyed&&!host.isDestroyed()&&!host.isFinishing())refresh.accept(note);}
    public void open(String id){
        if(busy())return;
        if("vad".equals(id)){vadOptions();return;}
        try{for(AsrModels.Pack pack:AsrModels.list(host))if(pack.id.equals(id)){packActions(pack);return;}}
        catch(Exception e){render("Lỗi danh mục ASR · "+e.getMessage());}
    }
    public void vadOptions(){
        if(busy())return;
        boolean installed=AsrVad.installed(host);
        if(installed)UiDialogs.alert(host).setTitle("Xóa model Silero VAD?").setMessage("Giữ nguyên ASR và Piper.").setPositiveButton("Xóa",(x,y)->changeFiles(()->AsrVad.file(host).delete(),"Đã xóa model VAD")).setNegativeButton("Hủy",null).show();
        else UiDialogs.alert(host).setTitle("Tải Silero VAD?").setMessage("Model 629 KiB, chạy offline bằng ONNX Runtime chung. Không tách nhạc khỏi lời thoại.").setPositiveButton("Tải",(d,i)->downloadVad()).setNegativeButton("Hủy",null).show();
    }
    private void packActions(AsrModels.Pack p){
        if(slot.busy())return;
        File root=AsrModels.root(host);
        if(!AsrModels.installed(root,p)){confirm(p);return;}
        AsrConfig config=AsrConfig.read(host);
        List<String> labels=new ArrayList<>();
        boolean compatible=AsrConfig.compatible(p,config.language);
        if(compatible)labels.add("Chọn model");
        labels.add("Xóa model");
        UiDialogs.menu(host).setTitle(p.name).setItems(labels.toArray(new String[0]),(d,i)->{
            if("Chọn model".equals(labels.get(i))){
                TtsChoices.prefs(host).edit().putString("asrModel",p.id).apply();changed(host);render("Đã chọn "+p.name);
            }else UiDialogs.alert(host).setTitle("Xóa "+p.name+"?").setMessage("Chỉ xóa file ASR đã tải, không ảnh hưởng TTS.").setPositiveButton("Xóa",(x,y)->{
                if(PlaybackService.playbackInUse()){render("Dừng video trước khi xóa model");return;}
                changeFiles(()->AsrModels.delete(root,p),"Đã xóa "+p.name);
            }).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Đóng",null).show();
    }
    private void changeFiles(Runnable change,String note){
        if(busy())return;changing=true;
        if(!ModelMemory.changeAsrFiles(change,()->{changing=false;render(note);})){changing=false;render("Dừng video trước khi thay đổi model");}
    }
    public void configure(){
        AsrConfig c=AsrConfig.read(host);
        String[] labels={"Sherpa-ONNX offline (ưu tiên)","API tương thích OpenAI","Tắt ASR"},values={"offline","api","off"};
        UiDialogs.menu(host).setTitle("Nguồn ASR").setSingleChoiceItems(labels,java.util.Arrays.asList(values).indexOf(c.mode),(d,i)->{
            d.dismiss();if(i==1){editApi();return;}TtsChoices.prefs(host).edit().putString("asrMode",values[i]).apply();changed(host);render("");
        }).setNegativeButton("Đóng",null).show();
    }
    public void chooseLanguage(){
        String[] langs=AsrConfig.LANGUAGES;
        UiDialogs.menu(host).setTitle("Ngôn ngữ âm thanh").setSingleChoiceItems(AsrConfig.LANGUAGE_LABELS,java.util.Arrays.asList(langs).indexOf(AsrConfig.read(host).language),(d,i)->{
            TtsChoices.prefs(host).edit().putString("asrLanguage",langs[i]).apply();changed(host);d.dismiss();render("");
        }).setNegativeButton("Đóng",null).show();
    }
    private void editApi(){
        AsrConfig c=AsrConfig.read(host);LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),dp(8));
        box.addView(text("Âm thanh ngắn sẽ gửi đến API bạn cấu hình. Không tự chuyển từ offline sang API.",14));
        EditText url=UiStyle.outlinedInput(box,"Base URL",c.url,"https://example.com/v1",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        EditText model=UiStyle.outlinedInput(box,"Model ASR",c.apiModel,"whisper-1",android.text.InputType.TYPE_CLASS_TEXT);
        EditText key=UiStyle.outlinedInput(box,"API key","","Để trống nếu không cần",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        try{if(!c.url.isEmpty())key.setText(ApiSecret.readAsr(host,c.url));}catch(Exception ignored){}
        ScrollView scroll=new ScrollView(host);scroll.addView(box);
        AlertDialog d=UiDialogs.alert(host).setTitle("API nhận dạng").setView(scroll).setPositiveButton("Lưu và chọn",null).setNegativeButton("Hủy",null).create();if(!UiDialogs.show(host,d))return;
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            String u=url.getText().toString().trim(),m=model.getText().toString().trim();AsrConfig.endpoint(u);if(!Settings.validModel(m))throw new IllegalArgumentException("Model không hợp lệ");
            ApiSecret.saveAsr(host,u,key.getText().toString().trim());
            TtsChoices.prefs(host).edit().putString("asrMode","api").putString("asrUrl",u).putString("asrApiModel",m).apply();changed(host);d.dismiss();render("Đã lưu API ASR");
        }catch(Exception e){UiStyle.inputError(url,"Kiểm tra URL, model và key");}});
    }
    private com.google.android.material.progressindicator.LinearProgressIndicator downloadIndicator(){
        com.google.android.material.progressindicator.LinearProgressIndicator bar=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(host));
        UiStyle.tintWidget(bar);bar.setMax(1000);bar.setIndeterminate(false);return bar;
    }
    private AlertDialog showDownload(String title,PiperCatalog.Job task,com.google.android.material.progressindicator.LinearProgressIndicator bar){
        LinearLayout box=new LinearLayout(UiStyle.material(host));box.setOrientation(1);box.setPadding(dp(22),dp(12),dp(22),dp(12));
        TextView status=text("Đang tải…",14);box.addView(status);box.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=UiDialogs.alert(host).setTitle(title).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        loading=dialog;if(!UiDialogs.show(host,dialog))task.cancel();else dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{task.cancel();status.setText("Đang hủy…");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        return dialog;
    }
    private void downloadVad(){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        com.google.android.material.progressindicator.LinearProgressIndicator bar=downloadIndicator();AlertDialog d=showDownload("Silero VAD",task,bar);
        worker.execute(()->{String result;try{AsrVad.install(host.getApplicationContext(),task,(bytes,total)->host.runOnUiThread(()->{if(d.isShowing()&&!task.canceled)bar.setProgress((int)(bytes*1000/AsrVad.SIZE));}));result="Đã cài Silero VAD · có thể dùng từ video tiếp theo";}catch(Exception e){result=task.canceled?"Đã hủy tải":"Lỗi tải model VAD";}final String note=result;host.runOnUiThread(()->{if(!slot.complete(task)||host.isDestroyed())return;d.dismiss();loading=null;if(note.startsWith("Đã cài"))changed(host);render(note);});});
    }
    private void confirm(AsrModels.Pack p){
        UiDialogs.alert(host).setTitle("Tải "+p.name+"?").setMessage(p.languages+"\n"+p.parts.size()+" file · "+(p.size/1048576)+" MiB. Chỉ lưu trên máy, dùng khi chọn Sherpa offline.").setPositiveButton("Tải",(d,i)->download(p)).setNegativeButton("Hủy",null).show();
    }
    private void download(AsrModels.Pack p){
        if(slot.busy())return;PiperCatalog.Job task=slot.begin();
        LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(22),dp(12),dp(22),dp(12));
        TextView status=text("Đang chuẩn bị tải…",14);box.addView(status);
        ProgressBar bar=new com.google.android.material.progressindicator.LinearProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));bar.setMax(1000);box.addView(bar);
        AlertDialog progress=UiDialogs.alert(host).setTitle(p.name).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        loading=progress;if(!UiDialogs.show(host,progress))task.cancel();else progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{task.cancel();status.setText("Đang hủy…");progress.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        File root=AsrModels.root(host.getApplicationContext());BridgeLog.add("ASR · bắt đầu tải "+p.name);
        worker.execute(()->{
            try{
                AsrModels.install(root,p,task,(part,i,n,bytes,total)->host.runOnUiThread(()->{if(task.canceled||!progress.isShowing())return;bar.setProgress((int)(bytes*1000/total));status.setText("File "+i+"/"+n+" · "+part+"\n"+String.format(Locale.US,"%.1f / %.1f MiB",bytes/1048576.0,total/1048576.0));}));
                host.runOnUiThread(()->{if(!slot.complete(task)||host.isDestroyed())return;progress.dismiss();loading=null;changed(host);render("Đã cài "+p.name);BridgeLog.add("ASR · đã cài "+p.name);});
            }catch(Exception e){host.runOnUiThread(()->{if(!slot.complete(task)||host.isDestroyed())return;progress.dismiss();loading=null;String error=task.canceled?"Đã hủy tải":"Lỗi tải ASR · "+e.getMessage();render(error);BridgeLog.add(error);if(!task.canceled&&!host.isFinishing())UiDialogs.alert(host).setTitle("Không tải được model").setMessage(error).setPositiveButton("Thử lại",(d,i)->download(p)).setNegativeButton("Đóng",null).show();});}
        });
    }
    public void destroy(){destroyed=true;slot.cancel();if(loading!=null)loading.dismiss();worker.shutdownNow();}
}
