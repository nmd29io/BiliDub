package io.nmd29.wvttsbridge.player_ui;
final class SeekFeedbackTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        SeekFeedback f=new SeekFeedback();
        check(f.add(10,0)==10);check(f.add(10,400)==20);check(f.add(10,800)==30);
        check(f.add(-10,900)==-10);check(f.add(-10,1200)==-20);check(f.add(-10,2300)==-10);
        f.reset();check(f.add(10,2400)==10);check(SeekFeedback.delta("+10 giây")==10);check(SeekFeedback.delta("-10 giây")==-10);check(SeekFeedback.delta("Zoom 100%")==0);
        System.out.println("PASS seek feedback bursts and direction");
    }
}
