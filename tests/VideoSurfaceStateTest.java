package io.nmd29.wvttsbridge.playback;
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
        // Inline player and mini use one fixed buffer, irrespective of view geometry.
        VideoSurfaceState.Size buffer=VideoSurfaceState.inlineBuffer(1080,1800,false);
        check(buffer.width==1080&&buffer.height==607);
        check(state.resize(recreated,buffer.width,buffer.height));
        VideoSurfaceState.Size mini=VideoSurfaceState.fit(480,270,buffer.width,buffer.height);
        check(mini.width==480&&mini.height==269);
        check(!state.resize(recreated,buffer.width,buffer.height));
        check(state.snapshot().generation==recreated&&state.snapshot().surface==b);
        VideoSurfaceState.Size portrait=VideoSurfaceState.inlineBuffer(1080,1600,true);
        check(portrait.width==900&&portrait.height==1600);
        VideoSurfaceState.Size compact=VideoSurfaceState.fit(1080,607,portrait.width,portrait.height);
        check(compact.width==341&&compact.height==607);
        VideoSurfaceState.Size portraitMini=VideoSurfaceState.fit(270,480,portrait.width,portrait.height);
        check(portraitMini.width==270&&portraitMini.height==480);
        check(VideoSurfaceState.fit(0,300,16,9).width==0);
        VideoSurfaceState.Size stable=VideoSurfaceState.presentationBuffer(1080,2400,false);
        VideoSurfaceState.Size rotated=VideoSurfaceState.presentationBuffer(2400,1080,false);
        check(stable.width==1920&&stable.height==1080&&stable.width==rotated.width&&stable.height==rotated.height);
        VideoSurfaceState.Size tall=VideoSurfaceState.presentationBuffer(1080,2400,true);
        check(tall.width==1080&&tall.height==1920);
        check(VideoSurfaceState.fit(1200,1080,stable.width,stable.height).width==1200);
        check(VideoSurfaceState.fit(480,270,stable.width,stable.height).height==270);
        System.out.println("PASS Surface generation, stale callbacks, stable buffer and aspect-fit geometry");
    }
}

