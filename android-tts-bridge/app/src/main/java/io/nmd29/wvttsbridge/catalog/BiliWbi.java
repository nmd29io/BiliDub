package io.nmd29.wvttsbridge.catalog;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import okhttp3.HttpUrl;
import org.json.JSONObject;

/** Standard web API query signing, using only the public image keys from nav. */
public final class BiliWbi {
    private static final int[] ORDER={46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52};
    private static String keyPart(String raw){
        HttpUrl u=HttpUrl.parse(raw);if(u==null||!u.isHttps())throw new IllegalArgumentException("WBI key");
        String path=u.encodedPath(),base=path.substring(path.lastIndexOf('/')+1);
        if(!base.matches("[0-9a-fA-F]{32}\\.[A-Za-z0-9]+"))throw new IllegalArgumentException("WBI key");
        return base.substring(0,32);
    }
    public static String key(JSONObject nav)throws Exception{
        JSONObject img=nav.getJSONObject("data").getJSONObject("wbi_img");
        String combined=keyPart(img.getString("img_url"))+keyPart(img.getString("sub_url"));
        StringBuilder s=new StringBuilder();for(int i=0;i<32;i++)s.append(combined.charAt(ORDER[i]));
        return s.toString();
    }
    private static String encode(String value)throws Exception{return URLEncoder.encode(value,"UTF-8").replace("+","%20").replace("*","%2A").replace("%7E","~");}
    public static HttpUrl sign(HttpUrl original,String key,long seconds)throws Exception{
        if(!BiliCookie.api(original)||key.length()!=32)throw new IllegalArgumentException("WBI request");
        String path=original.encodedPath(), target;
        switch(path){
            case "/x/player/playurl":
            case "/x/player/wbi/playurl": target="/x/player/wbi/playurl";break;
            case "/x/player/wbi/v2":
            case "/x/web-interface/wbi/index/top/feed/rcmd":
            case "/x/space/wbi/arc/search":
            case "/x/web-interface/wbi/search/type": target=path;break;
            default:throw new IllegalArgumentException("WBI request");
        }
        TreeMap<String,String> params=new TreeMap<>();
        for(String n:original.queryParameterNames()){if("wts".equals(n)||"w_rid".equals(n))continue;String v=original.queryParameter(n);params.put(n,v==null?"":v.replaceAll("[!'()*]",""));}
        params.put("wts",Long.toString(seconds));StringJoiner query=new StringJoiner("&");
        for(Map.Entry<String,String> e:params.entrySet())query.add(encode(e.getKey())+"="+encode(e.getValue()));
        String encoded=query.toString();byte[] digest=MessageDigest.getInstance("MD5").digest((encoded+key).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex=new StringBuilder();for(byte x:digest)hex.append(String.format(Locale.ROOT,"%02x",x&255));
        return original.newBuilder().encodedPath(target).encodedQuery(encoded+"&w_rid="+hex).build();
    }
}
