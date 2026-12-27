package io.nmd29.wvttsbridge.infrastructure;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
public final class SessionTraceTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        List<String> logs=new ArrayList<>();
        AtomicLong clock=new AtomicLong(100), cpu=new AtomicLong(20);
        SessionTrace off=new SessionTrace(false,clock::get,cpu::get,logs::add);
        off.inc(SessionTrace.Count.VIDEO_LOAD);off.ready();off.finish("closed");check(logs.isEmpty());
        SessionTrace on=new SessionTrace(true,clock::get,cpu::get,logs::add);
        on.inc(SessionTrace.Count.PLAYURL);on.inc(SessionTrace.Count.VIDEO_LOAD);
        clock.set(150);on.resolved();clock.set(200);on.handoff();clock.set(400);on.ready();on.ready();
        check(logs.stream().filter(s->s.contains(" · ready · ")).count()==1);
        check(logs.stream().anyMatch(s->s.contains("playurl=1")));
        on.closePart(true);check(logs.stream().noneMatch(s->s.contains(" · closed · ")));
        on.inc(SessionTrace.Count.HISTORY_SAVE);clock.set(500);cpu.set(45);on.closePart(false);
        check(logs.stream().filter(s->s.contains(" · closed · ")).count()==1);
        check(logs.stream().anyMatch(s->s.contains("elapsed=400ms processCPU=25ms")));
        check(logs.stream().anyMatch(s->s.contains("History · open/save=0/1")));
        int size=logs.size();on.finish("closed");on.inc(SessionTrace.Count.VIDEO_LOAD);on.closePart(true);check(logs.size()==size);
    }
}
