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
    static void tracks(Activity activity,PlayerMediaView media){
        PlayerDialogs.Builder builder=new PlayerDialogs.Builder(activity);
        builder.setTitle("Danh sách phụ đề").setNegativeButton("Đóng",null);
        if(media.isX()||media.isWeb()){
            builder.setMessage(media.hasSubtitles()?"Có phụ đề trong phiên hiện tại":media.subtitleLabel()).show();return;
        }
        BiliSource source=new BiliSource(activity);AtomicBoolean closed=new AtomicBoolean();
        TextView output=new TextView(builder.getContext());
        int padding=Math.round(20*activity.getResources().getDisplayMetrics().density);
        output.setPadding(padding,padding,padding,padding);output.setTextSize(16);output.setText("Đang lấy danh sách phụ đề…");
        ScrollView scroll=new ScrollView(builder.getContext());scroll.addView(output);
        AlertDialog dialog=builder.setView(scroll).setNeutralButton("Kiểm tra API",(d,i)->show(activity,media)).create();
        dialog.setOnDismissListener(d->{closed.set(true);source.close();});
        if(!PlayerDialogs.show(activity,dialog)){closed.set(true);source.close();return;}
        new Thread(()->{
            String result;
            try{
                BiliSubtitle.Availability availability=source.subtitleTracks(media);
                java.util.LinkedHashSet<String> names=new java.util.LinkedHashSet<>();
                for(BiliSubtitle.Track track:availability.tracks){
                    String language="zh".equals(track.language)?"Tiếng Trung":"Tiếng Việt";
                    names.add(language+" · "+track.name);
                }
                result=names.isEmpty()?(availability.state==BiliSubtitle.Availability.NONE?"Không có phụ đề vi/zh từ Bilibili":"Chưa xác minh được danh sách phụ đề"):String.join("\n\n",names);
                if(media.hasSubtitles())result+="\n\nCó phụ đề trong phiên hiện tại";
            }catch(Exception e){result="Không lấy được danh sách · "+BiliSubtitle.error(e);}
            finally{source.close();}
            final String text=result;activity.runOnUiThread(()->{if(!closed.get()&&dialog.isShowing())output.setText(text);});
        },"subtitle-track-list").start();
    }
    static void show(Activity activity,PlayerMediaView media){
        PlayerDialogs.Builder builder=new PlayerDialogs.Builder(activity);
        TextView output=new TextView(builder.getContext());
        int padding=Math.round(20*activity.getResources().getDisplayMetrics().density);
        output.setPadding(padding,padding,padding,padding);output.setTextSize(14);output.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(builder.getContext());scroll.addView(output);
        output.setText("Đang kiểm tra từng API bằng phiên hiện tại…\n");
        BiliSource source=new BiliSource(activity);
        AtomicBoolean closed=new AtomicBoolean();
        AlertDialog dialog=builder.setTitle("Kiểm tra API phụ đề").setView(scroll)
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
