package io.nmd29.wvttsbridge.playback;
final class VideoOutputHealthTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        VideoOutputHealth h=new VideoOutputHealth();
        check(!h.observe(0,1,true,0,null,null)); // unsupported properties
        check(!h.observe(1000,1,true,1,"1",true));
        check(!h.observe(2000,1,true,2,"no",true));
        check(!h.observe(3000,1,true,3,"no",true));
        check(h.observe(4000,1,true,4,"no",true));
        check(!h.observe(5000,1,true,5,"1",false));
        check(!h.observe(9000,1,true,9,"1",false)); // cooldown
        check(!h.observe(10000,2,false,10,"no",false)); // background/seek/pause
        check(!h.observe(11000,2,true,11,"1",false));
        check(!h.observe(12000,3,true,12,"1",false)); // new generation
        check(h.observe(14000,3,true,14,"1",false));
        check(!h.observe(26000,4,true,26,"no",true));
        check(!h.observe(30000,4,true,30,"no",true)); // bounded per session
        VideoOutputHealth stopped=new VideoOutputHealth();
        check(!stopped.observe(1,1,true,5,"no",false));
        check(!stopped.observe(4000,1,true,5,"no",false)); // no clock advance
        stopped.resetObservation();
        check(!stopped.observe(5000,1,true,6,"no",false)); // manual recovery clears timer
        System.out.println("PASS explicit video output loss, advancing clock, cooldown and bounded recovery");
    }
}
