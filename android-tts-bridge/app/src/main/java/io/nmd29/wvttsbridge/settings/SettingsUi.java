package io.nmd29.wvttsbridge.settings;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.android.material.card.MaterialCardView;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Native Material settings primitives; no preference or navigation ownership. */
public final class SettingsUi {
    private SettingsUi(){}
    public static int dp(Context c,int n){return UiStyle.dp(c,n);}
    public static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    public static TextView label(Context c,String title,int size,boolean secondary){
        TextView t=new TextView(UiStyle.material(c));t.setText(title);t.setTextSize(size);t.setTextColor(secondary?UiStyle.secondary(c):UiStyle.text(c));return t;
    }
    public static TextView section(LinearLayout root,String title){
        Context c=root.getContext();TextView t=label(c,title,13,false);t.setTextColor(UiStyle.accent(c));t.setTypeface(null,Typeface.BOLD);t.setPadding(dp(c,8),dp(c,20),dp(c,8),dp(c,8));root.addView(t);return t;
    }
    public static LinearLayout card(LinearLayout root){
        Context c=root.getContext();MaterialCardView card=new MaterialCardView(UiStyle.material(c));card.setCardBackgroundColor(UiStyle.surface(c));card.setRadius(dp(c,io.nmd29.wvttsbridge.shell.UiAppearance.cornerDp(c)));card.setCardElevation(0);card.setStrokeWidth(0);
        LinearLayout body=column(c);body.setPadding(dp(c,14),dp(c,8),dp(c,14),dp(c,8));card.addView(body,new android.widget.FrameLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,8);root.addView(card,lp);return body;
    }
    public static LinearLayout toolbar(Context c,String title,Runnable back){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setBackgroundColor(UiStyle.bg(c));
        PlayerIconButton close=new PlayerIconButton(c,PlayerIconButton.BACK,"Quay lại");close.setTextColor(UiStyle.text(c));close.setBackground(UiStyle.ripple(c,android.graphics.Color.TRANSPARENT,24));close.setContentDescription("Quay lại");close.setOnClickListener(v->back.run());row.addView(close,new LinearLayout.LayoutParams(dp(c,48),dp(c,56)));
        TextView name=label(c,title,22,false);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(2);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));name.setTag("settings-toolbar-title");return row;
    }
    public static void title(LinearLayout toolbar,String title){TextView name=toolbar.findViewWithTag("settings-toolbar-title");name.setText(title);}
    public static void contentPadding(View body,int extraBottom){
        Context c=body.getContext();body.setPadding(dp(c,16),dp(c,12),dp(c,16),dp(c,18)+Math.max(0,extraBottom));
    }
    public static void prepareContent(View content){
        if(content instanceof ScrollView){
            ScrollView scroll=(ScrollView)content;
            if(scroll.getChildCount()==1)contentPadding(scroll.getChildAt(0),0);
            scroll.setFillViewport(true);
        }else contentPadding(content,0);
    }
    public static void screen(Activity a,ScrollView scroll,String title){
        LinearLayout root=column(a);root.setBackgroundColor(UiStyle.bg(a));root.addView(toolbar(a,title,a::onBackPressed));
        prepareContent(scroll);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));a.setContentView(root);
    }
    public static LinearLayout symbolRow(LinearLayout parent,String name,String value,String symbol,Runnable action){
        int fallback="text_edit".equals(symbol)?PlayerIconButton.TEXT_EDIT:"bookmark".equals(symbol)?PlayerIconButton.BOOKMARK:"translate".equals(symbol)?PlayerIconButton.TRANSLATE:"captions".equals(symbol)?PlayerIconButton.CAPTIONS:"asr".equals(symbol)?PlayerIconButton.MIC:PlayerIconButton.SETTINGS;
        LinearLayout row=actionRow(parent,name,value,fallback,action);
        ((PlayerIconButton)row.getChildAt(0)).appearanceId(symbol);return row;
    }
    public static LinearLayout actionRow(LinearLayout parent,String name,String value,int glyph,Runnable action){
        Context c=parent.getContext();LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(c,10),dp(c,10),dp(c,10),dp(c,10));row.setMinimumHeight(dp(c,64));
        if(glyph>0){PlayerIconButton icon=new PlayerIconButton(c,glyph,"");icon.setTextColor(UiStyle.accent(c));icon.setClickable(false);icon.setFocusable(false);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(icon,new LinearLayout.LayoutParams(dp(c,38),dp(c,40)));}
        LinearLayout info=column(c);TextView title=label(c,name,16,false);title.setTypeface(null,Typeface.NORMAL);info.addView(title);
        TextView detail=label(c,value,13,true);detail.setPadding(0,dp(c,4),0,0);detail.setMaxLines(3);detail.setMinHeight(0);detail.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE);
        detail.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int count){detail.setVisibility(s.length()==0?View.GONE:View.VISIBLE);}
            public void afterTextChanged(android.text.Editable e){}
        });info.addView(detail);row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        PlayerIconButton arrow=new PlayerIconButton(c,PlayerIconButton.DOWN,"");arrow.appearanceId("chevron");arrow.setTextColor(UiStyle.secondary(c));arrow.setClickable(false);arrow.setFocusable(false);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(arrow,new LinearLayout.LayoutParams(dp(c,28),dp(c,40)));
        row.setBackground(UiStyle.ripple(c,android.graphics.Color.TRANSPARENT,12));row.setFocusable(true);row.setOnClickListener(v->action.run());parent.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    public static TextView value(LinearLayout row){LinearLayout info=(LinearLayout)row.getChildAt(row.getChildCount()-2);return (TextView)info.getChildAt(1);}
    public static void decorateSwitch(android.widget.CompoundButton b){Context c=b.getContext();b.setTextSize(15);b.setTextColor(UiStyle.text(c));b.setMinHeight(dp(c,56));b.setPadding(dp(c,8),dp(c,4),dp(c,8),dp(c,4));}
}
