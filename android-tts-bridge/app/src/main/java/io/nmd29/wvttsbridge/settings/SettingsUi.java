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
    /** Shared selectable/navigation card for player and settings sheets. */
    public static final class MenuCard extends MaterialCardView {
        private final LinearLayout content, info;
        private final TextView title, detail;
        private final PlayerIconButton leading, trailing;
        private final boolean tile;
        public MenuCard(Context c,boolean tile){
            super(UiStyle.material(c));this.tile=tile;
            setCardElevation(0);setRadius(dp(c,12));setStrokeWidth(dp(c,1));
            setClickable(true);setFocusable(true);setMinimumHeight(dp(c,tile?64:56));
            setCheckedIconTint(android.content.res.ColorStateList.valueOf(UiStyle.accent(c)));setCheckedIconSize(dp(c,16));setCheckedIconMargin(dp(c,6));
            content=new LinearLayout(getContext());content.setOrientation(tile?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);content.setGravity(tile?Gravity.CENTER:Gravity.CENTER_VERTICAL);
            content.setPadding(dp(c,12),dp(c,10),dp(c,tile?12:8),dp(c,10));
            leading=new PlayerIconButton(getContext(),PlayerIconButton.SETTINGS,"");leading.setTextColor(UiStyle.accent(c));leading.setClickable(false);leading.setFocusable(false);leading.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            content.addView(leading,new LinearLayout.LayoutParams(dp(c,32),dp(c,32)));
            info=column(getContext());info.setGravity(tile?Gravity.CENTER:Gravity.START);
            title=label(getContext(),"",tile?14:16,false);detail=label(getContext(),"",12,true);
            if(tile){title.setGravity(Gravity.CENTER);detail.setGravity(Gravity.CENTER);}
            info.addView(title);info.addView(detail);content.addView(info,tile?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
            trailing=new PlayerIconButton(getContext(),PlayerIconButton.DOWN,"");trailing.appearanceId("chevron");trailing.setTextColor(UiStyle.secondary(c));trailing.setClickable(false);trailing.setFocusable(false);trailing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if(!tile)content.addView(trailing,new LinearLayout.LayoutParams(dp(c,28),dp(c,32)));
            addView(content,new FrameLayout.LayoutParams(-1,-2));
        }
        /** An optional compact, non-interactive sample beside this choice only. */
        public void preview(View sample){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMarginStart(dp(getContext(),6));
            content.addView(sample,content.indexOfChild(info)+1,lp);
        }
        public void bind(CharSequence name,CharSequence subtitle,String symbol,boolean choice,boolean selected,Runnable action){
            Context c=getContext();title.setText(name);detail.setText(subtitle==null?"":subtitle);detail.setVisibility(detail.length()==0?View.GONE:View.VISIBLE);
            leading.setVisibility(symbol==null||symbol.isEmpty()?View.GONE:View.VISIBLE);if(symbol!=null&&!symbol.isEmpty())leading.appearanceId(symbol);
            setCheckable(true);setChecked(choice&&selected);setCheckable(choice);
            trailing.setVisibility(!tile&&!choice&&action!=null?View.VISIBLE:View.GONE);
            // Reserve the checked-icon area in list rows so text never overlaps.
            content.setPadding(dp(c,12),dp(c,10),dp(c,choice&&!tile?40:12),dp(c,10));
            setCardBackgroundColor(choice&&selected?androidx.core.graphics.ColorUtils.blendARGB(UiStyle.surface(c),UiStyle.accent(c),.17f):UiStyle.surface(c));
            setStrokeColor(choice&&selected?UiStyle.accent(c):UiStyle.outline(c));
            title.setTextColor(UiStyle.text(c));setContentDescription(detail.length()==0?name:name+", "+subtitle);
            setOnClickListener(action==null?null:v->action.run());setClickable(action!=null);setFocusable(action!=null);
        }
    }
    public static MenuCard menuCard(LinearLayout parent,CharSequence name,CharSequence detail,String symbol,boolean choice,boolean selected,Runnable action){
        Context c=parent.getContext();MenuCard card=new MenuCard(c,false);card.bind(name,detail,symbol,choice,selected,action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,8);parent.addView(card,lp);return card;
    }
    public static TextView value(LinearLayout row){LinearLayout info=(LinearLayout)row.getChildAt(row.getChildCount()-2);return (TextView)info.getChildAt(1);}
    public static void decorateSwitch(android.widget.CompoundButton b){Context c=b.getContext();b.setTextSize(15);b.setTextColor(UiStyle.text(c));b.setMinHeight(dp(c,56));b.setPadding(dp(c,8),dp(c,4),dp(c,8),dp(c,4));}
}
