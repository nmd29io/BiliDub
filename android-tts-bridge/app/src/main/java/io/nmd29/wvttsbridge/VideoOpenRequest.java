package io.nmd29.wvttsbridge;

/** Explicit use case: selecting current media must not be interpreted as seek-to-zero. */
final class VideoOpenRequest {
    enum Action { OPEN, RESUME, RESTART }
    final String raw;final Action action;final double at;
    private VideoOpenRequest(String raw,Action action,double at){this.raw=raw;this.action=action;this.at=Double.isFinite(at)?Math.max(0,at):0;}
    static VideoOpenRequest open(String raw){return new VideoOpenRequest(raw,Action.OPEN,0);}
    static VideoOpenRequest resume(String raw,double at){return new VideoOpenRequest(raw,Action.RESUME,at);}
    static VideoOpenRequest restart(String raw){return new VideoOpenRequest(raw,Action.RESTART,0);}
    boolean same(VideoId current,String aid){return current!=null&&(current.isWeb()?current.url().equals(raw):current.matches(VideoId.parse(raw),aid));}
    boolean seekCurrent(){return action==Action.RESTART;}
}
