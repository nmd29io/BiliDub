package io.nmd29.wvttsbridge.playback;
final class PlaybackControllerTest {
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        PlaybackController p=new PlaybackController();p.setIntent(true);
        PlaybackController.Snapshot snapshot=p.snapshot(42,1.5,100,false,1);
        check(snapshot.position==42&&snapshot.rate==1.5&&snapshot.play&&!snapshot.shouldPause(true,true),"resume intent independent of buffering");
        p.setIntent(false);check(p.snapshot(42,2,100,true,1.25).shouldPause(true,true),"paused state preserved");
        check(p.snapshot(42,2,100,true,1.25).rate==1.25,"temporary hold speed not persisted");
        System.out.println("PASS playback intent and speed snapshot");
    }
}
