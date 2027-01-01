package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.android.material.card.MaterialCardView;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Tiny samples of the actual component being edited. The caller supplies a
 * view-local candidate palette/profile; no global settings or live media are touched. */
public final class AppearancePreview {
    private AppearancePreview(){}
    private static int dp(Context c,int n){return UiStyle.dp(c,n);}
    private static LinearLayout row(Context c){
        LinearLayout result=new LinearLayout(c);result.setGravity(Gravity.CENTER);return result;
    }
    private static PlayerIconButton icon(Context c,String id){
        PlayerIconButton sample=new PlayerIconButton(c,PlayerIconButton.semanticGlyph(id),"");
        sample.appearanceId(id.endsWith("_off")?id.substring(0,id.length()-4):id);
        sample.crossed(id.endsWith("_off"));
        sample.setClickable(false);sample.setFocusable(false);
        sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return sample;
    }
    private static AppearanceTextButton textButton(Context c,String id,boolean off){
        AppearanceTextButton button=new AppearanceTextButton(c,id);
        button.setPadding(dp(c,2),0,dp(c,2),0);
        if(!"pinyin".equals(id)){button.videoChrome(true);button.setBackground(UiStyle.rounded(c,0xff202020,8));}
        button.setPaintFlags(off?button.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG:button.getPaintFlags()&~Paint.STRIKE_THRU_TEXT_FLAG);
        button.setValue("pinyin".equals(id)?"Py":"playback_speed".equals(id)?"1.5×":"1080p");
        button.setClickable(false);button.setFocusable(false);
        return button;
    }
    private static View palette(Context c){
        MaterialCardView card=new MaterialCardView(UiStyle.material(c));card.setCardElevation(0);
        card.setCardBackgroundColor(UiStyle.surface(c));card.setStrokeWidth(dp(c,1));card.setStrokeColor(UiStyle.outline(c));
        card.setRadius(dp(c,UiAppearance.cornerDp(c)));
        LinearLayout body=row(c);body.setPadding(dp(c,6),dp(c,3),dp(c,6),dp(c,3));
        body.setBackgroundColor(UiStyle.bg(c));
        TextView letters=SettingsUi.label(c,"Aa",14,false);letters.setPadding(dp(c,6),0,dp(c,6),0);letters.setBackground(UiStyle.rounded(c,UiStyle.surface(c),UiAppearance.cornerDp(c)));body.addView(letters);
        body.addView(icon(c,"settings"),new LinearLayout.LayoutParams(dp(c,36),dp(c,36)));
        card.addView(body,new FrameLayout.LayoutParams(-2,-2));return card;
    }
    public static View sample(Context c,String field){
        if(field.equals("theme")||field.equals("palette")||field.startsWith("color:")){
            if(field.startsWith("color:")){
                String role=field.substring(6);
                if(role.equals("inactive")||role.equals("loading")){
                    PlayerIconButton button=icon(c,role.equals("inactive")?"translate_off":"refresh");button.busy(role.equals("loading"));return boxed(c,button,56);
                }
                if(role.equals("secondary")||role.equals("tertiary")||role.equals("muted")||role.equals("error")||role.equals("onPrimary")){
                    TextView letters=SettingsUi.label(c,"Aa",16,false);
                    int color=UiAppearance.color(c,role,UiStyle.secondary(c));
                    letters.setTextColor(color);letters.setGravity(Gravity.CENTER);letters.setBackground(UiStyle.rounded(c,role.equals("onPrimary")?UiStyle.accent(c):UiStyle.surface(c),6));
                    return boxed(c,letters,56);
                }
            }
            return palette(c);
        }
        if(field.equals("pack")){
            LinearLayout result=row(c);
            for(String id:new String[]{"play","translate","search"})result.addView(icon(c,id),new LinearLayout.LayoutParams(dp(c,36),dp(c,40)));
            return result;
        }
        if(field.startsWith("button:"))return boxed(c,textButton(c,field.substring(7),false),-2);
        if(field.startsWith("icon:")){
            String id=field.substring(5),base=id.endsWith("_off")?id.substring(0,id.length()-4):id;
            if(base.equals("playback_speed")||base.equals("video_quality")||base.equals("pinyin"))
                return boxed(c,textButton(c,base,id.endsWith("_off")),-2);
            return boxed(c,icon(c,id),56);
        }
        if(field.equals("badgeShape")||field.equals("badgeProgress")){
            SubtitleBadge badge=new SubtitleBadge(c);badge.preview(false,63,74);
            return boxed(c,badge,96);
        }
        if(field.equals("cornerDp"))return palette(c);
        if(field.equals("textSp"))return boxed(c,textButton(c,"playback_speed",false),96);
        if(field.equals("fadeMs")){
            LinearLayout result=row(c);
            PlayerIconButton sample=icon(c,"play");
            FrameLayout frame=new FrameLayout(c);frame.addView(sample,new FrameLayout.LayoutParams(dp(c,48),dp(c,48),Gravity.CENTER));result.addView(frame,new LinearLayout.LayoutParams(dp(c,48),dp(c,48)));
            com.google.android.material.button.MaterialButton tryIt=UiStyle.textAction(c);tryIt.setText("Thử");tryIt.setOnClickListener(v->UiAppearance.previewFade(sample));result.addView(tryIt);return result;
        }
        PlayerIconButton sample=icon(c,field.equals("slashDp")?"translate_off":"translate");
        if(field.startsWith("loading"))sample.busy(true);
        return boxed(c,sample,56);
    }
    private static View boxed(Context c,View sample,int width){
        LinearLayout result=row(c);result.addView(sample,new LinearLayout.LayoutParams(width<0?width:dp(c,width),dp(c,48)));
        return result;
    }
}
