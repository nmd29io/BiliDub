package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.R;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;

/** A single pull-to-refresh gesture and indicator for native lists. */
public final class PullRefreshLayout extends FrameLayout {
    private final View list;
    private final BooleanSupplier canRefresh;
    private final Runnable refresh;
    private final LinearLayout indicator;
    private final PullIcon icon;
    private final ProgressBar spinner;
    private final TextView label;
    private final int threshold, slop;
    private float downX, downY;
    private boolean candidate, dragging, armed, refreshing, settling;

    public PullRefreshLayout(Context c,View list,BooleanSupplier canRefresh,Runnable refresh){
        super(c);this.list=list;this.canRefresh=canRefresh;this.refresh=refresh;
        threshold=UiStyle.dp(c,80);slop=ViewConfiguration.get(c).getScaledTouchSlop();
        addView(list,new FrameLayout.LayoutParams(-1,-1));
        indicator=new LinearLayout(c);indicator.setGravity(Gravity.CENTER_VERTICAL);
        indicator.setPadding(dp(12),dp(6),dp(12),dp(6));
        indicator.setBackground(UiStyle.rounded(c,UiStyle.surface(c),24));
        indicator.setElevation(dp(3));indicator.setVisibility(GONE);
        indicator.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        icon=new PullIcon(c);indicator.addView(icon,new LinearLayout.LayoutParams(dp(24),dp(24)));
        spinner=new ProgressBar(c,null,android.R.attr.progressBarStyleSmall);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(UiStyle.accent(c)));
        spinner.setVisibility(GONE);indicator.addView(spinner,new LinearLayout.LayoutParams(dp(24),dp(24)));
        label=new TextView(c);label.setTextSize(13);label.setSingleLine(true);
        LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-2,-2);labelParams.leftMargin=dp(8);indicator.addView(label,labelParams);
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);pos.topMargin=dp(8);
        addView(indicator,pos);
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    private void pull(float dy){
        indicator.animate().withEndAction(null).cancel();settling=false;indicator.setAlpha(1);
        float progress=Math.max(0,Math.min(1,dy/threshold));
        boolean ready=progress>=1;
        if(ready&&!armed)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        armed=ready;
        if(progress==0){indicator.setVisibility(GONE);return;}
        indicator.setVisibility(VISIBLE);icon.setVisibility(VISIBLE);spinner.setVisibility(GONE);
        indicator.setTranslationY(dp(28)*progress);
        icon.update(progress,armed);
        label.setTextColor(armed?UiStyle.accent(getContext()):(UiStyle.dark(getContext())?0xffe4e9ea:0xff354044));
        label.setText(armed?"Thả để làm mới":"Kéo để làm mới");
    }
    private void begin(){
        refreshing=true;candidate=false;dragging=false;armed=false;
        indicator.animate().withEndAction(null).cancel();settling=false;indicator.setAlpha(1);indicator.setVisibility(VISIBLE);
        indicator.animate().translationY(0).setDuration(180).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        icon.setVisibility(GONE);spinner.setVisibility(VISIBLE);
        label.setTextColor(UiStyle.accent(getContext()));label.setText("Đang làm mới…");
        refresh.run();
    }
    public void finish(){
        refreshing=false;candidate=false;dragging=false;armed=false;
        if(settling)return;
        if(indicator.getVisibility()!=VISIBLE||!NativeMotion.enabled()||!isShown()){hideIndicator();return;}
        indicator.animate().withEndAction(null).cancel();settling=true;
        indicator.animate().translationY(-dp(12)).alpha(0).setDuration(180).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(this::hideIndicator).start();
    }
    private void hideIndicator(){settling=false;indicator.setVisibility(GONE);spinner.setVisibility(GONE);indicator.setTranslationY(0);indicator.setAlpha(1);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(settling){indicator.animate().withEndAction(null).cancel();hideIndicator();}
                candidate=!CollapsingHeaderLayout.hasHiddenHeader(this)&&!refreshing&&canRefresh.getAsBoolean()&&!list.canScrollVertically(-1)
                    &&e.getX()>dp(24)&&e.getX()<getWidth()-dp(24);
                dragging=false;armed=false;downX=e.getX();downY=e.getY();break;
            case MotionEvent.ACTION_MOVE:
                if(candidate){
                    float dx=e.getX()-downX,dy=e.getY()-downY;
                    if(dy>slop&&dy>Math.abs(dx)*1.6f){
                        dragging=true;pull(dy);return true;
                    }
                    if(dy<-slop||Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy))candidate=false;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:candidate=false;break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!dragging)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:pull(e.getY()-downY);break;
            case MotionEvent.ACTION_UP:
                pull(e.getY()-downY);
                if(armed&&canRefresh.getAsBoolean())begin();else finish();
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:finish();break;
        }
        return true;
    }
    private static final class PullIcon extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress;private boolean ready;
        PullIcon(Context c){super(c);}
        void update(float value,boolean armed){progress=value;ready=armed;invalidate();}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(UiStyle.dark(getContext())?0xff465255:0xffc3d2d2);c.drawCircle(12,12,10,paint);
            paint.setColor(UiStyle.accent(getContext()));c.drawArc(2,2,22,22,-90,360*progress,false,paint);
            Path p=new Path();
            if(ready){p.moveTo(7,12);p.lineTo(10.5f,15.5f);p.lineTo(17,9);}
            else {p.moveTo(8,12);p.lineTo(12,16);p.lineTo(16,12);p.moveTo(12,16);p.lineTo(12,7);}
            c.drawPath(p,paint);c.restore();
        }
    }
}
