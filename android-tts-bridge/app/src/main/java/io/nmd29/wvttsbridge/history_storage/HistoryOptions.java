package io.nmd29.wvttsbridge.history_storage;
import android.app.Activity;
import android.widget.*;
import com.google.android.material.materialswitch.MaterialSwitch;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.shell.UiStyle;

public final class HistoryOptions {
    public static MaterialSwitch addTo(LinearLayout parent){
        android.content.Context host=parent.getContext();
        MaterialSwitch save=new MaterialSwitch(UiStyle.material(host));
        save.setText("Lưu lịch sử xem");SettingsUi.decorateSwitch(save);refresh(save);parent.addView(save);
        save.setOnCheckedChangeListener((v,on)->{if(on!=HistoryRepository.enabled(host))HistoryRepository.setEnabled(host,on);});
        TextView note=SettingsUi.label(host,"Bilibili tự đồng bộ khi đăng nhập. Khi chưa đăng nhập và với X, lịch sử lưu trên thiết bị. Khi tắt lưu, ứng dụng ngừng gửi tiến độ mới.",13,true);
        note.setPadding(SettingsUi.dp(host,8),0,SettingsUi.dp(host,8),SettingsUi.dp(host,12));parent.addView(note);
        return save;
    }
    public static void refresh(MaterialSwitch control){control.setChecked(HistoryRepository.enabled(control.getContext()));}
    public static void show(Activity host){
        LinearLayout box=SettingsUi.column(host);SettingsUi.contentPadding(box,0);addTo(box);
        UiDialogs.alert(host).setTitle("Lịch sử xem").setView(box).setPositiveButton("Đóng",null).show();
    }
}
