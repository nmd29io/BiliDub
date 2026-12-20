package io.nmd29.wvttsbridge;
import android.app.*;
import android.widget.*;
import java.util.Locale;

final class CacheOptions {
    static String size(long bytes){if(bytes<1024)return bytes+" B";if(bytes<1048576)return String.format(Locale.ROOT,"%.1f KiB",bytes/1024.0);return String.format(Locale.ROOT,"%.2f MiB",bytes/1048576.0);}
    static void show(Activity a){
        DiskCache disk=DiskCache.get(a);android.content.SharedPreferences prefs=TtsChoices.prefs(a);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int p=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(p,p,p,0);
        TextView status=new TextView(a);status.setText("Đang đọc cache…");box.addView(status);
        int[] textLimits={0,8,16,32,64,128},audioLimits={0,64,128,256,512,1024},sampleLimits={0,8,16,32,64,128};
        Spinner translations=spinner(a,box,"Giới hạn cache bản dịch",textLimits,prefs.getInt("translationCacheMB",32));
        Spinner audio=spinner(a,box,"Giới hạn cache audio TTS",audioLimits,prefs.getInt("audioCacheMB",128));
        Spinner samples=spinner(a,box,"Giới hạn mẫu Piper",sampleLimits,prefs.getInt("piperSampleCacheMB",32));
        SubtitleCache subtitles=new SubtitleCache(new java.io.File(a.getCacheDir(),"raw-subtitles"));
        Spinner sub=spinner(a,box,"Giới hạn cache phụ đề gốc",textLimits,prefs.getInt("subtitleCacheMB",32));
        TextView video=new TextView(a);video.setText("Video/audio gốc: dùng bộ đệm mặc định của MPV, không lưu range giữa phiên.");box.addView(video);
        Runnable update=()->new Thread(()->{long[] stats=disk.stats();long explore=FeedCache.bytes(a);long[] raw=subtitles.stats();a.runOnUiThread(()->{if(!a.isDestroyed())status.setText("Phụ đề gốc: "+raw[1]+" video/phần · "+raw[2]+" cue · "+size(raw[0])+"\nBản dịch: "+stats[2]+" cue · "+size(stats[0])+" (dữ liệu)\nÂm thanh TTS: "+size(stats[1])+" · mẫu Piper: "+size(stats[3])+"\nKhám phá: "+size(explore)+"\nNhật ký: "+size(BridgeLog.bytes()));});},"cache-stats").start();
        Button clearText=new Button(a),clearAudio=new Button(a);clearText.setText("Xóa cache bản dịch");clearAudio.setText("Xóa cache TTS");clearText.setAllCaps(false);clearAudio.setAllCaps(false);box.addView(clearText);box.addView(clearAudio);
        java.util.function.Consumer<Boolean> clear=isText->new AlertDialog.Builder(a).setTitle(isText?"Xóa cache bản dịch?":"Xóa cache âm thanh?").setMessage("Không xóa lịch sử, model hoặc cài đặt. Dữ liệu trong phiên phát hiện tại có thể vẫn còn.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->new Thread(()->{if(isText)disk.clearTranslation();else disk.clearAudio();update.run();},"cache-clear").start()).show();
        clearText.setOnClickListener(v->clear.accept(true));clearAudio.setOnClickListener(v->clear.accept(false));
        Button clearSamples=new Button(a);clearSamples.setText("Xóa mẫu Piper");clearSamples.setAllCaps(false);box.addView(clearSamples);
        clearSamples.setOnClickListener(v->new AlertDialog.Builder(a).setMessage("Xóa tất cả mẫu nghe thử Piper? Không xóa model hoặc TTS.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->new Thread(()->{disk.clearSamples();update.run();},"sample-clear").start()).show());
        Button clearExplore=new Button(a);clearExplore.setAllCaps(false);clearExplore.setText("Xóa cache Khám phá");box.addView(clearExplore);
        clearExplore.setOnClickListener(v->new AlertDialog.Builder(a).setTitle("Xóa cache Khám phá?").setMessage("Xóa danh sách, vị trí cuộn, ảnh và bản dịch tiêu đề đã lưu. Không xóa lịch sử xem hoặc cache phụ đề/TTS.")
            .setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->new Thread(()->{FeedCache.clearAll(a);update.run();},"explore-clear").start()).show());
        Button clearSub=new Button(a);clearSub.setText("Xóa cache phụ đề gốc");clearSub.setAllCaps(false);box.addView(clearSub);
        clearSub.setOnClickListener(v->new AlertDialog.Builder(a).setMessage("Xóa phụ đề gốc đã lưu? Không xóa bản dịch, TTS hoặc lịch sử.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->new Thread(()->{subtitles.clear();update.run();},"subtitle-clear").start()).show());
        Button clearLog=new Button(a);clearLog.setText("Xóa nhật ký");clearLog.setAllCaps(false);box.addView(clearLog);
        clearLog.setOnClickListener(v->new AlertDialog.Builder(a).setMessage("Xóa nhật ký chẩn đoán đã lưu?").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(dd,i)->{BridgeLog.clear();update.run();}).show());
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        new AlertDialog.Builder(a).setTitle("Bộ nhớ cache").setView(scroll).setPositiveButton("Lưu",(d,i)->{
            prefs.edit().putInt("subtitleCacheMB",textLimits[sub.getSelectedItemPosition()]).putInt("piperSampleCacheMB",sampleLimits[samples.getSelectedItemPosition()]).putInt("translationCacheMB",textLimits[translations.getSelectedItemPosition()]).putInt("audioCacheMB",audioLimits[audio.getSelectedItemPosition()]).apply();
            new Thread(()->{disk.trim();subtitles.trim(prefs.getInt("subtitleCacheMB",32));},"cache-trim").start();
        }).setNegativeButton("Đóng",null).show();update.run();
    }
    private static Spinner spinner(Activity a,LinearLayout box,String caption,int[] values,int selected){

        TextView label=new TextView(a);label.setText(caption);box.addView(label);Spinner spinner=new Spinner(a);String[] names=new String[values.length];int index=0;
        for(int i=0;i<values.length;i++){names[i]=values[i]==0?"Tắt":values[i]+" MB";if(values[i]==selected)index=i;}
        spinner.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,names));spinner.setSelection(index);box.addView(spinner);return spinner;
    }
}

