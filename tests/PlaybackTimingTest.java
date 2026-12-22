package io.nmd29.wvttsbridge;
final class PlaybackTimingTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(!PlaybackTiming.jumped(4,4,3000,1,1,true,false,false));
        check(!PlaybackTiming.jumped(4,7,3000,1,1,true,false,false));
        check(!PlaybackTiming.jumped(4,10,3000,2,2,true,false,false));
        check(PlaybackTiming.jumped(4,40,250,1,1,true,false,false));
        check(PlaybackTiming.jumped(40,4,250,1,1,true,false,false));
        check(!PlaybackTiming.jumped(0,100,-1,1,1,false,false,false));
        PlaybackTiming t=new PlaybackTiming();
        // A Surface/PiP internal seeking edge must not replay the active cue.
        check(!t.sample(4,4,250,1,1,true,true,250));
        check(!t.sample(4,4.2,250,1,1,false,false,500));
        // Real seek resets only after settling, even when the first seeking sample still
        // reports the old position or seek finishes between sampling ticks.
        t.requested(30,500);
        check(!t.sample(4.2,4.2,250,1,1,true,true,750)&&t.awaiting());
        check(t.sample(4.2,30,250,1,1,false,false,1000)&&!t.awaiting());
        check(!t.sample(30,30.25,250,1,1,true,false,1250));
        t.requested(30.1,1250);
        check(t.sample(30.25,30.1,250,1,1,true,false,1500));
        // Unannounced discontinuity observed during seeking still resets on completion.
        check(!t.sample(30.1,2,250,1,1,true,true,1750));
        check(t.sample(2,2,250,1,1,false,false,2000));
        t.requested(100,2000);
        check(!t.sample(2,2,250,1,1,false,false,2250)&&t.awaiting());
        check(!t.sample(2,2,5000,1,1,false,false,7250)&&!t.awaiting());
        System.out.println("PASS internal seeking, explicit seek completion, discontinuities and worker delays");
    }
}
