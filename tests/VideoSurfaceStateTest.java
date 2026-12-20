package io.nmd29.wvttsbridge;
final class VideoSurfaceStateTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        VideoSurfaceState<Object> state=new VideoSurfaceState<>();
        Object a=new Object(),b=new Object();
        long first=state.created(a);
        check(!state.snapshot().hasGeometry());
        check(state.resize(first,1920,1080));
        check(state.snapshot().hasGeometry());
        check(!state.resize(first,1920,1080));
        VideoSurfaceState.Snapshot<Object> old=state.snapshot();
        long next=state.created(b);
        check(state.snapshot().width==0&&state.snapshot().height==0&&!state.snapshot().hasGeometry());
        check(!state.resize(first,100,100)&&!state.destroyed(first));
        check(state.snapshot().surface==b&&state.resize(next,320,180));
        check(old.surface==a&&old.width==1920&&old.height==1080);
        check(state.destroyed(next)&&state.snapshot().surface==null&&!state.snapshot().hasGeometry());
        check(!state.destroyed(next)&&!state.resize(next,100,100));
        long recreated=state.created(b);
        check(recreated>next&&state.snapshot().width==0);
        System.out.println("PASS Surface generation, stale callback and immutable geometry");
    }
}

