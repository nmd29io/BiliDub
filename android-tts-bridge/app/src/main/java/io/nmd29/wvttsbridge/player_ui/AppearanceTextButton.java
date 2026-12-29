package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.content.res.ColorStateList;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Keeps the real dynamic text value and accessibility even in icon-only mode. */
final class AppearanceTextButton extends MaterialButton {
    private final String id;
    private int revision=-1;
    private Drawable custom;
    private String mode="text";private boolean off;
    AppearanceTextButton(Context c,String id){
        super(UiStyle.material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        this.id=id;setAllCaps(false);setInsetTop(0);setInsetBottom(0);setStrokeWidth(0);setBackgroundColor(android.graphics.Color.TRANSPARENT);
        setMinimumWidth(0);setMinWidth(0);setMinimumHeight(0);setMinHeight(0);setSingleLine(true);setIconGravity(ICON_GRAVITY_TEXT_START);
    }
    private void update(){
        boolean nextOff=(getPaintFlags()&Paint.STRIKE_THRU_TEXT_FLAG)!=0;if(id==null||revision==UiAppearance.revision(getContext())&&off==nextOff)return;off=nextOff;
        revision=UiAppearance.revision(getContext());mode=UiAppearance.textMode(getContext(),id);
        custom=mode.equals("text")?null:UiAppearance.drawable(getContext(),id,off);
        if(custom==null)mode="text";
        int size=UiStyle.dp(getContext(),UiAppearance.iconDp(getContext()));
        if(custom!=null){custom.setBounds(0,0,size,size);custom.setTint(getCurrentTextColor());}
        setIcon(null);setCompoundDrawablesRelative(null,null,null,null);
        setIconPadding(UiStyle.dp(getContext(),2));setIconSize(size);
        if(mode.equals("both")){setIcon(custom);setIconTint(ColorStateList.valueOf(getCurrentTextColor()));}
        setTextSize(UiAppearance.textSp(getContext()));
    }
    @Override protected void onMeasure(int w,int h){
        update();
        // The speed slot is independent of the current displayed rate. Measure the
        // longest supported label with the actual configured font and icon size.
        if("playback_speed".equals(id)&&MeasureSpec.getMode(w)!=MeasureSpec.EXACTLY){
            float textWidth=0;
            for(String rate:new String[]{"0.5×","0.75×","1×","1.25×","1.5×","1.75×","2×"})
                textWidth=Math.max(textWidth,getPaint().measureText(rate));
            int iconWidth=UiStyle.dp(getContext(),UiAppearance.iconDp(getContext()));
            int content=mode.equals("icon")?iconWidth:(int)Math.ceil(textWidth)+(mode.equals("both")?iconWidth+getIconPadding():0);
            int width=Math.max(UiStyle.dp(getContext(),44),content+getPaddingLeft()+getPaddingRight());
            w=MeasureSpec.makeMeasureSpec(resolveSize(width,w),MeasureSpec.EXACTLY);
        }
        super.onMeasure(w,h);
    }
    @Override protected void onDraw(Canvas canvas){
        update();
        int tint="pinyin".equals(id)?(off?UiStyle.inactive(getContext()):UiStyle.accent(getContext())):getCurrentTextColor();
        if(getCurrentTextColor()!=tint)setTextColor(tint);
        if(custom!=null){custom.setTint(tint);if(mode.equals("both")&&(getIconTint()==null||getIconTint().getDefaultColor()!=tint))setIconTint(ColorStateList.valueOf(tint));}
        if(!mode.equals("icon")){super.onDraw(canvas);return;}
        int size=Math.min(UiStyle.dp(getContext(),UiAppearance.iconDp(getContext())),Math.min(getWidth(),getHeight()));
        canvas.save();canvas.translate((getWidth()-size)/2f,(getHeight()-size)/2f);custom.setBounds(0,0,size,size);custom.draw(canvas);
        canvas.restore();
    }
}
