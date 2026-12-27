package io.nmd29.wvttsbridge.shell;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Bottom navigation uses a common 24dp viewport and equal stroke weights. */
final class BottomTabIcon extends Drawable {
    private final int size,tab;
    private int fallback;
    private android.content.res.ColorStateList tint;
    @Override public void setTintList(android.content.res.ColorStateList colors){tint=colors;onStateChange(getState());}
    @Override public boolean isStateful(){return true;}
    @Override protected boolean onStateChange(int[] state){
        int color=tint==null?fallback:tint.getColorForState(state,tint.getDefaultColor());
        if(paint.getColor()==color)return false;
        paint.setColor(color);invalidateSelf();return true;
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    BottomTabIcon(Context c,int tab,int color){
        fallback=color;this.tab=tab;size=UiStyle.dp(c,24);paint.setColor(color);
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
            if(tab==BrowsePanel.FOLLOWING){
                c.drawRoundRect(2,6,22,21,3,3,paint);
                c.drawLine(6,2,18,2,paint);
                Path triangle=new Path();triangle.moveTo(10,10);triangle.lineTo(15,13.5f);triangle.lineTo(10,17);triangle.close();c.drawPath(triangle,paint);
            }else{
                c.drawCircle(12,7,4,paint);
                c.drawArc(3,14,21,28,180,180,false,paint);
            }
        }
        c.restore();
    }
}
