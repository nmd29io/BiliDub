package io.nmd29.wvttsbridge.playback;
import android.view.Surface;
public final class ServicePlayerSessionAccess implements PlayerSessionAccess<Surface> {
    public PlayerMediaView currentMedia(){return PlaybackService.currentMedia();}
    public String retainedId(){return PlaybackService.retainedId();}
    public PlayerSessionPort<Surface> connect(PlayerMediaView media,PlayerSessionPort.Listener observer,double at,long opened){return media instanceof NativeMedia?PlaybackService.connect((NativeMedia)media,observer,at,opened):null;}
    public void disconnect(PlayerSessionPort<Surface> port,PlayerSessionPort.Listener observer,boolean retain){if(port instanceof PlaybackSession)PlaybackService.disconnect((PlaybackSession)port,observer,retain);}
}
