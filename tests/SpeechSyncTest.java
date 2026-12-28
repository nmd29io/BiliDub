package io.nmd29.wvttsbridge.narration;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
public final class SpeechSyncTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    public static byte[] wav(int ms){
        int n=ms*16;ByteBuffer b=ByteBuffer.allocate(44+n).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36+n).putInt(0x45564157).putInt(0x20746d66).putInt(16);
        b.putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).putInt(0x61746164).putInt(n);return b.array();
    }
    static AdaptiveDubScheduler.Plan plan(double[] starts,double[] lengths,double end,boolean slow){return AdaptiveDubScheduler.plan(0,1,0,starts,lengths,starts.length,end,slow);}
    public static void main(String[] args){
        check(Math.abs(AdaptiveDubScheduler.wavSeconds(wav(3200))-3.2)<1e-6,"measured WAV duration");
        check(Double.isNaN(AdaptiveDubScheduler.wavSeconds(new byte[12])),"invalid WAV");
        AdaptiveDubScheduler.Plan p=plan(new double[]{0,3,6},new double[]{3.2,1.5,2},9,true);
        check(p.speech==1&&p.video==1,"borrow gap and recover");
        p=plan(new double[]{0,1,2},new double[]{1.3,1.3,1.3},3,true);
        check(p.speech>1&&p.speech<=1.3&&p.video==1,"accelerate before video");
        p=plan(new double[]{0,1,2},new double[]{1.6,1.6,1.6},3,true);
        check(p.speech<=1.3&&p.video>=.85&&p.video<1,"reduce video bounded");
        p=plan(new double[]{0,1,2},new double[]{6,6,6},3,true);
        check(p.speech<=1.3&&p.video>=.85&&p.delay>.5,"overload is reported not truncated");
        p=plan(new double[]{0,1},new double[]{4,4},2,false);check(p.video==1,"hold/browsers disable video correction");
        p=AdaptiveDubScheduler.plan(0,1,0,new double[0],new double[0],0,1,true);check(p.speech==1&&p.video==1,"restore");
        check(SpeechSync.lookahead(5000,1,1)>15&&SpeechSync.lookahead(50000,2,.3)<=45,"bounded buffer horizon");
        double[] a={0,.7,1.4,2.1}, b={.5,1.2,1.9,2.6};
        String[] lines={"a","b","c","d"};boolean[] music=new boolean[4];
        check(new CueMergePolicy(CueMergePolicy.AUTO,400,6).count(0,a,b,lines,j->music[j])==4,"auto dense");
        check(new CueMergePolicy(CueMergePolicy.SLOW,400,6).count(0,a,b,lines,j->music[j])==1,"slow conservative");
        check(new CueMergePolicy(CueMergePolicy.OFF,400,6).count(0,a,b,lines,j->music[j])==1,"off");
        music[2]=true;check(new CueMergePolicy(CueMergePolicy.FAST,400,6).count(0,a,b,lines,j->music[j])==2,"music boundary");
        lines[1]="— speaker";check(new CueMergePolicy(CueMergePolicy.FAST,400,6).count(0,a,b,lines,j->music[j])==1,"speaker boundary");
        check(CueMergePolicy.waitingVideo(2,2,true,true)==.85&&CueMergePolicy.waitingVideo(7,2,true,true)==1&&CueMergePolicy.waitingVideo(2,2,true,false)==1,"bounded pending slowdown");
        check(SpeechSync.adaptiveBatch(8,0,true)==1&&SpeechSync.adaptiveBatch(8,2,true)==2&&SpeechSync.adaptiveBatch(8,5,true)==4&&SpeechSync.adaptiveBatch(8,10,true)==8,"deadline adaptive translation");
        System.out.println("PASS adaptive dubbing: WAV, gaps, recovery, saturation, speed limits");
    }
}

