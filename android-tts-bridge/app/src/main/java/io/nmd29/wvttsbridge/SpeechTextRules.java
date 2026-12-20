package io.nmd29.wvttsbridge;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Immutable literal whole-word/phrase rules display replacements and speech-only omissions. */
final class SpeechTextRules {
    static final String DEFAULT_TERMS="ah, aaa, aaaa, à à, ừ ừ, ờ ờ, hừ hừ, ưm";
    private static final String EDGE="\\p{L}\\p{M}\\p{N}_";
    private static final int FLAGS=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
    private final Pattern filter,replacement;
    private final List<String> values;
    private SpeechTextRules(Pattern f,Pattern r,List<String> v){filter=f;replacement=r;values=v;}
    static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFC).replaceAll("\\s+"," ").trim();}
    private static List<String> ordered(Collection<String> raw){
        List<String> out=new ArrayList<>(raw);out.sort(Comparator.comparingInt(String::length).reversed());return out;
    }
    private static Pattern compile(List<String> keys){
        if(keys.isEmpty())return null;
        StringBuilder regex=new StringBuilder("(?<!["+EDGE+"])(?:");
        for(String key:keys){
            if(regex.charAt(regex.length()-1)!=':')regex.append('|');
            regex.append('(').append(Pattern.quote(key)).append(')');
        }
        return Pattern.compile(regex.append(")(?!["+EDGE+"])").toString(),FLAGS);
    }
    static SpeechTextRules create(boolean filtering,String terms,boolean replacing,String raw){
        return create(filtering,terms,replacing,raw,"");
    }
    static SpeechTextRules create(boolean filtering,String terms,boolean replacing,String raw,String omissions){
        if(terms.length()>2000||raw.length()>8000||omissions.length()>2000)throw new IllegalArgumentException("Danh sách quá dài");
        Set<String> skip=new LinkedHashSet<>();
        for(String token:(filtering?terms:"").split("[,;\\n]")){String word=norm(token);if(!word.isEmpty()){if(word.length()>100)throw new IllegalArgumentException("Từ lọc quá dài");skip.add(word);}}
        for(String token:omissions.split("[,;\\n]")){String word=norm(token);if(!word.isEmpty()){if(word.length()>150)throw new IllegalArgumentException("Từ bỏ đọc quá dài");skip.add(word);}}
        Map<String,String> map=new LinkedHashMap<>();Set<String> seen=new HashSet<>();int row=0;
        for(String line:raw.split("\\r?\\n",-1)){
            row++;if(line.trim().isEmpty())continue;int pos=line.indexOf("=>");
            if(pos<0)throw new IllegalArgumentException("Dòng "+row+": dùng từ gốc => từ thay thế");
            String key=norm(line.substring(0,pos)),value=norm(line.substring(pos+2));
            if(key.isEmpty()||key.length()>150||value.length()>250)throw new IllegalArgumentException("Dòng "+row+": cụm từ không hợp lệ");
            if(!seen.add(key.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Dòng "+row+": trùng từ gốc");
            if(value.isEmpty()){if(replacing)skip.add(key);}else map.put(key,value);
        }
        if(skip.size()>100||map.size()>100)throw new IllegalArgumentException("Tối đa 100 từ lọc và 100 quy tắc thay thế");
        List<String> keys=ordered(map.keySet());List<String> vals=new ArrayList<>();for(String key:keys)vals.add(map.get(key));
        return new SpeechTextRules(compile(ordered(skip)),replacing?compile(keys):null,vals);
    }
    String display(String text){
        if(text==null||replacement==null)return text;
        Matcher m=replacement.matcher(norm(text));StringBuffer out=new StringBuffer();
        if(!m.find())return text;
        do{
            int i=1;while(i<=m.groupCount()&&m.group(i)==null)i++;
            m.appendReplacement(out,Matcher.quoteReplacement(values.get(i-1)));
        }while(m.find());
        m.appendTail(out);return out.toString();
    }
    String apply(String text){
        if(text==null)return "";
        String shown=display(text);
        if(filter==null)return shown;
        Matcher m=filter.matcher(norm(shown));
        if(!m.find())return shown;
        String s=norm(m.replaceAll("")).replaceAll("^\\s*[,;:!?…\\.\\-]+\\s*","").replaceAll("\\s+([,;:!?…\\.])","$1");
        return s.codePoints().anyMatch(cp->Character.isLetterOrDigit(cp))?s:"";
    }
}
