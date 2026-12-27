package io.nmd29.wvttsbridge.narration;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Immutable literal whole-word/phrase rules display replacements and speech-only omissions. */
public final class SpeechTextRules {
    static final String DEFAULT_TERMS="ah, aaa, aaaa, à à, ừ ừ, ờ ờ, hừ hừ, ưm, ha ha";
    private static final String EDGE="\\p{L}\\p{M}\\p{N}_";
    private static final int FLAGS=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
    private final Pattern filter,replacement;
    private final List<String> values,replaceKeys,omitKeys;
    private SpeechTextRules(Pattern f,Pattern r,List<String> v,List<String> rk,List<String> ok){filter=f;replacement=r;values=v;replaceKeys=rk;omitKeys=ok;}
    public static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFC).replaceAll("\\s+"," ").trim();}
    private static List<String> ordered(Collection<String> raw){
        List<String> out=new ArrayList<>(raw);out.sort(Comparator.comparingInt(String::length).reversed());return out;
    }
    private static Pattern compile(List<String> keys,boolean smart){
        if(keys.isEmpty())return null;
        StringBuilder regex=new StringBuilder("(?<!["+EDGE+"])(?:");
        for(String key:keys){
            if(regex.charAt(regex.length()-1)!=':')regex.append('|');
            regex.append('(').append(smart?omissionPattern(key):Pattern.quote(key)).append(')');
        }
        return Pattern.compile(regex.append(")(?!["+EDGE+"])").toString(),FLAGS);
    }
    // Expand only known interjections, never arbitrary dictionary words.
    private static String omissionPattern(String key){
        String[] parts=key.toLowerCase(Locale.ROOT).split(" ");
        String base=parts[0];for(String t:parts)if(!base.equals(t))return Pattern.quote(key);
        if(!Arrays.asList("ah","à","ừ","ờ","hừ","ưm","ha","aaa","aaaa").contains(base))return Pattern.quote(key);
        String unit;
        if(base.equals("aaa")||base.equals("aaaa"))unit="a{3,}";
        else{int last=base.offsetByCodePoints(base.length(),-1);unit=Pattern.quote(base.substring(0,last))+Pattern.quote(base.substring(last))+"+";}
        return "(?:"+unit+")(?:[\\s,;:!?….-]"+(base.equals("ha")||base.equals("ah")?"*":"+")+"(?:"+unit+"))*";
    }
    public static final class Mark {
        public final int start,end;public final String key,value;public final boolean omission;
        public Mark(int s,int e,String k,String v,boolean o){start=s;end=e;key=k;value=v;omission=o;}
    }
    public static final class Display {
        public final String text;public final List<Mark> marks;
        public Display(String t,List<Mark> m){text=t;marks=Collections.unmodifiableList(m);}
    }
    private static int group(Matcher m){int i=1;while(i<=m.groupCount()&&m.group(i)==null)i++;return i-1;}
    Display marked(String raw){
        if(raw==null)return new Display("",Collections.emptyList());
        String normalized=norm(raw);StringBuilder out=new StringBuilder();List<Mark> marks=new ArrayList<>();
        Matcher m=replacement==null?null:replacement.matcher(normalized);
        if(m!=null&&m.find()){
            int last=0;do{out.append(normalized,last,m.start());int i=group(m),start=out.length();out.append(values.get(i));marks.add(new Mark(start,out.length(),replaceKeys.get(i),values.get(i),false));last=m.end();}while(m.find());
            out.append(normalized,last,normalized.length());
        }else{out.append(raw);}
        String shown=out.toString();Matcher skip=filter==null?null:filter.matcher(shown);
        if(skip!=null)while(skip.find()){int i=group(skip);marks.add(new Mark(skip.start(),skip.end(),omitKeys.get(i),"",true));}
        return new Display(shown,marks);
    }
    public static SpeechTextRules create(boolean replacing,String raw,String omissions){
        if(raw.length()>8000||omissions.length()>12000)throw new IllegalArgumentException("Danh sách quá dài");
        Set<String> skip=new LinkedHashSet<>();
        for(String token:omissions.split("\\r?\\n")){String word=norm(token);if(!word.isEmpty()){if(word.length()>150)throw new IllegalArgumentException("Từ bỏ đọc quá dài");skip.add(word);}}
        Map<String,String> map=new LinkedHashMap<>();Set<String> seen=new HashSet<>();int row=0;
        for(String line:raw.split("\\r?\\n",-1)){
            row++;if(line.trim().isEmpty())continue;int pos=line.indexOf("=>");
            if(pos<0)throw new IllegalArgumentException("Dòng "+row+": dùng từ gốc => từ thay thế");
            String key=norm(line.substring(0,pos)),value=norm(line.substring(pos+2));
            if(key.isEmpty()||key.length()>150||value.length()>250)throw new IllegalArgumentException("Dòng "+row+": cụm từ không hợp lệ");
            if(!seen.add(key.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Dòng "+row+": trùng từ gốc");
            if(value.isEmpty())throw new IllegalArgumentException("Dòng "+row+": nhập từ thay thế hoặc thêm vào Bỏ đọc");
            map.put(key,value);
        }
        if(skip.size()>300||map.size()>100)throw new IllegalArgumentException("Tối đa 300 cụm bỏ đọc và 100 quy tắc thay thế");
        List<String> keys=ordered(map.keySet());List<String> vals=new ArrayList<>();for(String key:keys)vals.add(map.get(key));
        List<String> omissionsKeys=ordered(skip);return new SpeechTextRules(compile(omissionsKeys,true),replacing?compile(keys,false):null,vals,keys,omissionsKeys);
    }
    public String display(String text){
        if(text==null||replacement==null)return text;
        Matcher m=replacement.matcher(norm(text));StringBuffer out=new StringBuffer();
        if(!m.find())return text;
        do{
            int i=1;while(i<=m.groupCount()&&m.group(i)==null)i++;
            m.appendReplacement(out,Matcher.quoteReplacement(values.get(i-1)));
        }while(m.find());
        m.appendTail(out);return out.toString();
    }
    public String apply(String text){
        if(text==null)return "";
        String shown=display(text);
        if(filter==null)return shown;
        Matcher m=filter.matcher(norm(shown));
        if(!m.find())return shown;
        String s=norm(m.replaceAll("")).replaceAll("^\\s*[,;:!?…\\.\\-]+\\s*","").replaceAll("\\s+([,;:!?…\\.])","$1");
        return s.codePoints().anyMatch(cp->Character.isLetterOrDigit(cp))?s:"";
    }
}
