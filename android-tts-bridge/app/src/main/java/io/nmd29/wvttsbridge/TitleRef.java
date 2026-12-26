package io.nmd29.wvttsbridge;

/** Small shared metadata contract; UI lists and playback do not depend on each other. */
interface TitleRef {
    String titleId();
    String originalTitle();
    default boolean multilingual(){return false;}
    static boolean hasHan(String text){return text.codePoints().anyMatch(cp->Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN);}
    static boolean needsTranslation(String text,boolean multilingual){return multilingual?text.codePoints().anyMatch(Character::isLetter):hasHan(text);}
    static boolean supported(boolean api,String text,boolean multilingual){
        return needsTranslation(text,multilingual)&&(api||hasHan(text)&&(!multilingual||text.codePoints().noneMatch(cp->{
            Character.UnicodeScript script=Character.UnicodeScript.of(cp);
            return script==Character.UnicodeScript.HIRAGANA||script==Character.UnicodeScript.KATAKANA||script==Character.UnicodeScript.HANGUL;
        })));
    }
    static String normalize(String input){
        return BiliFeed.clean(input==null?"":input).replaceAll("\\s+"," ").trim();
    }
}
