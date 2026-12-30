package io.nmd29.wvttsbridge.runtime;

import android.widget.LinearLayout;
import io.nmd29.wvttsbridge.settings.SettingsUi;

/** Shared Material row; backend-specific actions are supplied by the owner. */
public final class ModelCard {
    private ModelCard(){}
    public static void add(LinearLayout parent,ModelEntry entry,String symbol,Runnable action){
        SettingsUi.symbolRow(SettingsUi.card(parent),entry.title,entry.summary(),symbol,action);
    }
}
