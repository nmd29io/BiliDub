package io.nmd29.wvttsbridge.subtitle_asr;

final class VadWindowTest {
    static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);}
    public static void main(String[] args){
        float[] pcm=new float[64000];pcm[13000]=.7f;pcm[34000]=.2f;
        VadWindow all=VadWindow.whole(pcm.length);check(all.audio(pcm)==pcm&&!all.silent(),"no copy for ordinary ASR");
        VadWindow empty=VadWindow.detected(pcm.length,-1,-1);check(empty.silent()&&empty.audio(pcm).length==0,"do not send non-speech");
        VadWindow speech=VadWindow.detected(pcm.length,16000,32000);
        check(speech.first==12800&&speech.last==35200&&speech.audio(pcm).length==22400,"padding and speech envelope");
        check(speech.audio(pcm)[200]==.7f&&speech.audio(pcm)[21200]==.2f,"preserve original samples");
        double[] t=speech.bounds(20,24);check(Math.abs(t[0]-20.8)<.0001&&Math.abs(t[1]-22.2)<.0001,"absolute timestamps");
        VadWindow edge=VadWindow.detected(pcm.length,0,pcm.length+100);check(edge.audio(pcm)==pcm,"clamp edges");
        VadWindow shortWindow=VadWindow.detected(5000,-1,-1);check(!shortWindow.silent()&&shortWindow.last==5000,"preserve short final phrase");
        try{VadWindow.detected(pcm.length,3,64000+513);throw new AssertionError("invalid span accepted");}catch(IllegalArgumentException expected){}
        java.util.List<VadWindow> spans=VadWindow.segments(128000,java.util.List.of(new long[]{1000,18000},new long[]{20000,30000},new long[]{80000,120000}));
        check(spans.size()==2&&spans.get(0).first==0&&spans.get(0).last==33200&&spans.get(1).first==76800,"adaptive merge and split");
        check(VadWindow.segments(128000,java.util.List.of()).isEmpty(),"silence");
        check(VadWindow.nonSpeech(.01f,.9f)&&!VadWindow.nonSpeech(.2f,.95f)&&!VadWindow.nonSpeech(.01f,.3f),"conservative CED");
        check(VadWindow.probe(24)&&!VadWindow.probe(16),"periodic probe");
        check(AsrWindow.grid(19,8)==16&&AsrWindow.end(16,21,8)==21,"adaptive absolute grid and EOF");
        System.out.println("PASS VAD silence gate, conservative speech padding, absolute times, short-window fallback and invalid offsets");
    }
}
