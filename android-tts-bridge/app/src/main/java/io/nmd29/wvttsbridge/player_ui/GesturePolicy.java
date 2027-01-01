package io.nmd29.wvttsbridge.player_ui;

/** Gesture geometry and seek bounds, independent of the Android UI. */
public final class GesturePolicy {
    public static final double HOLD_SPEED=2.0;
    static int doubleTapSeconds(float x,int width){
        float fraction=x/Math.max(1,width);
        return fraction<0.4f?-10:fraction>0.6f?10:0;
    }
    public static double seekTarget(double position,int delta,double duration){
        return Math.max(0,Math.min(duration,position+delta));
    }
    // 6: portrait minimize, 8: enter fullscreen, 9: leave fullscreen.
    static int playerSwipe(float dx,float dy,float slop,boolean fullscreen){
        return playerSwipe(dx,dy,slop,fullscreen,false);
    }
    static int playerSwipe(float dx,float dy,float slop,boolean fullscreen,boolean portraitFullscreen){
        if(Math.abs(dy)<=slop||Math.abs(dy)<=Math.abs(dx)*1.35f)return 0;
        if(fullscreen)return dy>0||portraitFullscreen?9:0;
        return dy>0?6:8;
    }
    /** Lock the viewport direction once: both fullscreen swipes shrink, and reversing restores height. */
    static float portraitVideoDragSign(boolean fromFull,float dy){return fromFull&&dy<0?1f:-1f;}
    /** Up collapses the portrait video; down expands only from the top of the content. */
    static int portraitContentResize(float dx,float dy,float threshold,boolean atTop){
        if(Math.abs(dy)<=threshold||Math.abs(dy)<=Math.abs(dx)*1.35f)return 0;
        return dy<0?1:atTop?-1:0;
    }
    /** Project a short release trajectory, without letting a quick flick cross multiple presentation states. */
    static boolean portraitFullscreenCommit(boolean fromFull,int start,int current,float velocity,int threshold){
        float delta=current-start;
        float projected=delta+Math.max(-threshold*2f,Math.min(threshold*2f,velocity*.12f));
        return fromFull?projected>-threshold:projected>=threshold;
    }
    static int draggedHeight(int start,float dy,int compact,int expanded){
        return Math.max(compact,Math.min(expanded,Math.round(start+dy)));
    }
    static boolean settleCompact(boolean initial,int start,int current,int threshold){
        return Math.abs(current-start)<threshold?initial:current<start;
    }
    static int portraitHeight(int width,int height,int minVideo,int reserved,boolean compact){
        return Math.min(compact?width*9/16:width*16/9,Math.max(minVideo,height-reserved));
    }
    /** Same settled height for drag, spring and ordinary layout, including split portrait fullscreen. */
    static int portraitViewportHeight(int width,int height,int minVideo,int reserved,int panelMin,boolean compact,boolean splitFullscreen){
        if(splitFullscreen&&!compact)return Math.max(1,height-Math.min(height*2/3,Math.max(panelMin,height/2)));
        return portraitHeight(width,height,minVideo,reserved,compact);
    }
    /** Keep the retained tab's top at the transformed video's bottom. */
    static float tabOffset(float videoTop,float videoHeight,float tabTop){return videoTop+videoHeight-tabTop;}
    static float seekSensitivity(float lift,float threshold){return lift>threshold*3?.10f:lift>threshold?.25f:1f;}
    public static boolean minimize(float dx,float dy,float threshold){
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
    static int sidePaneAxis(float dx,float dy,float slop,boolean open){
        if(Math.max(Math.abs(dx),Math.abs(dy))<=slop)return 0;
        if(Math.abs(dx)<=Math.abs(dy)*1.35f)return -1;
        return (open?dx>slop:dx<-slop)?1:-1;
    }
    static int sidePaneOffset(boolean open,float dx,int width){
        return Math.max(0,Math.min(width,Math.round((open?0:width)+dx)));
    }
    static boolean sidePaneCommit(boolean open,int offset,int width){
        return open?offset<width*.30f:offset<=width*.70f;
    }
    /** Softly approach a bounded overshoot outside the legal drag region, with unit slope at the edge. */
    static float elastic(float value,float min,float max,float limit){
        if(!Float.isFinite(value))return min;
        if(limit<=0)return Math.max(min,Math.min(max,value));
        if(value<min){double d=(double)min-value;return (float)(min-limit*d/(d+limit));}
        if(value>max){double d=(double)value-max;return (float)(max+limit*d/(d+limit));}
        return value;
    }
    static float unit(float t){return Math.max(0,Math.min(1,t));}
    static float lerp(float from,float to,float t){return from+(to-from)*t;}
    /** Map the released px/s onto a scalar start/end path, bounded for tiny remaining distances. */
    static float springVelocity(float vx,float vy,float dx,float dy){
        double length=(double)dx*dx+(double)dy*dy;
        if(length<1||!Double.isFinite(length))return 0;
        double v=(vx*(double)dx+vy*(double)dy)/length;
        return Double.isFinite(v)?(float)Math.max(-8,Math.min(8,v)):0;
    }
    private GesturePolicy(){}
}


/** Pixel-space gesture decisions, independent of Android views. */
