package io.nmd29.wvttsbridge.shell;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.Xml;
import androidx.core.graphics.PathParser;
import org.xmlpull.v1.XmlPullParser;
import java.io.StringReader;
import java.util.ArrayList;

/** Bounded, monochrome SVG subset; never resolves resources, scripts or external references. */
final class IconArtwork {
    static final int MAX_SVG=24000;
    private static final class Part {
        final Path path;final boolean fill,stroke;final float width;final Paint.Cap cap;final Paint.Join join;
        Part(Path p,boolean f,boolean s,float w,Paint.Cap c,Paint.Join j){path=p;fill=f;stroke=s;width=w;cap=c;join=j;}
    }
    final ArrayList<Part> parts=new ArrayList<>();
    float x,y,w,h;
    static IconArtwork parse(String svg)throws Exception{
        if(svg==null||svg.length()>MAX_SVG||svg.contains("<!")||svg.contains("<?")||svg.contains("&"))throw new IllegalArgumentException("SVG không hợp lệ");
        XmlPullParser p=Xml.newPullParser();p.setInput(new StringReader(svg));
        IconArtwork a=new IconArtwork();String fill="black",stroke="none",cap="round",join="round";float sw=2;boolean root=false;
        for(int e=p.getEventType();e!=XmlPullParser.END_DOCUMENT;e=p.next()){
            if(e!=XmlPullParser.START_TAG)continue;
            String name=p.getName();
            for(int i=0;i<p.getAttributeCount();i++){
                String k=p.getAttributeName(i),v=p.getAttributeValue(i);
                if(k.startsWith("on")||k.equals("href")||k.equals("style")||k.equals("transform")||v.contains("url("))throw new IllegalArgumentException("SVG không hỗ trợ tham chiếu/transform");
            }
            if(!root){
                if(!name.equals("svg"))throw new IllegalArgumentException("Thiếu svg");
                root=true;String[] b=attr(p,"viewBox","0 0 24 24").trim().split("[ ,]+");
                if(b.length!=4)throw new IllegalArgumentException("viewBox");
                a.x=num(b[0]);a.y=num(b[1]);a.w=num(b[2]);a.h=num(b[3]);
                if(a.w<=0||a.h<=0||a.w>4096||a.h>4096)throw new IllegalArgumentException("viewBox");
                fill=attr(p,"fill",fill);stroke=attr(p,"stroke",stroke);sw=n(p,"stroke-width",sw);cap=attr(p,"stroke-linecap",cap);join=attr(p,"stroke-linejoin",join);continue;
            }
            if(p.getDepth()!=2||a.parts.size()>=48)throw new IllegalArgumentException("SVG quá phức tạp");
            Path path=new Path();
            switch(name){
                case "path":String d=attr(p,"d","");if(d.length()>16000)throw new IllegalArgumentException("Path");path=PathParser.createPathFromPathData(d);break;
                case "circle":path.addCircle(n(p,"cx",0),n(p,"cy",0),n(p,"r",0),Path.Direction.CW);break;
                case "ellipse":float cx=n(p,"cx",0),cy=n(p,"cy",0),rx=n(p,"rx",0),ry=n(p,"ry",0);path.addOval(cx-rx,cy-ry,cx+rx,cy+ry,Path.Direction.CW);break;
                case "rect":float x=n(p,"x",0),y=n(p,"y",0),w=n(p,"width",0),h=n(p,"height",0),r=n(p,"rx",0);path.addRoundRect(x,y,x+w,y+h,r,n(p,"ry",r),Path.Direction.CW);break;
                case "line":path.moveTo(n(p,"x1",0),n(p,"y1",0));path.lineTo(n(p,"x2",0),n(p,"y2",0));break;
                case "polyline":case "polygon":String[] xy=attr(p,"points","").trim().split("[ ,\\s]+");if(xy.length<4||xy.length%2!=0||xy.length>256)throw new IllegalArgumentException("points");path.moveTo(num(xy[0]),num(xy[1]));for(int i=2;i<xy.length;i+=2)path.lineTo(num(xy[i]),num(xy[i+1]));if(name.equals("polygon"))path.close();break;
                default:throw new IllegalArgumentException("SVG không hỗ trợ "+name);
            }
            if(path==null)throw new IllegalArgumentException("Path");
            RectF bounds=new RectF();path.computeBounds(bounds,true);for(float v:new float[]{bounds.left,bounds.top,bounds.right,bounds.bottom})if(!Float.isFinite(v)||Math.abs(v)>20000)throw new IllegalArgumentException("Path ngoài phạm vi");
            if("evenodd".equals(attr(p,"fill-rule","")))path.setFillType(Path.FillType.EVEN_ODD);
            String pc=attr(p,"stroke-linecap",cap),pj=attr(p,"stroke-linejoin",join);
            float width=n(p,"stroke-width",sw);if(width<0||width>1000)throw new IllegalArgumentException("stroke");
            a.parts.add(new Part(path,!"none".equals(attr(p,"fill",fill)),!"none".equals(attr(p,"stroke",stroke)),width,pc.equals("butt")?Paint.Cap.BUTT:pc.equals("square")?Paint.Cap.SQUARE:Paint.Cap.ROUND,pj.equals("miter")?Paint.Join.MITER:pj.equals("bevel")?Paint.Join.BEVEL:Paint.Join.ROUND));
        }
        if(!root||a.parts.isEmpty())throw new IllegalArgumentException("SVG rỗng");return a;
    }
    private static float num(String v){float f=Float.parseFloat(v);if(!Float.isFinite(f)||Math.abs(f)>20000)throw new IllegalArgumentException("SVG number");return f;}
    private static String attr(XmlPullParser p,String k,String d){String v=p.getAttributeValue(null,k);return v==null?d:v;}
    private static float n(XmlPullParser p,String k,float d){return num(attr(p,k,Float.toString(d)));}
    Drawable drawable(float strokeScale){
        return new Drawable(){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            int color=Color.WHITE,alpha=255;android.content.res.ColorStateList tint;
            @Override public void draw(Canvas c){Rect b=getBounds();float scale=Math.min(b.width()/w,b.height()/h);c.save();c.translate(b.left+(b.width()-w*scale)/2,b.top+(b.height()-h*scale)/2);c.scale(scale,scale);c.translate(-x,-y);
                paint.setColor(color);paint.setAlpha(alpha*Color.alpha(color)/255);
                for(Part part:parts){if(part.fill){paint.setStyle(Paint.Style.FILL);c.drawPath(part.path,paint);}if(part.stroke){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(part.width*strokeScale);paint.setStrokeCap(part.cap);paint.setStrokeJoin(part.join);c.drawPath(part.path,paint);}}c.restore();}
            @Override public void setTint(int c){tint=null;color=c;invalidateSelf();}
            @Override public void setTintList(android.content.res.ColorStateList list){tint=list;if(list!=null)color=list.getColorForState(getState(),list.getDefaultColor());invalidateSelf();}
            @Override public boolean isStateful(){return tint!=null&&tint.isStateful();}
            @Override protected boolean onStateChange(int[] state){if(tint==null)return false;int next=tint.getColorForState(state,tint.getDefaultColor());if(next==color)return false;color=next;invalidateSelf();return true;}
            @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
            @Override public int getIntrinsicWidth(){return 24;}
            @Override public int getIntrinsicHeight(){return 24;}
        };
    }
}
