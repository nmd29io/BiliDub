package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.*;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** MaterialButton with native vector assets and app-only cache/progress overlays. */
public final class PlayerIconButton extends MaterialButton {
    public static final int PLAY=1, PAUSE=2, TRANSLATE=3, CAPTIONS=4, VOLUME=5, EXPAND=6, COLLAPSE=7, TRANSCRIPT=8, DOWN=9, CLOSE=10, SETTINGS=11, SEARCH=12, LINK=13, SHARE=14, TEXT_EDIT=15, LAYOUT=16, FOLLOW=17, MIC=18, REFRESH=19, HEADPHONES=20, HEART=21, BOOKMARK=22, USER_ADD=23, USER_CHECK=24, UP=25, COMMENTS=26, THUMB_UP=27, BACK=28, MORE=29, PREVIOUS=30, NEXT=31;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    static final int BADGE_BACKGROUND=0xc924292e;
    private int icon;private boolean crossed,busy,filled,badgeStyle;private int progress=-1;
    private BadgeOutline badgeOutline;private boolean defaultAccent,videoChrome;
    private static final int VIDEO_INACTIVE=0xff9e9e9e;
    public void badgeStyle(){badgeStyle=true;invalidate();}
    public void progress(int value){if(progress!=value){progress=value;invalidate();}}
    public void filled(boolean value){if(filled!=value){filled=value;invalidate();}}
    public void busy(boolean value){if(busy!=value){busy=value;invalidate();}}
    public PlayerIconButton(Context c,int icon,String description){super(io.nmd29.wvttsbridge.shell.UiStyle.material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);setInsetTop(0);setInsetBottom(0);setStrokeWidth(0);setBackgroundColor(android.graphics.Color.TRANSPARENT);setTextColor(UiStyle.accent(c));setRippleColor(UiStyle.actionRipple(c));this.icon=icon;setAllCaps(false);setText("");setIcon(null);setCompoundDrawablesRelative(null,null,null,null);setContentDescription(description);setTooltipText(description);defaultAccent=true;}
    // The default is a palette role, not a fixed RGB. Explicit player/disabled/media colors still win.
    @Override public void setTextColor(int color){super.setTextColor(color);defaultAccent=false;}
    @Override public void setTextColor(android.content.res.ColorStateList colors){super.setTextColor(colors);defaultAccent=false;}
    public boolean rebindDefaultAccent(){
        if(badgeStyle)return true;
        if(videoChrome){super.setTextColor(videoColor());return true;}
        if(!defaultAccent)return false;super.setTextColor(UiStyle.accent(getContext()));defaultAccent=true;return true;
    }
    private int videoColor(){return crossed?VIDEO_INACTIVE:Color.WHITE;}
    /** Controls on the dark video chrome are contrast roles, independent of app theme. */
    void videoChrome(boolean value){
        if(videoChrome==value)return;
        videoChrome=value;
        if(value){super.setTextColor(videoColor());defaultAccent=false;}
        else{super.setTextColor(UiStyle.accent(getContext()));defaultAccent=true;}
        invalidate();
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();rebindDefaultAccent();}
    public void icon(int value){if(icon!=value){icon=value;invalidate();}}
    public void crossed(boolean value){if(crossed!=value){crossed=value;if(videoChrome)super.setTextColor(videoColor());invalidate();}}
    private int UiStyleColor(){return io.nmd29.wvttsbridge.shell.UiStyle.accent(getContext());}
    private android.graphics.drawable.Drawable glyph;private int glyphResource,glyphRevision=-1,glyphTint;private boolean hasGlyphTint;private String glyphKey="",appearanceId;private boolean glyphOff;
    public void appearanceId(String id){appearanceId=id;glyphRevision=-1;invalidate();}
    private static final String[] KEYS={"","play","pause","translate","captions","volume","fullscreen","collapse","transcript","down","close","settings","search","link","share","text_edit","series","sync","asr","refresh","audio_only","favorite","bookmark","user_add","user_check","up","comments","thumb_up","back",""};
    static int semanticGlyph(String id){
        String base=id.endsWith("_off")?id.substring(0,id.length()-4):id;
        for(int i=1;i<KEYS.length;i++)if(KEYS[i].equals(base))return i;
        return SETTINGS;
    }
    private String key(){return appearanceId!=null?appearanceId:icon>=0&&icon<KEYS.length?KEYS[icon]:"";}
    private int resource(){switch(icon){
        case PREVIOUS: return android.R.drawable.ic_media_previous;
        case NEXT: return android.R.drawable.ic_media_next;
        case MORE: return io.nmd29.wvttsbridge.R.drawable.glyph_more_vertical;
        case BACK: return io.nmd29.wvttsbridge.R.drawable.glyph_back;
        case PLAY: return io.nmd29.wvttsbridge.R.drawable.glyph_play;
        case PAUSE: return io.nmd29.wvttsbridge.R.drawable.glyph_pause;
        case TRANSLATE: return io.nmd29.wvttsbridge.R.drawable.glyph_translate;
        case CAPTIONS: return io.nmd29.wvttsbridge.R.drawable.glyph_captions;
        case VOLUME: return io.nmd29.wvttsbridge.R.drawable.glyph_volume;
        case EXPAND: return io.nmd29.wvttsbridge.R.drawable.glyph_expand;
        case COLLAPSE: return io.nmd29.wvttsbridge.R.drawable.glyph_collapse;
        case TRANSCRIPT: return io.nmd29.wvttsbridge.R.drawable.glyph_transcript;
        case DOWN: return io.nmd29.wvttsbridge.R.drawable.glyph_down;
        case CLOSE: return io.nmd29.wvttsbridge.R.drawable.glyph_close;
        case SETTINGS: return io.nmd29.wvttsbridge.R.drawable.glyph_settings;
        case SEARCH: return io.nmd29.wvttsbridge.R.drawable.glyph_search;
        case LINK: return io.nmd29.wvttsbridge.R.drawable.glyph_link;
        case SHARE: return io.nmd29.wvttsbridge.R.drawable.glyph_share;
        case TEXT_EDIT: return io.nmd29.wvttsbridge.R.drawable.glyph_text_edit;
        case LAYOUT: return io.nmd29.wvttsbridge.R.drawable.glyph_layout;
        case FOLLOW: return io.nmd29.wvttsbridge.R.drawable.glyph_follow;
        case MIC: return io.nmd29.wvttsbridge.R.drawable.glyph_mic;
        case REFRESH: return io.nmd29.wvttsbridge.R.drawable.glyph_refresh;
        case HEADPHONES: return io.nmd29.wvttsbridge.R.drawable.glyph_headphones;
        case HEART: return filled?io.nmd29.wvttsbridge.R.drawable.glyph_heart_filled:io.nmd29.wvttsbridge.R.drawable.glyph_heart;
        case BOOKMARK: return filled?io.nmd29.wvttsbridge.R.drawable.glyph_bookmark_filled:io.nmd29.wvttsbridge.R.drawable.glyph_bookmark;
        case USER_ADD: return io.nmd29.wvttsbridge.R.drawable.glyph_user_add;
        case USER_CHECK: return io.nmd29.wvttsbridge.R.drawable.glyph_user_check;
        case UP: return io.nmd29.wvttsbridge.R.drawable.glyph_up;
        case COMMENTS: return io.nmd29.wvttsbridge.R.drawable.glyph_comments;
        case THUMB_UP: return filled?io.nmd29.wvttsbridge.R.drawable.glyph_thumb_up_filled:io.nmd29.wvttsbridge.R.drawable.glyph_thumb_up;
        default:return 0;
    }}
    /** A shared badge perimeter for its background, ring and filled pie. Only badge icons allocate it. */
    private static final class BadgeOutline {
        private final Path outer=new Path(),inner=new Path(),partial=new Path();
        private final PathMeasure outerMeasure=new PathMeasure(),innerMeasure=new PathMeasure();
        private float centerX=-1,centerY=-1,density;
        private boolean round;
        private void update(float x,float y,float unit,boolean circular){
            if(centerX==x&&centerY==y&&density==unit&&round==circular)return;
            centerX=x;centerY=y;density=unit;round=circular;
            float half=Math.min(x,y),radius=circular?half:Math.min(4*unit,half);
            float inset=Math.min(2*unit,half*.5f);
            perimeter(outer,x,y,half,radius);
            perimeter(inner,x,y,half-inset,Math.max(0,radius-inset));
            outerMeasure.setPath(outer,false);innerMeasure.setPath(inner,false);
        }
        // Start at twelve o'clock, clockwise, whether circular or rounded-square.
        private static void perimeter(Path path,float x,float y,float half,float radius){
            float l=x-half,t=y-half,r=x+half,b=y+half;
            path.reset();path.moveTo(x,t);path.lineTo(r-radius,t);
            if(radius>0)path.arcTo(r-2*radius,t,r,t+2*radius,-90,90,false);
            path.lineTo(r,b-radius);
            if(radius>0)path.arcTo(r-2*radius,b-2*radius,r,b,0,90,false);
            path.lineTo(l+radius,b);
            if(radius>0)path.arcTo(l,b-2*radius,l+2*radius,b,90,90,false);
            path.lineTo(l,t+radius);
            if(radius>0)path.arcTo(l,t,l+2*radius,t+2*radius,180,90,false);
            path.lineTo(x,t);path.close();
        }
        private void draw(Canvas c,Paint paint,float x,float y,float unit,boolean circular,boolean pie,int progress){
            update(x,y,unit,circular);
            boolean fill=pie&&progress>=0;
            paint.setStyle(Paint.Style.FILL);paint.setColor(fill?0xff34383d:BADGE_BACKGROUND);
            c.drawPath(outer,paint);
            if(progress<0)return;
            Path contour=fill?outer:inner;
            PathMeasure measure=fill?outerMeasure:innerMeasure;
            if(!fill){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.9f*unit);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setColor(0xff62676d);c.drawPath(contour,paint);
            }
            if(progress==0)return;
            paint.setColor(fill?0xff767c82:0xffeeeeee);
            if(progress>=100){c.drawPath(contour,paint);return;}
            partial.reset();
            if(measure.getSegment(0,measure.getLength()*progress/100f,partial,true)){
                // Pie follows the exact same outline as its badge, not a circle inside a square.
                if(fill){partial.lineTo(x,y);partial.close();}
                c.drawPath(partial,paint);
            }
        }
    }
    @Override protected void onDraw(Canvas c){
        float size=Math.min(Math.min(getWidth(),getHeight())*.58f,UiAppearance.iconDp(getContext())*getResources().getDisplayMetrics().density);
        if(size<=0)return;
        c.save();
        if(badgeStyle){
            if(badgeOutline==null)badgeOutline=new BadgeOutline();
            badgeOutline.draw(c,paint,getWidth()/2f,getHeight()/2f,getResources().getDisplayMetrics().density,
                UiAppearance.roundSubtitleBadge(getContext()),"pie".equals(UiAppearance.badgeProgressStyle(getContext())),progress);
        }else if(progress>=0){
            // The player's ordinary (non-thumbnail) progress ring is unchanged.
            float unit=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-2*unit;
            RectF bounds=new RectF(cx-r,cy-r,cx+r,cy+r);
            if(r>0){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.9f*unit);paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(0xff62676d);c.drawCircle(cx,cy,r,paint);
                paint.setColor(0xffeeeeee);
                if(progress>=100)c.drawCircle(cx,cy,r,paint);
                else if(progress>0)c.drawArc(bounds,-90,360f*progress/100f,false,paint);
            }
        }
        String loadingStyle=UiAppearance.loadingStyle(getContext());
        boolean animate=busy&&!crossed&&isShown()&&getWindowVisibility()==VISIBLE&&getAlpha()>0f&&android.animation.ValueAnimator.areAnimatorsEnabled();
        float phase=animate?(android.os.SystemClock.uptimeMillis()%UiAppearance.loadingMs(getContext()))/(float)UiAppearance.loadingMs(getContext()):0;
        int stateColor=videoChrome&&!badgeStyle?videoColor():crossed&&!badgeStyle?UiStyle.inactive(getContext()):getCurrentTextColor();
        if(busy&&!crossed&&loadingStyle.equals("ring")){
            float ring=Math.min(size*.78f,Math.min(getWidth(),getHeight())/2f-2*getResources().getDisplayMetrics().density),cx=getWidth()/2f,cy=getHeight()/2f;paint.setColor(videoChrome&&!badgeStyle?stateColor:UiAppearance.color(getContext(),"loading",UiAppearance.color(getContext(),"tertiary",stateColor)));paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(UiAppearance.loadingDp(getContext())*getResources().getDisplayMetrics().density);
            paint.setAlpha(54);c.drawCircle(cx,cy,ring,paint);paint.setAlpha(255);float angle=phase*360;c.drawArc(cx-ring,cy-ring,cx+ring,cy+ring,angle,105,false,paint);
        }
        if(animate&&!loadingStyle.equals("none"))postInvalidateOnAnimation();
        if(busy&&!crossed&&loadingStyle.equals("pulse")){float scale=.82f+.18f*(float)Math.cos(phase*Math.PI*2);c.scale(scale,scale,getWidth()/2f,getHeight()/2f);}
        if(busy&&!crossed&&loadingStyle.equals("blink"))stateColor=(stateColor&0xffffff)|((int)(150+105*Math.cos(phase*Math.PI*2))<<24);
        c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/24,size/24);
        paint.setColor(stateColor);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(1.9f);paint.setStyle(Paint.Style.STROKE);
        int id=resource(),revision=UiAppearance.revision(getContext());String key=key();if(id!=glyphResource||revision!=glyphRevision||!key.equals(glyphKey)||glyphOff!=crossed){glyphResource=id;glyphRevision=revision;glyphKey=key;glyphOff=crossed;hasGlyphTint=false;glyph=filled?null:UiAppearance.drawable(getContext(),key,crossed);if(glyph==null)glyph=id==0?null:getContext().getDrawable(id);if(glyph!=null)glyph=glyph.mutate();}
        if(glyph!=null){
            glyph.setBounds(0,0,24,24);
            if(!hasGlyphTint||glyphTint!=stateColor){glyph.setTint(stateColor);glyphTint=stateColor;hasGlyphTint=true;}
            glyph.draw(c);
        }
        c.restore();
    }
}

