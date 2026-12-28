package io.nmd29.wvttsbridge.player_ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleStatus;

/** Two independent cache-backed thumbnail status icons, with recycled-view fencing. */
public final class SubtitleBadge extends LinearLayout {
    private final PlayerIconButton source,translation;
    private long request;
    public SubtitleBadge(Context context){
        super(context);setGravity(Gravity.CENTER_VERTICAL);setBackground(UiStyle.rounded(context,0xc924292e,4));
        source=icon(PlayerIconButton.CAPTIONS);translation=icon(PlayerIconButton.TRANSLATE);
        addView(source,new LayoutParams(dp(24),dp(23)));addView(translation,new LayoutParams(dp(24),dp(23)));setVisibility(GONE);
    }
    private int dp(int value){return UiStyle.dp(getContext(),value);}
    private PlayerIconButton icon(int glyph){
        PlayerIconButton icon=new PlayerIconButton(getContext(),glyph,"");icon.setTextColor(Color.WHITE);icon.setBackgroundColor(Color.TRANSPARENT);
        icon.setMinWidth(0);icon.setMinimumWidth(0);icon.setMinHeight(0);icon.setMinimumHeight(0);icon.setPadding(0,0,0,0);
        icon.setClickable(false);icon.setFocusable(false);icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;
    }
    public void clear(){request++;apply(0);}
    public void bind(Object entry,int hint){
        final long token=++request;apply(hint==1?SubtitleStatus.CC:0);
        SubtitleStatus.badges(getContext(),entry,hint,flags->{if(token==request)apply(flags);});
    }
    private void apply(int flags){
        boolean cc=(flags&SubtitleStatus.CC)!=0,asr=(flags&SubtitleStatus.MIC)!=0,translated=(flags&SubtitleStatus.TRANSLATED)!=0;
        source.icon(cc?PlayerIconButton.CAPTIONS:PlayerIconButton.MIC);source.setVisibility(cc||asr?VISIBLE:GONE);
        translation.setVisibility(translated?VISIBLE:GONE);setVisibility(flags==0?GONE:VISIBLE);
        setContentDescription((cc?"Có phụ đề gốc":asr?"Có phụ đề ASR":"")+(translated?(cc||asr?" · ":"")+"Có bản dịch phụ đề trong cache":""));
    }
}
