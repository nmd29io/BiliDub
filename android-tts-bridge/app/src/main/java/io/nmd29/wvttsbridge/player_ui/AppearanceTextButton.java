package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Keeps the real dynamic text value and accessibility even in icon-only mode. */
final class AppearanceTextButton extends MaterialButton {
    private final String id;
    private int revision=-1;
    private Drawable custom;
    private String mode="text";
    AppearanceTextButton(Context c,String id){
        super(UiStyle.material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        this.id=id;setAllCaps(false);setInsetTop(0);setInsetBottom(0);setStrokeWidth(0);setBackgroundColor(android.graphics.Color.TRANSPARENT);
        setMinimumWidth(0);setMinWidth(0);setMinimumHeight(0);setMinHeight(0);
    }
    private void update(){
        if(id==null||revision==UiAppearance.revision(getContext()))return;
        revision=UiAppearance.revision(getContext());mode=UiAppearance.textMode(getContext(),id);
        custom=mode.equals("text")?null:UiAppearance.drawable(getContext(),id);
        if(custom==null)mode="text";
        int size=UiStyle.dp(getContext(),UiAppearance.iconDp(getContext()));
        if(custom!=null){custom.setBounds(0,0,size,size);custom.setTint(getCurrentTextColor());}
        setCompoundDrawables(null,null,null,null);setCompoundDrawablePadding(UiStyle.dp(getContext(),2));
        if(mode.equals("both"))setCompoundDrawablesRelative(custom,null,null,null);
        setTextSize(UiAppearance.textSp(getContext()));
    }
    @Override protected void onMeasure(int w,int h){update();super.onMeasure(w,h);}
    @Override protected void onDraw(Canvas canvas){
        update();if(custom!=null)custom.setTint(getCurrentTextColor());
        if(!mode.equals("icon")){super.onDraw(canvas);return;}
        int size=Math.min(UiStyle.dp(getContext(),UiAppearance.iconDp(getContext())),Math.min(getWidth(),getHeight()));
        canvas.save();canvas.translate((getWidth()-size)/2f,(getHeight()-size)/2f);custom.setBounds(0,0,size,size);custom.draw(canvas);
        if((getPaintFlags()&Paint.STRIKE_THRU_TEXT_FLAG)!=0){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(getCurrentTextColor());p.setStrokeWidth(UiAppearance.slashDp(getContext())*getResources().getDisplayMetrics().density);p.setStrokeCap(Paint.Cap.ROUND);canvas.drawLine(size/8f,size/8f,size*7/8f,size*7/8f,p);}canvas.restore();
    }
}
