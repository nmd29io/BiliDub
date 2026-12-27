package io.nmd29.wvttsbridge.shell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/** Fixed viewport, native nested scroll consumption; no resizing during scroll. */
final class CollapsingHeaderLayout extends FrameLayout {
    private final View header, content;
    private int height,snapMs=150;
    private int offset;
    private boolean allowed=true,configured=true;
    private ValueAnimator snap;
    CollapsingHeaderLayout(Context c, View header, View content, int height){
        super(c);this.header=header;this.content=content;this.height=height;
        addView(content,new LayoutParams(-1,-1));addView(header,new LayoutParams(-1,height));
        header.setBackgroundColor(UiStyle.bg(c));apply(0);
    }
    void configure(int nextHeight,boolean collapse,int duration){
        stop();int next=height==0?0:Math.round(offset*(nextHeight/(float)height));
        height=nextHeight;configured=collapse;snapMs=duration;
        LayoutParams p=(LayoutParams)header.getLayoutParams();p.height=height;header.setLayoutParams(p);
        apply(allowed&&configured?next:0);
    }
    private void apply(int value){
        offset=Math.max(0,Math.min(height,value));
        header.setTranslationY(-offset);content.setTranslationY(height-offset);
        header.setImportantForAccessibility(offset==height?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }
    private void stop(){if(snap!=null){snap.cancel();snap=null;}}
    void allow(boolean value){allowed=value;if(!allowed||!configured){stop();apply(0);}}
    @Override public boolean onStartNestedScroll(View child,View target,int axes){return allowed&&configured&&(axes&View.SCROLL_AXIS_VERTICAL)!=0;}
    @Override public void onNestedScrollAccepted(View child,View target,int axes){super.onNestedScrollAccepted(child,target,axes);stop();}
    @Override public void onNestedPreScroll(View target,int dx,int dy,int[] consumed){
        if(!allowed||!configured||dy==0)return;
        if(dy>0&&!target.canScrollVertically(1))return;
        int before=offset;apply(offset+dy);consumed[1]=offset-before;
    }
    @Override public void onStopNestedScroll(View target){
        super.onStopNestedScroll(target);stop();
        int end=offset>=height/2?height:0;
        if(!allowed||!configured)end=0;
        if(end==offset)return;
        if(!NativeMotion.enabled()||snapMs==0){apply(end);return;}
        snap=ValueAnimator.ofInt(offset,end);snap.setDuration(snapMs);snap.addUpdateListener(a->apply((Integer)a.getAnimatedValue()));snap.start();
    }
    static boolean hasHiddenHeader(View child){
        for(android.view.ViewParent parent=child.getParent();parent!=null;parent=parent.getParent())
            if(parent instanceof CollapsingHeaderLayout)return ((CollapsingHeaderLayout)parent).offset>0;
        return false;
    }
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
}
