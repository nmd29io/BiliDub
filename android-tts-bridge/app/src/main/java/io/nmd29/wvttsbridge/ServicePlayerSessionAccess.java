package io.nmd29.wvttsbridge;
import android.view.Surface;
final class ServicePlayerSessionAccess implements PlayerSessionAccess<Surface> {
    public NativeMedia currentMedia(){return PlaybackService.currentMedia();}
    public String retainedId(){return PlaybackService.retainedId();}
    public PlayerSessionPort<Surface> connect(NativeMedia media,PlayerSessionPort.Listener observer,double at,long opened){return PlaybackService.connect(media,observer,at,opened);}
    public void disconnect(PlayerSessionPort<Surface> port,PlayerSessionPort.Listener observer,boolean retain){if(port instanceof PlaybackSession)PlaybackService.disconnect((PlaybackSession)port,observer,retain);}
}
