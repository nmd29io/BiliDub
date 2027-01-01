package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import java.util.function.BooleanSupplier;

/** Keep a downward drag alive across resolver -> SurfaceView handoff. */
final class LoadingVideoFrame extends FrameLayout {
    private final BooleanSupplier loading;
    interface Drag {
        void begin(MotionEvent event);
        void sample(MotionEvent event);
        void finish(MotionEvent event,boolean commit);
        void cancel();
    }
    private final Drag drag;
    private final float threshold;
    private float x,y;
    private boolean tracking;
    LoadingVideoFrame(Context context,BooleanSupplier loading,Drag drag){
        super(context);this.loading=loading;this.drag=drag;
        threshold=45*getResources().getDisplayMetrics().density;
    }
    @Override protected void onDetachedFromWindow(){
        // The same loading frame is reattached synchronously when the resolver hands off
        // to MPV. Do not discard the finger velocity on that temporary detach.
        if(tracking)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
            if(!isAttachedToWindow()){drag.cancel();tracking=false;}
        });
        super.onDetachedFromWindow();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            tracking=loading.getAsBoolean();x=event.getRawX();y=event.getRawY();
            drag.cancel();if(tracking)drag.begin(event);
        }
        if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){tracking=false;drag.cancel();}
        if(tracking&&action==MotionEvent.ACTION_MOVE)drag.sample(event);
        if(tracking&&action==MotionEvent.ACTION_UP){
            tracking=false;
            if(GesturePolicy.minimize(event.getRawX()-x,event.getRawY()-y,threshold)){
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
                drag.finish(event,true);return true;
            }
            drag.finish(event,false);
        }
        return super.dispatchTouchEvent(event)||tracking;
    }
}
