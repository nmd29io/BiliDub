package io.nmd29.wvttsbridge.player_ui;

/** Gesture geometry and seek bounds, independent of the Android UI. */
public final class PageSwipePolicy {
    public static int axis(float dx,float dy,float slop){
        float x=Math.abs(dx),y=Math.abs(dy);
        if(x>slop&&x>y*1.35f)return 1;
        if(y>slop&&y>=x)return -1;
        return 0;
    }
    public static int direction(float dx){return dx<0?1:dx>0?-1:0;}
    public static float clamp(float dx,int width){return Math.max(-width,Math.min(width,dx));}
    public static boolean commit(float dx,int width,float velocity,float minVelocity,float slop){
        if(width<=0||Math.abs(dx)<slop)return false;
        if(Math.abs(velocity)>=minVelocity)return dx*velocity>0;
        return Math.abs(dx)>=width*.30f;
    }
}
