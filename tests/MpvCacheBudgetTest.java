package io.nmd29.wvttsbridge.playback;
class MpvCacheBudgetTest {
    static void check(long total,boolean low,int forward,int back){
        MpvCacheBudget b=MpvCacheBudget.forDevice(total,low);
        if(b.forwardMiB!=forward||b.backMiB!=back||b.limited()!=(forward>0))throw new AssertionError("cache budget: "+total+"/"+low);
    }
    public static void main(String[] args){
        long GiB=1024L*1024*1024;
        check(4*GiB,false,32,8);check(4*GiB+1,false,64,16);
        check(6*GiB,false,64,16);check(6*GiB+1,false,0,0);
        check(12*GiB,true,32,8);check(0,false,0,0);check(0,true,32,8);
        check(-1,false,0,0);
        System.out.println("PASS MPV cache budget boundaries");
    }
}
