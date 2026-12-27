package io.nmd29.wvttsbridge.shell;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.widget.Button;
import android.widget.LinearLayout;

/** A single indicator moves without measuring or rebuilding the tab contents. */
public final class TabRail extends LinearLayout {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float index;
    private ValueAnimator motion;
    public TabRail(Context context){super(context);setWillNotDraw(false);paint.setColor(UiStyle.surface(context));}
    public void position(float value,boolean animate){
        if(motion!=null){motion.cancel();motion=null;}
        value=Math.max(0,Math.min(getChildCount()-1,value));
        if(animate&&isAttachedToWindow()&&NativeMotion.enabled()&&value!=index){
            motion=ValueAnimator.ofFloat(index,value);motion.setDuration(180);
            motion.addUpdateListener(a->{index=(Float)a.getAnimatedValue();invalidate();});motion.start();
        }else{index=value;invalidate();}
    }
    public void style(Button button,boolean selected){NativeTabs.style(button,selected);button.setBackground(UiStyle.ripple(getContext(),Color.TRANSPARENT,12));}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);if(getChildCount()==0)return;
        int left=Math.min((int)index,getChildCount()-1),right=Math.min(left+1,getChildCount()-1);
        float t=index-left,radius=12*getResources().getDisplayMetrics().density;
        android.view.View a=getChildAt(left),b=getChildAt(right);
        canvas.drawRoundRect(a.getLeft()+(b.getLeft()-a.getLeft())*t,0,a.getRight()+(b.getRight()-a.getRight())*t,getHeight(),radius,radius,paint);
    }
    @Override protected void onDetachedFromWindow(){if(motion!=null)motion.cancel();super.onDetachedFromWindow();}
}
