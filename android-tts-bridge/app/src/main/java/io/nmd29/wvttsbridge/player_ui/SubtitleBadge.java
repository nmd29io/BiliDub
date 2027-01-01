package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus;

/** Independent cache-backed thumbnail status icons, with recycled-view fencing. */
public final class SubtitleBadge extends LinearLayout {
    private final PlayerIconButton source,microphone,translation;
    private final TextView noCc;
    private final LinearLayout icons;
    private int lastFlags;
    private long request;private String key="";private boolean bili;
    public SubtitleBadge(Context context){
        super(context);setOrientation(VERTICAL);setGravity(Gravity.CENTER);
        source=icon(PlayerIconButton.CAPTIONS);microphone=icon(PlayerIconButton.MIC);translation=icon(PlayerIconButton.TRANSLATE);
        noCc=UiStyle.textView(context);noCc.setText("Không CC");noCc.setTextSize(10);noCc.setTextColor(0xffc1c1c1);noCc.setGravity(Gravity.CENTER);noCc.setVisibility(GONE);
        noCc.setPadding(dp(4),dp(1),dp(4),dp(1));noCc.setBackground(UiStyle.rounded(context,PlayerIconButton.BADGE_BACKGROUND,4));
        LayoutParams noCcBounds=new LayoutParams(-2,-2);noCcBounds.bottomMargin=dp(2);addView(noCc,noCcBounds);
        icons=new LinearLayout(context);icons.setGravity(Gravity.CENTER);
        icons.addView(source,badgeBounds(false));icons.addView(translation,badgeBounds(true));icons.addView(microphone,badgeBounds(true));addView(icons);
        apply(0);
    }
    private int dp(int value){return UiStyle.dp(getContext(),value);}
    private LayoutParams badgeBounds(boolean spaced){
        LayoutParams bounds=new LayoutParams(dp(24),dp(24));if(spaced)bounds.setMarginStart(dp(3));return bounds;
    }
    private PlayerIconButton icon(int glyph){
        PlayerIconButton icon=new PlayerIconButton(getContext(),glyph,"");icon.badgeStyle();icon.setTextColor(Color.WHITE);icon.setBackgroundColor(Color.TRANSPARENT);
        icon.setMinWidth(0);icon.setMinimumWidth(0);icon.setMinHeight(0);icon.setMinimumHeight(0);icon.setPadding(0,0,0,0);
        icon.setClickable(false);icon.setFocusable(false);icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;
    }
    /** Update this bound card purely from its cached flags; no cache read or network request. */
    public void refreshAppearance(){apply(lastFlags);source.invalidate();translation.invalidate();microphone.invalidate();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();refreshAppearance();}

    public void clear(){request++;key="";bili=false;apply(0);}
    public void bind(Object entry,int hint){
        SubtitleStatus.BadgeRef ref=SubtitleStatus.badgeRef(getContext(),entry);
        if(ref==null){clear();return;}
        final long token=++request;key=ref.key;bili=ref.bili();
        apply(SubtitleStatus.peekBadge(ref,hint));
        SubtitleStatus.badges(getContext(),ref,hint,flags->{if(token==request&&key.equals(ref.key))apply(flags);});
    }
    /** Draw synthetic cached flags for the settings preview, never resolve an entry. */
    public void preview(boolean noOriginal,int asrPercent,int translatedPercent){
        request++;key="";bili=true;
        int coverage=Math.max(0,Math.min(100,asrPercent)),translated=Math.max(0,Math.min(100,translatedPercent));
        apply((noOriginal?SubtitleStatus.NO_CC:SubtitleStatus.CC)|SubtitleStatus.MIC|SubtitleStatus.TRANSLATED|32|((coverage+1)<<16)|(translated<<8));
    }
    private void apply(int flags){
        lastFlags=flags;
        boolean cc=(flags&SubtitleStatus.CC)!=0,asr=(flags&SubtitleStatus.MIC)!=0,translated=(flags&SubtitleStatus.TRANSLATED)!=0;
        boolean none=bili&&(flags&SubtitleStatus.NO_CC)!=0&&!cc;
        int inactive=0xffb5b5b5;
        source.crossed(none);source.setTextColor(cc?Color.WHITE:inactive);
        noCc.setVisibility(none?VISIBLE:GONE);
        microphone.setTextColor(asr?Color.WHITE:inactive);
        int coverage=SubtitleStatus.asrProgress(flags);
        microphone.progress(asr?coverage:-1);
        translation.setTextColor(translated?Color.WHITE:inactive);
        translation.progress(translated?SubtitleStatus.progress(flags):-1);
        setVisibility(VISIBLE);
        setContentDescription((cc?"Có phụ đề gốc":none?"Không CC":"Chưa có phụ đề gốc")+
            (translated?" · Có bản dịch"+(SubtitleStatus.progress(flags)>=0?" "+SubtitleStatus.progress(flags)+"%":""):" · Chưa có bản dịch")+
            (asr?" · ASR"+(coverage>=0?" "+coverage+"%":""):" · Chưa có ASR"));
    }
}
