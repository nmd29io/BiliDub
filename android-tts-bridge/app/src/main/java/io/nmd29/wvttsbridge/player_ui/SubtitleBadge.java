package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus;

/** Independent cache-backed thumbnail status icons, with recycled-view fencing. */
public final class SubtitleBadge extends LinearLayout {
    private final PlayerIconButton source,microphone,translation;
    private long request;private String key="";
    public SubtitleBadge(Context context){
        super(context);setGravity(Gravity.CENTER_VERTICAL);setBackground(UiStyle.rounded(context,0xc924292e,4));
        source=icon(PlayerIconButton.CAPTIONS);microphone=icon(PlayerIconButton.MIC);translation=icon(PlayerIconButton.TRANSLATE);
        addView(source,new LayoutParams(dp(24),dp(23)));addView(microphone,new LayoutParams(dp(24),dp(23)));addView(translation,new LayoutParams(dp(24),dp(23)));setVisibility(GONE);
    }
    private int dp(int value){return UiStyle.dp(getContext(),value);}
    private PlayerIconButton icon(int glyph){
        PlayerIconButton icon=new PlayerIconButton(getContext(),glyph,"");icon.setTextColor(Color.WHITE);icon.setBackgroundColor(Color.TRANSPARENT);
        icon.setMinWidth(0);icon.setMinimumWidth(0);icon.setMinHeight(0);icon.setMinimumHeight(0);icon.setPadding(0,0,0,0);
        icon.setClickable(false);icon.setFocusable(false);icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;
    }
    public void clear(){request++;key="";apply(0);}
    public void bind(Object entry,int hint){
        SubtitleStatus.BadgeRef ref=SubtitleStatus.badgeRef(getContext(),entry);
        if(ref==null){clear();return;}
        final long token=++request;key=ref.key;
        apply(SubtitleStatus.peekBadge(ref,hint));
        SubtitleStatus.badges(getContext(),ref,hint,flags->{if(token==request&&key.equals(ref.key))apply(flags);});
    }
    private void apply(int flags){
        boolean cc=(flags&SubtitleStatus.CC)!=0,asr=(flags&SubtitleStatus.MIC)!=0,translated=(flags&SubtitleStatus.TRANSLATED)!=0;
        boolean none=(flags&SubtitleStatus.NO_CC)!=0&&!cc;
        source.icon(PlayerIconButton.CAPTIONS);source.crossed(none);source.setTextColor(none?0xffa0a0a0:Color.WHITE);source.setVisibility(cc||none?VISIBLE:GONE);microphone.setVisibility(asr?VISIBLE:GONE);
        translation.setVisibility(translated?VISIBLE:GONE);translation.progress(cc&&translated?SubtitleStatus.progress(flags):-1);setVisibility(cc||none||asr||translated?VISIBLE:GONE);
        setContentDescription((cc?"Có phụ đề gốc":none?"Không có phụ đề vi/zh":"")+(asr?(cc||none?" · ":"")+"Có phụ đề ASR":"")+(translated?(cc||asr||none?" · ":"")+"Có bản dịch phụ đề trong cache":""));
    }
}
