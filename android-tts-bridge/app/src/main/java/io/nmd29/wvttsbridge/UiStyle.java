package io.nmd29.wvttsbridge;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.*;
final class UiStyle {
    static void transition(android.view.ViewGroup root){
        if(!root.isLaidOut()||!NativeMotion.enabled())return;
        android.transition.Fade fade=new android.transition.Fade();
        for(int i=0;i<root.getChildCount();i++)fade.excludeChildren(root.getChildAt(i),true);
        android.transition.TransitionManager.beginDelayedTransition(root,fade);
    }
    static void show(android.app.Activity a,android.app.Dialog dialog){
        if(a.isFinishing()||a.isDestroyed())return;
        if(a instanceof MainActivity){
            MainActivity host=(MainActivity)a;
            if(!host.canShowUiDialog())return;
            host.trackUiDialog(dialog);
        }
        dialog.show();
    }
    static Context material(Context c){
        Context wrapped=new androidx.appcompat.view.ContextThemeWrapper(c,R.style.BiliMaterial);
        return com.google.android.material.color.DynamicColors.wrapContextIfAvailable(wrapped);
    }
    static final String[] THEMES={"Theo hệ thống","Sáng","Tối","AMOLED"};
    static int theme(Context c){return Math.max(0,Math.min(3,TtsChoices.prefs(c).getInt("uiTheme",0)));}
    static Context themed(Context base){
        int mode=theme(base);if(mode==0)return base;
        Configuration cfg=new Configuration();
        cfg.uiMode=(cfg.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|
            (mode==1?Configuration.UI_MODE_NIGHT_NO:Configuration.UI_MODE_NIGHT_YES);
        return base.createConfigurationContext(cfg);
    }
    static void window(android.app.Activity a){
        int color=bg(a);
        a.getWindow().setStatusBarColor(color);a.getWindow().setNavigationBarColor(color);
        View decor=a.getWindow().getDecorView();
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(dark(a)?decor.getSystemUiVisibility()&~flags:decor.getSystemUiVisibility()|flags);
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
    }
    static void field(EditText field){
        Context c=field.getContext();field.setTextSize(15);field.setMinHeight(dp(c,48));
        field.setBackground(rounded(c,surface(c),24));field.setPadding(dp(c,16),dp(c,6),dp(c,14),dp(c,6));
    }
    static boolean dark(Context c){return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    static int bg(Context c){return dark(c)?(theme(c)==3?0xff000000:0xff141318):0xfffffbff;}
    static int surface(Context c){return dark(c)?0xff28262f:0xffefedf5;}
    static int accent(Context c){
        if(android.os.Build.VERSION.SDK_INT>=31)return c.getColor(dark(c)?android.R.color.system_accent1_200:android.R.color.system_accent1_700);
        return dark(c)?0xffd0bcff:0xff6245a3;}
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable rounded(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
    static void thumb(ImageView v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),12));v.setClipToOutline(true);}
    static RippleDrawable ripple(Context c,int color,int radius){return new RippleDrawable(ColorStateList.valueOf(dark(c)?0x3382d7ca:0x26146d63),rounded(c,color,radius),rounded(c,0xffffffff,radius));}
    static Button action(Context c){
        return new com.google.android.material.button.MaterialButton(material(c),null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle);
    }
    static void button(Button b,boolean selected){Context c=b.getContext();b.setBackground(ripple(c,selected?surface(c):0x00000000,12));b.setTextColor(selected?accent(c):(dark(c)?0xffe4e9ea:0xff354044));}
}
