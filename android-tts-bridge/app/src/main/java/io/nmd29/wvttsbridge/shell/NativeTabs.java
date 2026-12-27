package io.nmd29.wvttsbridge.shell;
import android.graphics.Typeface;
import android.widget.Button;
public final class NativeTabs {
    public static void style(Button button,boolean selected){
        UiStyle.button(button,selected);button.setSelected(selected);
        button.setTypeface(null,selected?Typeface.BOLD:Typeface.NORMAL);
    }
}
