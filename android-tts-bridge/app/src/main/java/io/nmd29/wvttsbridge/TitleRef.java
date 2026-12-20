package io.nmd29.wvttsbridge;

/** Small shared metadata contract; UI lists and playback do not depend on each other. */
interface TitleRef {
    String titleId();
    String originalTitle();
    static String normalize(String input){
        return BiliFeed.clean(input==null?"":input).replaceAll("\\s+"," ").trim();
    }
}
