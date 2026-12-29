package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;


import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

/** One X account control for Settings and Explore. The local label does not verify server validity. */
public final class XAccountOptions {
    public static String label(Activity host){return XSessionStore.present(host)?"Đã lưu phiên":"Chưa đăng nhập";}
    public static void settings(Activity host,Runnable changed){
        android.widget.LinearLayout root=SettingsUi.column(host);int pad=SettingsUi.dp(host,16);root.setPadding(pad,pad,pad,pad);
        SettingsUi.section(root,"Phiên đăng nhập");android.widget.LinearLayout card=SettingsUi.card(root);card.addView(SettingsUi.label(host,label(host),17,false));
        androidx.appcompat.app.AlertDialog dialog=UiDialogs.form(host).setTitle("Tài khoản X").setView(root).setNegativeButton("Đóng",null).create();
        SettingsUi.actionRow(card,XSessionStore.present(host)?"Đăng nhập lại / đổi tài khoản":"Đăng nhập X","",0,()->{dialog.dismiss();host.startActivity(new Intent(host,XLoginActivity.class));});
        if(XSessionStore.present(host))SettingsUi.actionRow(card,"Đăng xuất khỏi BiliDub","Không xóa lịch sử hoặc model",0,()->{
            UiDialogs.alert(host).setTitle("Đăng xuất X?").setMessage("Gỡ phiên đăng nhập X khỏi thiết bị.").setNegativeButton("Hủy",null).setPositiveButton("Đăng xuất",(d,i)->{if(XSessionStore.clear(host)){dialog.dismiss();changed.run();}else Toast.makeText(host,"Không xóa được phiên X",Toast.LENGTH_SHORT).show();}).show();
        });
        UiDialogs.show(host,dialog);
    }
    public static void show(Activity host,Runnable changed){
        Runnable login=()->host.startActivity(new Intent(host,XLoginActivity.class));
        if(!XSessionStore.present(host)){login.run();return;}
        UiDialogs.menu(host).setTitle("Tài khoản X")
            .setItems(new String[]{"Đăng nhập lại / đổi tài khoản","Đăng xuất khỏi BiliDub"},(d,i)->{
                if(i==0)login.run();
                else if(XSessionStore.clear(host))changed.run();
                else Toast.makeText(host,"Không xóa được phiên X",Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Đóng",null).show();
    }
}
