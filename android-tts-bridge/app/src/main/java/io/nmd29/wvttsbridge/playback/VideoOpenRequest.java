package io.nmd29.wvttsbridge.playback;

/** Explicit use case: selecting current media must not be interpreted as seek-to-zero. */
public final class VideoOpenRequest {
    public enum Action { OPEN, RESUME, RESTART }
    public final String raw;public final Action action;public final double at;
    private VideoOpenRequest(String raw,Action action,double at){this.raw=raw;this.action=action;this.at=Double.isFinite(at)?Math.max(0,at):0;}
    public static VideoOpenRequest open(String raw){return new VideoOpenRequest(raw,Action.OPEN,0);}
    public static VideoOpenRequest resume(String raw,double at){return new VideoOpenRequest(raw,Action.RESUME,at);}
    public static VideoOpenRequest restart(String raw){return new VideoOpenRequest(raw,Action.RESTART,0);}
    public boolean same(VideoId current,String aid){return current!=null&&(current.isWeb()?current.url().equals(raw):current.matches(VideoId.parse(raw),aid));}
    public boolean seekCurrent(){return action==Action.RESTART;}
}
