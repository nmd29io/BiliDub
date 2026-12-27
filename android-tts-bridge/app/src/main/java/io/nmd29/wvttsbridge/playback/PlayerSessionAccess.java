package io.nmd29.wvttsbridge.playback;
public interface PlayerSessionAccess<S> {
    PlayerMediaView currentMedia();
    String retainedId();
    PlayerSessionPort<S> connect(PlayerMediaView media,PlayerSessionPort.Listener observer,double at,long opened);
    void disconnect(PlayerSessionPort<S> port,PlayerSessionPort.Listener observer,boolean retain);
}
