package io.nmd29.wvttsbridge.shell;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

/** AndroidX owns drag distance, nested scroll, release threshold and cancellation.
 * Read the actual indicator position to tint the existing spinner (no second gesture recognizer). */
final class ThresholdRefreshLayout extends SwipeRefreshLayout {
    private boolean armed;
    ThresholdRefreshLayout(Context c){
        super(c);setColorSchemeColors(UiStyle.inactive(c));setProgressBackgroundColorSchemeColor(UiStyle.surface(c));
    }
    private void indicatorColor(){
        boolean next=isRefreshing();
        if(!next)for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);
            if(child instanceof ImageView&&child.getVisibility()==VISIBLE){
                next=child.getTop()>=getProgressViewEndOffset()-getProgressCircleDiameter();break;
            }
        }
        if(next!=armed){armed=next;setColorSchemeColors(armed?UiStyle.accent(getContext()):UiStyle.inactive(getContext()));}
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){boolean handled=super.dispatchTouchEvent(e);indicatorColor();return handled;}
    @Override public void setRefreshing(boolean refreshing){super.setRefreshing(refreshing);indicatorColor();}
}
