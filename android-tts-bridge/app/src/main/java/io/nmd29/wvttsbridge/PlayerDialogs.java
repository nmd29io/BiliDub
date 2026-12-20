package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;

/** Track native dialogs owned by the single player Activity without replacing caller listeners. */
final class PlayerDialogs {
    static final class Builder extends AlertDialog.Builder {
        private final Activity owner;
        Builder(Activity owner){super(owner);this.owner=owner;}
        @Override public AlertDialog show(){AlertDialog dialog=create();PlayerDialogs.show(owner,dialog);return dialog;}
    }
    static boolean show(Activity owner,AlertDialog dialog){
        if(owner.isFinishing()||owner.isDestroyed())return false;
        if(owner instanceof MainActivity){
            MainActivity host=(MainActivity)owner;
            if(!host.canShowUiDialog())return false;
            host.trackUiDialog(dialog);
        }
        dialog.show();return true;
    }
}
