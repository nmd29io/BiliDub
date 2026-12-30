package io.nmd29.wvttsbridge.history_storage;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.runtime.ModelManager;
import io.nmd29.wvttsbridge.runtime.RuntimeManagerActivity;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.R;

import android.app.*;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Native storage overview, collapsible categories and explicit per-cache actions. */
public final class CacheOptions {
    public static String size(long bytes){if(bytes<1024)return bytes+" B";if(bytes<1048576)return String.format(Locale.ROOT,"%.1f KiB",bytes/1024.0);return String.format(Locale.ROOT,"%.2f MiB",bytes/1048576.0);}
    public static void show(Activity a){new Screen(a).show();}
    private static final class Screen{
        final Activity a;final StorageAccess storage;
        final LinearLayout box,summary,groups;final TextView total,data,cache;
        final LinearLayout bar;
        final Spinner audio;
        final int[] limits={0,64,128,256,512,1024};
        final java.util.Map<String,TextView> groupValues=new java.util.HashMap<>(),values=new java.util.HashMap<>();
        LinearLayout details;
        AlertDialog dialog;
        boolean closed,busy;
        int request;
        Screen(Activity host){
            a=host;storage=new StorageAccess(a);
            box=column();box.setPadding(dp(18),dp(4),dp(18),dp(8));
            summary=column();summary.setPadding(dp(14),dp(12),dp(14),dp(12));summary.setBackground(UiStyle.rounded(a,UiStyle.surface(a),14));box.addView(summary);
            summary.addView(text("Dung lượng nội bộ",13,false));
            total=text("Đang đọc…",26,true);summary.addView(total);
            bar=new LinearLayout(a);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setBackground(UiStyle.rounded(a,UiStyle.bg(a),6));bar.setClipToOutline(true);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(12));bp.topMargin=dp(10);bp.bottomMargin=dp(10);summary.addView(bar,bp);
            data=legend(summary,"Dữ liệu người dùng",0xff647ab8);
            cache=legend(summary,"Bộ nhớ đệm Android",UiStyle.accent(a));
            TextView hint=text("Model, runtime và tài khoản được giữ riêng; cache Android có thể tự dọn khi thiếu bộ nhớ.",12,false);hint.setPadding(0,dp(7),0,0);summary.addView(hint);
            groups=column();box.addView(groups);
            LinearLayout runtime=group("runtime","Runtime",false);
            item(runtime,"mpv","MPV",null,null);item(runtime,"piper","Piper",null,null);item(runtime,"sherpa","Sherpa",null,null);item(runtime,"espeak","eSpeak riêng",null,null);item(runtime,"sharedOrt","ONNX Runtime chung",null,null);
            action(runtime,"Quản lý runtime",()->a.startActivity(new Intent(a,RuntimeManagerActivity.class)));
            LinearLayout models=group("models","Model offline",false);
            item(models,"translationModels","Dịch offline","Quản lý",()->a.startActivity(ModelManager.intent(a,ModelManager.Page.TRANSLATION)));
            item(models,"asrModels","ASR", "Quản lý",()->a.startActivity(ModelManager.intent(a,ModelManager.Page.ASR)));
            item(models,"piperModels","Giọng Piper","Quản lý",()->TtsChoices.piperModels(a));
            item(models,"duplicates","Trùng hash/config",null,null);
            LinearLayout caches=group("cache","Cache Android",true);
            item(caches,"tts","Âm thanh TTS","Xóa",()->confirm("Xóa cache TTS?","Giữ model, bản dịch và cài đặt.",storage::clearAudio));
            item(caches,"samples","Mẫu nghe thử Piper","Xóa",()->confirm("Xóa mẫu Piper?","Giữ model và âm thanh TTS.",storage::clearSamples));
            item(caches,"biliLists","Danh sách Bilibili",null,null);item(caches,"platformLists","Danh sách X / thư viện",null,null);item(caches,"webLists","Danh sách nguồn web",null,null);
            item(caches,"covers","Ảnh thu nhỏ",null,null);item(caches,"titles","Dịch tiêu đề",null,null);
            action(caches,"Xóa cache Bilibili / X / web",()->confirm("Xóa cache Bilibili / X / web?","Xóa danh sách, vị trí cuộn, ảnh và dịch tiêu đề. Không xóa lịch sử xem.",storage::clearFeeds));
            item(caches,"subtitles","Phụ đề gốc","Xóa",()->confirm("Xóa phụ đề gốc?","Giữ bản dịch, TTS và lịch sử.",storage::clearSubtitles));
            item(caches,"asrLegacy","ASR cũ chưa chuyển",null,null);
            item(caches,"mpvCache","Bộ đệm MPV",null,null);item(caches,"otherCache","Cache khác",null,null);
            item(caches,"audioOther","File phụ cache audio",null,null);
            LinearLayout persistent=group("data","Dữ liệu khác",false);
            item(persistent,"asr","Kết quả ASR đã lưu","Xóa",()->confirm("Xóa cache ASR?","Giữ model ASR và TTS.",storage::clearAsr));
            item(persistent,"translation","Database bản dịch","Xóa",()->confirm("Xóa bản dịch đã lưu?","Không xóa lịch sử, model hoặc cài đặt.",storage::clearTranslation));
            action(persistent,"Thu gọn database bản dịch",()->work(()->storage.compactTranslation()?"Đã thu gọn database":"Dừng video hoặc kiểm tra bộ nhớ trống"));
            item(persistent,"history","Lịch sử xem",null,null);item(persistent,"settings","Cài đặt và tài khoản",null,null);
            item(persistent,"log","Nhật ký","Xóa",()->confirm("Xóa nhật ký?","Chỉ xóa nhật ký chẩn đoán.",storage::clearLog));
            item(persistent,"webview","WebView",null,null);item(persistent,"otherData","Dữ liệu khác",null,null);
            item(persistent,"legacyAudio","Cache audio cũ chưa chuyển",null,null);
            action(persistent,"Thử chuyển cache cũ",()->work(()->{long moved=storage.migrateAudio();return "Đã chuyển "+size(moved);}));
            LinearLayout extra=group("details","Chi tiết lưu trữ",false);
            item(extra,"temporary","File tạm (đã nằm trong tổng)","Dọn",()->confirm("Dọn file tạm?","Chỉ dọn file tạm nhận diện được cũ hơn 24 giờ.",()->{long freed=storage.cleanTemporary();a.runOnUiThread(()->Toast.makeText(a,"Đã dọn "+size(freed),Toast.LENGTH_SHORT).show());}));
            details=column();extra.addView(details);
            TextView settings=text("Giới hạn cache TTS",14,true);settings.setPadding(0,dp(14),0,dp(5));box.addView(settings);
            audio=spinner(a,box,limits,storage.audioLimit());
            TextView note=text("Dung lượng là chiều dài file thực tế, có thể chênh lệch với số liệu Android. MPV giữ bộ đệm mặc định.",12,false);note.setPadding(0,dp(6),0,0);box.addView(note);
        }
        int dp(int n){return UiStyle.dp(a,n);}
        LinearLayout column(){LinearLayout x=new LinearLayout(a);x.setOrientation(LinearLayout.VERTICAL);return x;}
        TextView text(String value,int size,boolean bold){TextView t=new TextView(a);t.setText(value);t.setTextSize(size);if(bold)t.setTypeface(null,Typeface.BOLD);return t;}
        TextView legend(LinearLayout parent,String title,int color){
            LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);View dot=new View(a);dot.setBackground(UiStyle.rounded(a,color,4));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(9),dp(9));lp.rightMargin=dp(8);row.addView(dot,lp);
            TextView label=text(title,13,false);label.setGravity(Gravity.CENTER_VERTICAL);label.setMinHeight(dp(30));row.addView(label,new LinearLayout.LayoutParams(0,-2,1));TextView count=text("—",13,true);count.setGravity(Gravity.CENTER_VERTICAL);row.addView(count);parent.addView(row);return count;
        }
        LinearLayout group(String key,String label,boolean open){
            LinearLayout outer=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);groups.addView(outer,lp);
            outer.setBackground(UiStyle.rounded(a,UiStyle.surface(a),12));
            LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(12),dp(8),dp(12),dp(8));header.setMinimumHeight(dp(48));header.setBackground(UiStyle.ripple(a,0x00000000,12));
            TextView title=text(label,15,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            TextView amount=text("—",13,true);header.addView(amount);groupValues.put(key,amount);
            TextView arrow=text(open?"  ▾":"  ›",18,true);header.addView(arrow);outer.addView(header);
            LinearLayout inner=column();inner.setPadding(dp(12),0,dp(12),dp(8));inner.setVisibility(open?View.VISIBLE:View.GONE);outer.addView(inner);
            header.setContentDescription(label+(open?", thu gọn":", mở rộng"));header.setOnClickListener(v->{boolean next=inner.getVisibility()!=View.VISIBLE;inner.setVisibility(next?View.VISIBLE:View.GONE);arrow.setText(next?"  ▾":"  ›");header.setContentDescription(label+(next?", thu gọn":", mở rộng"));});return inner;
        }
        void item(LinearLayout parent,String key,String label,String verb,Runnable click){
            LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(44));
            row.addView(text(label,14,false),new LinearLayout.LayoutParams(0,-2,1));TextView value=text("—",13,true);row.addView(value);values.put(key,value);
            if(verb!=null)row.addView(button(verb,click),new LinearLayout.LayoutParams(-2,dp(48)));
            parent.addView(row);
        }
        Button button(String label,Runnable click){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(a));b.setText(label);b.setTextSize(12);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(9),0,dp(4),0);b.setTextColor(UiStyle.accent(a));b.setBackground(UiStyle.ripple(a,0x00000000,8));b.setOnClickListener(v->{if(!busy&&!closed)click.run();});return b;}
        void action(LinearLayout parent,String label,Runnable click){Button b=button(label,click);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);parent.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));}
        void confirm(String title,String message,Runnable clear){UiDialogs.alert(a).setTitle(title).setMessage(message).setNegativeButton("Hủy",null).setPositiveButton("Xác nhận",(d,i)->work(()->{clear.run();return "Đã xử lý";})).show();}
        void work(java.util.function.Supplier<String> op){
            if(busy||closed)return;busy=true;
            new Thread(()->{String msg;try{msg=op.get();}catch(Exception e){msg="Không hoàn tất thao tác";}final String result=msg;
                a.runOnUiThread(()->{busy=false;if(!closed&&!a.isDestroyed()){Toast.makeText(a,result,Toast.LENGTH_SHORT).show();update();}});
            },"storage-action").start();
        }
        void update(){
            final int token=++request;
            new Thread(()->{StorageInventory.Snapshot s=storage.snapshot();a.runOnUiThread(()->{if(!closed&&!a.isDestroyed()&&request==token)render(s);});},"storage-stats").start();
        }
        void render(StorageInventory.Snapshot s){
            total.setText(size(s.data+s.cache));data.setText(size(s.data));cache.setText(size(s.cache));bar.removeAllViews();
            if(s.data+s.cache>0){segment(s.data,0xff647ab8,s.data+s.cache);segment(s.cache,UiStyle.accent(a),s.data+s.cache);}
            for(java.util.Map.Entry<String,TextView> cell:values.entrySet()){
                String k=cell.getKey();cell.getValue().setText("duplicates".equals(k)?String.valueOf(s.duplicateModels):size("temporary".equals(k)?s.temporary:s.get(k)));
            }
            groupValues.get("runtime").setText(size(s.runtime()));groupValues.get("models").setText(size(s.models()));groupValues.get("cache").setText(size(s.cache));
            groupValues.get("data").setText(size(Math.max(0,s.data-s.runtime()-s.models())));groupValues.get("details").setText(size(s.temporary));
            details.removeAllViews();for(java.util.Map.Entry<String,Long> e:s.directories.entrySet()){LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(text(e.getKey(),12,false),new LinearLayout.LayoutParams(0,dp(28),1));r.addView(text(size(e.getValue()),12,true));details.addView(r);}
        }
        void segment(long bytes,int color,long sum){if(bytes<=0)return;View v=new View(a);v.setBackgroundColor(color);bar.addView(v,new LinearLayout.LayoutParams(0,-1,(float)((double)bytes/sum)));}
        void show(){
            ScrollView scroll=new ScrollView(a);scroll.addView(box);
            dialog=UiDialogs.form(a).setTitle("Quản lý bộ nhớ").setView(scroll).setPositiveButton("Lưu",(d,i)->{
                storage.setAudioLimit(limits[audio.getSelectedItemPosition()]);new Thread(storage::trim,"cache-trim").start();
            }).setNegativeButton("Đóng",null).create();dialog.setOnDismissListener(d->closed=true);if(UiDialogs.show(a,dialog))update();else closed=true;
        }
    }
    private static Spinner spinner(Activity a,LinearLayout box,int[] values,int selected){
        Spinner spinner=new Spinner(a);String[] names=new String[values.length];int index=0;
        for(int i=0;i<values.length;i++){names[i]=values[i]==0?"Tắt":values[i]+" MiB";if(values[i]==selected)index=i;}
        spinner.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,names));spinner.setSelection(index);box.addView(spinner);return spinner;
    }
}
