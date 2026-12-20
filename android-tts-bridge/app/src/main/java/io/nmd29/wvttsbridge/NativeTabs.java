package io.nmd29.wvttsbridge;
import android.graphics.Typeface;
import android.widget.Button;
final class NativeTabs {
    static void style(Button button,boolean selected){
        UiStyle.button(button,selected);button.setSelected(selected);
        button.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);
    }
}
