package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.playback.PlaybackService;
import io.nmd29.wvttsbridge.playback.PlayerSessionPort;
import io.nmd29.wvttsbridge.R;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.Intent;
import android.graphics.drawable.Icon;
import java.util.ArrayList;

/** Native system PiP menu; explicit actions use the same session-checked service commands. */
final class PictureControls {
    private static RemoteAction action(Activity host,String id,String command,int icon,String title){
        Intent intent=new Intent(host,PlaybackService.class).setAction(command).putExtra("session",id);
        // Identity includes the media session so an old PiP action cannot target a new video.
        intent.setData(android.net.Uri.parse("bilidub-pip://action/"+android.net.Uri.encode(id)+"/"+command));
        PendingIntent pending=PendingIntent.getService(host,0,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new RemoteAction(Icon.createWithResource(host,icon),title,title,pending);
    }
    static void apply(PictureInPictureParams.Builder builder,Activity host,String id,boolean playing){
        ArrayList<RemoteAction> actions=new ArrayList<>();
        actions.add(action(host,id,PlayerSessionPort.AUDIO_ONLY,R.drawable.ic_pip_audio,"Chỉ nghe âm thanh"));
        actions.add(action(host,id,playing?"PAUSE":"PLAY",playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"Tạm dừng":"Phát"));
        if(host.getMaxNumPictureInPictureActions()>=3)actions.add(action(host,id,"FORWARD10",android.R.drawable.ic_media_ff,"Tua tới 10 giây"));
        if(host.getMaxNumPictureInPictureActions()>=4)actions.add(action(host,id,"BACK10",android.R.drawable.ic_media_rew,"Tua lại 10 giây"));
        builder.setActions(actions);
    }
}
