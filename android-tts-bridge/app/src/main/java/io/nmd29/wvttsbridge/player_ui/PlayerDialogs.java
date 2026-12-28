package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.MainActivity;

import android.app.Activity;
import android.app.AlertDialog;

/** Track native dialogs owned by the single player Activity without replacing caller listeners. */
public final class PlayerDialogs {
    public static final class Builder extends AlertDialog.Builder {
        private final Activity owner;private boolean selection;
        public Builder(Activity owner){super(owner,io.nmd29.wvttsbridge.shell.UiStyle.dark(owner)?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);this.owner=owner;}
        @Override public Builder setItems(CharSequence[] items,android.content.DialogInterface.OnClickListener listener){selection=true;super.setItems(items,listener);return this;}
        @Override public Builder setSingleChoiceItems(CharSequence[] items,int checked,android.content.DialogInterface.OnClickListener listener){selection=true;super.setSingleChoiceItems(items,checked,listener);return this;}
        @Override public Builder setMultiChoiceItems(CharSequence[] items,boolean[] checked,android.content.DialogInterface.OnMultiChoiceClickListener listener){selection=true;super.setMultiChoiceItems(items,checked,listener);return this;}
        @Override public AlertDialog show(){
            AlertDialog dialog=create();if(!PlayerDialogs.show(owner,dialog))return dialog;
            if(selection&&dialog.getWindow()!=null){
                android.view.Window w=dialog.getWindow();w.setGravity(android.view.Gravity.BOTTOM);w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                w.setBackgroundDrawable(io.nmd29.wvttsbridge.shell.UiStyle.rounded(owner,io.nmd29.wvttsbridge.shell.UiStyle.bg(owner),20));
            }
            return dialog;
        }
    }
    public static void quickSwitch(android.view.View control,java.util.function.IntConsumer switchBy){
        final float threshold=28*control.getResources().getDisplayMetrics().density;
        control.setOnTouchListener(new android.view.View.OnTouchListener(){float x,y;boolean swipe,cancelled;
            public boolean onTouch(android.view.View v,android.view.MotionEvent e){
                int action=e.getActionMasked();
                if(action==android.view.MotionEvent.ACTION_DOWN){x=e.getRawX();y=e.getRawY();swipe=cancelled=false;if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);return false;}
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                if(action==android.view.MotionEvent.ACTION_POINTER_DOWN){cancelled=true;cancel(v,e);return true;}
                if(action==android.view.MotionEvent.ACTION_MOVE){
                    if(!swipe&&!cancelled&&Math.abs(dy)>threshold*.4f&&Math.abs(dy)>Math.abs(dx)*1.3f){swipe=true;cancel(v,e);}
                    return swipe||cancelled;
                }
                if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(false);
                    if(swipe&&!cancelled&&action==android.view.MotionEvent.ACTION_UP&&Math.abs(dy)>=threshold){v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);switchBy.accept(dy<0?1:-1);}
                    return swipe||cancelled;
                }return swipe||cancelled;
            }
            private void cancel(android.view.View v,android.view.MotionEvent e){v.cancelLongPress();android.view.MotionEvent cancel=android.view.MotionEvent.obtain(e);cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);v.onTouchEvent(cancel);cancel.recycle();v.setPressed(false);}
        });
    }
    public static boolean show(Activity owner,AlertDialog dialog){
        if(owner.isFinishing()||owner.isDestroyed())return false;
        if(owner instanceof MainActivity){
            MainActivity host=(MainActivity)owner;
            if(!host.canShowUiDialog())return false;
            host.trackUiDialog(dialog);
        }
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(io.nmd29.wvttsbridge.shell.UiStyle.rounded(owner,io.nmd29.wvttsbridge.shell.UiStyle.surface(owner),24));
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){android.widget.Button b=dialog.getButton(which);if(b!=null)b.setTextColor(io.nmd29.wvttsbridge.shell.UiStyle.accent(owner));}
        return true;
    }
}
