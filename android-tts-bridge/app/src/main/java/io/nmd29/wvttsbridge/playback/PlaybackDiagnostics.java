package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.infrastructure.SessionTrace;

import android.os.SystemClock;
import is.xyz.mpv.MPV;

/** Observability only: does not change playback policy or expose stream URLs. */
final class PlaybackDiagnostics {
    private volatile SessionTrace trace=SessionTrace.OFF;
    void setTrace(SessionTrace value){trace=value;}
    private long next,nextMemory,lastAt,lastUiLog,lastWorkerLog,lastCommandLog,lastSyncLog,lastStallLog,stallSince;
    private double lastPosition;
    private boolean lastBuffer,lastSeeking;
    private Integer lastDrop,lastDecoder;
    void sample(MPV m,double position,double rate,boolean running,boolean intended,boolean buffering,boolean seeking){
        if(!trace.enabled())return;
        long now=SystemClock.elapsedRealtime();
        if(now>=nextMemory){nextMemory=now+30000;BridgeLog.captureMemory();}
        if(buffering!=lastBuffer){BridgeLog.add("Perf · cache "+(buffering?"waiting":"ready"));lastBuffer=buffering;}
        if(lastAt!=0&&intended&&!seeking&&!lastSeeking&&Math.abs(position-lastPosition)<.02){
            if(stallSince==0)stallSince=lastAt;
            if(now-stallSince>=750&&now-lastStallLog>=3000){lastStallLog=now;BridgeLog.add("Perf · clock stalled "+(now-stallSince)+" ms · cache="+buffering);}
        }else stallSince=0;
        lastAt=now;lastPosition=position;lastSeeking=seeking;
        if(now<next)return;
        next=now+5000;
        try{
            Integer dropped=m.getPropertyInt("frame-drop-count"),decoder=m.getPropertyInt("decoder-frame-drop-count");
            Double cache=m.getPropertyDouble("demuxer-cache-duration"),av=m.getPropertyDouble("avsync");
            String hw=m.getPropertyString("hwdec-current"),vid=m.getPropertyString("vid");
            Boolean vo=m.getPropertyBoolean("vo-configured");Integer width=m.getPropertyInt("video-out-params/w");
            Double fps=m.getPropertyDouble("estimated-vf-fps"),audio=m.getPropertyDouble("audio-pts");String codec=m.getPropertyString("video-format");
            BridgeLog.add("Perf · drop="+dropped+" delta="+delta(dropped,lastDrop)+" decoder="+decoder+" delta="+delta(decoder,lastDecoder)+" cache="+cache+"s av="+av+" hw="+hw+" vid="+vid+" vo="+vo+" videoWidth="+width+" codec="+codec+" vfFps="+fps+" audioPts="+audio+" run="+running+" seek="+seeking);
            lastDrop=dropped;lastDecoder=decoder;
        }catch(RuntimeException ignored){}
    }
    private static String delta(Integer now,Integer old){return now==null||old==null||now<old?"?":String.valueOf(now-old);}
    void mpvEvent(String event){if(trace.enabled())BridgeLog.add("Perf · MPV event "+event);}
    void timeline(String reason,double position){if(trace.enabled())BridgeLog.add("Perf · timeline reset "+reason+" · "+position);}
    void presentation(boolean visible){if(!trace.enabled())return;BridgeLog.add("Perf · presentation "+(visible?"visible":"background"));}
    void surfaceTransition(long delay){if(!trace.enabled())return;BridgeLog.add("Perf · Surface output transition "+delay+" ms");}
    void surface(String event,long generation){if(!trace.enabled())return;switch(event){case "created":trace.inc(SessionTrace.Count.SURFACE_CREATE);break;case "attached":trace.inc(SessionTrace.Count.SURFACE_ATTACH);break;case "detached":trace.inc(SessionTrace.Count.SURFACE_DETACH);break;case "destroyed":trace.inc(SessionTrace.Count.SURFACE_DESTROY);break;}BridgeLog.add("Perf · Surface "+event+" #"+generation);}
    void workerEnd(long delay){if(!trace.enabled())return;trace.worker(delay);long now=SystemClock.elapsedRealtime();if(delay>125&&now-lastWorkerLog>3000){lastWorkerLog=now;BridgeLog.add("Perf · MPV worker "+delay+" ms");}}
    void commandDelay(long delay){if(!trace.enabled())return;trace.queue(delay);long now=SystemClock.elapsedRealtime();if(delay>100&&now-lastCommandLog>3000){lastCommandLog=now;BridgeLog.add("Perf · MPV queue "+delay+" ms");}}
    void syncDelay(long delay,boolean speaking){if(!trace.enabled())return;long now=SystemClock.elapsedRealtime();if(delay>50&&now-lastSyncLog>3000){lastSyncLog=now;BridgeLog.add("Perf · TTS sync "+delay+" ms · speaking="+speaking);}}
    void uiDelay(long delay){if(!trace.enabled())return;long now=SystemClock.elapsedRealtime();if(delay>100&&now-lastUiLog>3000){lastUiLog=now;BridgeLog.add("Perf · UI queue "+delay+" ms");}}
}

