package io.nmd29.wvttsbridge.shell;

import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.R;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.*;
public final class UiStyle {
    public static void transition(android.view.ViewGroup root){
        if(!root.isLaidOut()||!NativeMotion.enabled())return;
        android.transition.Fade fade=new android.transition.Fade();
        for(int i=0;i<root.getChildCount();i++)fade.excludeChildren(root.getChildAt(i),true);
        android.transition.TransitionManager.beginDelayedTransition(root,fade);
    }
    public static void show(android.app.Activity a,android.app.Dialog dialog){
        if(a.isFinishing()||a.isDestroyed())return;
        if(a instanceof MainActivity){
            MainActivity host=(MainActivity)a;
            if(!host.canShowUiDialog())return;
            host.trackUiDialog(dialog);
        }
        dialog.show();
    }
    public static Context material(Context c){
        Context wrapped=new androidx.appcompat.view.ContextThemeWrapper(c,R.style.BiliMaterial);
        return com.google.android.material.color.DynamicColors.wrapContextIfAvailable(wrapped);
    }
    public static final String[] THEMES={"Theo hệ thống","Sáng","Tối","AMOLED"};
    public static int theme(Context c){return Math.max(0,Math.min(3,TtsChoices.prefs(c).getInt("uiTheme",0)));}
    public static Context themed(Context base){
        int mode=theme(base);if(mode==0)return base;
        Configuration cfg=new Configuration();
        cfg.uiMode=(cfg.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|
            (mode==1?Configuration.UI_MODE_NIGHT_NO:Configuration.UI_MODE_NIGHT_YES);
        return base.createConfigurationContext(cfg);
    }
    public static void window(android.app.Activity a){
        int color=bg(a);
        a.getWindow().setStatusBarColor(color);a.getWindow().setNavigationBarColor(color);
        View decor=a.getWindow().getDecorView();
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(dark(a)?decor.getSystemUiVisibility()&~flags:decor.getSystemUiVisibility()|flags);
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
    }
    public static void field(EditText field){
        Context c=field.getContext();field.setTextSize(15);field.setMinHeight(dp(c,48));
        field.setBackground(rounded(c,surface(c),24));field.setPadding(dp(c,16),dp(c,6),dp(c,14),dp(c,6));
    }
    public static boolean dark(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    public static int bg(Context c){return dark(c)?(theme(c)==3?0xff000000:0xff141318):0xfffffbff;}
    public static int surface(Context c){return dark(c)?0xff28262f:0xffefedf5;}
    public static int accent(Context c){
        if(android.os.Build.VERSION.SDK_INT>=31)return c.getColor(dark(c)?android.R.color.system_accent1_200:android.R.color.system_accent1_700);
        return dark(c)?0xffd0bcff:0xff6245a3;}
    public static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    public static GradientDrawable rounded(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
    public static void thumb(ImageView v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),12));v.setClipToOutline(true);}
    public static RippleDrawable ripple(Context c,int color,int radius){return new RippleDrawable(ColorStateList.valueOf(dark(c)?0x3382d7ca:0x26146d63),rounded(c,color,radius),rounded(c,0xffffffff,radius));}
    public static final int COMPACT_GUTTER=8,COMPACT_NAV=64,COMPACT_TAB=40;
    public static int text(Context c){return dark(c)?0xffe7e3e9:0xff24232a;}
    public static int secondary(Context c){return dark(c)?0xffbdb7c2:0xff625e69;}
    public static void avatar(ImageView v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),100));v.setClipToOutline(true);}
    public static String count(long n){
        if(n<1000)return Long.toString(Math.max(0,n));
        double scale=n>=1000000?1000000d:1000d;
        java.text.DecimalFormat f=new java.text.DecimalFormat("0.#",java.text.DecimalFormatSymbols.getInstance(new java.util.Locale("vi","VN")));
        return f.format(n/scale)+(scale==1000d?"K":"M");
    }
    public static void busy(TextView v,boolean loading,String description){
        android.graphics.drawable.Drawable old=v.getCompoundDrawablesRelative()[0];
        if(loading){
            if(!(old instanceof androidx.swiperefreshlayout.widget.CircularProgressDrawable)){
                androidx.swiperefreshlayout.widget.CircularProgressDrawable d=new androidx.swiperefreshlayout.widget.CircularProgressDrawable(v.getContext());
                d.setColorSchemeColors(v.getCurrentTextColor());d.setStrokeWidth(dp(v.getContext(),2));d.setCenterRadius(dp(v.getContext(),7));d.setBounds(0,0,dp(v.getContext(),20),dp(v.getContext(),20));
                v.setCompoundDrawablesRelative(d,null,null,null);v.setCompoundDrawablePadding(dp(v.getContext(),4));d.start();
            }
            v.setContentDescription(description);
        }else if(old instanceof androidx.swiperefreshlayout.widget.CircularProgressDrawable){
            ((androidx.swiperefreshlayout.widget.CircularProgressDrawable)old).stop();v.setCompoundDrawablesRelative(null,null,null,null);v.setContentDescription(null);
        }
    }
    public static void status(TextView v,String message){
        boolean loading=message.startsWith("Đang ")||message.startsWith("ASR · Đang ");
        busy(v,loading,message);String text=loading?"":message;
        if(!text.contentEquals(v.getText()))v.setText(text);
    }
    public static Button compactAction(Context c){
        Button b=new Button(c);b.setAllCaps(false);b.setTextSize(13);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setPadding(dp(c,6),0,dp(c,6),0);b.setBackground(ripple(c,surface(c),18));b.setTextColor(text(c));return b;
    }
    public static Button action(Context c){
        return new com.google.android.material.button.MaterialButton(material(c),null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle);
    }
    public static void button(Button b,boolean selected){Context c=b.getContext();b.setBackground(ripple(c,selected?surface(c):0x00000000,12));b.setTextColor(selected?accent(c):(dark(c)?0xffe4e9ea:0xff354044));}
}
