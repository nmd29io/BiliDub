package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.infrastructure.SessionTrace;
import io.nmd29.wvttsbridge.playback.VideoId;

/** Live, read-only history metadata; no transport or player implementation. */
public interface HistoryMedia {
    String id();
    VideoId videoId();
    boolean isX();
    boolean isWeb();
    String title();
    double duration();
    default boolean preview(){return false;}
    String cover();
    String aid();
    String cid();
    String bvid();
    default long published(){return 0;}
    default long views(){return -1;}
    default String author(){return "";}
    String historyScope();
    SessionTrace historyTrace();
}
