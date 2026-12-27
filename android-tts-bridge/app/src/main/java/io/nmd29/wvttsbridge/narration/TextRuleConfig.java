package io.nmd29.wvttsbridge.narration;
import java.util.*;

/** Pure, idempotent-by-marker preference migration and rule editing. */
final class TextRuleConfig {
    static final class Migration {
        final String replacements,omissions,inactive;
        Migration(String r,String o,String i){replacements=r;omissions=o;inactive=i;}
    }
    static Migration migrate(boolean filter,String terms,boolean replace,String rules,String omit){
        LinkedHashMap<String,String> active=new LinkedHashMap<>(),inactive=new LinkedHashMap<>();
        addLegacy(active,omit);
        addLegacy(filter?active:inactive,terms);
        StringBuilder remaining=new StringBuilder();
        for(String line:rules.split("\\r?\\n")){
            int i=line.indexOf("=>");
            if(i>=0&&SpeechTextRules.norm(line.substring(i+2)).isEmpty())add(replace?active:inactive,line.substring(0,i));
            else if(!line.trim().isEmpty()){if(remaining.length()>0)remaining.append('\n');remaining.append(line);}
        }
        return new Migration(remaining.toString(),join(active),join(inactive));
    }
    private static void addLegacy(Map<String,String> map,String raw){for(String term:raw.split("[,;\\n]"))add(map,term);}
    private static void add(Map<String,String> map,String term){String s=SpeechTextRules.norm(term);if(!s.isEmpty())map.putIfAbsent(s.toLowerCase(Locale.ROOT),s);}
    private static Map<String,String> terms(String raw){Map<String,String> map=new LinkedHashMap<>();for(String term:raw.split("\\r?\\n"))add(map,term);return map;}
    private static String join(Map<String,String> map){return String.join("\n",map.values());}
    static String merge(String raw,String extra){Map<String,String> map=terms(raw);for(String s:extra.split("\\r?\\n"))add(map,s);return join(map);}
    static boolean omitted(String raw,String key){return terms(raw).containsKey(SpeechTextRules.norm(key).toLowerCase(Locale.ROOT));}
    static String omit(String raw,String key,boolean add){Map<String,String> map=terms(raw);if(add)add(map,key);else map.remove(SpeechTextRules.norm(key).toLowerCase(Locale.ROOT));return join(map);}
    static String replacement(String rules,String key,String value){
        StringBuilder out=new StringBuilder();for(String line:rules.split("\\r?\\n")){
            int i=line.indexOf("=>");if(i>=0&&SpeechTextRules.norm(line.substring(0,i)).equalsIgnoreCase(key))continue;
            if(!line.trim().isEmpty()){if(out.length()>0)out.append('\n');out.append(line);}
        }
        if(value!=null){if(out.length()>0)out.append('\n');out.append(key).append(" => ").append(value);}return out.toString();
    }
    static Map<String,String> matching(String rules,String selected){
        Map<String,String> exact=new LinkedHashMap<>(),reverse=new LinkedHashMap<>();
        for(String line:rules.split("\\r?\\n")){
            int i=line.indexOf("=>");if(i<0)continue;
            String key=SpeechTextRules.norm(line.substring(0,i)),value=SpeechTextRules.norm(line.substring(i+2));
            if(key.equalsIgnoreCase(selected))exact.put(key,value);
            if(!value.isEmpty()&&value.equalsIgnoreCase(selected))reverse.put(key,value);
        }
        exact.putAll(reverse);return exact;
    }
}
