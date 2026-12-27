package io.nmd29.wvttsbridge.history_storage;

/** CDN image path transformation, after HTTPS host validation by BiliFeed. */
final class CoverPath {
    static String thumbnail(String path){
        if(path.contains("@")||!path.matches("(?i).*\\.(jpg|jpeg|png|webp)$"))return path;
        return path+"@480w_75q.webp";
    }
    private CoverPath(){}
}
