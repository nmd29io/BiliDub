package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.subtitle_asr.BiliSubtitle;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-demand read-only check with the user's existing Bilibili session. */
final class SubtitleApiDialog {
    static void show(Activity activity,PlayerMediaView media){
        TextView output=new TextView(activity);
        int padding=Math.round(20*activity.getResources().getDisplayMetrics().density);
        output.setPadding(padding,padding,padding,padding);output.setTextSize(14);output.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(activity);scroll.addView(output);
        output.setText("Đang kiểm tra từng API bằng phiên hiện tại…\n");
        BiliSource source=new BiliSource(activity);
        AtomicBoolean closed=new AtomicBoolean();
        AlertDialog dialog=new PlayerDialogs.Builder(activity).setTitle("Kiểm tra API phụ đề").setView(scroll)
            .setNegativeButton("Đóng",null).setPositiveButton("Sao chép",null).create();
        dialog.setOnDismissListener(d->{closed.set(true);source.close();});
        if(!PlayerDialogs.show(activity,dialog)){closed.set(true);source.close();return;}
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("BiliDub API phụ đề",output.getText()));
        });
        java.util.function.Consumer<String> append=line->{
            if(closed.get())return;
            activity.runOnUiThread(()->{if(!closed.get()&&dialog.isShowing())output.append("\n"+line+"\n");});
        };
        Thread worker=new Thread(()->{
            try{source.probeSubtitles(media,append);}
            catch(Exception e){append.accept("Kiểm tra thất bại · "+BiliSubtitle.error(e));}
            finally{source.close();}
        },"subtitle-api-probe");
        worker.start();
    }
    private SubtitleApiDialog(){}
}
