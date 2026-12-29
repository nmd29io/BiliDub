package io.nmd29.wvttsbridge.narration;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Offline NghiTTS CSV lookup, preserving accented words and avoiding recursive replacements.
 * Data and transliteration port are Apache-2.0; see assets/nghitts/NOTICE.txt. */
public final class NghiLexicon {
    private static final Pattern WORD=Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])(?:[\\p{L}\\p{M}]+(?:[-.'’][\\p{L}\\p{M}]+)*)(?![\\p{L}\\p{M}\\p{N}_])");
    private final Map<String,String> words,acronyms;
    private NghiLexicon(Map<String,String> words,Map<String,String> acronyms){this.words=words;this.acronyms=acronyms;}
    public static NghiLexicon load(InputStream words,InputStream acronyms)throws IOException{
        return new NghiLexicon(read(words),read(acronyms));
    }
    private static Map<String,String> read(InputStream in)throws IOException{
        Map<String,String> result=new HashMap<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
            if(r.readLine()==null)throw new IOException("Empty NghiTTS dictionary");
            for(String line;(line=r.readLine())!=null;){
                if(line.trim().isEmpty())continue;
                int comma=line.indexOf(',');if(comma<=0)throw new IOException("Invalid NghiTTS dictionary row");
                String key=unquote(line.substring(0,comma)).toLowerCase(Locale.ROOT);
                String value=unquote(line.substring(comma+1));
                if(!key.isEmpty()&&!value.isEmpty())result.put(key,value);
            }
        }
        return Collections.unmodifiableMap(result);
    }
    private static String unquote(String value){
        value=value.trim();
        if(value.length()>=2&&value.startsWith("\"")&&value.endsWith("\""))return value.substring(1,value.length()-1).replace("\"\"","\"");
        return value;
    }
    public int wordCount(){return words.size();}
    public int acronymCount(){return acronyms.size();}
    private static String fixed(String token){
        switch(token){
            case "AI":return "ây ai";
            case "CPU":return "xi pi diu";
            case "GPU":return "gi pi diu";
            case "USB":return "diu ét bi";
            case "MPV":return "em pi vi";
            case "TTS":return "ti ti ét";
            case "ASR":return "ây ét a";
            case "ONNX":return "on ích";
            case "Wi-Fi":return "quai phai";
            case "BiliDub":return "bi li đắp";
            default:return null;
        }
    }
    String apply(String text){
        Matcher m=WORD.matcher(text);StringBuffer out=new StringBuffer();
        while(m.find())m.appendReplacement(out,Matcher.quoteReplacement(convert(m.group())));
        return m.appendTail(out).toString();
    }
    private String convert(String token){
        String value=fixed(token),key=token.toLowerCase(Locale.ROOT);
        if(value!=null)return value;
        value=acronyms.get(key);if(value!=null)return value;
        value=words.get(key);if(value!=null)return value;
        // Preserve ambiguous unaccented Vietnamese syllables and unknown dotted names.
        if(token.length()<2||token.indexOf('.')>=0||!key.matches("[a-z]+(?:[-'’][a-z]+)*"))return token;
        if(key.indexOf('-')>=0||key.indexOf('\'')>=0||key.indexOf('’')>=0){
            StringJoiner joined=new StringJoiner("-");
            for(String part:key.split("[-'’]"))joined.add(convert(part));
            return joined.toString();
        }
        if(!key.matches("[a-z]{2,48}")||NghiTransliterator.vietnamese(key))return token;
        return NghiTransliterator.convert(key);
    }
}
