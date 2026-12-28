package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.*;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiAppearance;

/** MaterialButton with native vector assets and app-only cache/progress overlays. */
public final class PlayerIconButton extends MaterialButton {
    public static final int PLAY=1, PAUSE=2, TRANSLATE=3, CAPTIONS=4, VOLUME=5, EXPAND=6, COLLAPSE=7, TRANSCRIPT=8, DOWN=9, CLOSE=10, SETTINGS=11, SEARCH=12, LINK=13, SHARE=14, TEXT_EDIT=15, LAYOUT=16, FOLLOW=17, MIC=18, REFRESH=19, HEADPHONES=20, HEART=21, BOOKMARK=22, USER_ADD=23, USER_CHECK=24, UP=25, COMMENTS=26, THUMB_UP=27;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int icon;private boolean crossed,busy,filled;private int progress=-1;
    public void progress(int value){if(progress!=value){progress=value;invalidate();}}
    public void filled(boolean value){if(filled!=value){filled=value;invalidate();}}
    public void busy(boolean value){if(busy!=value){busy=value;invalidate();}}
    public PlayerIconButton(Context c,int icon,String description){super(io.nmd29.wvttsbridge.shell.UiStyle.material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);setInsetTop(0);setInsetBottom(0);setStrokeWidth(0);setBackgroundColor(android.graphics.Color.TRANSPARENT);this.icon=icon;setAllCaps(false);setText("");setContentDescription(description);setTooltipText(description);}
    public void icon(int value){if(icon!=value){icon=value;invalidate();}}
    public void crossed(boolean value){if(crossed!=value){crossed=value;invalidate();}}
    private int UiStyleColor(){return io.nmd29.wvttsbridge.shell.UiStyle.accent(getContext());}
    private void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,paint);}
    private android.graphics.drawable.Drawable glyph;private int glyphResource,glyphRevision=-1;private String glyphKey="",appearanceId;
    public void appearanceId(String id){appearanceId=id;glyphRevision=-1;invalidate();}
    private String key(){String[] keys={"","play","pause","translate","captions","volume","fullscreen","collapse","transcript","down","close","settings","search","link","share","text_edit","series","sync","asr","refresh","audio_only","favorite","bookmark","user_add","user_check","up","comments","thumb_up"};return appearanceId!=null?appearanceId:icon>=0&&icon<keys.length?keys[icon]:"";}
    private int resource(){switch(icon){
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
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float size=Math.min(Math.min(getWidth(),getHeight())*.58f,UiAppearance.iconDp(getContext())*getResources().getDisplayMetrics().density);
        if(size<=0)return;
        c.save();
        if(progress>=0){
            float unit=getResources().getDisplayMetrics().density;float w=getWidth()-4*unit,h=getHeight()-4*unit;
            RectF bounds=new RectF((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
            Path outline=new Path();outline.addRoundRect(bounds,3*unit,3*unit,Path.Direction.CW);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.4f*unit);paint.setColor(0x66777777);c.drawPath(outline,paint);
            if(progress>0){PathMeasure measure=new PathMeasure(outline,true);Path arc=new Path();measure.getSegment(0,measure.getLength()*Math.min(100,progress)/100f,arc,true);paint.setColor(UiStyleColor());c.drawPath(arc,paint);}
        }
        String loadingStyle=UiAppearance.loadingStyle(getContext());
        boolean animate=busy&&!crossed&&isShown()&&getWindowVisibility()==VISIBLE&&getAlpha()>0f&&android.animation.ValueAnimator.areAnimatorsEnabled();
        float phase=animate?(android.os.SystemClock.uptimeMillis()%UiAppearance.loadingMs(getContext()))/(float)UiAppearance.loadingMs(getContext()):0;
        int stateColor=crossed?UiAppearance.color(getContext(),"inactive",getCurrentTextColor()):getCurrentTextColor();
        if(busy&&!crossed&&loadingStyle.equals("ring")){
            float ring=Math.min(size*.78f,Math.min(getWidth(),getHeight())/2f-2*getResources().getDisplayMetrics().density),cx=getWidth()/2f,cy=getHeight()/2f;paint.setColor(UiAppearance.color(getContext(),"loading",stateColor));paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(UiAppearance.loadingDp(getContext())*getResources().getDisplayMetrics().density);
            paint.setAlpha(54);c.drawCircle(cx,cy,ring,paint);paint.setAlpha(255);float angle=phase*360;c.drawArc(cx-ring,cy-ring,cx+ring,cy+ring,angle,105,false,paint);
        }
        if(animate&&!loadingStyle.equals("none"))postInvalidateOnAnimation();
        if(busy&&!crossed&&loadingStyle.equals("pulse")){float scale=.82f+.18f*(float)Math.cos(phase*Math.PI*2);c.scale(scale,scale,getWidth()/2f,getHeight()/2f);}
        if(busy&&!crossed&&loadingStyle.equals("blink"))stateColor=(stateColor&0xffffff)|((int)(150+105*Math.cos(phase*Math.PI*2))<<24);
        c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/24,size/24);
        paint.setColor(stateColor);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(1.9f);paint.setStyle(Paint.Style.STROKE);
        int id=resource(),revision=UiAppearance.revision(getContext());String key=key();if(id!=glyphResource||revision!=glyphRevision||!key.equals(glyphKey)){glyphResource=id;glyphRevision=revision;glyphKey=key;glyph=filled?null:UiAppearance.drawable(getContext(),key);if(glyph==null)glyph=id==0?null:getContext().getDrawable(id);if(glyph!=null)glyph=glyph.mutate();}
        if(glyph!=null){glyph.setBounds(0,0,24,24);glyph.setTint(stateColor);glyph.draw(c);}
        if(crossed){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(UiAppearance.slashDp(getContext())*getResources().getDisplayMetrics().density*24/size);line(c,3,3,21,21);}
        c.restore();
    }
}

