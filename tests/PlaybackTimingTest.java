package io.nmd29.wvttsbridge.playback;
import static io.nmd29.wvttsbridge.playback.PlaybackTiming.Result.*;
final class PlaybackTimingTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(!PlaybackTiming.discontinuous(4,4,3000,1,1));
        check(!PlaybackTiming.discontinuous(4,7,3000,1,1));
        check(!PlaybackTiming.discontinuous(4,10,3000,2,2));
        check(PlaybackTiming.discontinuous(4,40,250,1,1));
        check(PlaybackTiming.discontinuous(40,4,250,1,1));
        check(!PlaybackTiming.discontinuous(0,100,-1,1,1));
        PlaybackTiming t=new PlaybackTiming();
        t.anchor(4,1,100);
        // Surface reconfiguration may present SEEK then PLAYBACK_RESTART without timeline jump.
        check(t.sample(4.1,1,350,true,1,0)==WAITING);
        check(t.position()==4);
        check(t.sample(4.2,1,600,false,1,2)==CONTINUOUS);
        // Clock catches up after a delayed worker or playback resume.
        check(t.sample(6.2,1,2600,false,1,2)==CONTINUOUS);
        // Explicit seek: no reset until settled, exactly one reset even if events coalesce.
        t.request(20,2,2600,8000);
        check(t.sample(6.3,1,2850,false,1,2)==WAITING);
        check(t.sample(20,1,3100,true,3,2)==WAITING);
        check(t.sample(20,1,3350,false,3,4)==USER_SEEK);
        check(t.sample(20.25,1,3600,false,3,4)==CONTINUOUS);
        // Native jump not issued by Activity: compare stable clock across seeking.
        check(t.sample(10,1,3850,true,5,4)==WAITING);
        check(t.sample(10,1,4100,false,5,6)==NATIVE_JUMP);
        // New request before previous seek completes wins.
        t.request(30,6,4100,9000);t.request(40,6,4150,9000);
        check(t.sample(30,1,4200,false,7,8)==WAITING);
        check(t.sample(39.8,1,4350,false,7,8)==USER_SEEK);
        // Failed/ignored seek does not permanently stop narration or reset a stable clock.
        t.request(99,8,4350,5000);
        check(t.sample(40,1,4600,false,7,8)==WAITING);
        check(t.sample(40,1,5100,false,7,8)==CONTINUOUS);
        NarrationClock n=new NarrationClock();
        check(MediaMode.read("bogus")==MediaMode.VIDEO&&MediaMode.read("AUDIO")==MediaMode.AUDIO);
        check(n.anchor(20,1,100,120)==20);
        check(n.sample(100,true,120)==20);
        check(n.sample(1100,true,120)==21);
        n.rate(2);check(n.sample(1600,true,120)==22);
        check(n.sample(1700,false,120)==22);
        check(n.sample(5000,true,120)==22);
        check(n.sample(5500,true,120)==23);
        check(n.anchor(119,2,5500,120)==119);
        n.sample(5500,true,120);check(n.sample(6500,true,120)==120);
        check(n.anchor(-10,1,6500,120)==0);
        System.out.println("PASS output reconfiguration, delayed clock, explicit seek, native jump and ignored seek");
    }
}

