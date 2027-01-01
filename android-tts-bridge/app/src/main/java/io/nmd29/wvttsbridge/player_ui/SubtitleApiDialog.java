package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import io.nmd29.wvttsbridge.subtitle_asr.BiliSubtitle;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;

import android.app.Activity;
import android.widget.LinearLayout;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.shell.UiStyle;
import androidx.appcompat.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

/** On-demand read-only check with the user's existing Bilibili session. */
final class SubtitleApiDialog {
    static void tracks(Activity activity,PlayerMediaView media,boolean asrEnabled,java.util.function.Consumer<String> selected){
        tracks(activity,media,asrEnabled,selected,false);
    }
    private static void tracks(Activity activity,PlayerMediaView media,boolean asrEnabled,java.util.function.Consumer<String> selected,boolean force){
        Context context=io.nmd29.wvttsbridge.shell.UiStyle.material(activity);
        android.widget.LinearLayout box=new android.widget.LinearLayout(context);box.setOrientation(1);
        int pad=io.nmd29.wvttsbridge.shell.UiStyle.dp(activity,20);box.setPadding(pad,0,pad,0);
        ScrollView scroll=new ScrollView(context);scroll.addView(box);
        com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(activity,"Nguồn phụ đề",scroll,null);
        String choice=media.subtitleChoice();
        SettingsUi.section(box,"Chế độ");
        if(!media.isX()&&!media.isWeb())SettingsUi.menuCard(box,"Tự động","Ưu tiên CC","captions",true,choice.isEmpty(),()->{dialog.dismiss();selected.accept("");});
        SettingsUi.menuCard(box,asrEnabled?"Nhận dạng ASR":"Bật ASR và nhận dạng","","asr",true,"ASR".equals(choice)||media.isX()||media.isWeb(),()->{dialog.dismiss();selected.accept("ASR");});
        TextView active=SettingsUi.label(context,media.subtitleSwitching()?"Đang đổi nguồn…":media.asrSelected()?"Nguồn hiện tại: ASR":!media.subtitleTrack().isEmpty()?"Nguồn hiện tại: "+media.subtitleTrack():media.subtitleLabel(),13,true);
        if(active.length()>0)box.addView(active);
        if(media.isX()||media.isWeb()){io.nmd29.wvttsbridge.shell.UiStyle.show(activity,dialog);return;}
        BiliSource source=new BiliSource(activity);AtomicBoolean closed=new AtomicBoolean();
        TextView status=SettingsUi.section(box,"Đang lấy danh sách phụ đề…");LinearLayout tracks=SettingsUi.column(context);box.addView(tracks);
        SettingsUi.menuCard(box,"Tải lại danh sách","","refresh",false,false,()->{dialog.dismiss();tracks(activity,media,asrEnabled,selected,true);});
        SettingsUi.menuCard(box,"Kiểm tra API","","diagnostics",false,false,()->{dialog.dismiss();show(activity,media);});
        dialog.setOnDismissListener(d->{closed.set(true);source.close();});
        io.nmd29.wvttsbridge.shell.UiStyle.show(activity,dialog);if(!dialog.isShowing()){source.close();return;}
        new Thread(()->{
            try{
                BiliSubtitle.Availability availability=source.subtitleTracks(media,force);
                activity.runOnUiThread(()->{if(closed.get()||!dialog.isShowing())return;
                    status.setText(availability.state==BiliSubtitle.Availability.NONE?"Không có CC":availability.state==BiliSubtitle.Availability.UNKNOWN?"Chưa xác minh CC":"Phụ đề video");
                    java.util.Set<String> names=new java.util.LinkedHashSet<>();
                    for(BiliSubtitle.Track track:availability.tracks)if(names.add(track.name))SettingsUi.menuCard(tracks,track.name,"","captions",true,track.name.equals(choice),()->{dialog.dismiss();selected.accept(track.name);});
                });
            }catch(Exception e){activity.runOnUiThread(()->{if(!closed.get())status.setText("Không lấy được danh sách · "+BiliSubtitle.error(e));});}
            finally{source.close();}
        },"subtitle-track-list").start();
    }
    static void show(Activity activity,PlayerMediaView media){
        androidx.appcompat.app.AlertDialog.Builder builder=UiDialogs.alert(activity);
        TextView output=UiStyle.textView(builder.getContext());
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
