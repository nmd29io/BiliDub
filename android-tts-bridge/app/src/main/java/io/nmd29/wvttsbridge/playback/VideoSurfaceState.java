package io.nmd29.wvttsbridge.playback;

/** A generation binds geometry to exactly one Surface lifecycle. */
public final class VideoSurfaceState<T> {
    /** Aspect-fit dimensions for an independent buffer and its onscreen viewport. */
    public static final class Size {
        public final int width,height;
        public Size(int w,int h){width=w;height=h;}
    }
    public static Size fit(int width,int height,int ratioWidth,int ratioHeight){
        if(width<=0||height<=0||ratioWidth<=0||ratioHeight<=0)return new Size(0,0);
        if((long)width*ratioHeight>(long)height*ratioWidth)
            return new Size(Math.max(1,(int)((long)height*ratioWidth/ratioHeight)),height);
        return new Size(width,Math.max(1,(int)((long)width*ratioHeight/ratioWidth)));
    }
    public static Size inlineBuffer(int windowWidth,int availableHeight,boolean portrait){
        return fit(windowWidth,availableHeight,portrait?9:16,portrait?16:9);
    }
    public static Size presentationBuffer(int displayWidth,int displayHeight,boolean portrait){
        int shortEdge=Math.min(displayWidth,displayHeight),longEdge=Math.max(displayWidth,displayHeight);
        return fit(portrait?shortEdge:longEdge,portrait?longEdge:shortEdge,portrait?9:16,portrait?16:9);
    }
    public static final class Snapshot<T> {
        public final T surface; public final long generation; public final int width,height;
        public Snapshot(T s,long g,int w,int h){surface=s;generation=g;width=w;height=h;}
        boolean hasGeometry(){return surface!=null&&width>0&&height>0;}
    }
    private volatile Snapshot<T> current=new Snapshot<>(null,0,0,0);
    public Snapshot<T> snapshot(){return current;}
    public synchronized long created(T surface){
        current=new Snapshot<>(surface,current.generation+1,0,0);
        return current.generation;
    }
    synchronized boolean resize(long generation,int width,int height){
        Snapshot<T> s=current;
        if(s.surface==null||s.generation!=generation||width<=0||height<=0||(s.width==width&&s.height==height))return false;
        current=new Snapshot<>(s.surface,s.generation,width,height);return true;
    }
    synchronized boolean destroyed(long generation){
        if(current.generation!=generation||current.surface==null)return false;
        current=new Snapshot<>(null,generation+1,0,0);return true;
    }
}

