package io.nmd29.wvttsbridge.catalog;

/** Shared validation and classification; delegates to existing source URL policies. */
public final class VideoLink {
    public static boolean isX(String raw){return XSource.identity(raw)!=null;}
    public static boolean platform(String raw){if(isX(raw))return true;try{BiliSource.shareUrl(raw);return true;}catch(Exception e){return false;}}
    public static String webPage(String raw){return WebStreamResolver.clean(raw);}
    public static void validate(String raw)throws Exception{
        if(!platform(raw)&&webPage(raw).isEmpty())throw new java.io.IOException("Chỉ hỗ trợ link Bilibili, X hoặc web HTTPS công khai");
    }
    public static boolean needsWebSelection(String raw){return !platform(raw)&&WebStreamResolver.prepared(raw)==null;}
}
