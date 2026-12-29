package io.nmd29.wvttsbridge.narration;

import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.regex.*;

/** Speech-only Vietnamese normalization. Keep display, raw translations and other languages intact. */
public final class ViSpeech {
    private static final Pattern TOKEN=Pattern.compile(
        "https?://\\S+|(?<![\\p{L}\\p{N}_./:])(?:"
        +"(?:[Nn]gày +)?(?:[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}|[0-9]{4}-[0-9]{2}-[0-9]{2})"
        +"|[0-9]{1,2}(?::[0-9]{2}(?::[0-9]{2})?|h[0-9]{2})"
        +"|[0-9]{1,3}(?:[.][0-9]{3}){1,3}đ|[0-9]{1,9}đ|[0-9]{1,9}×"
        +"|[0-9]{1,9}(?:[.,][0-9]{1,2})?%|[0-9]{1,9}[.,][0-9]{1,2}|AI|CPU|GPU|USB|Wi-Fi"
        +")(?![\\p{L}\\p{N}_]|[./:][0-9])|(?<!\\S)[@#$%&*()](?!\\S)");
    public static String normalize(String text){
        Matcher m=TOKEN.matcher(text);StringBuffer out=new StringBuffer();
        while(m.find())m.appendReplacement(out,Matcher.quoteReplacement(expand(m.group())));
        return m.appendTail(out).toString();
    }
    private static String expand(String token){
        switch(token){
            case "@":return "a còng";
            case "#":return "dấu thăng";
            case "$":return "đô la";
            case "%":return "phần trăm";
            case "&":return "và";
            case "*":return "dấu sao";
            case "(":return "mở ngoặc";
            case ")":return "đóng ngoặc";
            case "AI":return "ây ai";
            case "CPU":return "xi pi diu";
            case "GPU":return "gi pi diu";
            case "USB":return "diu ét bi";
            case "Wi-Fi":return "quai phai";
        }
        if(token.startsWith("http"))return token;
        if(token.endsWith("đ"))return token.substring(0,token.length()-1).replace(".","")+" đồng";
        if(token.endsWith("×"))return token.substring(0,token.length()-1)+" lần";
        if(token.contains("/")||token.contains("-")){
            boolean iso=token.contains("-");
            String[] p=token.substring(token.lastIndexOf(' ')+1).split("[-/]");
            int year=Integer.parseInt(p[iso?0:2]),month=Integer.parseInt(p[1]),day=Integer.parseInt(p[iso?2:0]);
            try{LocalDate.of(year,month,day);}catch(DateTimeException e){return token;}
            return "ngày "+day+" tháng "+month+" năm "+year;
        }
        if(token.contains(":")||token.contains("h")){
            String[] p=token.split("[:h]");
            int h=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]),s=p.length>2?Integer.parseInt(p[2]):0;
            if(h>23||m>59||s>59)return token;
            return h+" giờ"+(m==0?"":" "+m+" phút")+(s==0?"":" "+s+" giây");
        }
        String[] p=token.replace("%","").split("[.,]");
        String value=p[0];
        if(p.length>1){value+=" phẩy";for(char digit:p[1].toCharArray())value+=" "+digit;}
        return value+(token.endsWith("%")?" phần trăm":"");
    }
}
