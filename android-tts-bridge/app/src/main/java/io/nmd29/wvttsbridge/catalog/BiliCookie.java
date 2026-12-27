package io.nmd29.wvttsbridge.catalog;

import java.util.*;
import okhttp3.HttpUrl;
import okhttp3.Cookie;

/** A minimal, bounded cookie header, never a general browser cookie jar. */
final class BiliCookie {
    static final List<String> NAMES=Arrays.asList("SESSDATA","bili_jct","DedeUserID","DedeUserID__ckMd5","buvid3","buvid4","b_nut","sid");
    static boolean api(HttpUrl u){return u!=null&&u.isHttps()&&u.port()==443&&"api.bilibili.com".equals(u.host())&&u.username().isEmpty()&&u.password().isEmpty();}
    static boolean passport(HttpUrl u){return u!=null&&u.isHttps()&&u.port()==443&&u.username().isEmpty()&&u.password().isEmpty()&&u.fragment()==null&&
        ("passport.bilibili.com".equals(u.host())||"passport.biligame.com".equals(u.host()));}
    static boolean crossDomain(HttpUrl u){return passport(u)&&"/x/passport-login/web/crossDomain".equals(u.encodedPath());}
    static boolean loginUrl(HttpUrl u){return u!=null&&u.isHttps()&&u.port()==443&&u.username().isEmpty()&&u.password().isEmpty()&&u.fragment()==null&&
        ("bilibili.com".equals(u.host())||u.host().endsWith(".bilibili.com")||"b23.tv".equals(u.host()));}
    static void put(Map<String,String> out,String name,String value){
        if(!NAMES.contains(name)||value==null||value.isEmpty())return;
        if(value.length()>4096||!value.matches("[!-~]+")||value.indexOf(';')>=0||value.indexOf('"')>=0||value.indexOf('\\')>=0)
            throw new IllegalArgumentException("Cookie không hợp lệ");
        if("DedeUserID".equals(name)&&!value.matches("[0-9]{1,20}"))throw new IllegalArgumentException("ID tài khoản không hợp lệ");
        out.put(name,value);
    }
    static String normalize(String input){
        if(input==null||input.length()>16384||input.indexOf('\r')>=0||input.indexOf('\n')>=0)throw new IllegalArgumentException("Nhập cookie trên một dòng");
        Map<String,String> out=new HashMap<>();
        String s=input.trim();if(s.regionMatches(true,0,"Cookie:",0,7))s=s.substring(7).trim();
        // Accept a standard Cookie header, including SESSDATA=value alone.
        for(String item:s.split(";")){
            int eq=item.indexOf('=');
            if(eq>=0)put(out,item.substring(0,eq).trim(),item.substring(eq+1).trim());
        }
        return header(out);
    }
    static String header(Map<String,String> out){
        if(!out.containsKey("SESSDATA"))throw new IllegalArgumentException("Thiếu SESSDATA");
        return sessionHeader(out);
    }
    private static String sessionHeader(Map<String,String> values){
        StringJoiner join=new StringJoiner("; ");
        for(String n:NAMES)if(values.containsKey(n))join.add(n+"="+values.get(n));
        return join.toString();
    }
    private static Map<String,String> parse(String header){
        Map<String,String> out=new HashMap<>();
        for(String item:header.split(";")){int eq=item.indexOf('=');if(eq>=0)put(out,item.substring(0,eq).trim(),item.substring(eq+1).trim());}
        return out;
    }
    static String value(String header,String name){String value=parse(header).get(name);return value==null?"":value;}
    static boolean hasDevice(String header){Map<String,String> v=parse(header);return v.containsKey("buvid3")&&v.containsKey("buvid4");}
    static String guest(String b3,String b4,long now){
        Map<String,String> v=new HashMap<>();put(v,"buvid3",b3);put(v,"buvid4",b4);put(v,"b_nut",Long.toString(now));
        if(!v.containsKey("buvid3")||!v.containsKey("buvid4"))throw new IllegalArgumentException("Bilibili không cấp BUVID");
        return sessionHeader(v);
    }
    // Guest device identity is never a login credential. Saved account cookies take precedence.
    static String withDevice(String auth,String guest){
        Map<String,String> v=parse(guest);v.keySet().retainAll(Arrays.asList("buvid3","buvid4","b_nut"));
        v.putAll(parse(auth));return sessionHeader(v);
    }
    static void collect(Map<String,String> out,HttpUrl url,List<String> headers){
        if(!passport(url))return;
        for(String raw:headers){
            Cookie c=Cookie.parse(url,raw);
            if(c!=null&&c.expiresAt()>System.currentTimeMillis())put(out,c.name(),c.value());
        }
    }
    static void query(Map<String,String> out,HttpUrl url){
        if(!loginUrl(url)&&!passport(url))return;
        for(String n:NAMES){String v=url.queryParameter(n);if(v!=null&&!out.containsKey(n)){
            // HttpUrl decodes percent escapes once. Encode delimiters for cookie headers.
            if("SESSDATA".equals(n))v=v.replace(",","%2C").replace("+","%2B");
            put(out,n,v);
        }}
    }
}
