package io.nmd29.wvttsbridge;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Icon;
import java.util.Arrays;

/** Explicit, session-scoped PiP controls. Android shows these when the user taps PiP. */
final class PictureControls {
    private static RemoteAction action(Context context,String id,String name,int icon,String label){
        Intent intent=new Intent(context,PlaybackService.class).setAction(name)
            .setData(new android.net.Uri.Builder().scheme("bilidub-control").authority("pip").appendPath(id).build())
            .putExtra("session",id);
        PendingIntent command=PendingIntent.getService(context,4,intent,PendingIntent.FLAG_IMMUTABLE);
        return new RemoteAction(Icon.createWithResource(context,icon),label,label,command);
    }
    static void apply(PictureInPictureParams.Builder builder,Context context,String id,boolean playing){
        builder.setActions(Arrays.asList(
            action(context,id,"BACK10",android.R.drawable.ic_media_rew,"Lùi 10 giây"),
            playing?action(context,id,"PAUSE",android.R.drawable.ic_media_pause,"Tạm dừng")
                   :action(context,id,"PLAY",android.R.drawable.ic_media_play,"Phát"),
            action(context,id,"FORWARD10",android.R.drawable.ic_media_ff,"Tiến 10 giây")));
    }
}
