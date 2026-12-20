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
        check(GesturePolicy.dismissMini(0,60,45));
        check(!GesturePolicy.dismissMini(0,-60,45));
        check(!GesturePolicy.dismissMini(5,8,45));
        check(GesturePolicy.dismissMini(-60,0,45));
        check(PageSwipePolicy.axis(100,20,8)==1);
        check(PageSwipePolicy.axis(10,100,8)==-1);
        check(PageSwipePolicy.axis(4,2,8)==0);
        check(PageSwipePolicy.clamp(-500,300)==-300);
        check(PageSwipePolicy.direction(-1)==1&&PageSwipePolicy.direction(1)==-1);
        check(PageSwipePolicy.commit(-120,300,0,650,8));
        check(!PageSwipePolicy.commit(-50,300,0,650,8));
        check(PageSwipePolicy.commit(-30,300,-800,650,8));
        check(!PageSwipePolicy.commit(-120,300,800,650,8));
        check(!PageSwipePolicy.commit(0,300,800,650,8));
        System.out.println("PASS gesture zones, seek bounds, hold speed, interactive page swipe");
    }
    private static void check(boolean pass){if(!pass)throw new AssertionError();}
}
