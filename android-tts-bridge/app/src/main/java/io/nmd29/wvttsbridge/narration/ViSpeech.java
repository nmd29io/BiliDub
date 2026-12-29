package io.nmd29.wvttsbridge.narration;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.*;
import java.util.regex.*;

/** Speech-only Vietnamese normalizer. Adapted from NghiTTS vietnamese-processor.js
 * (Apache-2.0, assets/nghitts/NOTICE.txt). Never changes subtitles or raw translations. */
public final class ViSpeech {
    private static final String[] DIGITS={"không","một","hai","ba","bốn","năm","sáu","bảy","tám","chín"};
    private static final String B="(?<![\\p{L}\\p{M}\\p{N}_./:])", E="(?![\\p{L}\\p{M}\\p{N}_]|[./:][0-9])";
    private static final String NUM="-?(?:[0-9]{1,3}(?:\\.[0-9]{3})+|[0-9]+)(?:[.,][0-9]+)?";
    private static final String RANGE="[-–—]";
    private static final String NUMBER_WORD="(?:không|một|hai|ba|bốn|năm|sáu|bảy|tám|chín|mười|mươi|trăm|nghìn|triệu|tỷ|lẻ|mốt|tư|lăm|phẩy)";
    private static final Map<String,String> UNITS=new LinkedHashMap<>();
    static {
        String[][] pairs={
            {"m","mét"},{"cm","xăng-ti-mét"},{"mm","mi-li-mét"},{"km","ki-lô-mét"},{"dm","đề-xi-mét"},{"hm","héc-tô-mét"},{"dam","đề-ca-mét"},{"inch","in"},
            {"kg","ki-lô-gam"},{"g","gam"},{"mg","mi-li-gam"},{"t","tấn"},{"tấn","tấn"},{"yến","yến"},{"lạng","lạng"},{"ml","mi-li-lít"},{"l","lít"},{"lít","lít"},
            {"m²","mét vuông"},{"m2","mét vuông"},{"km²","ki-lô-mét vuông"},{"km2","ki-lô-mét vuông"},{"ha","héc-ta"},{"cm²","xăng-ti-mét vuông"},{"cm2","xăng-ti-mét vuông"},
            {"m³","mét khối"},{"m3","mét khối"},{"cm³","xăng-ti-mét khối"},{"cm3","xăng-ti-mét khối"},{"km³","ki-lô-mét khối"},{"km3","ki-lô-mét khối"},
            {"s","giây"},{"sec","giây"},{"min","phút"},{"h","giờ"},{"hr","giờ"},{"hrs","giờ"},
            {"km/h","ki-lô-mét trên giờ"},{"kmh","ki-lô-mét trên giờ"},{"m/s","mét trên giây"},{"ms","mi-li-giây"},{"mm/h","mi-li-mét trên giờ"},{"cm/s","xăng-ti-mét trên giây"},
            {"°C","độ xê"},{"°F","độ ép"},{"°K","độ ca"},{"°R","độ rờ"},{"°Re","độ re"},{"°Ro","độ rô"},{"°N","độ en"},{"°D","độ đê"},
            {"đ","đồng"},{"₫","đồng"},{"đồng","đồng"},{"VND","đồng"},{"vnđ","đồng"},{"USD","đô la"},{"$","đô la"},{"%","phần trăm"},{"×","lần"}
        };
        for(String[] p:pairs)UNITS.put(p[0].toLowerCase(Locale.ROOT),p[1]);
    }
    private static String unitPattern(){
        List<String> keys=new ArrayList<>(UNITS.keySet());keys.sort(Comparator.comparingInt(String::length).reversed());
        List<String> patterns=new ArrayList<>();for(String k:keys)patterns.add(Pattern.quote(k));
        return String.join("|",patterns);
    }
    private static final String UNIT=unitPattern();
    private static final Pattern PROTECTED=Pattern.compile(
        "(?i)https?://\\S+|www\\.\\S+|[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.[a-z]{2,}|"
        +B+"(?:v[0-9]+(?:\\.[0-9]+)+|[a-z][a-z0-9_-]*[0-9][a-z0-9_-]*|(?:[a-z0-9_-]+\\.)+(?:com|net|org|io|vn|mp4|apk|onnx|json|zip))"+E
        +"|(?<![\\p{L}\\p{N}_])[@#][\\p{L}\\p{N}_]+");
    private static final Pattern TOKEN=Pattern.compile(
        B+"(?:"
        +"(?<daterange>(?:ngày\\s+)?[0-9]{1,2}\\s*"+RANGE+"\\s*[0-9]{1,2}/[0-9]{1,2}(?:/[0-9]{4})?)"
        +"|(?<monthrange>(?:tháng\\s+)?[0-9]{1,2}\\s*"+RANGE+"\\s*[0-9]{1,2}/[0-9]{4})"
        +"|(?<date>(?:ngày\\s+)?(?:[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}|[0-9]{1,2}-[0-9]{1,2}-[0-9]{4}|[0-9]{4}-[0-9]{2}-[0-9]{2}))"
        +"|(?<time>[0-9]{1,2}(?::[0-9]{2}(?::[0-9]{2})?|h[0-9]{2}))"
        +"|(?<rangeunit>"+NUM+"\\s*(?:"+RANGE+"|/)\\s*"+NUM+"\\s*(?:"+UNIT+"))"
        +"|(?<monthyear>(?:tháng\\s+)?[0-9]{1,2}[/-][0-9]{4})"
        +"|(?<shortdate>(?:ngày\\s+)?[0-9]{1,2}/[0-9]{1,2}|ngày\\s+[0-9]{1,2}-[0-9]{1,2})"
        +"|(?<phone>\\+84[0-9]{9}|0[0-9]{9,10})"
        +"|(?<price>[$]\\s*"+NUM+")"
        +"|(?<ordinal>(?:thứ|lần|bước|phần|chương|tập|số)\\s+(?:[0-9]+|(?-i:[IVXLCDM]{1,10})))"
        +"|(?<roman>(?-i:[IVXLCDM]{2,10}))"
        +"|(?<wordunit>"+NUMBER_WORD+"(?:\\s+"+NUMBER_WORD+")*\\s+(?:"+UNIT+"))"
        +"|(?<numunit>"+NUM+"\\s*(?:"+UNIT+"))"
        +"|(?<range>"+NUM+"\\s*"+RANGE+"\\s*"+NUM+")"
        +"|(?<fraction>[0-9]+/[0-9]+)"
        +"|(?<version>[0-9]+(?:\\.[0-9]+){2,})"
        +"|(?<number>"+NUM+")"
        +")"+E+"|(?<symbol>(?<!\\S)[@#$%&*()](?!\\S))",
        Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern WORD_UNIT=Pattern.compile("^("+NUMBER_WORD+"(?:\\s+"+NUMBER_WORD+")*)\\s+("+UNIT+")$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern WITH_UNIT=Pattern.compile("^("+NUM+")\\s*("+UNIT+")$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern RANGE_UNIT=Pattern.compile("^("+NUM+")\\s*("+RANGE+"|/)\\s*("+NUM+")\\s*("+UNIT+")$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern SIMPLE_RANGE=Pattern.compile("^("+NUM+")\\s*"+RANGE+"\\s*("+NUM+")$");
    private static final Pattern ROMAN=Pattern.compile("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})");
    private static final Pattern EMOJI=Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\uFE0F\\u200D]");
    private static final String[] GROUPS={"daterange","monthrange","date","time","rangeunit","monthyear","shortdate","phone","price","ordinal","roman","wordunit","numunit","range","fraction","version","number","symbol"};

    public static String normalize(String text){return normalize(text,null);}
    public static String normalize(String text,NghiLexicon lexicon){
        if(text==null||text.isEmpty())return text;
        String input=Normalizer.normalize(text,Normalizer.Form.NFC);
        StringBuilder out=new StringBuilder();Matcher p=PROTECTED.matcher(input);int from=0;
        while(p.find()){
            out.append(normalizeChunk(input.substring(from,p.start()),lexicon)).append(p.group());
            from=p.end();
        }
        out.append(normalizeChunk(input.substring(from),lexicon));
        String result=out.toString().replaceAll("[\\s\\p{Zs}]+"," ").trim();
        // Keep the existing runtime limit; don't lose a cue solely because expansion exceeds it.
        return result.isEmpty()||result.length()>4096?text:result;
    }
    private static String normalizeChunk(String text,NghiLexicon lexicon){
        text=EMOJI.matcher(text).replaceAll("").replace('“','"').replace('”','"').replace('‘','\'').replace('’','\'').replace("…","...").replace('−','-').replaceAll("([!?])\\1+","$1").replaceAll("\\.{4,}","...");
        Matcher m=TOKEN.matcher(text);StringBuilder out=new StringBuilder();int from=0;
        while(m.find()){
            out.append(words(text.substring(from,m.start()),lexicon));
            String value=m.group();
            for(String group:GROUPS)if(m.group(group)!=null){value=expand(group,value);break;}
            out.append(value);from=m.end();
        }
        return out.append(words(text.substring(from),lexicon)).toString();
    }
    private static String words(String text,NghiLexicon lexicon){
        if(lexicon!=null)return lexicon.apply(text);
        // Keep the independent JVM/host normalizer usable without Android assets.
        return text.replaceAll("(?<![\\p{L}\\p{N}_])AI(?![\\p{L}\\p{N}_])","ây ai")
            .replaceAll("(?<![\\p{L}\\p{N}_])CPU(?![\\p{L}\\p{N}_])","xi pi diu")
            .replaceAll("(?<![\\p{L}\\p{N}_])GPU(?![\\p{L}\\p{N}_])","gi pi diu")
            .replaceAll("(?<![\\p{L}\\p{N}_])USB(?![\\p{L}\\p{N}_])","diu ét bi")
            .replaceAll("(?<![\\p{L}\\p{N}_])Wi-Fi(?![\\p{L}\\p{N}_])","quai phai");
    }
    private static String expand(String kind,String raw){
        String token=raw.toLowerCase(Locale.ROOT);
        try{
            switch(kind){
                case "daterange":{
                    String[] p=token.replaceFirst("^ngày\\s+","").split("\\s*[-–—/]\\s*");
                    if(p.length==3||p.length==4){
                        int year=p.length==4?Integer.parseInt(p[3]):2000;
                        LocalDate.of(year,Integer.parseInt(p[2]),Integer.parseInt(p[0]));LocalDate.of(year,Integer.parseInt(p[2]),Integer.parseInt(p[1]));
                        return "ngày "+number(p[0])+" đến "+number(p[1])+" tháng "+number(p[2])+(p.length==4?" năm "+number(p[3]):"");
                    }return raw;
                }
                case "monthrange":{
                    String[] p=token.replaceFirst("^tháng\\s+","").split("\\s*[-–—/]\\s*");
                    if(p.length!=3||!month(p[0])||!month(p[1]))return raw;
                    return "tháng "+number(p[0])+" đến tháng "+number(p[1])+" năm "+number(p[2]);
                }
                case "date":{
                    String[] p=token.replaceFirst("^ngày\\s+","").split("[-/]");
                    boolean iso=p[0].length()==4;String d=p[iso?2:0],mo=p[1],y=p[iso?0:2];
                    LocalDate.of(Integer.parseInt(y),Integer.parseInt(mo),Integer.parseInt(d));
                    return "ngày "+number(d)+" tháng "+number(mo)+" năm "+number(y);
                }
                case "shortdate":{
                    String[] p=token.replaceFirst("^ngày\\s+","").split("[-/]");
                    LocalDate.of(2000,Integer.parseInt(p[1]),Integer.parseInt(p[0]));
                    return "ngày "+number(p[0])+" tháng "+number(p[1]);
                }
                case "monthyear":{
                    String[] p=token.replaceFirst("^tháng\\s+","").split("[-/]");
                    return month(p[0])?"tháng "+number(p[0])+" năm "+number(p[1]):raw;
                }
                case "time":{
                    String[] p=token.split("[:h]");int h=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]),s=p.length==3?Integer.parseInt(p[2]):0;
                    if(h>23||m>59||s>59)return raw;
                    return number(p[0])+" giờ"+(m==0?"":" "+number(p[1])+" phút")+(s==0?"":" "+number(p[2])+" giây");
                }
                case "rangeunit":{
                    Matcher m=RANGE_UNIT.matcher(token);if(!m.matches())return raw;
                    return number(m.group(1))+(m.group(2).equals("/")?" phần ":" đến ")+number(m.group(3))+" "+UNITS.get(m.group(4));
                }
                case "range":{
                    Matcher m=SIMPLE_RANGE.matcher(token);return m.matches()?number(m.group(1))+" đến "+number(m.group(2)):raw;
                }
                case "fraction":{
                    String[] p=token.split("/");return number(p[0])+" phần "+number(p[1]);
                }
                case "phone":return digitWords(token.replace("+",""));
                case "price":return number(token.substring(1).trim())+" đô la";
                case "wordunit":{
                    Matcher m=WORD_UNIT.matcher(token);return m.matches()?m.group(1)+" "+UNITS.get(m.group(2)):raw;
                }
                case "numunit":{
                    Matcher m=WITH_UNIT.matcher(token);return m.matches()?number(m.group(1))+" "+UNITS.get(m.group(2)):raw;
                }
                case "ordinal":{
                    String[] p=raw.split("\\s+",2);int roman=roman(p[1]);String n=roman>0?String.valueOf(roman):p[1];
                    if(!n.matches("[0-9]+"))return raw;
                    return p[0]+" "+(p[0].equalsIgnoreCase("thứ")&&n.equals("1")?"nhất":p[0].equalsIgnoreCase("thứ")&&n.equals("4")?"tư":number(n));
                }
                case "roman":{int n=roman(raw);return n>0&&n<=30?number(String.valueOf(n)):raw;}
                case "version":return token.matches("[1-9][0-9]{0,2}(?:\\.[0-9]{3})+")?number(token):raw;
                case "number":return number(token);
                case "symbol":
                    switch(token){case "@":return "a còng";case "#":return "dấu thăng";case "$":return "đô la";case "%":return "phần trăm";case "&":return "và";case "*":return "dấu sao";case "(":return "mở ngoặc";case ")":return "đóng ngoặc";default:return raw;}
                default:return raw;
            }
        }catch(DateTimeException|NumberFormatException ex){return raw;}
    }
    private static boolean month(String s){int m=Integer.parseInt(s);return m>=1&&m<=12;}
    private static int roman(String s){
        if(s.isEmpty()||!ROMAN.matcher(s).matches())return -1;
        String symbols="IVXLCDM";int[] values={1,5,10,50,100,500,1000};int total=0,previous=0;
        for(int i=s.length()-1;i>=0;i--){int v=values[symbols.indexOf(s.charAt(i))];total+=v<previous?-v:v;previous=v;}
        return total;
    }
    private static String digitWords(String s){
        StringJoiner out=new StringJoiner(" ");for(char c:s.toCharArray())out.add(c>='0'&&c<='9'?DIGITS[c-'0']:String.valueOf(c));return out.toString();
    }
    private static String number(String s){
        if(s.startsWith("-"))return "âm "+number(s.substring(1));
        if(s.matches("[0-9]{1,3}(?:\\.[0-9]{3})+(?:,[0-9]+)?"))s=s.replace(".","");
        String[] p=s.split("[.,]",2);String integer=p[0].replaceFirst("^0+(?!$)","");
        String spoken=integer.length()>12?digitWords(integer):integerWords(Long.parseLong(integer));
        return p.length==2?spoken+" phẩy "+digitWords(p[1]):spoken;
    }
    private static String integerWords(long n){
        if(n<1000)return hundreds((int)n,false);
        String[] scales={"","nghìn","triệu","tỷ"};String result="";
        for(int i=0;n>0;i++,n/=1000){
            int g=(int)(n%1000);if(g==0)continue;
            String part=hundreds(g,n>=1000&&i==0)+(i==0?"":" "+scales[i]);result=part+(result.isEmpty()?"":" "+result);
        }
        return result;
    }
    private static String hundreds(int n,boolean pad){
        int h=n/100,t=n/10%10,u=n%10;StringBuilder out=new StringBuilder();
        if(h>0||pad)out.append(DIGITS[h]).append(" trăm");
        if(t==0){if(u>0){if(out.length()>0)out.append(" lẻ ");out.append(DIGITS[u]);}else if(out.length()==0)out.append("không");return out.toString();}
        if(out.length()>0)out.append(' ');
        out.append(t==1?"mười":DIGITS[t]+" mươi");if(u>0)out.append(' ').append(u==1&&t>1?"mốt":u==4&&t>1?"tư":u==5?"lăm":DIGITS[u]);
        return out.toString();
    }
}
