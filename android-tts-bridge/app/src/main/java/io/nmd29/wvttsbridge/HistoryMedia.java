package io.nmd29.wvttsbridge;

/** Live, read-only history metadata; no transport or player implementation. */
interface HistoryMedia {
    String id();
    VideoId videoId();
    boolean isX();
    boolean isWeb();
    String title();
    double duration();
    String cover();
    String aid();
    String cid();
    String bvid();
    String historyScope();
    SessionTrace historyTrace();
}
