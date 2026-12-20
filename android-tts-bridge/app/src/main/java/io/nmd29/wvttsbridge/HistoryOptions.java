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
        for(Switch option:new Switch[]{save,sync}){option.setMinHeight(3*pad);box.addView(option);}
        save.setOnCheckedChangeListener((v,on)->HistoryRepository.setEnabled(host,on));
        sync.setOnCheckedChangeListener((v,on)->HistoryRepository.setSync(host,on));
        TextView note=new TextView(host);
        note.setText("Lưu khi mở, đóng hoặc đổi video, cả khi đăng nhập. Lịch sử đồng bộ Bilibili vẫn tách riêng. Khi tắt lưu, ứng dụng ngừng gửi tiến độ mới.");
        box.addView(note);
        new AlertDialog.Builder(host).setTitle("Lịch sử xem").setView(box).setPositiveButton("Đóng",null).show();
    }
}
