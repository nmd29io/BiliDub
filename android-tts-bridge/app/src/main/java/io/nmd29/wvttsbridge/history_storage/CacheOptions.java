package io.nmd29.wvttsbridge.history_storage;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Read-only storage summary plus one safe disposable-cache action. */
public final class CacheOptions {
    public static String size(long bytes){if(bytes<1024)return bytes+" B";if(bytes<1048576)return String.format(Locale.ROOT,"%.1f KiB",bytes/1024.0);return String.format(Locale.ROOT,"%.2f MiB",bytes/1048576.0);}
    public static void show(Activity a){new Screen(a).show();}
    private static final class Screen{
        final Activity a;final StorageAccess storage;final LinearLayout box;
        final TextView total,cache,models,runtime,data;AlertDialog dialog;
        boolean closed,busy;int request;
        Screen(Activity a){
            this.a=a;storage=new StorageAccess(a);box=io.nmd29.wvttsbridge.settings.SettingsUi.column(a);
            LinearLayout card=io.nmd29.wvttsbridge.settings.SettingsUi.card(box);
            total=row(card,"Dung lượng nội bộ");cache=row(card,"Cache");models=row(card,"Model offline");runtime=row(card,"Runtime");data=row(card,"Dữ liệu người dùng và kết quả đã lưu");
            io.nmd29.wvttsbridge.settings.SettingsUi.symbolRow(io.nmd29.wvttsbridge.settings.SettingsUi.card(box),"Xóa cache","Giữ nguyên dữ liệu, model và runtime","storage",this::confirm);
        }
        TextView row(LinearLayout parent,String name){
            LinearLayout line=new LinearLayout(a);line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(UiStyle.dp(a,48));parent.addView(line);
            TextView label=io.nmd29.wvttsbridge.settings.SettingsUi.label(a,name,15,false);line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            TextView value=io.nmd29.wvttsbridge.settings.SettingsUi.label(a,"Đang đọc…",14,true);line.addView(value);return value;
        }
        void confirm(){
            if(busy||closed)return;
            UiDialogs.alert(a).setTitle("Xóa cache?").setMessage("Xóa cache tạm của video, phụ đề gốc và âm thanh. Giữ lịch sử, tài khoản, từ điển, bản dịch và kết quả ASR đã lưu.")
                .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->{
                    if(busy||closed)return;busy=true;
                    new Thread(()->{String result;try{result=storage.clearCache();}catch(Exception e){result="Không hoàn tất thao tác";}final String note=result;
                        a.runOnUiThread(()->{busy=false;if(!closed&&!a.isDestroyed()){Toast.makeText(a,note,Toast.LENGTH_SHORT).show();update();}});},"storage-action").start();
                }).show();
        }
        void update(){
            final int token=++request;
            new Thread(()->{try{StorageInventory.Snapshot s=storage.snapshot();a.runOnUiThread(()->{
                if(closed||a.isDestroyed()||request!=token)return;
                total.setText(size(s.data+s.cache));cache.setText(size(s.cache));models.setText(size(s.models()));runtime.setText(size(s.runtime()));data.setText(size(Math.max(0,s.data-s.models()-s.runtime())));
            });}catch(Exception e){a.runOnUiThread(()->{if(!closed&&!a.isDestroyed())total.setText("Không đọc được dung lượng");});}},"storage-stats").start();
        }
        void show(){
            ScrollView scroll=new ScrollView(a);scroll.addView(box);
            dialog=UiDialogs.form(a).setTitle("Quản lý bộ nhớ").setView(scroll).setNegativeButton("Đóng",null).create();
            dialog.setOnDismissListener(d->closed=true);if(UiDialogs.show(a,dialog))update();else closed=true;
        }
    }
}
