package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.history_storage.TitleRef;
/** Shared list projection for platform video results; URLs have already been validated. */
public interface VideoListItem extends TitleRef {
    String key();
    String title();
    String detail();
    String url();
    String cover();
    default String timelineCid(){return "";}
    default String durationLabel(){return "";}
    default long viewCount(){return -1;}
    default long publishedAt(){return 0;}
    default boolean webCover(){return false;}
    default String authorKey(){return "";}
    default String authorName(){return "";}
    default String originalAuthor(){return authorName();}
    default String authorAvatar(){return "";}
    default String handle(){return "";}
}
