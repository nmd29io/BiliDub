package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.*;
import android.widget.Button;

/** Lightweight, resolution-independent native Android icons without external dependencies. */
public final class PlayerIconButton extends Button {
    public static final int PLAY=1, PAUSE=2, TRANSLATE=3, CAPTIONS=4, VOLUME=5, EXPAND=6, COLLAPSE=7, TRANSCRIPT=8, DOWN=9, CLOSE=10, SETTINGS=11, SEARCH=12, LINK=13, SHARE=14, TEXT_EDIT=15, LAYOUT=16, FOLLOW=17, MIC=18, REFRESH=19, HEADPHONES=20, HEART=21, BOOKMARK=22, USER_ADD=23, USER_CHECK=24, UP=25, COMMENTS=26, THUMB_UP=27;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int icon;private boolean crossed,busy,filled;private int progress=-1;
    public void progress(int value){if(progress!=value){progress=value;invalidate();}}
    public void filled(boolean value){if(filled!=value){filled=value;invalidate();}}
    public void busy(boolean value){if(busy!=value){busy=value;invalidate();}}
    public PlayerIconButton(Context c,int icon,String description){super(c);this.icon=icon;setAllCaps(false);setText("");setContentDescription(description);setTooltipText(description);}
    public void icon(int value){if(icon!=value){icon=value;invalidate();}}
    public void crossed(boolean value){if(crossed!=value){crossed=value;invalidate();}}
    private int UiStyleColor(){return io.nmd29.wvttsbridge.shell.UiStyle.accent(getContext());}
    private void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,paint);}
    private void path(Canvas c,float... points){Path p=new Path();p.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)p.lineTo(points[i],points[i+1]);c.drawPath(p,paint);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float size=Math.min(Math.min(getWidth(),getHeight())*.58f,24*getResources().getDisplayMetrics().density);
        if(size<=0)return;
        c.save();
        if(progress>=0){
            float unit=getResources().getDisplayMetrics().density;float w=getWidth()-4*unit,h=getHeight()-4*unit;
            RectF bounds=new RectF((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
            Path outline=new Path();outline.addRoundRect(bounds,3*unit,3*unit,Path.Direction.CW);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.4f*unit);paint.setColor(0x66777777);c.drawPath(outline,paint);
            if(progress>0){PathMeasure measure=new PathMeasure(outline,true);Path arc=new Path();measure.getSegment(0,measure.getLength()*Math.min(100,progress)/100f,arc,true);paint.setColor(UiStyleColor());c.drawPath(arc,paint);}
        }
        if(busy&&!crossed){
            float ring=size*.72f,cx=getWidth()/2f,cy=getHeight()/2f;paint.setColor(getCurrentTextColor());paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(Math.max(1f,size*.07f));
            paint.setAlpha(54);c.drawCircle(cx,cy,ring,paint);paint.setAlpha(255);
            float angle=(android.os.SystemClock.uptimeMillis()%1000)*.36f;c.drawArc(cx-ring,cy-ring,cx+ring,cy+ring,angle,105,false,paint);
            if(isShown()&&getWindowVisibility()==VISIBLE&&getAlpha()>0f&&android.animation.ValueAnimator.areAnimatorsEnabled())postInvalidateOnAnimation();
            size*=.78f;
        }
        c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/24,size/24);
        paint.setColor(getCurrentTextColor());paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(1.9f);paint.setStyle(Paint.Style.STROKE);
        switch(icon){
            case PLAY: paint.setStyle(Paint.Style.FILL);Path p=new Path();p.moveTo(8,4.5f);p.lineTo(20,12);p.lineTo(8,19.5f);p.close();c.drawPath(p,paint);break;
            case PAUSE: paint.setStyle(Paint.Style.FILL);c.drawRoundRect(6,4.5f,10,19.5f,1,1,paint);c.drawRoundRect(14,4.5f,18,19.5f,1,1,paint);break;
            case TRANSLATE:
                line(c,3,5,14,5);line(c,8.5f,2.5f,8.5f,5);
                path(c,12,5,11,8,8,11,4,13);path(c,5,7,7,10,11,13);
                path(c,13,21,17.5f,11,22,21);line(c,15,17,20,17);break;
            case CAPTIONS:
                c.drawRoundRect(2.5f,5,21.5f,19,2,2,paint);path(c,9,9,6,9,6,15,9,15);path(c,17,9,14,9,14,15,17,15);break;
            case MIC:c.drawRoundRect(9,3,15,15,3,3,paint);c.drawArc(5,6,19,20,0,180,false,paint);line(c,12,20,12,23);break;
            case HEADPHONES:
                c.drawArc(3,3,21,21,180,180,false,paint);c.drawRoundRect(3,11,7,20,2,2,paint);c.drawRoundRect(17,11,21,20,2,2,paint);break;
            case HEART:{
                Path heart=new Path();heart.moveTo(12,21);heart.cubicTo(9,18,2,13,2,8);heart.cubicTo(2,2,9,1,12,6);heart.cubicTo(15,1,22,2,22,8);heart.cubicTo(22,13,15,18,12,21);heart.close();if(filled)paint.setStyle(Paint.Style.FILL);c.drawPath(heart,paint);break;}
            case BOOKMARK:
                if(filled)paint.setStyle(Paint.Style.FILL);path(c,6,3,18,3,18,21,12,17,6,21,6,3);break;
            case USER_ADD:case USER_CHECK:
                c.drawCircle(9,7,4,paint);c.drawArc(2,13,16,26,180,180,false,paint);
                if(icon==USER_ADD){line(c,19,8,19,16);line(c,15,12,23,12);}else path(c,15,12,18,15,23,9);break;
            case REFRESH:c.drawArc(4,4,20,20,40,300,false,paint);path(c,20,3,20,10,13,10);break;
            case VOLUME:
                path(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);c.drawArc(9,7,19,17,-55,110,false,paint);c.drawArc(7,3,23,21,-53,106,false,paint);break;
            case EXPAND:
                path(c,3,9,3,3,9,3);path(c,15,3,21,3,21,9);path(c,21,15,21,21,15,21);path(c,9,21,3,21,3,15);break;
            case COLLAPSE:
                path(c,3,9,9,9,9,3);path(c,21,9,15,9,15,3);path(c,15,21,15,15,21,15);path(c,9,21,9,15,3,15);break;
            case TRANSCRIPT:
                c.drawRoundRect(4,2.5f,20,21.5f,2,2,paint);line(c,8,7,16,7);line(c,8,11,16,11);line(c,8,15,16,15);line(c,8,18,13,18);break;
            case UP:path(c,5,13,12,6,19,13);line(c,12,6,12,21);break;
            case COMMENTS:path(c,3,3,21,3,21,17,10,17,5,22,5,17,3,17,3,3);line(c,7,8,17,8);line(c,7,12,15,12);break;
            case THUMB_UP:if(filled)paint.setStyle(Paint.Style.FILL);path(c,8,10,12,3,15,4,15,10,21,10,22,12,19,21,8,21,8,10);c.drawRoundRect(2,10,6,21,1,1,paint);break;
            case DOWN: path(c,5,9,12,16,19,9);break;
            case SETTINGS:
                c.drawCircle(12,12,7,paint);c.drawCircle(12,12,2.7f,paint);
                for(int i=0;i<8;i++){double a=i*Math.PI/4;line(c,12+(float)(7*Math.cos(a)),12+(float)(7*Math.sin(a)),12+(float)(10*Math.cos(a)),12+(float)(10*Math.sin(a)));}break;
            case SEARCH:c.drawCircle(10,10,6,paint);line(c,15,15,21,21);break;
            case LINK:path(c,10,7,13,4,17,4,20,7,20,11,17,14);path(c,14,17,11,20,7,20,4,17,4,13,7,10);line(c,9,15,15,9);break;
            case SHARE:c.drawCircle(5,12,2.5f,paint);c.drawCircle(19,5,2.5f,paint);c.drawCircle(19,19,2.5f,paint);line(c,7.4f,10.8f,16.6f,6.2f);line(c,7.4f,13.2f,16.6f,17.8f);break;
            case TEXT_EDIT:
                path(c,13,3,5,3,5,21,15,21,15,17);line(c,8,7,11,7);line(c,8,11,12,11);
                path(c,11,16,19,8,22,11,14,19,10,20,11,16);break;
            case LAYOUT:
                c.drawRoundRect(3,4,21,20,2,2,paint);line(c,3,10,21,10);line(c,12,10,12,20);break;
            case FOLLOW:c.drawCircle(12,12,6,paint);c.drawCircle(12,12,2,paint);line(c,12,2,12,5);line(c,12,19,12,22);line(c,2,12,5,12);line(c,19,12,22,12);break;
            case CLOSE:line(c,6,6,18,18);line(c,18,6,6,18);break;
        }
        if(crossed){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f);line(c,3,3,21,21);}
        c.restore();
    }
}

