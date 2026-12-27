package io.nmd29.wvttsbridge.catalog;

import java.util.*;
import okhttp3.*;

/** A single, user-authorized X session. Never log or forward to a non-X host. */
final class XSession {
    private static final String[] NAMES={"auth_token","ct0","twid","guest_id","gt","att"};
    final String cookie,csrf,userId;
    private XSession(String cookie,String csrf,String userId){this.cookie=cookie;this.csrf=csrf;this.userId=userId;}
    static XSession parse(String raw){
        if(raw==null||raw.length()>16384||raw.contains("\r")||raw.contains("\n"))return null;
        Map<String,String> values=new HashMap<>();
        for(String pair:raw.split(";")){
            int at=pair.indexOf('=');if(at<=0)continue;
            String k=pair.substring(0,at).trim(),v=pair.substring(at+1).trim();
            if(v.length()>1&&v.startsWith("\"")&&v.endsWith("\""))v=v.substring(1,v.length()-1);
            if(!Arrays.asList(NAMES).contains(k))continue;
            if(v.length()>2048||!v.matches("[A-Za-z0-9%_+./=:-]+")){
                if(k.equals("auth_token")||k.equals("ct0")||k.equals("twid"))return null;
                continue;
            }
            if(values.put(k,v)!=null)return null;
        }
        String auth=values.get("auth_token"),csrf=values.get("ct0");
        if(auth==null||!auth.matches("[A-Za-z0-9]{20,128}")||csrf==null||!csrf.matches("[A-Za-z0-9]{16,512}"))return null;
        String uid=values.getOrDefault("twid","").replace("%3D","=").replace("%3d","=");
        if(!uid.matches("u=[1-9][0-9]{0,19}"))return null;
        StringJoiner out=new StringJoiner("; ");
        for(String name:NAMES)if(values.containsKey(name))out.add(name+"="+values.get(name));
        return new XSession(out.toString(),csrf,uid.substring(2));
    }
    Request attach(Request request){
        HttpUrl u=request.url();
        if(!u.isHttps()||!"x.com".equals(u.host())||u.port()!=443||!u.username().isEmpty()||!u.password().isEmpty()||!(u.encodedPath().startsWith("/i/api/graphql/")||"POST".equals(request.method())&&u.encodedPath().matches("/i/api/1\\.1/friendships/(?:create|destroy)\\.json")&&request.body() instanceof FormBody))
            throw new IllegalArgumentException("X session host");
        return request.newBuilder().header("Cookie",cookie).header("x-csrf-token",csrf)
            .header("x-twitter-auth-type","OAuth2Session").header("x-twitter-active-user","yes")
            .header("x-twitter-client-language","en").header("Referer","https://x.com/").header("Origin","https://x.com").removeHeader("x-guest-token").build();
    }
}
