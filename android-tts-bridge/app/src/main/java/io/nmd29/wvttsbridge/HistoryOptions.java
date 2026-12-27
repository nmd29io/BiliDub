package io.nmd29.wvttsbridge;
import android.app.*;
import android.widget.*;

final class HistoryOptions {
    static void show(Activity host){
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(20*host.getResources().getDisplayMetrics().density);
        box.setPadding(pad,pad/2,pad,0);
        Switch save=new Switch(host),sync=new Switch(host);
        save.setText("Lưu lịch sử xem");
        sync.setText("Tự động lấy lịch sử và gửi tiến độ Bilibili");
        save.setChecked(HistoryRepository.enabled(host));
        sync.setChecked(HistoryRepository.syncEnabled(host));
        for(Switch option:new Switch[]{save}){option.setMinHeight(3*pad);box.addView(option);}
        save.setOnCheckedChangeListener((v,on)->HistoryRepository.setEnabled(host,on));
        sync.setOnCheckedChangeListener((v,on)->HistoryRepository.setSync(host,on));
        TextView note=new TextView(host);
        note.setText("Bilibili tự đồng bộ khi đăng nhập. Khi chưa đăng nhập và với X, lịch sử lưu trên thiết bị. Khi tắt lưu, ứng dụng ngừng gửi tiến độ mới.");
        box.addView(note);
        new AlertDialog.Builder(host).setTitle("Lịch sử xem").setView(box).setPositiveButton("Đóng",null).show();
    }
}
