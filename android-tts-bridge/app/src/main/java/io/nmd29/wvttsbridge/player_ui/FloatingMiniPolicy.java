package io.nmd29.wvttsbridge.player_ui;

/** Gesture geometry and seek bounds, independent of the Android UI. */
final class FloatingMiniPolicy {
    static int scaledWidth(int base,float scale,int width,int height,boolean portrait){
        int limit=portrait?Math.min(height,width*16/9):Math.min(width,height*16/9);
        return Math.max(1,Math.min(limit,Math.round(base*clamp(scale,.75f,2f))));
    }
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(Math.max(min,max),x));}
    static boolean right(float left,float width,float screen){return left+width/2>=screen/2;}
    private static float projected(float position,float velocity,float travel){
        return position+(Float.isFinite(velocity)?clamp(velocity*.18f,-Math.max(0,travel),Math.max(0,travel)):0);
    }
    static boolean flingRight(float left,float width,float screen,float vx){
        return right(projected(left,vx,screen),width,screen);
    }
    // Projection selects the next on-screen dock only; it never authorizes hiding or closing.
    static float flingFraction(float top,float travel,float vy){
        return fraction(projected(top,vy,travel),travel);
    }
    // Moving within the usable screen (including the bottom dock) never closes playback.
    // Only a downward release with the video's actual bottom at/beyond the window edge does.
    static boolean dismissDown(float dx,float dy,float top,float height,float screenHeight,float slop){
        return height>0&&screenHeight>0&&dy>slop&&dy>Math.abs(dx)&&top+height>=screenHeight;
    }
    static boolean hide(float left,float width,float screen){return left<-.35f*width||left+width>screen+.35f*width;}
    static float fraction(float y,float travel){return travel<=0?0:clamp(y/travel,0,1);}
}
