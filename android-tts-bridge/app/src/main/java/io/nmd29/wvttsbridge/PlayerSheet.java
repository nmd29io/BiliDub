package io.nmd29.wvttsbridge;

import android.content.Context;
import android.view.*;
import android.widget.*;

/** One lower-video sheet, with its own content and gesture lifecycle. */
final class PlayerSheet extends LinearLayout {
    private final TextView title;
    private final FrameLayout body;
    private final PlayerIconButton action;
    private int motionGeneration;
    private final Runnable dismiss;
    private View content;
    private boolean selecting;
    private boolean expanded;
    private int lowerTop;
    boolean isExpanded(){return expanded;}
    void setLowerTop(int top){lowerTop=Math.max(0,top);if(getVisibility()==VISIBLE&&!expanded)position(lowerTop);}
    private void position(int top){if(getLayoutParams() instanceof FrameLayout.LayoutParams){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)getLayoutParams();if(p.topMargin!=top){p.topMargin=top;setLayoutParams(p);}}}
    void collapse(){snap(false);}
    private void snap(boolean full){expanded=full;motionGeneration++;animate().cancel();int old=getLayoutParams() instanceof FrameLayout.LayoutParams?((FrameLayout.LayoutParams)getLayoutParams()).topMargin:getTop();float offset=getTranslationY();int target=full?0:lowerTop;position(target);setTranslationY(old+offset-target);animate().translationY(0).setDuration(NativeMotion.enabled()?220:0).start();}
    void setSelectionActive(boolean value){selecting=value;}
    PlayerSheet(Context c,Runnable dismiss){
        super(c);this.dismiss=dismiss;setOrientation(VERTICAL);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(UiStyle.bg(c));float r=dp(24);bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});setBackground(bg);setClipToOutline(false);
        setClickable(true);setFocusable(true);
        LinearLayout header=new LinearLayout(c);header.setOrientation(VERTICAL);header.setGravity(Gravity.CENTER_HORIZONTAL);
        View handle=new View(c);handle.setBackground(UiStyle.rounded(c,0xff78838b,3));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(36),dp(4));hp.topMargin=dp(9);hp.bottomMargin=dp(5);header.addView(handle,hp);
        title=new TextView(c);title.setTextSize(18);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setMaxLines(2);title.setPadding(dp(12),dp(5),dp(12),dp(8));LinearLayout headingRow=new LinearLayout(c);headingRow.setGravity(Gravity.CENTER_VERTICAL);
        headingRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        action=new PlayerIconButton(c,PlayerIconButton.TEXT_EDIT,"Xử lý văn bản");
        action.setTextColor(UiStyle.accent(c));action.setBackgroundColor(android.graphics.Color.TRANSPARENT);action.setVisibility(GONE);
        headingRow.addView(action,new LinearLayout.LayoutParams(dp(48),dp(48)));header.addView(headingRow,new LinearLayout.LayoutParams(-1,-2));
        header.setContentDescription("Kéo lên để mở rộng, kéo xuống để thu gọn hoặc đóng");header.setOnClickListener(v->dismiss.run());
        header.setOnTouchListener(new OnTouchListener(){float down;public boolean onTouch(View v,MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:down=e.getRawY();return true;
                case MotionEvent.ACTION_MOVE:drag(e.getRawY()-down);return true;
                case MotionEvent.ACTION_UP:float dy=e.getRawY()-down;release(dy);if(Math.abs(dy)<dp(8))v.performClick();return true;
                case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:reset();return true;
                default:return true;
            }
        }});
        addView(header);
        body=new FrameLayout(c);addView(body,new LinearLayout.LayoutParams(-1,0,1));setVisibility(GONE);
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void setHeadingAction(Runnable run){
        action.setVisibility(run==null?GONE:VISIBLE);
        action.setOnClickListener(run==null?null:v->run.run());
    }
    void show(String heading,View view){
        reset();expanded=false;position(lowerTop);title.setText(heading);title.setVisibility(heading.isEmpty()?GONE:VISIBLE);
        if(content!=view){body.removeAllViews();body.addView(view,new FrameLayout.LayoutParams(-1,-1));content=view;}
        setVisibility(VISIBLE);bringToFront();
        if(NativeMotion.enabled()){
            final int token=motionGeneration;setTranslationY(getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels);
            getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                public boolean onPreDraw(){
                    if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnPreDrawListener(this);
                    if(token==motionGeneration&&getVisibility()==VISIBLE){setTranslationY(getHeight());animate().translationY(0).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
                    return true;
                }
            });
        }
    }
    void hide(){
        selecting=false;motionGeneration++;animate().cancel();
        if(getVisibility()!=VISIBLE||!NativeMotion.enabled()){setVisibility(GONE);setTranslationY(0);return;}
        final int token=motionGeneration;
        animate().translationY(getHeight()).setDuration(180).withEndAction(()->{
            if(token==motionGeneration){setVisibility(GONE);setTranslationY(0);}
        }).start();
    }
    private void drag(float y){motionGeneration++;animate().cancel();int base=expanded?0:lowerTop;int top=Math.max(0,base+Math.round(y));int bottom=getParent() instanceof View?((View)getParent()).getHeight():base+getHeight();position(Math.min(top,bottom));setTranslationY(0);}
    private void reset(){motionGeneration++;animate().cancel();position(expanded?0:lowerTop);setTranslationY(0);}
    private void release(float y){if(y< -dp(56)&&!expanded){snap(true);}else if(y>dp(56)){if(expanded)snap(false);else dismiss.run();}else snap(expanded);}
    ListView newList(){ListView list=new ListView(getContext()){
        float x,y;boolean eligible,pulling;
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            int a=e.getActionMasked();
            if(a==MotionEvent.ACTION_DOWN){x=e.getRawX();y=e.getRawY();eligible=!selecting&&!canScrollVertically(-1);pulling=false;}
            else if(a==MotionEvent.ACTION_POINTER_DOWN){eligible=false;if(pulling){pulling=false;reset();return true;}}
            else if(a==MotionEvent.ACTION_MOVE&&eligible&&!selecting){float dy=e.getRawY()-y,dx=e.getRawX()-x;
                if(!pulling&&(dy>dp(18)||(!expanded&&dy< -dp(18)))&&Math.abs(dy)>Math.abs(dx)*1.5f){pulling=true;MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();}
                if(pulling){drag(dy);return true;}
                if(Math.abs(dx)>dp(18)||(expanded&&dy< -dp(18)))eligible=false;
            }else if((a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)&&pulling){pulling=false;eligible=false;if(a==MotionEvent.ACTION_UP)release(e.getRawY()-y);else reset();return true;}
            return super.dispatchTouchEvent(e);
        }
    };list.setBackgroundColor(UiStyle.bg(getContext()));list.setVerticalFadingEdgeEnabled(false);list.setOverScrollMode(View.OVER_SCROLL_NEVER);return list;}
}

