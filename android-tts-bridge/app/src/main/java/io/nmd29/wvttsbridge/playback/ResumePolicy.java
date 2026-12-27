package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.history_storage.WatchEntry;

/** Applied only to ordinary opens after the resolver identifies the actual episode/part. */
public final class ResumePolicy {
    public static double position(WatchEntry e,VideoId id,String aid,String cid,double duration){
        if(id==null||e==null||!id.matches(e.videoId,aid))return 0;
        if(!cid.isEmpty()&&!e.cid.isEmpty()&&!cid.equals(e.cid))return 0;
        if(e.duration>0&&e.position>=e.duration-.1)return 0;
        return e.position>0&&e.position<duration-.1?e.position:0;
    }
}
