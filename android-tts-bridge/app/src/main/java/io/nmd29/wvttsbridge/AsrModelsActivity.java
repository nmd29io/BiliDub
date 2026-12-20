package io.nmd29.wvttsbridge;

import android.app.*;
import android.os.Bundle;
import android.widget.*;
import android.view.*;
import java.util.*;
import java.io.*;

public final class AsrModelsActivity extends Activity {
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final PiperCatalog.JobSlot slot=new PiperCatalog.JobSlot();
    private AlertDialog loading;
    private TextView message;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setTextSize(size);t.setText(s);return t;}
    private Button button(String s,Runnable r){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->r.run());return b;}
    @Override protected void onCreate(Bundle b){super.onCreate(b);render("");}
    private void render(String note){
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(16),dp(18),dp(16),dp(16));scroll.addView(body);setContentView(scroll);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text("Model ASR",24);title.setTypeface(null,android.graphics.Typeface.BOLD);head.addView(title,new LinearLayout.LayoutParams(0,-2,1));head.addView(button("Đóng",this::finish));body.addView(head);
        body.addView(text("Quản lý file nhận dạng · chưa tạo phụ đề",14));
        message=text(note,14);body.addView(message);
        try{
            List<AsrModels.Pack> packs=AsrModels.list(this);File root=AsrModels.root(this);long used=0;int count=0;
            for(AsrModels.Pack p:packs)if(AsrModels.installed(root,p)){used+=p.size;count++;}
            body.addView(text(count+" gói đã cài · "+(used/1048576)+" MiB",14));
            for(AsrModels.Pack p:packs){
                boolean installed=AsrModels.installed(root,p);
                LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(12),0,dp(12));
                LinearLayout info=new LinearLayout(this);info.setOrientation(1);TextView label=text(p.name,17);label.setTypeface(null,android.graphics.Typeface.BOLD);info.addView(label);
                info.addView(text(p.languages+" · "+p.mode,14));info.addView(text((p.size/1048576)+" MiB · "+(installed?"Đã cài":"Chưa cài"),13));row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                row.addView(button(installed?"Xóa":"Tải",()->{if(slot.busy())return;if(installed)new AlertDialog.Builder(this).setTitle("Xóa "+p.name+"?").setMessage("Chỉ xóa file ASR đã tải, không ảnh hưởng TTS.").setPositiveButton("Xóa",(d,i)->{AsrModels.delete(root,p);render("Đã xóa "+p.name);}).setNegativeButton("Hủy",null).show();else confirm(p);}));
                body.addView(row);View line=new View(this);line.setBackgroundColor(0x33777777);body.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
            }
        }catch(Exception e){message.setText("Lỗi danh mục ASR · "+e.getMessage());}
    }
    private void confirm(AsrModels.Pack p){
        new AlertDialog.Builder(this).setTitle("Tải "+p.name+"?").setMessage(p.languages+"\n"+p.parts.size()+" file · "+(p.size/1048576)+" MiB. Chỉ lưu trên máy, chưa chạy ASR.").setPositiveButton("Tải",(d,i)->download(p)).setNegativeButton("Hủy",null).show();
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
                runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;render("Đã cài "+p.name);BridgeLog.add("ASR · đã cài "+p.name);});
            }catch(Exception e){runOnUiThread(()->{if(!slot.complete(task)||isDestroyed())return;progress.dismiss();loading=null;String error=task.canceled?"Đã hủy tải":"Lỗi tải ASR · "+e.getMessage();render(error);BridgeLog.add(error);if(!task.canceled&&!isFinishing())new AlertDialog.Builder(this).setTitle("Không tải được model").setMessage(error).setPositiveButton("Thử lại",(d,i)->download(p)).setNegativeButton("Đóng",null).show();});}
        });
    }
    @Override protected void onDestroy(){slot.cancel();if(loading!=null)loading.dismiss();worker.shutdownNow();super.onDestroy();}
}
