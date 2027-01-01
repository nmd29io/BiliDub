package io.nmd29.wvttsbridge.catalog;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;
import io.nmd29.wvttsbridge.player_ui.SubtitleBadge;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Cache-only overlay shared by every video card, including the recent shelf. */
final class ThumbnailStatus extends FrameLayout {
    final SubtitleBadge badge;
    final TextView duration;
    ThumbnailStatus(Context c){
        super(c);int m=UiStyle.dp(c,5);
        badge=new SubtitleBadge(c);LayoutParams b=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);b.setMargins(m,0,m,m);addView(badge,b);
        duration=UiStyle.textView(c);duration.setTextSize(11);duration.setTextColor(0xffffffff);duration.setPadding(m,UiStyle.dp(c,2),m,UiStyle.dp(c,2));duration.setBackground(UiStyle.rounded(c,0xcc121416,4));
        LayoutParams d=new LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);d.setMargins(m,m,m,m);addView(duration,d);
    }
    static String durationLabel(Object data){
        return data instanceof VideoListItem?((VideoListItem)data).durationLabel():
            data instanceof WatchEntry&&((WatchEntry)data).duration>0?BiliFeed.clock((long)((WatchEntry)data).duration):
            data instanceof SeriesInfo.Episode&&((SeriesInfo.Episode)data).seconds>0?BiliFeed.clock(((SeriesInfo.Episode)data).seconds):"";
    }
    void bindDuration(String label,boolean visible){duration.setText(label);duration.setVisibility(visible&&!label.isEmpty()?View.VISIBLE:View.GONE);}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        if(duration.getVisibility()==VISIBLE&&badge.getVisibility()==VISIBLE&&
            badge.getLeft()<duration.getRight()&&duration.getLeft()<badge.getRight()+UiStyle.dp(getContext(),3)){
            // Narrow list covers: duration at the opposite (top) edge.
            int top=UiStyle.dp(getContext(),5);duration.layout(duration.getLeft(),top,duration.getRight(),top+duration.getMeasuredHeight());
        }
    }
}
