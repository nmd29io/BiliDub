package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.R;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Native Material icon/text control. Display mode does not destroy the playback value. */
final class AppearanceTextButton extends MaterialButton {
    private final String id;
    private int revision=-1;
    private String mode="text";private boolean off,videoChrome;
    private CharSequence value="";
    AppearanceTextButton(Context c,String id){
        super(UiStyle.material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        this.id=id;setAllCaps(false);setInsetTop(0);setInsetBottom(0);setStrokeWidth(0);setBackgroundColor(android.graphics.Color.TRANSPARENT);
        setMinimumWidth(0);setMinWidth(0);setMinimumHeight(0);setMinHeight(0);setSingleLine(true);
        setGravity(Gravity.CENTER);setIconGravity(ICON_GRAVITY_TEXT_START);
    }
    void videoChrome(boolean value){videoChrome=value;refreshAppearance();}
    CharSequence value(){return value;}
    void setValue(CharSequence next){
        value=next==null?"":next;
        refreshAppearance();renderValue();
        setContentDescription(("pinyin".equals(id)?"Pinyin":"playback_speed".equals(id)?"Tốc độ phát":"Chất lượng video")+" · "+value);
    }
    private void renderValue(){
        CharSequence shown="icon".equals(mode)?"":value;
        if(!android.text.TextUtils.equals(getText(),shown))setText(shown);
    }
    void refreshAppearance(){
        if(id==null)return;
        boolean nextOff=(getPaintFlags()&Paint.STRIKE_THRU_TEXT_FLAG)!=0;
        int nextRevision=UiAppearance.revision(getContext());
        if(revision!=nextRevision||off!=nextOff){
            revision=nextRevision;off=nextOff;mode=UiAppearance.textMode(getContext(),id);
            Drawable custom=null;
            if(!"text".equals(mode)){
                custom=UiAppearance.drawable(getContext(),id,off);
                // Original and partial imported packs must never leave an empty button.
                if(custom==null)custom=getContext().getDrawable("pinyin".equals(id)?R.drawable.glyph_pinyin:
                    "playback_speed".equals(id)?R.drawable.glyph_playback_speed:R.drawable.glyph_video_quality);
                if(custom==null)mode="text";
            }
            setIconPadding(UiStyle.dp(getContext(),2));
            setIconSize(UiStyle.dp(getContext(),UiAppearance.iconDp(getContext())));
            setTextSize(UiAppearance.textSp(getContext()));
            setIcon(custom);renderValue();
        }
        int tint=videoChrome?android.graphics.Color.WHITE:"pinyin".equals(id)&&off?UiStyle.inactive(getContext()):UiStyle.accent(getContext());
        if(getCurrentTextColor()!=tint)setTextColor(tint);
        if(getIcon()!=null&&(getIconTint()==null||getIconTint().getDefaultColor()!=tint))setIconTint(ColorStateList.valueOf(tint));
    }
    @Override protected void onMeasure(int w,int h){
        refreshAppearance();
        if(MeasureSpec.getMode(w)!=MeasureSpec.EXACTLY){
            int minimum=UiStyle.dp(getContext(),"pinyin".equals(id)?48:44);
            float textWidth=0;
            if(!"icon".equals(mode)){
                if("playback_speed".equals(id))for(String rate:new String[]{"0.5×","0.75×","1×","1.25×","1.5×","1.75×","2×"})
                    textWidth=Math.max(textWidth,getPaint().measureText(rate));
                else textWidth=getPaint().measureText(value.toString());
            }
            int iconWidth=getIcon()==null?0:getIconSize();
            int content=(int)Math.ceil(textWidth)+iconWidth+(getIcon()!=null&&textWidth>0?getIconPadding():0);
            int width=Math.max(minimum,content+getPaddingLeft()+getPaddingRight());
            w=MeasureSpec.makeMeasureSpec(resolveSize(width,w),MeasureSpec.EXACTLY);
        }
        super.onMeasure(w,h);
    }
}
