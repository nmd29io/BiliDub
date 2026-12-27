package io.nmd29.wvttsbridge;
/** Shared list projection for platform video results; URLs have already been validated. */
interface VideoListItem extends TitleRef {
    String key();
    String title();
    String detail();
    String url();
    String cover();
    default boolean webCover(){return false;}
    default String handle(){return "";}
}
