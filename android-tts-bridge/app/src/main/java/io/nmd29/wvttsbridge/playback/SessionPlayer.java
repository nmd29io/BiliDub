package io.nmd29.wvttsbridge.playback;

import android.os.Looper;
import android.media.session.PlaybackState;
import androidx.media3.common.*;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.Collections;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

/** Main-looper projection of the service timeline, including narration with no video renderer. */
final class SessionPlayer extends SimpleBasePlayer {
    private final Consumer<String> control;
    private final LongConsumer seek;
    private MediaItemData item;
    private int status=Player.STATE_IDLE;
    private float speed=1;
    private long at;
    private boolean playing;
    private static final Player.Commands COMMANDS=new Player.Commands.Builder()
        .addAll(COMMAND_PLAY_PAUSE,COMMAND_STOP,COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            COMMAND_GET_CURRENT_MEDIA_ITEM,COMMAND_GET_TIMELINE,COMMAND_GET_METADATA,COMMAND_RELEASE).build();

    SessionPlayer(Consumer<String> control,LongConsumer seek){
        super(Looper.getMainLooper());this.control=control;this.seek=seek;
    }
    void clearItem(){
        item=null;status=Player.STATE_IDLE;at=0;playing=false;speed=1;invalidateState();
    }
    void metadata(NativeMedia m,byte[] art){
        metadata(m.id,m.displayTitle,m.author,m.duration,art);
    }
    void metadata(String id,String title,String author,double duration,byte[] art){
        MediaMetadata.Builder meta=new MediaMetadata.Builder().setTitle(title).setArtist(author);
        if(art!=null)meta.setArtworkData(art,MediaMetadata.PICTURE_TYPE_FRONT_COVER);
        MediaItem value=new MediaItem.Builder().setMediaId(id).setMediaMetadata(meta.build()).build();
        item=new MediaItemData.Builder(id).setMediaItem(value).setMediaMetadata(value.mediaMetadata)
            .setDurationUs(duration>0?(long)(duration*1000000):C.TIME_UNSET).setIsSeekable(duration>0).build();
        invalidateState();
    }
    void update(int state,double seconds,double rate){
        if(item==null)return;
        at=Math.max(0,Math.round(seconds*1000));speed=rate>0?(float)rate:1;
        playing=state==PlaybackState.STATE_PLAYING||state==PlaybackState.STATE_BUFFERING;
        status=state==PlaybackState.STATE_BUFFERING?Player.STATE_BUFFERING:
            state==PlaybackState.STATE_STOPPED?Player.STATE_ENDED:Player.STATE_READY;
        invalidateState();
    }
    @Override protected State getState(){
        State.Builder s=new State.Builder().setAvailableCommands(COMMANDS);
        if(item!=null)s.setPlaylist(Collections.singletonList(item)).setCurrentMediaItemIndex(0)
            .setContentPositionMs(at).setPlaybackState(status).setPlaybackParameters(new PlaybackParameters(speed))
            .setPlayWhenReady(playing,Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST);
        return s.build();
    }
    @Override protected ListenableFuture<?> handleSetPlayWhenReady(boolean value){
        control.accept(value?"PLAY":"PAUSE");return Futures.immediateVoidFuture();
    }
    @Override protected ListenableFuture<?> handleSeek(int index,long positionMs,int command){
        if(index==0)seek.accept(Math.max(0,positionMs));return Futures.immediateVoidFuture();
    }
    @Override protected ListenableFuture<?> handleStop(){
        control.accept("STOP");return Futures.immediateVoidFuture();
    }
    @Override protected ListenableFuture<?> handleRelease(){return Futures.immediateVoidFuture();}
}
