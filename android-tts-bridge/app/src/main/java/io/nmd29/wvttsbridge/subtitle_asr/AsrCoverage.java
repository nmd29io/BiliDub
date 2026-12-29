package io.nmd29.wvttsbridge.subtitle_asr;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Duration coverage of completed cached windows, not watch position or cue count. */
public final class AsrCoverage {
    private AsrCoverage(){}
    public static boolean valid(double start,double end,double duration){
        return Double.isFinite(duration)&&duration>0&&Double.isFinite(start)&&Double.isFinite(end)&&start>=0&&end>start&&end<=duration+.001;
    }
    public static int percent(List<double[]> windows,double duration){
        if(!Double.isFinite(duration)||duration<=0)return -1;
        List<double[]> sorted=new ArrayList<>();
        for(double[] w:windows)if(w!=null&&w.length==2&&valid(w[0],w[1],duration))sorted.add(w);
        sorted.sort(Comparator.comparingDouble(w->w[0]));
        double covered=0,end=0;
        for(double[] w:sorted){double next=Math.min(duration,w[1]);covered+=Math.max(0,next-Math.max(end,w[0]));end=Math.max(end,next);}
        return covered>=duration-.001?100:Math.max(0,Math.min(99,(int)Math.floor(100*covered/duration)));
    }
}
