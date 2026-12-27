package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import java.util.function.BooleanSupplier;

/** Keep a downward drag alive across resolver -> SurfaceView handoff. */
final class LoadingVideoFrame extends FrameLayout {
    private final BooleanSupplier loading;
    private final Runnable minimize;
    private final float threshold;
    private float x,y;
    private boolean tracking;
    LoadingVideoFrame(Context context,BooleanSupplier loading,Runnable minimize){
        super(context);this.loading=loading;this.minimize=minimize;
        threshold=45*getResources().getDisplayMetrics().density;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            tracking=loading.getAsBoolean();x=event.getRawX();y=event.getRawY();
        }
        if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)tracking=false;
        if(tracking&&action==MotionEvent.ACTION_UP){
            tracking=false;
            if(GesturePolicy.minimize(event.getRawX()-x,event.getRawY()-y,threshold)){
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
                minimize.run();return true;
            }
        }
        return super.dispatchTouchEvent(event)||tracking;
    }
}
