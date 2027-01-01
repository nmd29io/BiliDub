package io.nmd29.wvttsbridge.shell;

import android.animation.ValueAnimator;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/** Presentation only: never schedules data requests or changes selection. */
public final class NativeMotion {
    private static final DecelerateInterpolator EASE=new DecelerateInterpolator();
    public static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}
    @FunctionalInterface public interface FloatUpdate{void apply(float value);}
    /** One interruptible spring channel. Cancel leaves the last rendered value untouched and never commits. */
    public static final class Spring {
        private SpringAnimation motion;
        public boolean running(){return motion!=null;}
        public void cancel(){
            SpringAnimation old=motion;motion=null;
            if(old!=null)old.cancel();
        }
        public void start(float from,float target,float velocity,float visibleChange,FloatUpdate update,Runnable complete){
            cancel();
            if(!enabled()||!Float.isFinite(from)||!Float.isFinite(velocity)||
                Math.abs(from-target)<=visibleChange&&Math.abs(velocity)<=visibleChange*60){
                update.apply(target);complete.run();return;
            }
            SpringAnimation next=new SpringAnimation(new FloatValueHolder(from));
            next.setSpring(new SpringForce(target).setStiffness(500f).setDampingRatio(.92f));
            next.setMinimumVisibleChange(visibleChange);next.setStartValue(from);next.setStartVelocity(velocity);
            motion=next;
            next.addUpdateListener((a,value,v)->{if(motion==next)update.apply(value);});
            next.addEndListener((a,canceled,value,v)->{
                if(motion!=next)return;motion=null;
                if(!canceled){update.apply(target);complete.run();}
            });
            next.start();
        }
    }
    /** Track the finger in screen pixels, not coordinates of an already moving/scaled child. */
    public static final class TouchVelocity {
        private VelocityTracker tracker;
        private int pointer;
        public float x,y;
        public void begin(MotionEvent e){cancel();tracker=VelocityTracker.obtain();pointer=e.getPointerId(0);sample(e);}
        public void sample(MotionEvent e){
            if(tracker==null||e.getPointerCount()!=1||e.getPointerId(0)!=pointer)return;
            MotionEvent raw=MotionEvent.obtainNoHistory(e);
            raw.offsetLocation(e.getRawX()-e.getX(),e.getRawY()-e.getY());
            tracker.addMovement(raw);raw.recycle();
        }
        public void finish(MotionEvent e,View view,boolean up){
            x=y=0;
            if(up&&tracker!=null){sample(e);tracker.computeCurrentVelocity(1000,ViewConfiguration.get(view.getContext()).getScaledMaximumFlingVelocity());
                x=tracker.getXVelocity(pointer);y=tracker.getYVelocity(pointer);}
            recycle();
        }
        private void recycle(){if(tracker!=null){tracker.recycle();tracker=null;}}
        public void cancel(){recycle();x=y=0;}
    }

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
