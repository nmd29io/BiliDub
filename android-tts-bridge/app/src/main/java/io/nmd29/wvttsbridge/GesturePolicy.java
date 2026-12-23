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
    // 6: portrait minimize, 8: enter fullscreen, 9: leave fullscreen.
    static int playerSwipe(float dx,float dy,float slop,boolean fullscreen){
        if(Math.abs(dy)<=slop||Math.abs(dy)<=Math.abs(dx)*1.35f)return 0;
        if(fullscreen)return dy>0?9:0;
        return dy>0?6:8;
    }
    static float seekSensitivity(float lift,float threshold){return lift>threshold*3?.10f:lift>threshold?.25f:1f;}
    static boolean minimize(float dx,float dy,float threshold){
        return dy>=threshold&&dy>Math.abs(dx);
    }
    static float fullscreenProgress(int direction,float dy,float travel){
        return Math.max(0,Math.min(1,(direction==8?-dy:dy)/Math.max(1,travel)));
    }
    static boolean commitFullscreen(int direction,float dy,float threshold){return (direction==8&&dy<-threshold)||(direction==9&&dy>threshold);}
    static int miniDismissAxis(float dx,float dy,float slop){
        if(Math.abs(dx)>slop&&Math.abs(dx)>Math.abs(dy))return 1;
        if(dy>slop&&dy>Math.abs(dx))return 2;
        return 0;
    }
    static boolean dismissMini(float dx,float dy,float threshold){return (dy>=threshold&&dy>Math.abs(dx))||(Math.abs(dx)>=threshold&&Math.abs(dx)>Math.abs(dy));}
    private GesturePolicy(){}
}


/** Pixel-space gesture decisions, independent of Android views. */
final class PageSwipePolicy {
    static int axis(float dx,float dy,float slop){
        float x=Math.abs(dx),y=Math.abs(dy);
        if(x>slop&&x>y*1.35f)return 1;
        if(y>slop&&y>=x)return -1;
        return 0;
    }
    static int direction(float dx){return dx<0?1:dx>0?-1:0;}
    static float clamp(float dx,int width){return Math.max(-width,Math.min(width,dx));}
    static boolean commit(float dx,int width,float velocity,float minVelocity,float slop){
        if(width<=0||Math.abs(dx)<slop)return false;
        if(Math.abs(velocity)>=minVelocity)return dx*velocity>0;
        return Math.abs(dx)>=width*.30f;
    }
}


/** One pointer-owned seek preview. Only finish returns a target to commit. */
final class SeekDrag {
    private boolean active;
    private float lastX,startY,progress;
    private int width,max;
    boolean active(){return active;}
    int begin(float x,float y,int left,int width,int max){
        this.width=Math.max(1,width);this.max=Math.max(1,max);
        active=true;lastX=x;startY=y;
        progress=clamp((x-left)*this.max/this.width);
        return Math.round(progress);
    }
    int move(float x,float y,float threshold){
        if(active){progress=clamp(progress+(x-lastX)*max/width*GesturePolicy.seekSensitivity(startY-y,threshold));lastX=x;}
        return Math.round(progress);
    }
    Integer finish(float x,float y,float threshold){
        if(!active)return null;
        int result=move(x,y,threshold);active=false;return result;
    }
    void cancel(){active=false;}
    private float clamp(float value){return Math.max(0,Math.min(max,value));}
}
