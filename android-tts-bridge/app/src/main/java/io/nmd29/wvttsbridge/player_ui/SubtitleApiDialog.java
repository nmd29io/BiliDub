package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.subtitle_asr.BiliSubtitle;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-demand read-only check with the user's existing Bilibili session. */
final class SubtitleApiDialog {
    static void tracks(Activity activity,PlayerMediaView media,java.util.function.Consumer<String> selected,Runnable asrSettings){
        Context context=io.nmd29.wvttsbridge.shell.UiStyle.material(activity);
        android.widget.LinearLayout box=new android.widget.LinearLayout(context);box.setOrientation(1);
        int pad=io.nmd29.wvttsbridge.shell.UiStyle.dp(activity,20);box.setPadding(pad,0,pad,0);
        ScrollView scroll=new ScrollView(context);scroll.addView(box);
        com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(activity,"Nguồn phụ đề",scroll,"Đóng");
        java.util.function.BiConsumer<String,Runnable> add=(label,run)->{com.google.android.material.button.MaterialButton button=new com.google.android.material.button.MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);button.setText(label);button.setAllCaps(false);box.addView(button,new android.widget.LinearLayout.LayoutParams(-1,-2));button.setOnClickListener(v->{dialog.dismiss();run.run();});};
        if(!media.isX()&&!media.isWeb()){com.google.android.material.radiobutton.MaterialRadioButton cc=new com.google.android.material.radiobutton.MaterialRadioButton(context);cc.setText("Tự động · ưu tiên CC");cc.setChecked(!media.asrSelected()&&!media.hasSubtitles());box.addView(cc);cc.setOnClickListener(v->{dialog.dismiss();selected.accept("");});}
        com.google.android.material.radiobutton.MaterialRadioButton asr=new com.google.android.material.radiobutton.MaterialRadioButton(context);asr.setText("Nhận dạng ASR");asr.setChecked(media.asrSelected()||media.isX()||media.isWeb());box.addView(asr);asr.setOnClickListener(v->{dialog.dismiss();selected.accept("ASR");});add.accept("Cài đặt ASR · model / ngôn ngữ / lọc âm",asrSettings);
        if(media.isX()||media.isWeb()){io.nmd29.wvttsbridge.shell.UiStyle.show(activity,dialog);return;}
        BiliSource source=new BiliSource(activity);AtomicBoolean closed=new AtomicBoolean();
        TextView status=new TextView(context);status.setText("Đang lấy danh sách phụ đề…");box.addView(status);
        dialog.setOnDismissListener(d->{closed.set(true);source.close();});
        io.nmd29.wvttsbridge.shell.UiStyle.show(activity,dialog);if(!dialog.isShowing()){source.close();return;}
        new Thread(()->{
            try{
                BiliSubtitle.Availability availability=source.subtitleTracks(media);
                activity.runOnUiThread(()->{if(closed.get()||!dialog.isShowing())return;
                    status.setText(availability.state==BiliSubtitle.Availability.NONE?"Không có CC":availability.state==BiliSubtitle.Availability.UNKNOWN?"Chưa xác minh CC":"Phụ đề video");
                    java.util.Set<String> names=new java.util.LinkedHashSet<>();
                    for(BiliSubtitle.Track track:availability.tracks)if(names.add(track.name))add.accept(track.name,()->selected.accept(track.name));
                    add.accept("Tải lại danh sách",()->tracks(activity,media,selected,asrSettings));add.accept("Kiểm tra API",()->show(activity,media));
                });
            }catch(Exception e){activity.runOnUiThread(()->{if(!closed.get())status.setText("Không lấy được danh sách · "+BiliSubtitle.error(e));});}
            finally{source.close();}
        },"subtitle-track-list").start();
    }
    static void show(Activity activity,PlayerMediaView media){
        androidx.appcompat.app.AlertDialog.Builder builder=UiDialogs.alert(activity);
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
        if(!UiDialogs.show(activity,dialog)){closed.set(true);source.close();return;}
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
