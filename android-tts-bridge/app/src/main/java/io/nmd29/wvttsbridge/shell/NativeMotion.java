package io.nmd29.wvttsbridge.shell;

import android.animation.ValueAnimator;
import android.view.*;
import android.view.animation.DecelerateInterpolator;

/** Presentation only: never schedules data requests or changes selection. */
public final class NativeMotion {
    private static final DecelerateInterpolator EASE=new DecelerateInterpolator();
    public static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}
    public static void reset(View v){v.animate().withEndAction(null).cancel();v.setAlpha(1);v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);}
    public static void enter(View v,int direction,int duration){
        reset(v);if(!enabled()||!v.isAttachedToWindow())return;
        int distance=v.getWidth()>0?v.getWidth():v.getResources().getDisplayMetrics().widthPixels;
        v.setTranslationX(distance*direction);
        v.animate().translationX(0).setInterpolator(EASE).setDuration(duration).start();
    }
    public static void fade(View v,boolean visible,boolean immediate){
        fade(v,visible,immediate,150);
    }
    public static void fade(View v,boolean visible,boolean immediate,int duration){
        if(immediate||duration==0||!enabled()||!v.isAttachedToWindow()){
            v.animate().withEndAction(null).cancel();v.setAlpha(1);v.setVisibility(visible?View.VISIBLE:View.GONE);return;
        }
        v.animate().withEndAction(null).cancel();
        if(visible&&v.getVisibility()==View.VISIBLE&&v.getAlpha()==1)return;
        if(!visible&&v.getVisibility()!=View.VISIBLE)return;
        if(visible){
            if(v.getVisibility()!=View.VISIBLE){v.setAlpha(0);v.setVisibility(View.VISIBLE);}
            v.animate().alpha(1).setInterpolator(EASE).setDuration(duration).start();
        }else{
            v.animate().alpha(0).setInterpolator(EASE).setDuration(duration).withEndAction(()->{v.setVisibility(View.GONE);v.setAlpha(1);}).start();
        }
    }
}
