package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.catalog.SeriesInfo;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
/** Read-only metadata; no signed transport URLs. */
public interface PlayerMediaView extends TitleRef {
    default boolean asrSelected(){return false;}
    default String subtitleChoice(){return "";}
    default String subtitleTrack(){return "";}
    default boolean subtitleSwitching(){return false;}
    default boolean asrSelectionPending(){return false;}
    String id();
    String route();
    String title();
    String displayTitle();
    VideoId videoId();
    boolean isX();
    boolean isWeb();
    String description();
    String author();
    String authorAvatar();
    String cover();
    String cid();
    String aid();
    String bvid();
    long views();
    long published();
    boolean portraitVideo();
    SeriesInfo series();
    double duration();
    default boolean exclusive(){return false;}
    default boolean preview(){return false;}
    default double fullDuration(){return duration();}
    boolean hasSubtitles();
    /** Original catalogue status: 0 unknown, 1 present, 2 confirmed absent. */
    default int originalSubtitleState(){return 0;}
    boolean subtitlePending();
    default boolean asrProcessing(){return false;}
    default double[] asrWindow(){return new double[0];}
    boolean asrRetryable();
    String authorId();String postId();String relatedId();String fullText();long likes();long replies();long reposts();boolean canRetryAsr();String subtitleLabel();
}
