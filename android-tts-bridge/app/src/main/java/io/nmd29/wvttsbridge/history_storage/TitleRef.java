package io.nmd29.wvttsbridge.history_storage;

/** Small shared metadata contract; UI lists and playback do not depend on each other. */
public interface TitleRef {
    String titleId();
    String originalTitle();
    default boolean multilingual(){return false;}
    default String originalAuthor(){return "";}
    default String authorTranslationId(){return "author:"+normalize(originalAuthor());}
    default boolean authorEligible(){String name=originalAuthor().trim();return !name.isEmpty()&&!name.startsWith("@")&&needsTranslation(name,multilingual());}
    static boolean cardNeeds(TitleRef row){return needsTranslation(row.originalTitle(),row.multilingual())||row.authorEligible();}
    static boolean cardMissing(TitleRef row,java.util.Map<String,String> known){
        return needsTranslation(row.originalTitle(),row.multilingual())&&!known.containsKey(row.titleId())||
            row.authorEligible()&&!known.containsKey(row.authorTranslationId());
    }
    /** Existing title batches also accept independent, deduplicated author display names. */
    static java.util.List<TitleRef> cardWork(java.util.List<? extends TitleRef> rows,java.util.Map<String,String> known){
        java.util.Map<String,TitleRef> work=new java.util.LinkedHashMap<>();
        for(TitleRef row:rows){
            if(needsTranslation(row.originalTitle(),row.multilingual())&&!known.containsKey(row.titleId()))work.putIfAbsent(row.titleId(),row);
            if(row.authorEligible()&&!known.containsKey(row.authorTranslationId())){
                final String id=row.authorTranslationId(),name=row.originalAuthor();final boolean multilingual=row.multilingual();
                work.putIfAbsent(id,new TitleRef(){public String titleId(){return id;}public String originalTitle(){return name;}public boolean multilingual(){return multilingual;}});
            }
        }
        return new java.util.ArrayList<>(work.values());
    }
    static String withAuthor(String metadata,String original,String translated){
        if(original.isEmpty()||translated==null||translated.equals(original))return metadata;
        return metadata.equals(original)||metadata.startsWith(original+" · ")?translated+metadata.substring(original.length()):metadata;
    }
    static boolean hasHan(String text){return text.codePoints().anyMatch(cp->Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN);}
    static boolean needsTranslation(String text,boolean multilingual){return multilingual?text.codePoints().anyMatch(Character::isLetter):hasHan(text);}
    static boolean supported(boolean api,String text,boolean multilingual){
        return needsTranslation(text,multilingual)&&(api||hasHan(text)&&(!multilingual||text.codePoints().noneMatch(cp->{
            Character.UnicodeScript script=Character.UnicodeScript.of(cp);
            return script==Character.UnicodeScript.HIRAGANA||script==Character.UnicodeScript.KATAKANA||script==Character.UnicodeScript.HANGUL;
        })));
    }
    static String clean(String v){String s=v.replaceAll("<[^>]{0,200}>","").replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&lt;","<").replace("&gt;",">").trim();return s.substring(0,Math.min(250,s.length()));}
    static String normalize(String input){
        return clean(input==null?"":input).replaceAll("\\s+"," ").trim();
    }
}
