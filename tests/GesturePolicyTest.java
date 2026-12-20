package io.nmd29.wvttsbridge;
final class GesturePolicyTest {
    public static void main(String[] args){
        check(GesturePolicy.doubleTapSeconds(30,360)==-10);
        check(GesturePolicy.doubleTapSeconds(180,360)==0);
        check(GesturePolicy.doubleTapSeconds(330,360)==10);
        check(GesturePolicy.seekTarget(3,-10,100)==0);
        check(GesturePolicy.seekTarget(95,10,100)==100);
        check(GesturePolicy.seekTarget(23,10,100)==33);
        check(GesturePolicy.HOLD_SPEED==2);
        System.out.println("PASS gesture zones, seek bounds, hold speed");
    }
    private static void check(boolean pass){if(!pass)throw new AssertionError();}
}
