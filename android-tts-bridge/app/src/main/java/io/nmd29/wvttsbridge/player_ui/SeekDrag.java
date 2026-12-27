package io.nmd29.wvttsbridge.player_ui;

/** Gesture geometry and seek bounds, independent of the Android UI. */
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
