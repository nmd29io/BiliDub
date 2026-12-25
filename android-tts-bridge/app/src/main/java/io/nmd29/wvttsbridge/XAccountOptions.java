package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.content.Intent;
import android.widget.Toast;

/** One X account control for Settings and Explore. The local label does not verify server validity. */
final class XAccountOptions {
    static String label(Activity host){return XSessionStore.present(host)?"Đã lưu phiên":"Chưa đăng nhập";}
    static void show(Activity host,Runnable changed){
        Runnable login=()->host.startActivity(new Intent(host,XLoginActivity.class));
        if(!XSessionStore.present(host)){login.run();return;}
        new PlayerDialogs.Builder(host).setTitle("Tài khoản X")
            .setItems(new String[]{"Đăng nhập lại / đổi tài khoản","Đăng xuất khỏi BiliDub"},(d,i)->{
                if(i==0)login.run();
                else if(XSessionStore.clear(host))changed.run();
                else Toast.makeText(host,"Không xóa được phiên X",Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Đóng",null).show();
    }
}
