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
        return playerSwipe(dx,dy,slop,fullscreen,false);
    }
    static int playerSwipe(float dx,float dy,float slop,boolean fullscreen,boolean minimizePortraitFullscreen){
        if(Math.abs(dy)<=slop||Math.abs(dy)<=Math.abs(dx)*1.35f)return 0;
        if(fullscreen)return dy>0?(minimizePortraitFullscreen?6:9):0;
        return dy>0?6:8;
    }
    /** Up collapses the portrait video; down expands only from the top of the content. */
    static int portraitContentResize(float dx,float dy,float threshold,boolean atTop){
        if(Math.abs(dy)<=threshold||Math.abs(dy)<=Math.abs(dx)*1.35f)return 0;
        return dy<0?1:atTop?-1:0;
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
    /** Keep the retained tab's top at the transformed video's bottom. */
    static float tabOffset(float videoTop,float videoHeight,float tabTop){return videoTop+videoHeight-tabTop;}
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
    private boolean active,moved;
    private float lastX,startY,progress,slop;
    private int width,max,initial;
    boolean active(){return active;}
    int begin(float x,float y,int initial,int width,int max,float slop){
        this.width=Math.max(1,width);this.max=Math.max(1,max);this.slop=Math.max(0,slop);
        active=true;moved=false;lastX=x;startY=y;
        this.initial=Math.round(clamp(initial));progress=this.initial;
        return this.initial;
    }
    int move(float x,float y,float threshold){
        if(active){
            if(!moved&&Math.abs(x-lastX)<slop)return Math.round(progress);
            moved=true;
            progress=clamp(progress+(x-lastX)*max/width*GesturePolicy.seekSensitivity(startY-y,threshold));lastX=x;
        }
        return Math.round(progress);
    }
    Integer finish(float x,float y,float threshold){
        if(!active)return null;
        int result=move(x,y,threshold);active=false;
        return result==initial?null:result;
    }
    void cancel(){active=false;}
    private float clamp(float value){return Math.max(0,Math.min(max,value));}
}

/** Floating mini-player placement, independent of views. */
final class FloatingMiniPolicy {
    static int scaledWidth(int base,float scale,int width,int height,boolean portrait){
        int limit=portrait?Math.min(height,width*16/9):Math.min(width,height*16/9);
        return Math.max(1,Math.min(limit,Math.round(base*clamp(scale,.75f,2f))));
    }
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(Math.max(min,max),x));}
    static boolean right(float left,float width,float screen){return left+width/2>=screen/2;}
    static boolean flingRight(float left,float width,float screen,float vx){
        return right(left+clamp(vx*.18f,-screen,screen),width,screen);
    }
    // Moving within the usable screen (including the bottom dock) never closes playback.
    // Only a downward release with the video's actual bottom at/beyond the window edge does.
    static boolean dismissDown(float dx,float dy,float top,float height,float screenHeight,float slop){
        return height>0&&screenHeight>0&&dy>slop&&dy>Math.abs(dx)&&top+height>=screenHeight;
    }
    static boolean hide(float left,float width,float screen){return left<-.35f*width||left+width>screen+.35f*width;}
    static float fraction(float y,float travel){return travel<=0?0:clamp(y/travel,0,1);}
}
