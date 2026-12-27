package io.nmd29.wvttsbridge.history_storage;
final class TitleLanguageTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        check(TitleRef.needsTranslation("中文 video",false),"old Bilibili Han policy");
        check(!TitleRef.needsTranslation("English",false),"old Bilibili Latin policy");
        for(String title:new String[]{"English title","中文","日本語の動画","한국어","Привет","Tiếng Việt"})
            check(TitleRef.supported(true,title,true),"API multilingual: "+title);
        check(!TitleRef.needsTranslation("... 123",true),"no letter, no request");
        check(TitleRef.supported(false,"中文",true),"STV Chinese");
        for(String title:new String[]{"English","日本語の動画","한국어"})
            check(!TitleRef.supported(false,title,true),"STV skips non-Chinese: "+title);
        System.out.println("PASS shared title language policy");
    }
}
