package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.player_ui.PageSwipePolicy;

import android.animation.*;
import android.content.Context;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.function.Consumer;

/** Horizontal gesture owner. Vertical gestures and taps stay with native children. */
public final class SwipePager extends FrameLayout {
    public interface Host {
        boolean canStart(int direction,float rawX,float rawY);
        boolean busy();
        void drag(float dx);
        void release(float velocity,boolean cancelled);
    }
    private final Host host;
    private final int slop;
    private float downX,downY;
    private boolean tracking,dragging,consume;
    private VelocityTracker velocity;
    public SwipePager(Context context,Host host){
        super(context);this.host=host;slop=ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(true);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            resetTouch();consume=host.busy();
            if(consume)return true;
            downX=e.getRawX();downY=e.getRawY();
            tracking=e.getX()>UiStyle.dp(getContext(),24)&&e.getX()<getWidth()-UiStyle.dp(getContext(),24)
                &&!interactiveAt(this,downX,downY);
            if(tracking){velocity=VelocityTracker.obtain();velocity.addMovement(e);}
            return super.dispatchTouchEvent(e)||tracking;
        }
        if(consume){if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)resetTouch();return true;}
        if(velocity!=null)velocity.addMovement(e);
        if(action==MotionEvent.ACTION_MOVE&&(tracking||dragging)){
            float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
            if(!dragging){
                int axis=PageSwipePolicy.axis(dx,dy,slop);
                if(axis<0)tracking=false;
                else if(axis>0){
                    if(host.canStart(PageSwipePolicy.direction(dx),downX,downY)){
                        MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                        dragging=true;
                    }else tracking=false;
                }
            }
            if(dragging){host.drag(PageSwipePolicy.clamp(dx,getWidth()));return true;}
        }
        if(dragging&&(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)){
            if(action==MotionEvent.ACTION_UP)host.drag(PageSwipePolicy.clamp(e.getRawX()-downX,getWidth()));
            float speed=0;if(velocity!=null){velocity.computeCurrentVelocity(1000);speed=velocity.getXVelocity();}
            host.release(speed,action!=MotionEvent.ACTION_UP);resetTouch();consume=action==MotionEvent.ACTION_POINTER_DOWN;return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)resetTouch();
        return super.dispatchTouchEvent(e);
    }
    private void resetTouch(){tracking=dragging=consume=false;if(velocity!=null){velocity.recycle();velocity=null;}}
    private static boolean interactiveAt(View v,float x,float y){
        if(!v.isShown())return false;
        int[] loc=new int[2];v.getLocationOnScreen(loc);if(x<loc[0]||y<loc[1]||x>=loc[0]+v.getWidth()||y>=loc[1]+v.getHeight())return false;
        if(v instanceof EditText||v instanceof SeekBar||v instanceof Switch||v instanceof HorizontalScrollView)return true;
        if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=group.getChildCount()-1;i>=0;i--)if(interactiveAt(group.getChildAt(i),x,y))return true;}
        return false;
    }
    public static boolean commit(View v,float dx,float speed){return PageSwipePolicy.commit(dx,v.getWidth(),speed,UiStyle.dp(v.getContext(),650),ViewConfiguration.get(v.getContext()).getScaledTouchSlop());}
    public static ValueAnimator settle(float from,float to,Consumer<Float> update,Runnable end){
        ValueAnimator animator=ValueAnimator.ofFloat(from,to);animator.setDuration(220);animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a->update.accept((Float)a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter(){boolean cancelled;@Override public void onAnimationCancel(Animator a){cancelled=true;}@Override public void onAnimationEnd(Animator a){if(!cancelled)end.run();}});
        return animator;
    }
}
