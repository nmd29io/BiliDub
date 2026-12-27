package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.history_storage.TitleRef;
/** Shared list projection for platform video results; URLs have already been validated. */
public interface VideoListItem extends TitleRef {
    String key();
    String title();
    String detail();
    String url();
    String cover();
    default boolean webCover(){return false;}
    default String handle(){return "";}
}
