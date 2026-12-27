package io.nmd29.wvttsbridge.runtime;
class PiperRetentionTest {
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);}
    public static void main(String[] args){
        check(!PiperRetention.canTrim(true,false,60000),"active playback or handoff retains model");
        check(!PiperRetention.canTrim(false,true,60000),"warming retains model");
        check(!PiperRetention.canTrim(false,false,14999),"recent synthesis/preview retains model");
        check(PiperRetention.canTrim(false,false,15000),"idle pressure may release model");
        check(!PiperRetention.canTrim(false,false,-1),"clock race stays conservative");
        System.out.println("PASS Piper model retention during playback/handoff and recent use");
    }
}
