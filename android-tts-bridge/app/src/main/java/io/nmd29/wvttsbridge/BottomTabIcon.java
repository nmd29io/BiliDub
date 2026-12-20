package io.nmd29.wvttsbridge;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Bottom navigation uses a common 24dp viewport and equal stroke weights. */
final class BottomTabIcon extends Drawable {
    private final int size,tab;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    BottomTabIcon(Context c,int tab,int color){
        this.tab=tab;size=UiStyle.dp(c,24);paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.9f);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    @Override public void draw(Canvas c){
        Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
        if(tab==BrowsePanel.EXPLORE){
            Path p=new Path();p.moveTo(2.5f,10.5f);p.lineTo(12,3);p.lineTo(21.5f,10.5f);p.lineTo(20,10.5f);p.lineTo(20,21);p.lineTo(15,21);p.lineTo(15,14);p.lineTo(9,14);p.lineTo(9,21);p.lineTo(4,21);p.lineTo(4,10.5f);p.close();c.drawPath(p,paint);
        }else if(tab==BrowsePanel.HISTORY){
            c.drawArc(3,3,21,21,-142,318,false,paint);
            Path p=new Path();p.moveTo(3,3);p.lineTo(3,9);p.lineTo(9,9);c.drawPath(p,paint);
            c.drawLine(12,7,12,12,paint);c.drawLine(12,12,16,14,paint);
        }else{
            Path gear=new Path();
            for(int i=0;i<32;i++){
                double angle=i*Math.PI/16-Math.PI/2;float r=(i%4==0||i%4==3)?10:7.7f;
                float x=12+(float)Math.cos(angle)*r,y=12+(float)Math.sin(angle)*r;
                if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);
            }
            gear.close();c.drawPath(gear,paint);c.drawCircle(12,12,3.2f,paint);
        }
        c.restore();
    }
}
