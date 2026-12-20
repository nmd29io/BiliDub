package io.nmd29.wvttsbridge;
import android.app.PictureInPictureParams;
import android.content.Context;
import java.util.Collections;
/** Only system-provided PiP controls; no application RemoteActions. */
final class PictureControls {
    static void apply(PictureInPictureParams.Builder builder,Context context,String id,boolean playing){
        builder.setActions(Collections.emptyList());
    }
}
