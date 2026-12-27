package io.nmd29.wvttsbridge.infrastructure;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Opt-in, bounded per-session aggregates. No URLs, text, account data or per-frame logs. */
public final class SessionTrace {
    public static final String PREF="deepDiagnostics";
    public enum Count { PLAYURL, OTHER_HTTP, STREAM_HIT, STREAM_WRITE, SUB_START, SUB_END, SUB_CANCEL,
        MPV_INIT, MPV_CLOSE, VIDEO_LOAD, AUDIO_ADD, FALLBACK, REFRESH, QUALITY, SEEK,
        SURFACE_CREATE, SURFACE_ATTACH, SURFACE_DESTROY, SURFACE_DETACH, OUTPUT_RECOVERY,
        CUE_RENDER, CUE_CANCEL, MEMORY_HIT, TRANSLATE_REQUEST, TRANSLATE_HIT, TRANSLATE_WRITE,
        TTS_SYNTH, TTS_HIT, TTS_WRITE, HISTORY_OPEN, HISTORY_SAVE }
    private static final AtomicInteger NEXT=new AtomicInteger();
    public static final SessionTrace OFF=new SessionTrace(false,()->0L,()->0L,s->{});
    private final boolean enabled;
    private final LongSupplier clock,cpu;
    private final Consumer<String> output;
    private final int id;
    private final long start,startCpu;
    private final long[] counts;
    private long resolved=-1,handoff=-1,ready=-1,workerCount,workerTotal,workerMax,queueMax;
    private boolean ended,failed,mpvDone,serviceDone;
    public SessionTrace(boolean enabled,LongSupplier clock,LongSupplier cpu,Consumer<String> output){
        this.enabled=enabled;this.clock=clock;this.cpu=cpu;this.output=output;
        id=enabled?NEXT.incrementAndGet():0;start=enabled?clock.getAsLong():0;startCpu=enabled?cpu.getAsLong():0;
        counts=enabled?new long[Count.values().length]:null;
        if(enabled)line("start");
    }
    public boolean enabled(){return enabled;}
    public void inc(Count key){if(enabled)synchronized(this){if(!ended)counts[key.ordinal()]++;}}
    public void worker(long elapsed){if(enabled)synchronized(this){if(!ended){workerCount++;workerTotal+=elapsed;workerMax=Math.max(workerMax,elapsed);}}}
    public void queue(long elapsed){if(enabled)synchronized(this){if(!ended)queueMax=Math.max(queueMax,elapsed);}}
    public void resolved(){if(enabled)synchronized(this){if(resolved<0)resolved=elapsed();}}
    public void handoff(){if(enabled)synchronized(this){if(handoff<0)handoff=elapsed();}}
    public void ready(){if(enabled)synchronized(this){if(!ended&&ready<0){ready=elapsed();report("ready");}}}
    public void failed(){if(enabled)synchronized(this){if(!ended&&!failed){failed=true;report("error");}}}
    public void finish(String state){if(enabled)synchronized(this){if(!ended){ended=true;report(state);}}}
    public void closePart(boolean mpv){if(enabled)synchronized(this){if(mpv)mpvDone=true;else serviceDone=true;if(mpvDone&&serviceDone)finish("closed");}}
    private long elapsed(){return Math.max(0,clock.getAsLong()-start);}
    private long n(Count c){return counts[c.ordinal()];}
    private void line(String s){output.accept("Trace #"+id+" · "+s);}
    private void report(String state){
        Runtime rt=Runtime.getRuntime();long heap=(rt.totalMemory()-rt.freeMemory())/1048576L;
        line(state+" · resolve="+resolved+"ms handoff="+handoff+"ms ready="+ready+"ms elapsed="+elapsed()+"ms processCPU="+Math.max(0,cpu.getAsLong()-startCpu)+"ms javaHeap="+heap+"MiB");
        line("HTTP · playurl="+n(Count.PLAYURL)+" other="+n(Count.OTHER_HTTP)+" streamHit="+n(Count.STREAM_HIT)+" store="+n(Count.STREAM_WRITE)+" refresh="+n(Count.REFRESH)+" subStart/Done/Cancel="+n(Count.SUB_START)+"/"+n(Count.SUB_END)+"/"+n(Count.SUB_CANCEL));
        line("MPV · init/close="+n(Count.MPV_INIT)+"/"+n(Count.MPV_CLOSE)+" loadfile="+n(Count.VIDEO_LOAD)+" audio-add="+n(Count.AUDIO_ADD)+" fallback="+n(Count.FALLBACK)+" quality="+n(Count.QUALITY)+" seek="+n(Count.SEEK)+" outputRecovery="+n(Count.OUTPUT_RECOVERY));
        line("Surface · create/attach/detach/destroy="+n(Count.SURFACE_CREATE)+"/"+n(Count.SURFACE_ATTACH)+"/"+n(Count.SURFACE_DETACH)+"/"+n(Count.SURFACE_DESTROY)+" · worker n="+workerCount+" total="+workerTotal+"ms max="+workerMax+"ms queueMax="+queueMax+"ms");
        line("Speech · cue="+n(Count.CUE_RENDER)+" cancel="+n(Count.CUE_CANCEL)+" RAMhit="+n(Count.MEMORY_HIT)+" translateBatch/hit/writeCall="+n(Count.TRANSLATE_REQUEST)+"/"+n(Count.TRANSLATE_HIT)+"/"+n(Count.TRANSLATE_WRITE)+" TTS synth/hit/write="+n(Count.TTS_SYNTH)+"/"+n(Count.TTS_HIT)+"/"+n(Count.TTS_WRITE));
        line("History · open/save="+n(Count.HISTORY_OPEN)+"/"+n(Count.HISTORY_SAVE));
        if(n(Count.SUB_START)>n(Count.SUB_END))line("Kiểm tra · subtitle worker chưa báo kết thúc tại mốc này");
        if(n(Count.VIDEO_LOAD)>1+n(Count.FALLBACK)+n(Count.QUALITY)||n(Count.MPV_INIT)>1)line("Kiểm tra · có thể mở luồng/runtime lặp; đối chiếu lần đổi chất lượng và phục hồi");
    }
}
