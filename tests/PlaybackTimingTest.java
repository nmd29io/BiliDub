package io.nmd29.wvttsbridge;
final class PlaybackTimingTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        check(!PlaybackTiming.jumped(4,4,3000,1,1,true,false,false)); // stalled clock is not seek
        check(!PlaybackTiming.jumped(4,7,3000,1,1,true,false,false)); // delayed worker is not seek
        check(!PlaybackTiming.jumped(4,10,3000,2,2,true,false,false));
        check(PlaybackTiming.jumped(4,40,250,1,1,true,false,false));
        check(PlaybackTiming.jumped(40,4,250,1,1,true,false,false));
        check(PlaybackTiming.jumped(4,4,250,1,1,true,true,false));
        check(!PlaybackTiming.jumped(4,4,250,1,1,true,true,true));
        check(!PlaybackTiming.jumped(0,100,-1,1,1,false,false,false));
        System.out.println("PASS stall, worker delay, rates and explicit seek classification");
    }
}
