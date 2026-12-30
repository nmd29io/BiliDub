package io.nmd29.wvttsbridge.playback;

import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/** Android system-control projection only. MPV remains the sole playback clock. */
final class SessionPlayer {
    private final MediaSession session;
    private final Consumer<String> control;
    private final LongConsumer seek;
    private boolean hasItem;
    private long durationMs;
    private static final long TRANSPORT=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE
        |PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP;

    // Bound to the main looper; the service resolves commands against its retained MPV session.
    final MediaSession.Callback callback=new MediaSession.Callback(){
        @Override public void onPlay(){if(hasItem)control.accept("PLAY");}
        @Override public void onPause(){if(hasItem)control.accept("PAUSE");}
        @Override public void onStop(){if(hasItem)control.accept("STOP");}
        @Override public void onSeekTo(long position){if(hasItem&&durationMs>0)seek.accept(Math.max(0,position));}
    };

    SessionPlayer(Context context,Consumer<String> control,LongConsumer seek){
        this.control=control;this.seek=seek;
        session=new MediaSession(context,"BiliDub");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS|MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setPlaybackToLocal(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
        session.setCallback(callback,new Handler(Looper.getMainLooper()));
        clearItem();
    }
    MediaSession.Token token(){return session.getSessionToken();}
    MediaController controller(){return session.getController();}
    void setSessionActivity(PendingIntent open){session.setSessionActivity(open);}
    void clearItem(){
        hasItem=false;durationMs=0;
        session.setActive(false);
        session.setMetadata(null);
        session.setPlaybackState(new PlaybackState.Builder().setActions(0)
            .setState(PlaybackState.STATE_NONE,0,0f,SystemClock.elapsedRealtime()).build());
    }
    void metadata(NativeMedia m,Bitmap art){
        metadata(m.id,m.displayTitle,m.author,m.duration,art);
    }
    void metadata(String id,String title,String author,double duration,Bitmap art){
        hasItem=true;durationMs=duration>0?Math.round(duration*1000):0;
        MediaMetadata.Builder meta=new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID,id)
            .putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,author);
        if(durationMs>0)meta.putLong(MediaMetadata.METADATA_KEY_DURATION,durationMs);
        if(art!=null)meta.putBitmap(MediaMetadata.METADATA_KEY_ART,art);
        session.setMetadata(meta.build());
        if(!session.isActive())session.setActive(true);
    }
    void update(int state,double seconds,double rate){
        if(!hasItem)return;
        long at=Math.max(0,Math.round(seconds*1000));
        // State/position are MPV snapshots, not an independent advancing narration clock.
        float speed=rate>0?(float)rate:1f;
        float projectedSpeed=state==PlaybackState.STATE_PLAYING?speed:0f;
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(TRANSPORT|(durationMs>0?PlaybackState.ACTION_SEEK_TO:0))
            .setState(state,at,projectedSpeed,SystemClock.elapsedRealtime()).build());
    }
    void release(){clearItem();session.setCallback(null);session.release();}
}
