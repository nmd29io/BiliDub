package io.nmd29.wvttsbridge;

/** Gesture geometry and seek bounds, independent of the Android UI. */
final class GesturePolicy {
    static final double HOLD_SPEED=2.0;
    static int doubleTapSeconds(float x,int width){
        float fraction=x/Math.max(1,width);
        return fraction<0.4f?-10:fraction>0.6f?10:0;
    }
    static double seekTarget(double position,int delta,double duration){
        return Math.max(0,Math.min(duration,position+delta));
    }
    // 1 seek, 2 brightness, 3 video volume, 6 minimize, 7 ignored.
    static int dragMode(float horizontal,float vertical,float x,int width,boolean fullscreen){
        if(Math.abs(horizontal)>Math.abs(vertical))return 1;
        if(!fullscreen)return vertical<0?6:7;
        return x<width/2f?2:3;
    }
    static boolean minimize(float dx,float dy,float threshold){
        return dy>=threshold&&dy>Math.abs(dx);
    }
    static boolean dismissMini(float dx,float dy,float threshold){return (dy>=threshold&&dy>Math.abs(dx))||(Math.abs(dx)>=threshold&&Math.abs(dx)>Math.abs(dy));}
    private GesturePolicy(){}
}
