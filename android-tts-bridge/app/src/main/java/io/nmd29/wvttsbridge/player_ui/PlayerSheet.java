package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.NativeMotion;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.content.Context;
import android.view.*;
import android.widget.*;

/** One lower-video sheet, with its own content and gesture lifecycle. */
final class PlayerSheet extends LinearLayout {
    private final TextView title;
    private final LinearLayout header,headingRow;
    private final View handle;
    private int openMs=220,closeMs=180,snapMs=220,swipeDp=56;
    private boolean bodyDrag=true;
    private final FrameLayout body;
    private final PlayerIconButton action;
    private int motionGeneration;
    private final Runnable dismiss;
    private View content;
    private boolean selecting;
    private enum State{CLOSED,LOWER,FULL}
    private State state=State.CLOSED;
    private boolean dragging,bodyPulling;
    private float touchX,touchY;private View scrollTarget;
    private int lowerTop;
    boolean isExpanded(){return state==State.FULL;}
    void setLowerTop(int top){lowerTop=Math.max(0,top);if(state==State.LOWER&&!dragging)position(lowerTop);}
    private void position(int top){if(getLayoutParams() instanceof FrameLayout.LayoutParams){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)getLayoutParams();if(p.topMargin!=top){p.topMargin=top;setLayoutParams(p);}}}
    void collapse(){snap(false);}
    private void snap(boolean full){dragging=false;state=full?State.FULL:State.LOWER;motionGeneration++;animate().cancel();int old=getLayoutParams() instanceof FrameLayout.LayoutParams?((FrameLayout.LayoutParams)getLayoutParams()).topMargin:getTop();float offset=getTranslationY();int target=full?0:lowerTop;position(target);setTranslationY(old+offset-target);animate().translationY(0).setDuration(NativeMotion.enabled()?snapMs:0).start();}
    void setSelectionActive(boolean value){selecting=value;}
    PlayerSheet(Context c,Runnable dismiss){
        super(c);this.dismiss=dismiss;setOrientation(VERTICAL);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(UiStyle.bg(c));float r=dp(24);bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});setBackground(bg);setClipToOutline(false);
        setClickable(true);setFocusable(true);
        header=new LinearLayout(c);header.setOrientation(VERTICAL);header.setGravity(Gravity.CENTER_HORIZONTAL);
        handle=new View(c);handle.setBackground(UiStyle.rounded(c,0xff78838b,3));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(36),dp(4));hp.topMargin=dp(9);hp.bottomMargin=dp(5);header.addView(handle,hp);
        title=new TextView(c);title.setTextSize(18);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setMaxLines(2);title.setPadding(dp(12),dp(5),dp(12),dp(8));headingRow=new LinearLayout(c);headingRow.setGravity(Gravity.CENTER_VERTICAL);
        headingRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        action=new PlayerIconButton(c,PlayerIconButton.TEXT_EDIT,"Xử lý văn bản");
        action.setTextColor(UiStyle.accent(c));action.setBackgroundColor(android.graphics.Color.TRANSPARENT);action.setVisibility(GONE);
        headingRow.addView(action,new LinearLayout.LayoutParams(dp(48),dp(48)));header.addView(headingRow,new LinearLayout.LayoutParams(-1,-2));
        header.setContentDescription("Kéo lên để mở rộng, kéo xuống để thu gọn hoặc đóng");header.setOnClickListener(v->{if(isExpanded())collapse();else dismiss.run();});
        header.setOnTouchListener(new OnTouchListener(){float down;public boolean onTouch(View v,MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:down=e.getRawY();return true;
                case MotionEvent.ACTION_MOVE:drag(e.getRawY()-down);return true;
                case MotionEvent.ACTION_UP:float dy=e.getRawY()-down;if(Math.abs(dy)<dp(8))v.performClick();else release(dy);return true;
                case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:reset();return true;
                default:return true;
            }
        }});
        addView(header);
        body=new FrameLayout(c);addView(body,new LinearLayout.LayoutParams(-1,0,1));setVisibility(GONE);applyUiLayout();
    }
    void applyUiLayout(){
        Context c=getContext();float r=dp(UiStyle.uiNumber(c,"sheetRadiusDp"));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(UiStyle.bg(c));bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});setBackground(bg);
        title.setTextSize(UiStyle.uiNumber(c,"sheetTitleSp"));android.view.ViewGroup.LayoutParams hp=handle.getLayoutParams();hp.width=dp(UiStyle.uiNumber(c,"sheetHandleDp"));handle.setLayoutParams(hp);
        UiStyle.orderViews(header,"player.sheet",handle,headingRow);
        openMs=UiStyle.uiNumber(c,"sheetOpenMs");closeMs=UiStyle.uiNumber(c,"sheetCloseMs");snapMs=UiStyle.uiNumber(c,"sheetSnapMs");swipeDp=UiStyle.uiNumber(c,"sheetSwipeDp");bodyDrag=UiStyle.uiFlag(c,"sheetBodyDrag");
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void setHeadingAction(Runnable run){
        action.setVisibility(run==null?GONE:VISIBLE);
        action.setOnClickListener(run==null?null:v->run.run());
    }
    void show(String heading,View view){
        reset();state=State.LOWER;position(lowerTop);title.setText(heading);title.setVisibility(heading.isEmpty()?GONE:VISIBLE);
        if(content!=view){body.removeAllViews();body.addView(view,new FrameLayout.LayoutParams(-1,-1));content=view;}
        setVisibility(VISIBLE);bringToFront();
        if(NativeMotion.enabled()&&openMs>0){
            final int token=motionGeneration;setTranslationY(getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels);
            getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnPreDrawListener(this);
                    if(token==motionGeneration&&getVisibility()==VISIBLE){setTranslationY(getHeight());animate().translationY(0).setDuration(openMs).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
                    return true;
                }
            });
        }
    }
    void hide(){
        selecting=false;dragging=false;bodyPulling=false;scrollTarget=null;state=State.CLOSED;motionGeneration++;animate().cancel();
        if(getVisibility()!=VISIBLE||!NativeMotion.enabled()||closeMs==0){setVisibility(GONE);setTranslationY(0);return;}
        final int token=motionGeneration;
        animate().translationY(getHeight()).setDuration(closeMs).withEndAction(()->{
            if(token==motionGeneration){setVisibility(GONE);setTranslationY(0);}
        }).start();
    }
    private void drag(float y){motionGeneration++;animate().cancel();dragging=true;int base=isExpanded()?0:lowerTop;int top=Math.max(0,base+Math.round(y));int bottom=getParent() instanceof View?((View)getParent()).getHeight():base+getHeight();position(Math.min(top,bottom));setTranslationY(0);}
    private void reset(){motionGeneration++;animate().cancel();dragging=false;position(isExpanded()?0:lowerTop);setTranslationY(0);}
    private void release(float y){if(y< -dp(swipeDp)&&!isExpanded()){snap(true);}else if(y>dp(swipeDp)){if(isExpanded())snap(false);else dismiss.run();}else snap(isExpanded());}
    /** Intercept only a vertical gesture that begins in a scroller at its edge.
     * The existing child retains horizontal gestures, taps and ordinary list scrolling. */
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            bodyPulling=false;touchX=e.getRawX();touchY=e.getRawY();
            scrollTarget=scrollAt(body,touchX,touchY);
        }else if(action==MotionEvent.ACTION_MOVE&&bodyDrag&&state!=State.CLOSED&&!selecting&&scrollTarget!=null){
            float dy=e.getRawY()-touchY,dx=e.getRawX()-touchX;
            if(!bodyPulling&&!scrollTarget.canScrollVertically(-1)&&
                    (dy>dp(18)||!isExpanded()&&dy< -dp(18))&&Math.abs(dy)>Math.abs(dx)*1.5f){
                bodyPulling=true;MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();
            }
            if(bodyPulling){drag(dy);return true;}
            if(Math.abs(dx)>dp(18)||isExpanded()&&dy< -dp(18))scrollTarget=null;
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
            scrollTarget=null;
            if(bodyPulling){bodyPulling=false;if(action==MotionEvent.ACTION_UP)release(e.getRawY()-touchY);else reset();return true;}
        }
        return super.dispatchTouchEvent(e);
    }
    private View scrollAt(View view,float x,float y){
        if(view.getVisibility()!=VISIBLE)return null;
        int[] at=new int[2];view.getLocationOnScreen(at);
        if(x<at[0]||x>=at[0]+view.getWidth()||y<at[1]||y>=at[1]+view.getHeight())return null;
        if(view instanceof AbsListView||view instanceof androidx.recyclerview.widget.RecyclerView||view instanceof ScrollView)return view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;
            for(int i=group.getChildCount()-1;i>=0;i--){View result=scrollAt(group.getChildAt(i),x,y);if(result!=null)return result;}
        }
        return null;
    }
}
