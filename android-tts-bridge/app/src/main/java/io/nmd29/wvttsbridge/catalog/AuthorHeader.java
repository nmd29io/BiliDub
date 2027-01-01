package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shell.UiStyle;
import android.content.Context;
import android.view.*;
import android.widget.*;

final class AuthorHeader extends LinearLayout {
    final ImageView avatar;
    final TextView name,bio,counts;
    final LinearLayout actions;
    AuthorHeader(Context c){
        super(c);setOrientation(VERTICAL);
        LinearLayout head=new LinearLayout(c);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(8),dp(4),dp(8),0);addView(head);
        avatar=new ImageView(c);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.avatar(avatar);avatar.setVisibility(GONE);head.addView(avatar,new LayoutParams(dp(44),dp(44)));
        name=UiStyle.textView(c);name.setTextSize(16);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setTextColor(UiStyle.text(c));name.setPadding(dp(8),0,dp(4),0);head.addView(name,new LayoutParams(0,-2,1));
        actions=new LinearLayout(c);head.addView(actions,new LayoutParams(dp(128),dp(44)));
        bio=UiStyle.textView(c);bio.setPadding(dp(10),0,dp(10),0);bio.setMaxLines(2);addView(bio);
        counts=UiStyle.textView(c);counts.setPadding(dp(8),dp(2),dp(8),dp(2));counts.setTextSize(12);counts.setTextColor(UiStyle.secondary(c));addView(counts);
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
}
