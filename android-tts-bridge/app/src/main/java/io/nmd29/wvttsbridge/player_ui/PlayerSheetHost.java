package io.nmd29.wvttsbridge.player_ui;
import io.nmd29.wvttsbridge.shell.UiStyle;
import android.content.Context;
import android.view.*;
import android.widget.*;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDragHandleView;
/** Persistent player sheet: hidden, collapsed below the player, expanded. No custom drag engine. */
final class PlayerSheetHost extends CoordinatorLayout {
    private final LinearLayout panel;
    private final TextView title;
    private final FrameLayout body;
    private final PlayerIconButton action;
    private final HandleBehavior behavior;
    private final Runnable dismiss;
    private boolean opened;
    private int lowerTop;
    PlayerSheetHost(Context c,Runnable dismiss){
        super(UiStyle.material(c));this.dismiss=dismiss;
        Context m=getContext();panel=new LinearLayout(m);panel.setOrientation(LinearLayout.VERTICAL);panel.setClickable(true);
        panel.setBackground(UiStyle.rounded(m,UiStyle.bg(c),16));panel.setClipToOutline(true);
        LinearLayout header=new LinearLayout(m);header.setOrientation(LinearLayout.VERTICAL);header.setBackgroundColor(UiStyle.surface(c));
        BottomSheetDragHandleView handle=new BottomSheetDragHandleView(m);header.addView(handle,new LinearLayout.LayoutParams(-1,0));handle.setVisibility(GONE);
        LinearLayout row=new LinearLayout(m);row.setGravity(Gravity.CENTER_VERTICAL);
        title=new TextView(m);title.setTextSize(18);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setTextColor(UiStyle.text(c));title.setPadding(UiStyle.dp(c,16),0,0,0);row.addView(title,new LinearLayout.LayoutParams(0,UiStyle.dp(c,48),1));title.setGravity(Gravity.CENTER_VERTICAL);
        action=new PlayerIconButton(m,PlayerIconButton.TEXT_EDIT,"Xử lý văn bản");action.setVisibility(GONE);row.addView(action,new LinearLayout.LayoutParams(UiStyle.dp(c,48),UiStyle.dp(c,48)));
        PlayerIconButton close=new PlayerIconButton(m,PlayerIconButton.CLOSE,"Đóng");close.setOnClickListener(v->dismiss.run());row.addView(close,new LinearLayout.LayoutParams(UiStyle.dp(c,48),UiStyle.dp(c,48)));
        header.addView(row);panel.addView(header);body=new FrameLayout(m);panel.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        for(View staticArea:new View[]{action,close,body})blockDirectDrag(staticArea);
        behavior=new HandleBehavior();behavior.setHideable(true);behavior.setFitToContents(true);behavior.setSkipCollapsed(false);behavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        CoordinatorLayout.LayoutParams lp=new CoordinatorLayout.LayoutParams(-1,-1);lp.setBehavior(behavior);addView(panel,lp);
        behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback(){
            public void onSlide(View view,float offset){}
            public void onStateChanged(View view,int state){if(state==BottomSheetBehavior.STATE_HIDDEN){if(opened){opened=false;dismiss.run();}setVisibility(GONE);}}
        });
        setVisibility(GONE);
    }
    private static void blockDirectDrag(View view){
        view.setClickable(true);
        view.setOnTouchListener((v,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)v.getParent().requestDisallowInterceptTouchEvent(true);
            else if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL)v.getParent().requestDisallowInterceptTouchEvent(false);
            return false;
        });
    }
    private static void enableNestedLists(View view){
        if(view instanceof AbsListView||view instanceof ScrollView)view.setNestedScrollingEnabled(true);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)enableNestedLists(group.getChildAt(i));}
    }
    /** Material owns all drag coordinates, velocity and settling. While the
     * nested list owns a touch, permit only downward transfer at its top. */
    private static final class HandleBehavior extends BottomSheetBehavior<LinearLayout>{
        private boolean selection,nestedTouch;
        void selection(boolean value){selection=value;setDraggable(!selection&&!nestedTouch);}
        @Override public boolean onStartNestedScroll(CoordinatorLayout parent,LinearLayout child,View direct,View target,int axes,int type){
            boolean accepted=super.onStartNestedScroll(parent,child,direct,target,axes,type);
            if(accepted&&type==androidx.core.view.ViewCompat.TYPE_TOUCH){nestedTouch=true;setDraggable(false);}
            return accepted;
        }
        @Override public void onNestedPreScroll(CoordinatorLayout parent,LinearLayout child,View target,int dx,int dy,int[] consumed,int type){
            if(!selection&&nestedTouch&&dy<0&&Math.abs(dy)>Math.abs(dx)&&!target.canScrollVertically(-1)){
                setDraggable(true);
                try{super.onNestedPreScroll(parent,child,target,dx,dy,consumed,type);}
                finally{setDraggable(false);}
            }
        }
        @Override public void onStopNestedScroll(CoordinatorLayout parent,LinearLayout child,View target,int type){
            if(type==androidx.core.view.ViewCompat.TYPE_TOUCH){nestedTouch=false;setDraggable(!selection);}
            super.onStopNestedScroll(parent,child,target,type);
        }
        @Override public boolean onNestedPreFling(CoordinatorLayout parent,LinearLayout child,View target,float vx,float vy){
            return !selection&&getState()==STATE_DRAGGING&&vy<0&&super.onNestedPreFling(parent,child,target,vx,vy);
        }
    }
    boolean isExpanded(){return behavior.getState()==BottomSheetBehavior.STATE_EXPANDED;}
    void setLowerTop(int top){lowerTop=Math.max(0,top);int h=getHeight();if(h>0)behavior.setPeekHeight(Math.max(UiStyle.dp(getContext(),64),h-lowerTop));}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);setLowerTop(lowerTop);}
    void collapse(){if(opened)behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);}
    void setSelectionActive(boolean value){behavior.selection(value);}
    void setHeadingAction(Runnable run){action.setVisibility(run==null?GONE:VISIBLE);action.setOnClickListener(run==null?null:v->run.run());}
    void show(String heading,View view){title.setText(heading);if(view.getParent()!=body){if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);body.removeAllViews();body.addView(view,new FrameLayout.LayoutParams(-1,-1));enableNestedLists(view);}opened=true;setVisibility(VISIBLE);setLowerTop(lowerTop);behavior.setState(BottomSheetBehavior.STATE_COLLAPSED);}
    void hide(){opened=false;behavior.setState(BottomSheetBehavior.STATE_HIDDEN);if(!isLaidOut())setVisibility(GONE);}
}
