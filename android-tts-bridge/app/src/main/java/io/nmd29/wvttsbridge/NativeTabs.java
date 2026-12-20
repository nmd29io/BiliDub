package io.nmd29.wvttsbridge;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.Button;

/** Theme-native selection/ripple; no per-screen accent palettes or painted pills. */
final class NativeTabs {
    private NativeTabs(){}
    static void style(Button button,boolean selected){
        TypedValue value=new TypedValue();
        if(button.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground,value,true))
            button.setBackgroundResource(value.resourceId);
        button.setSelected(selected);
        button.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);
        int flags=button.getPaintFlags();
        button.setPaintFlags(selected?flags|Paint.UNDERLINE_TEXT_FLAG:flags&~Paint.UNDERLINE_TEXT_FLAG);
    }
}
