package io.nmd29.wvttsbridge;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.*;
final class UiStyle {
    static boolean dark(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    static int bg(Context c){return dark(c)?0xff14171b:0xfff8fafb;}
    static int surface(Context c){return dark(c)?0xff20262b:0xffeaf0f1;}
    static int accent(Context c){return dark(c)?0xff82d7ca:0xff146d63;}
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable rounded(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
    static void thumb(ImageView v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),8));v.setClipToOutline(true);}
    static RippleDrawable ripple(Context c,int color,int radius){return new RippleDrawable(ColorStateList.valueOf(dark(c)?0x3382d7ca:0x26146d63),rounded(c,color,radius),rounded(c,0xffffffff,radius));}
    static void button(Button b,boolean selected){Context c=b.getContext();b.setBackground(ripple(c,selected?surface(c):0x00000000,12));b.setTextColor(selected?accent(c):(dark(c)?0xffe4e9ea:0xff354044));}
}
