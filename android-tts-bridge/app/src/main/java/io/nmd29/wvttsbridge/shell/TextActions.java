package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.player_ui.PlayerDialogs;

import android.app.Activity;
import android.content.*;
import android.view.*;
import android.widget.*;

/** Only user-selected, plain text is passed to another app. */
public final class TextActions {
    public static void copy(Activity a,String text){
        ClipboardManager clipboard=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard==null)return;
        clipboard.setPrimaryClip(ClipData.newPlainText("BiliDub",text));
        if(android.os.Build.VERSION.SDK_INT<33)Toast.makeText(a,"Đã sao chép",Toast.LENGTH_SHORT).show();
    }
    public static void lookup(Activity a,String text){
        if(text.trim().isEmpty())return;
        Intent i=new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT,text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,true);
        try{a.startActivity(i);}
        catch(ActivityNotFoundException|SecurityException e){
            Toast.makeText(a,"Không có ứng dụng tra từ tương thích. Bạn có thể sao chép văn bản.",Toast.LENGTH_LONG).show();
        }
    }
    public static void bind(Activity a,TextView v){
        v.setOnLongClickListener(view->{show(a,v.getText().toString());return true;});
    }
    public static void inList(Activity a,TextView v,ListView list){
        bind(a,v);v.setFocusable(false);
        v.setOnClickListener(view->{
            int pos=list.getPositionForView(view);
            if(pos>=0&&pos<list.getCount())list.performItemClick(list.getChildAt(pos-list.getFirstVisiblePosition()),pos,list.getItemIdAtPosition(pos));
        });
    }
    public static void show(Activity a,String value){
        if(value.trim().isEmpty()||a.isFinishing()||a.isDestroyed())return;
        TextView text=new TextView(a);int pad=UiStyle.dp(a,18);
        text.setPadding(pad,pad,pad,pad);text.setTextSize(18);text.setText(value);text.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(a);scroll.addView(text);
        new PlayerDialogs.Builder(a).setTitle("Chọn văn bản").setView(scroll)
            .setPositiveButton("Sao chép",(d,i)->copy(a,selected(text,value)))
            .setNeutralButton("Tra từ",(d,i)->lookup(a,selected(text,value)))
            .setNegativeButton("Đóng",null).show();
    }
    private static String selected(TextView text,String all){
        int a=text.getSelectionStart(),b=text.getSelectionEnd();
        return a>=0&&b>=0&&a!=b?all.substring(Math.min(a,b),Math.max(a,b)):all;
    }
}
