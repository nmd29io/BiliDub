package io.nmd29.wvttsbridge.infrastructure;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.nmd29.wvttsbridge.catalog.BiliAccountActivity;
import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.catalog.XAccountOptions;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;

/** Account-scoped personal dashboard. No global settings shortcuts or duplicate menus. */
final class PersonalPanel {
    final LinearLayout view;private final LinearLayout profile;
    private final TextView name,status;private final Activity host;
    private boolean x,web;private View library;
    PersonalPanel(Activity host){
        this.host=host;view=SettingsUi.column(host);LinearLayout card=SettingsUi.card(view);
        profile=SettingsUi.actionRow(card,"Bilibili","",PlayerIconButton.USER_ADD,()->{if(web)return;if(x)XAccountOptions.settings(host,this::refresh);else host.startActivity(new Intent(host,BiliAccountActivity.class));});
        LinearLayout info=(LinearLayout)profile.getChildAt(1);name=(TextView)info.getChildAt(0);status=SettingsUi.value(profile);refresh();
    }
    void setLibrary(View shelf){library=shelf;view.addView(shelf);refresh();}
    void platform(boolean x,boolean web){this.x=x;this.web=web;refresh();}
    void refresh(){name.setText(web?"Web":x?"X":"Bilibili");status.setText(web?"Nguồn web":x?XAccountOptions.label(host):BiliAccountStore.label(host));((PlayerIconButton)profile.getChildAt(0)).icon("Đã lưu phiên".contentEquals(status.getText())?PlayerIconButton.USER_CHECK:PlayerIconButton.USER_ADD);profile.setEnabled(!web);if(library!=null)library.setVisibility(web?View.GONE:View.VISIBLE);}
}
