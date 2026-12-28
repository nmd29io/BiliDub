package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.subtitle_asr.TrackInfo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONArray;

/** Stable per-track identity and bounded, read-only context snapshot. */
public final class CueContext {
    public final String track,title,previous,following,existing,group;public final String[] keys;
    public final SessionTrace trace;
    public final String mediaRoute,mediaCid;public final boolean asr;
    public final int index;public final boolean force;final double[] durations;
    public CueContext(String track,String title,int index,String previous,String following,boolean force){
        this(track,title,index,previous,following,force,null);
    }
    public CueContext(String track,String title,int index,String previous,String following,boolean force,String existing){
        this(track,title,index,previous,following,force,existing,new double[0]);
    }
    public CueContext(String track,String title,int index,String previous,String following,boolean force,String existing,double[] durations){
        this(track,title,index,previous,following,force,existing,durations,"",new String[0]);
    }
    public CueContext(String track,String title,int index,String previous,String following,boolean force,String existing,double[] durations,String group,String[] keys){
        this(track,title,index,previous,following,force,existing,durations,group,keys,SessionTrace.OFF);
    }
    private CueContext(String track,String title,int index,String previous,String following,boolean force,String existing,double[] durations,String group,String[] keys,SessionTrace trace){
        this(track,title,index,previous,following,force,existing,durations,group,keys,trace,"","",false);
    }
    private CueContext(String track,String title,int index,String previous,String following,boolean force,String existing,double[] durations,String group,String[] keys,SessionTrace trace,String mediaRoute,String mediaCid,boolean asr){
        this.mediaRoute=mediaRoute;this.mediaCid=mediaCid;this.asr=asr;this.trace=trace;this.track=track;this.title=title;this.index=index;this.previous=previous;this.following=following;this.force=force;this.existing=existing;this.durations=durations.clone();this.group=group;this.keys=keys.clone();
    }
    public String timing(int count){
        StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(count,durations.length);i++)b.append(String.format(java.util.Locale.ROOT,"[%d] %.1fs; ",i,durations[i]));
        return b.toString();
    }
    public static String hash(String... parts){
        try{MessageDigest d=MessageDigest.getInstance("SHA-256");for(String p:parts)feed(d,p);return hex(d.digest());}catch(Exception e){throw new IllegalStateException(e);}
    }
    public static String track(String route,String lang,TrackInfo info,String[] lines,double[] starts,double[] ends){
        try{MessageDigest d=MessageDigest.getInstance("SHA-256");feed(d,"track-v1");feed(d,route);feed(d,lang);if(info!=null){feed(d,info.cid);feed(d,info.track);feed(d,info.title);}
            for(int i=0;i<lines.length;i++){feed(d,Double.toString(starts[i]));feed(d,Double.toString(ends[i]));feed(d,lines[i]);}return hex(d.digest());
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    /** Stable video/part scope, deliberately independent of mutable title and track revision. */
    public static String group(String route,String lang,TrackInfo info){
        return info==null?hash("cue-group-v1",route,lang):hash("cue-group-v1",info.bvid,info.cid,lang);
    }
    /** Keep repeated text at different positions separate. Quantization tolerates small rounding changes. */
    private static final java.util.regex.Pattern SPACES=java.util.regex.Pattern.compile("\\s+");
    public static String[] keys(String[] lines,double[] starts){
        String[] result=new String[lines.length];
        for(int i=0;i<result.length;i++)result[i]=hash("cue-key-v1",Long.toString(Math.round(starts[i]*5)),SPACES.matcher(lines[i]).replaceAll(" ").trim());
        return result;
    }
    public CueContext withKeys(String group,String[] all,int count){
        return new CueContext(track,title,index,previous,following,force,existing,durations,group,java.util.Arrays.copyOfRange(all,index,index+count));
    }
    CueContext withTrace(SessionTrace value){return value==SessionTrace.OFF?this:new CueContext(track,title,index,previous,following,force,existing,durations,group,keys,value);}
    CueContext withMedia(String route,String cid,boolean recognized){return new CueContext(track,title,index,previous,following,force,existing,durations,group,keys,trace,route,cid,recognized);}
    public CueContext withFollowing(String newFollowing){
        return new CueContext(track,title,index,previous,newFollowing,force,existing,durations,group,keys,trace,mediaRoute,mediaCid,asr);
    }
    private static void feed(MessageDigest d,String s){byte[] b=s.getBytes(StandardCharsets.UTF_8);int n=b.length;d.update(new byte[]{(byte)(n>>>24),(byte)(n>>>16),(byte)(n>>>8),(byte)n});d.update(b);}
    private static String hex(byte[] b){char[] out=new char[b.length*2];String digits="0123456789abcdef";for(int i=0;i<b.length;i++){int x=b[i]&255;out[2*i]=digits.charAt(x>>>4);out[2*i+1]=digits.charAt(x&15);}return new String(out);}
    public static String bounded(String s,int max){return s.length()<=max?s:s.substring(0,max);}
    public static CueContext from(String track,String title,int at,int count,String[] lines,String[] translated,boolean force){return from(track,title,at,count,lines,translated,force,null,null);}
    public static CueContext from(String track,String title,int at,int count,String[] lines,String[] translated,boolean force,double[] starts,double[] ends){
        StringBuilder before=new StringBuilder(),after=new StringBuilder();
        for(int j=Math.max(0,at-5);j<at;j++){before.append(bounded(lines[j],300));if(translated[j]!=null)before.append(" → ").append(bounded(translated[j],300));before.append('\n');}
        for(int j=at+count;j<Math.min(lines.length,at+count+4);j++)after.append(bounded(lines[j],300)).append('\n');
        double[] timing=starts==null?new double[0]:new double[count];for(int i=0;i<timing.length;i++)timing[i]=ends[at+i]-starts[at+i];
        return new CueContext(track,title,at,bounded(before.toString(),2000),bounded(after.toString(),1200),force,translated[at],timing);
    }
}
