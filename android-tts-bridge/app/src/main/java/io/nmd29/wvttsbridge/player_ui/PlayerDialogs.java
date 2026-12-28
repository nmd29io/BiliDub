package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.MainActivity;

import android.app.Activity;
import android.app.AlertDialog;

/** Track native dialogs owned by the single player Activity without replacing caller listeners. */
public final class PlayerDialogs {
    public static final class Builder extends AlertDialog.Builder {
        private final Activity owner;
        public Builder(Activity owner){super(owner);this.owner=owner;}
        @Override public AlertDialog show(){AlertDialog dialog=create();PlayerDialogs.show(owner,dialog);return dialog;}
    }
    public static void quickSwitch(android.view.View control,java.util.function.IntConsumer switchBy){
        final float threshold=48*control.getResources().getDisplayMetrics().density;
        control.setOnTouchListener(new android.view.View.OnTouchListener(){float x,y;boolean swipe;
            public boolean onTouch(android.view.View v,android.view.MotionEvent e){
                int action=e.getActionMasked();if(action==android.view.MotionEvent.ACTION_DOWN){x=e.getX();y=e.getY();swipe=false;if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);return false;}
                float dx=e.getX()-x,dy=e.getY()-y;
                if(action==android.view.MotionEvent.ACTION_MOVE){if(!swipe&&Math.abs(dx)>threshold*.5f&&Math.abs(dx)>Math.abs(dy)*1.5f){swipe=true;v.cancelLongPress();v.setPressed(false);}return swipe;}
                if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(false);if(swipe&&action==android.view.MotionEvent.ACTION_UP&&Math.abs(dx)>=threshold)switchBy.accept(dx<0?1:-1);return swipe;}return false;
            }
        });
    }
    private static void bindChoiceSwipe(AlertDialog dialog){
        android.widget.ListView list=dialog.getListView();if(list==null||list.getChoiceMode()!=android.widget.AbsListView.CHOICE_MODE_SINGLE)return;
        final float threshold=56*list.getResources().getDisplayMetrics().density;
        list.setOnTouchListener(new android.view.View.OnTouchListener(){float x,y;boolean horizontal,vertical;
            public boolean onTouch(android.view.View v,android.view.MotionEvent e){
                int action=e.getActionMasked();if(action==android.view.MotionEvent.ACTION_DOWN){x=e.getX();y=e.getY();horizontal=vertical=false;return false;}
                float dx=e.getX()-x,dy=e.getY()-y;
                if(action==android.view.MotionEvent.ACTION_MOVE){
                    if(!horizontal&&Math.abs(dy)>threshold*.5f&&Math.abs(dy)>Math.abs(dx))vertical=true;
                    if(!vertical&&!horizontal&&Math.abs(dx)>threshold*.5f&&Math.abs(dx)>Math.abs(dy)*1.5f){horizontal=true;
                        android.view.MotionEvent cancel=android.view.MotionEvent.obtain(e);cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);list.onTouchEvent(cancel);cancel.recycle();}
                    return horizontal;
                }
                if(action==android.view.MotionEvent.ACTION_UP&&horizontal){
                    if(Math.abs(dx)>=threshold){int count=list.getCount(),old=list.getCheckedItemPosition();if(old<0)old=list.pointToPosition((int)x,(int)y);
                        if(count>0){int target=Math.max(0,Math.min(count-1,Math.max(0,old)+(dx<0?1:-1)));if(target!=old){
                            int child=target-list.getFirstVisiblePosition();android.view.View item=child>=0&&child<list.getChildCount()?list.getChildAt(child):null;
                            list.performItemClick(item,target,list.getItemIdAtPosition(target));}}}return true;
                }return horizontal;
            }
        });
    }
    public static boolean show(Activity owner,AlertDialog dialog){
        if(owner.isFinishing()||owner.isDestroyed())return false;
        if(owner instanceof MainActivity){
            MainActivity host=(MainActivity)owner;
            if(!host.canShowUiDialog())return false;
            host.trackUiDialog(dialog);
        }
        dialog.show();bindChoiceSwipe(dialog);return true;
    }
}
