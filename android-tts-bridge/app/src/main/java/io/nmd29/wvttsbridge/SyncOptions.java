package io.nmd29.wvttsbridge;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
final class SyncOptions {
    static final String KEY="speechSyncMode";
    static SpeechSync.Mode get(SharedPreferences prefs){return SpeechSync.parse(prefs.getString(KEY,"AUTO"));}
    static String label(SharedPreferences prefs){return SpeechSync.LABELS[get(prefs).ordinal()];}
    static void show(Activity a,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);
        String[] labels={"Tự động · chồng tối đa 0,4 giây","Ngắt câu trước · không chồng","Đọc nối tiếp · chờ tối đa 0,8 giây","Đọc chồng · tối đa 2 câu / 2 giây"};
        new AlertDialog.Builder(a).setTitle("Đồng bộ giọng đọc").setSingleChoiceItems(labels,get(p).ordinal(),(d,i)->{
            p.edit().putString(KEY,SpeechSync.Mode.values()[i].name()).apply();d.dismiss();changed.run();
        }).setNegativeButton("Đóng",null).show();
    }
}
