package io.nmd29.wvttsbridge.history_storage;
import android.app.*;
import android.widget.*;

public final class HistoryOptions {
    public static void show(Activity host){
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(20*host.getResources().getDisplayMetrics().density);
        box.setPadding(pad,pad/2,pad,0);
        Switch save=new Switch(host);
        save.setText("Lưu lịch sử xem");
        save.setChecked(HistoryRepository.enabled(host));
        save.setMinHeight(3*pad);box.addView(save);
        save.setOnCheckedChangeListener((v,on)->HistoryRepository.setEnabled(host,on));
        TextView note=new TextView(host);
        note.setText("Bilibili tự đồng bộ khi đăng nhập. Khi chưa đăng nhập và với X, lịch sử lưu trên thiết bị. Khi tắt lưu, ứng dụng ngừng gửi tiến độ mới.");
        box.addView(note);
        new AlertDialog.Builder(host).setTitle("Lịch sử xem").setView(box).setPositiveButton("Đóng",null).show();
    }
}
