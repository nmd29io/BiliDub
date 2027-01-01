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
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.checkbox.MaterialCheckBox;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
public final class UiStyle {
    public static void transition(android.view.ViewGroup root){
        if(!root.isLaidOut()||!NativeMotion.enabled())return;
        android.transition.Fade fade=new android.transition.Fade();fade.setDuration(UiAppearance.fadeMs(root.getContext()));
        for(int i=0;i<root.getChildCount();i++)fade.excludeChildren(root.getChildAt(i),true);
        android.transition.TransitionManager.beginDelayedTransition(root,fade);
    }
    /** Every dialog is attached to its actual Activity window, even with a theme wrapper. */
    public static Context dialogContext(android.app.Activity owner){
        Context palette=material(owner);
        return new android.content.ContextWrapper(palette){
            @Override public Object getSystemService(String name){
                return Context.WINDOW_SERVICE.equals(name)?owner.getWindowManager():super.getSystemService(name);
            }
        };
    }
    public static boolean show(android.app.Activity a,android.app.Dialog dialog){
        if(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper()||a.isFinishing()||a.isDestroyed())return false;
        View decor=a.getWindow().getDecorView();
        if(!decor.isAttachedToWindow()||decor.getWindowToken()==null)return false;
        if(a instanceof MainActivity&&!((MainActivity)a).canShowUiDialog())return false;
        if(dialog.isShowing())return true;
        dialog.setOwnerActivity(a);
        try{
            dialog.show();
            if(dialog.getWindow()!=null)tintTree(dialog.getWindow().getDecorView());
            if(dialog instanceof androidx.appcompat.app.AlertDialog){
                androidx.appcompat.app.AlertDialog alert=(androidx.appcompat.app.AlertDialog)dialog;
                for(int which:new int[]{android.content.DialogInterface.BUTTON_POSITIVE,android.content.DialogInterface.BUTTON_NEGATIVE,android.content.DialogInterface.BUTTON_NEUTRAL}){
                    Button button=alert.getButton(which);if(button!=null)button.setTextColor(actionColors(a,accent(a)));
                }
                TextView message=alert.findViewById(android.R.id.message);if(message!=null)message.setTextColor(text(a));
                TextView title=alert.findViewById(androidx.appcompat.R.id.alertTitle);if(title!=null)title.setTextColor(text(a));
            }
        }catch(android.view.WindowManager.BadTokenException e){
            io.nmd29.wvttsbridge.infrastructure.BridgeLog.add("UI · BadTokenException · "+a.getClass().getSimpleName()+" · "+dialog.getClass().getSimpleName());
            return false;
        }
        if(a instanceof MainActivity){MainActivity host=(MainActivity)a;host.trackUiDialog(dialog);}
        if(dialog instanceof com.google.android.material.bottomsheet.BottomSheetDialog){View sheet=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);if(sheet!=null)sheet.setBackgroundTintList(ColorStateList.valueOf(surface(a)));android.view.Window w=dialog.getWindow();if(w!=null){int color=surface(a);w.setNavigationBarColor(color);if(android.os.Build.VERSION.SDK_INT>=29)w.setNavigationBarContrastEnforced(false);androidx.core.view.WindowCompat.getInsetsController(w,w.getDecorView()).setAppearanceLightNavigationBars(android.graphics.Color.luminance(color)>.5f);}}
        return true;
    }
    private static android.app.Activity activity(Context c){
        for(int i=0;i<16&&c!=null;i++){
            if(c instanceof android.app.Activity)return (android.app.Activity)c;
            if(!(c instanceof android.content.ContextWrapper))break;
            Context base=((android.content.ContextWrapper)c).getBaseContext();if(base==c)break;c=base;
        }
        return null;
    }
    /** Resolve Material roles from the selected mode, even if an Activity theme
     * was populated by a stale system DynamicColors overlay. */
    private static boolean materialMatches(Context c,boolean dark){
        int fallback=dark?0xff141318:0xfffffbff;
        int surface=com.google.android.material.color.MaterialColors.getColor(c,com.google.android.material.R.attr.colorSurface,fallback);
        int container=com.google.android.material.color.MaterialColors.getColor(c,com.google.android.material.R.attr.colorSurfaceContainer,dark?0xff28262f:0xffefedf5);
        int foreground=com.google.android.material.color.MaterialColors.getColor(c,com.google.android.material.R.attr.colorOnSurface,dark?0xffe7e3e9:0xff24232a);
        return (android.graphics.Color.luminance(surface)<.45f)==dark
            &&(android.graphics.Color.luminance(container)<.45f)==dark
            &&androidx.core.graphics.ColorUtils.calculateContrast(foreground,container)>=4.5;
    }
    static Context materialForMode(Context c,boolean dark,boolean amoled){
        Context base=new androidx.appcompat.view.ContextThemeWrapper(c,dark?R.style.BiliMaterialDark:R.style.BiliMaterialLight);
        return amoled?new androidx.appcompat.view.ContextThemeWrapper(base,R.style.BiliAmoled):base;
    }
    public static Context material(Context c){
        // A detached preview carries an immutable local profile; never unwrap it
        // into the live Activity when Material widgets ask for their context.
        if(UiAppearance.isPreview(c))return c;
        android.app.Activity owner=activity(c);
        boolean dark=dark(c);
        Context base=owner!=null&&materialMatches(owner,dark)?owner:materialForMode(c,dark,false);
        return theme(c)==3?new androidx.appcompat.view.ContextThemeWrapper(base,R.style.BiliAmoled):base;
    }
    public static final String[] THEMES={"Theo hệ thống","Sáng","Tối","AMOLED"};
    public static int theme(Context c){Integer preview=UiAppearance.previewTheme(c);return preview!=null?preview:Math.max(0,Math.min(3,TtsChoices.prefs(c).getInt("uiTheme",0)));}
    public static Context themed(Context base){
        int mode=theme(base);if(mode==0)return base;
        int target=mode==1?Configuration.UI_MODE_NIGHT_NO:Configuration.UI_MODE_NIGHT_YES;
        if((base.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==target)return base;
        Configuration cfg=new Configuration();
        cfg.uiMode=(cfg.uiMode&~Configuration.UI_MODE_NIGHT_MASK)|
            (mode==1?Configuration.UI_MODE_NIGHT_NO:Configuration.UI_MODE_NIGHT_YES);
        return base.createConfigurationContext(cfg);
    }
    public static void window(android.app.Activity a){
        // Keep matching system DynamicColors; repair only a mismatched Activity theme.
        if(!materialMatches(a,dark(a)))a.setTheme(dark(a)?R.style.BiliMaterialDark:R.style.BiliMaterialLight);
        int color=bg(a);
        a.getWindow().setStatusBarColor(color);a.getWindow().setNavigationBarColor(color);
        View decor=a.getWindow().getDecorView();
        androidx.core.view.WindowInsetsControllerCompat controller=androidx.core.view.WindowCompat.getInsetsController(a.getWindow(),decor);controller.setAppearanceLightStatusBars(android.graphics.Color.luminance(color)>.5f);controller.setAppearanceLightNavigationBars(android.graphics.Color.luminance(color)>.5f);
        a.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
    }
    /** All native editable text is created here; callers own only content and input semantics. */
    public static EditText input(Context context){
        EditText field=new androidx.appcompat.widget.AppCompatEditText(material(context));
        tintInput(field);return field;
    }
    /** Material owns the floating label and draws the example only while the label is collapsed. */
    public static EditText outlinedInput(LinearLayout parent,String label,String value,String placeholder,int inputType){
        Context c=material(parent.getContext());
        com.google.android.material.textfield.TextInputLayout wrapper=new com.google.android.material.textfield.TextInputLayout(c);
        wrapper.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);
        wrapper.setHint(label);
        EditText field=new com.google.android.material.textfield.TextInputEditText(wrapper.getContext());
        field.setInputType(inputType);field.setText(value);
        wrapper.addView(field,new LinearLayout.LayoutParams(-1,-2));
        // Never assign a second hint to the child: it can overlap the expanded Material label.
        wrapper.setPlaceholderText(placeholder==null||placeholder.isEmpty()?null:placeholder);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){if(wrapper.getError()!=null)wrapper.setError(null);}
            public void afterTextChanged(android.text.Editable e){}
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,12);
        parent.addView(wrapper,lp);tintOutlinedInput(wrapper);tintInput(field);return field;
    }
    public static void inputError(EditText field,CharSequence message){
        // TextInputLayout wraps its EditText in an internal FrameLayout.
        for(android.view.ViewParent parent=field.getParent();parent instanceof View;parent=parent.getParent()){
            if(parent instanceof com.google.android.material.textfield.TextInputLayout){
                ((com.google.android.material.textfield.TextInputLayout)parent).setError(message);return;
            }
        }
        field.setError(message);
    }
    private static ColorStateList inputStates(Context c,int normal,int focused){
        int disabled=androidx.core.graphics.ColorUtils.blendARGB(surface(c),normal,.38f);
        return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_focused},new int[]{}},new int[]{disabled,focused,normal});
    }
    private static void tintOutlinedInput(com.google.android.material.textfield.TextInputLayout wrapper){
        Context c=wrapper.getContext();
        wrapper.setBoxStrokeColorStateList(inputStates(c,outline(c),accent(c)));
        wrapper.setDefaultHintTextColor(inputStates(c,secondary(c),accent(c)));
        wrapper.setHintTextColor(ColorStateList.valueOf(accent(c)));
        wrapper.setPlaceholderTextColor(inputStates(c,secondary(c),secondary(c)));
        int error=UiAppearance.color(c,"error",color(c,androidx.appcompat.R.attr.colorError,0xffba1a1a));
        wrapper.setErrorTextColor(ColorStateList.valueOf(error));
        wrapper.setBoxStrokeErrorColor(ColorStateList.valueOf(error));
    }
    private static void tintInput(EditText field){
        Context c=field.getContext();
        field.setTextColor(inputStates(c,text(c),text(c)));
        if(!(field instanceof com.google.android.material.textfield.TextInputEditText)){
            field.setHintTextColor(inputStates(c,secondary(c),secondary(c)));
            // Compact search/preview controls retain their shape; ordinary inputs use native underline tint.
            if(Boolean.TRUE.equals(field.getTag(R.id.bili_rounded_input)))field.setBackgroundTintList(null);
            else field.setBackgroundTintList(inputStates(c,outline(c),accent(c)));
        }
        field.setHighlightColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent(c),70));
        if(android.os.Build.VERSION.SDK_INT>=29){
            android.graphics.drawable.Drawable cursor=field.getTextCursorDrawable();
            if(cursor!=null){cursor=cursor.mutate();cursor.setTint(accent(c));field.setTextCursorDrawable(cursor);}
        }
    }
    public static void field(EditText field){
        Context c=field.getContext();field.setTextSize(15);field.setMinHeight(dp(c,48));
        field.setTag(R.id.bili_rounded_input,Boolean.TRUE);field.setBackgroundTintList(null);
        field.setBackground(rounded(c,surface(c),24));field.setPadding(dp(c,16),dp(c,6),dp(c,14),dp(c,6));
        tintInput(field);
    }
    public static boolean scrollTop(View root){
        if(root==null||root.getVisibility()!=View.VISIBLE)return false;
        if(root instanceof androidx.recyclerview.widget.RecyclerView){((androidx.recyclerview.widget.RecyclerView)root).scrollToPosition(0);return true;}
        if(root instanceof AbsListView){((AbsListView)root).setSelection(0);return true;}
        if(root instanceof ScrollView){((ScrollView)root).smoothScrollTo(0,0);return true;}
        if(root instanceof androidx.core.widget.NestedScrollView){((androidx.core.widget.NestedScrollView)root).smoothScrollTo(0,0);return true;}
        if(root instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)root;for(int i=0;i<group.getChildCount();i++)if(scrollTop(group.getChildAt(i)))return true;}
        return false;
    }
    /** The existing rounded EditText with a separate, accessible clear action in its trailing edge. */
    public static FrameLayout clearableSearch(EditText field){
        Context c=field.getContext();FrameLayout box=new FrameLayout(c);
        box.addView(field,new FrameLayout.LayoutParams(-1,-2));
        PlayerIconButton clear=new PlayerIconButton(c,PlayerIconButton.CLOSE,"Xóa nội dung tìm kiếm");
        box.addView(clear,new FrameLayout.LayoutParams(dp(c,44),dp(c,44),android.view.Gravity.END|android.view.Gravity.CENTER_VERTICAL));
        int start=field.getPaddingStart(),top=field.getPaddingTop(),end=field.getPaddingEnd(),bottom=field.getPaddingBottom();
        Runnable visibility=()->{
            boolean visible=field.length()>0;int target=visible?View.VISIBLE:View.GONE;
            if(clear.getVisibility()!=target)clear.setVisibility(target);
            int padding=visible?Math.max(end,dp(c,44)):end;
            if(field.getPaddingEnd()!=padding)field.setPaddingRelative(start,top,padding,bottom);
        };
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int count){visibility.run();}
            public void afterTextChanged(android.text.Editable e){}
        });
        clear.setOnClickListener(v->{
            if(!field.isEnabled())return;
            field.setText("");field.setError(null);field.requestFocus();
            android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(ime!=null)ime.showSoftInput(field,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        visibility.run();return box;
    }
    public static void searchToggle(android.app.Activity a,LinearLayout row,EditText field){
        FrameLayout box=clearableSearch(field);row.addView(box,new LinearLayout.LayoutParams(0,-2,1));box.setVisibility(View.GONE);
        View spacer=new View(a);row.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        PlayerIconButton icon=new PlayerIconButton(a,PlayerIconButton.SEARCH,"Tìm kiếm");
        row.addView(icon,new LinearLayout.LayoutParams(dp(a,48),dp(a,48)));
        icon.setOnClickListener(v->{boolean open=box.getVisibility()!=View.VISIBLE;box.setVisibility(open?View.VISIBLE:View.GONE);spacer.setVisibility(open?View.GONE:View.VISIBLE);
            icon.icon(open?PlayerIconButton.CLOSE:PlayerIconButton.SEARCH);icon.setContentDescription(open?"Đóng tìm kiếm":"Tìm kiếm");
            android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(open){field.requestFocus();field.post(()->ime.showSoftInput(field,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
            else{field.setText("");field.clearFocus();ime.hideSoftInputFromWindow(field.getWindowToken(),0);}
        });
    }
    public static boolean dark(Context c){Boolean preview=UiAppearance.previewDark(c);if(preview!=null)return preview;int mode=theme(c);if(mode!=0)return mode!=1;return (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    private static int color(Context c,int attr,int fallback){return com.google.android.material.color.MaterialColors.getColor(material(c),attr,fallback);}
    public static int bg(Context c){return UiAppearance.color(c,"background",theme(c)==3?0xff000000:color(c,com.google.android.material.R.attr.colorSurface,dark(c)?0xff141318:0xfffffbff));}
    public static int surface(Context c){
        int fallback=theme(c)==3?0xff161616:color(c,com.google.android.material.R.attr.colorSurfaceContainer,dark(c)?0xff28262f:0xffefedf5);
        if((android.graphics.Color.luminance(fallback)<.45f)!=dark(c))fallback=dark(c)?0xff28262f:0xffefedf5;
        int selected=UiAppearance.color(c,"surface",fallback);
        // Old preset generation could write a dark surface into a light palette.
        // Repair the presentation, not the saved palette or user data; intentional
        // contrasting custom surface/text pairs with readable text are retained.
        if((android.graphics.Color.luminance(selected)<.45f)!=dark(c)
            &&androidx.core.graphics.ColorUtils.calculateContrast(text(c),selected)<4.5)return fallback;
        return selected;
    }
    public static int accent(Context c){return UiAppearance.color(c,"primary",color(c,androidx.appcompat.R.attr.colorPrimary,dark(c)?0xffd0bcff:0xff6245a3));}
    public static androidx.swiperefreshlayout.widget.SwipeRefreshLayout refreshLayout(Context c){return new ThresholdRefreshLayout(material(c));}
    public static androidx.swiperefreshlayout.widget.SwipeRefreshLayout pullRefresh(Context c,View list,java.util.function.BooleanSupplier enabled,Runnable refresh){
        androidx.swiperefreshlayout.widget.SwipeRefreshLayout layout=refreshLayout(c);layout.addView(list,new android.view.ViewGroup.LayoutParams(-1,-1));
        layout.setOnChildScrollUpCallback((v,child)->!enabled.getAsBoolean()||BrowseHeader.hidden(list)||list.canScrollVertically(-1));
        layout.setOnRefreshListener(()->{if(enabled.getAsBoolean())refresh.run();else layout.setRefreshing(false);});return layout;
    }
    public static com.google.android.material.slider.Slider slider(Context c,int min,int max,int value){com.google.android.material.slider.Slider slider=new com.google.android.material.slider.Slider(material(c));slider.setValueFrom(min);slider.setValueTo(max);slider.setStepSize(1);slider.setTickVisible(false);slider.setValue(Math.max(min,Math.min(max,value)));tintWidget(slider);return slider;}
    public static void navigation(com.google.android.material.bottomnavigation.BottomNavigationView nav,Context c){
        int primary=accent(c);
        ColorStateList tint=new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{primary,secondary(c)});
        nav.setBackgroundColor(surface(c));nav.setItemIconTintList(tint);nav.setItemTextColor(tint);
        nav.setItemActiveIndicatorColor(ColorStateList.valueOf(androidx.core.graphics.ColorUtils.blendARGB(surface(c),primary,.22f)));
    }
    private static ColorStateList actionColors(Context c,int normal){
        return new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{inactive(c),normal});
    }
    public static ColorStateList actionRipple(Context c){return ColorStateList.valueOf(androidx.core.graphics.ColorUtils.setAlphaComponent(accent(c),dark(c)?51:38));}
    public static android.graphics.drawable.Drawable iconDrawable(Context c,String id,int fallback){
        android.graphics.drawable.Drawable icon=UiAppearance.drawable(c,id);
        return icon!=null?icon:c.getDrawable(fallback);
    }
    public static void retainPalette(View root){UiAppearance.retainPalette(root);}
    public static void refreshPalette(View root){UiAppearance.refreshRetainedPalette(root);}
    public static TextView textView(Context c){TextView t=new TextView(c);t.setTextColor(text(c));return t;}
    public static MaterialSwitch switchControl(Context c){MaterialSwitch sw=new MaterialSwitch(material(c));tintWidget(sw);return sw;}
    public static MaterialCheckBox checkControl(Context c){MaterialCheckBox box=new MaterialCheckBox(material(c));tintWidget(box);return box;}
    public static void tintWidget(View v){
        Context c=v.getContext();ColorStateList tint=ColorStateList.valueOf(accent(c));
        if(v instanceof com.google.android.material.textfield.TextInputLayout)tintOutlinedInput((com.google.android.material.textfield.TextInputLayout)v);
        if(v instanceof EditText)tintInput((EditText)v);
        if(v instanceof TextView){
            TextView label=(TextView)v;android.graphics.drawable.Drawable icon=label.getCompoundDrawablesRelative()[0];
            if(icon instanceof androidx.swiperefreshlayout.widget.CircularProgressDrawable)
                ((androidx.swiperefreshlayout.widget.CircularProgressDrawable)icon).setColorSchemeColors(UiAppearance.color(c,"loading",UiAppearance.color(c,"tertiary",label.getCurrentTextColor())));
        }
        if(v instanceof com.google.android.material.progressindicator.BaseProgressIndicator)
            ((com.google.android.material.progressindicator.BaseProgressIndicator<?>)v).setIndicatorColor(accent(c));
        if(v instanceof com.google.android.material.tabs.TabLayout){
            com.google.android.material.tabs.TabLayout tabs=(com.google.android.material.tabs.TabLayout)v;
            tabs.setSelectedTabIndicatorColor(accent(c));tabs.setTabTextColors(secondary(c),accent(c));
        }
        if(v instanceof com.google.android.material.bottomnavigation.BottomNavigationView)navigation((com.google.android.material.bottomnavigation.BottomNavigationView)v,c);
        if(v instanceof MaterialButton){
            MaterialButton b=(MaterialButton)v;
            Object role=b.getTag(R.id.bili_button_role);
            if("primary".equals(role)){
                b.setBackgroundTintList(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{androidx.core.graphics.ColorUtils.blendARGB(surface(c),accent(c),.12f),accent(c)}));
                ColorStateList foreground=actionColors(c,UiAppearance.onPrimary(c));b.setTextColor(foreground);if(b.getIcon()!=null)b.setIconTint(foreground);
                b.setRippleColor(ColorStateList.valueOf(androidx.core.graphics.ColorUtils.setAlphaComponent(UiAppearance.onPrimary(c),38)));
            }else if(b.getStrokeWidth()>0||"text".equals(role)){
                // Outlined and text actions use the selected app accent, not the underlying system Material color.
                ColorStateList foreground=actionColors(c,accent(c));b.setTextColor(foreground);if(b.getIcon()!=null)b.setIconTint(foreground);
                if(b.getStrokeWidth()>0)b.setStrokeColor(ColorStateList.valueOf(outline(c)));
                b.setRippleColor(actionRipple(c));
            }else if(b instanceof PlayerIconButton){
                // Explicit player/media/state colors remain intact; only the interaction ripple is rebound.
                if(b.getBackground() instanceof RippleDrawable)((RippleDrawable)b.getBackground()).setColor(actionRipple(c));
            }
        }
        if(v instanceof MaterialSwitch){
            MaterialSwitch sw=(MaterialSwitch)v;
            int[][] states={new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_checked},new int[]{}};
            sw.setTextColor(actionColors(c,text(c)));
            sw.setThumbTintList(new ColorStateList(states,new int[]{inactive(c),UiAppearance.onPrimary(c),inactive(c)}));
            sw.setTrackTintList(new ColorStateList(states,new int[]{outline(c),accent(c),surface(c)}));
        }
        if(v instanceof MaterialCheckBox){
            MaterialCheckBox check=(MaterialCheckBox)v;
            int[][] states={new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_checked},new int[]{}};
            check.setTextColor(actionColors(c,text(c)));
            check.setButtonTintList(new ColorStateList(states,new int[]{inactive(c),accent(c),outline(c)}));
            check.setButtonIconTintList(ColorStateList.valueOf(UiAppearance.onPrimary(c)));
        }
        if(v instanceof com.google.android.material.slider.Slider){
            com.google.android.material.slider.Slider slider=(com.google.android.material.slider.Slider)v;
            slider.setThumbTintList(tint);slider.setTrackActiveTintList(tint);slider.setTrackInactiveTintList(ColorStateList.valueOf(outline(c)));
            slider.setHaloTintList(actionRipple(c));
        }
        if(v instanceof SeekBar){
            SeekBar seek=(SeekBar)v;seek.setProgressTintList(tint);seek.setThumbTintList(tint);
            seek.setSecondaryProgressTintList(ColorStateList.valueOf(UiAppearance.color(c,"secondary",androidx.core.graphics.ColorUtils.blendARGB(surface(c),accent(c),.55f))));
        }
    }
    public static void tintTree(View v){
        tintWidget(v);if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)tintTree(g.getChildAt(i));}
    }
    public static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    public static GradientDrawable rounded(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
    public static void thumb(View v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),12));v.setClipToOutline(true);}
    public static RippleDrawable ripple(Context c,int color,int radius){return new RippleDrawable(actionRipple(c),rounded(c,color,radius),rounded(c,0xffffffff,radius));}
    public static final int COMPACT_GUTTER=8,COMPACT_NAV=76,COMPACT_TAB=40;
    public static int text(Context c){return UiAppearance.color(c,"text",color(c,com.google.android.material.R.attr.colorOnSurface,dark(c)?0xffe7e3e9:0xff24232a));}
    public static int outline(Context c){return UiAppearance.color(c,"outline",color(c,com.google.android.material.R.attr.colorOutlineVariant,dark(c)?0xff49454f:0xffcac4d0));}
    public static int inactive(Context c){return UiAppearance.color(c,"inactive",dark(c)?0xffa0a0a0:0xff757575);}
    public static int secondary(Context c){return UiAppearance.color(c,"muted",UiAppearance.color(c,"secondary",color(c,com.google.android.material.R.attr.colorOnSurfaceVariant,dark(c)?0xffbdb7c2:0xff625e69)));}
    public static void avatar(ImageView v){v.setBackground(rounded(v.getContext(),surface(v.getContext()),100));v.setClipToOutline(true);}
    public static String count(long n){
        if(n<1000)return Long.toString(Math.max(0,n));
        double scale=n>=1000000?1000000d:1000d;
        java.text.DecimalFormat f=new java.text.DecimalFormat("0.#",java.text.DecimalFormatSymbols.getInstance(new java.util.Locale("vi","VN")));
        return f.format(n/scale)+(scale==1000d?"K":"M");
    }
    /** Skip duplicate accessibility notifications and tooltip updates on periodic UI frames. */
    public static void describe(View view,String description,boolean tooltip){
        if(!android.text.TextUtils.equals(view.getContentDescription(),description))view.setContentDescription(description);
        if(tooltip&&!android.text.TextUtils.equals(view.getTooltipText(),description))view.setTooltipText(description);
    }
    public static void tintText(TextView view,int color){if(view.getCurrentTextColor()!=color)view.setTextColor(color);}
    public static void busy(TextView v,boolean loading,String description){
        android.graphics.drawable.Drawable old=v.getCompoundDrawablesRelative()[0];
        if(loading){
            if(!(old instanceof androidx.swiperefreshlayout.widget.CircularProgressDrawable)){
                androidx.swiperefreshlayout.widget.CircularProgressDrawable d=new androidx.swiperefreshlayout.widget.CircularProgressDrawable(v.getContext());
                d.setColorSchemeColors(UiAppearance.color(v.getContext(),"loading",UiAppearance.color(v.getContext(),"tertiary",v.getCurrentTextColor())));d.setStrokeWidth(dp(v.getContext(),2));d.setCenterRadius(dp(v.getContext(),7));d.setBounds(0,0,dp(v.getContext(),20),dp(v.getContext(),20));
                v.setCompoundDrawablesRelative(d,null,null,null);v.setCompoundDrawablePadding(dp(v.getContext(),4));d.start();
            }
            describe(v,description,false);
        }else if(old instanceof androidx.swiperefreshlayout.widget.CircularProgressDrawable){
            ((androidx.swiperefreshlayout.widget.CircularProgressDrawable)old).stop();v.setCompoundDrawablesRelative(null,null,null,null);v.setContentDescription(null);
        }
    }
    public static void status(TextView v,String message){
        boolean loading=message.startsWith("Đang ")||message.startsWith("ASR · Đang ");
        busy(v,loading,message);String text=loading?"":message;
        if(!text.contentEquals(v.getText()))v.setText(text);
    }
    public static MaterialButton primaryAction(Context c){
        MaterialButton b=new MaterialButton(material(c));b.setTag(R.id.bili_button_role,"primary");tintWidget(b);return b;
    }
    public static MaterialButton textAction(Context c){
        MaterialButton b=new MaterialButton(material(c),null,android.R.attr.borderlessButtonStyle);
        b.setStrokeWidth(0);b.setBackgroundColor(android.graphics.Color.TRANSPARENT);b.setTag(R.id.bili_button_role,"text");tintWidget(b);return b;
    }
    public static MaterialButton action(Context c){
        MaterialButton b=new MaterialButton(material(c),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);tintWidget(b);return b;
    }
    public static void button(Button b,boolean selected){Context c=b.getContext();b.setBackground(ripple(c,selected?surface(c):0x00000000,12));b.setTextColor(selected?accent(c):text(c));}
}
