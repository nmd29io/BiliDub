package io.nmd29.wvttsbridge;
interface PlayerSessionAccess<S> {
    NativeMedia currentMedia();
    String retainedId();
    PlayerSessionPort<S> connect(NativeMedia media,PlayerSessionPort.Listener observer,double at,long opened);
    void disconnect(PlayerSessionPort<S> port,PlayerSessionPort.Listener observer,boolean retain);
}
