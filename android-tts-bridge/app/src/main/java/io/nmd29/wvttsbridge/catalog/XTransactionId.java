package io.nmd29.wvttsbridge.catalog;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.regex.*;

/** Native implementation of the public X page's transaction header, based on QuaX
 * and XClientTransaction (MIT). Only reads static first-party sources. */
final class XTransactionId {
    interface Fetch { String text(String url)throws Exception; }
    private static final Pattern ENTRY=Pattern.compile("[\"'](https://abs\\.twimg\\.com/[^\"']+/entry-client[\\w-]*\\.js)[\"']");
    private static final Pattern IMPORT=Pattern.compile("from\\s*[\"'`]([./\\w-]+\\.js)[\"'`]");
    private static final Pattern SIGN=Pattern.compile("import\\(\\s*[\"'`]([./\\w-]+\\.js)[\"'`]\\s*\\)\\.then\\(\\s*\\(?(\\w+)\\)?\\s*=>\\s*\\2\\.default\\(\\)\\s*\\)");
    private static final Pattern INDICES=Pattern.compile("\\(\\w\\[(\\d{1,2})\\],\\s*16\\)");
    private static final SecureRandom RANDOM=new SecureRandom();
    final byte[] key;final String animation;
    private XTransactionId(byte[] key,String animation){this.key=key;this.animation=animation;}
    static XTransactionId fetch(Fetch f)throws Exception{
        String home=f.text("https://x.com/home");
        String entry=match(ENTRY,home);
        String entryText=f.text(asset(entry));
        Matcher imports=IMPORT.matcher(entryText);
        Set<String> seen=new HashSet<>();
        while(imports.find()&&seen.size()<12){
            String url=asset(new URI(entry).resolve(imports.group(1)).toString());
            if(!seen.add(url))continue;
            String module=f.text(url);Matcher sign=SIGN.matcher(module);
            if(sign.find())return fromSources(home,f.text(asset(new URI(url).resolve(sign.group(1)).toString())));
        }
        throw new IOException("X signing module unavailable");
    }
    static String asset(String url)throws Exception{
        URI u=new URI(url);
        if(!"https".equals(u.getScheme())||!"abs.twimg.com".equals(u.getHost())||u.getUserInfo()!=null||u.getFragment()!=null||u.getQuery()!=null||(u.getPort()!=-1&&u.getPort()!=443)||!u.getPath().startsWith("/x-web/")||!u.getPath().endsWith(".js"))throw new IOException("X asset origin");
        return url;
    }
    private static String match(Pattern p,String s)throws IOException{Matcher m=p.matcher(s);if(!m.find())throw new IOException("X signing data unavailable");return m.group(1);}
    static XTransactionId fromSources(String html,String js)throws Exception{
        byte[] key=Base64.getDecoder().decode(match(Pattern.compile("<meta[^>]*name=[\"']twitter-site-verification[\"'][^>]*content=[\"']([A-Za-z0-9+/=]+)[\"']"),html));
        if(key.length<6||key.length>128)throw new IOException("X signing key shape");
        Matcher m=INDICES.matcher(js);List<Integer> indices=new ArrayList<>();
        while(m.find()&&indices.size()<16){int i=Integer.parseInt(m.group(1));if(i>=key.length)throw new IOException("X signing index");indices.add(i);}
        if(indices.size()<2||indices.size()>8)throw new IOException("X signing indices");
        int row=(key[indices.get(0)]&255)%16;long product=1;
        for(int i=1;i<indices.size();i++)product*=((key[indices.get(i)]&255)%16);
        int frame=(key[5]&255)%4;
        String svg=match(Pattern.compile("(?s)<svg[^>]*id=[\"']loading-x-anim-"+frame+"[\"'][^>]*>(.*?)</svg>"),html);
        Matcher paths=Pattern.compile("<path[^>]*\\sd=[\"']([^\"']+)[\"']").matcher(svg);
        if(!paths.find()||!paths.find())throw new IOException("X signing frame");
        String d=paths.group(1);if(d.length()<10)throw new IOException("X signing path");
        List<int[]> frames=new ArrayList<>();
        for(String part:d.substring(9).split("C")){
            String clean=part.replaceAll("[^0-9]+"," ").trim();if(clean.isEmpty())continue;
            String[] arr=clean.split(" +");int[] a=new int[arr.length];for(int i=0;i<a.length;i++)a[i]=Integer.parseInt(arr[i]);frames.add(a);
        }
        if(row>=frames.size()||frames.get(row).length!=11)throw new IOException("X signing frame row");
        return new XTransactionId(key,animation(frames.get(row),Math.round(product/10.0)*10.0/4096.0));
    }
    private static double round2(double d){return Math.copySign(Math.round(Math.abs(d)*100)/100.0,d);}
    private static double bezier(double a,double b,double t){return 3*a*(1-t)*(1-t)*t+3*b*(1-t)*t*t+t*t*t;}
    private static double curve(double[] c,double x){
        if(x<=0)return (c[0]>0?c[1]/c[0]:c[1]==0&&c[2]>0?c[3]/c[2]:0)*x;
        if(x>=1)return 1+(c[2]<1?(c[3]-1)/(c[2]-1):c[2]==1&&c[0]<1?(c[1]-1)/(c[0]-1):0)*(x-1);
        double low=0,high=1,t=.5;for(int i=0;i<64;i++){t=(low+high)/2;double est=bezier(c[0],c[2],t);if(Math.abs(est-x)<.00001)break;if(est<x)low=t;else high=t;}
        return bezier(c[1],c[3],t);
    }
    private static String animation(int[] f,double target){
        double[] c=new double[4];for(int i=0;i<4;i++){double min=i%2==1?-1:0;c[i]=round2(f[7+i]*(1-min)/255.0+min);}
        double v=curve(c,target);StringBuilder out=new StringBuilder();
        for(int i=0;i<3;i++)out.append(Long.toHexString(Math.round(Math.max(0,Math.min(255,f[i]*(1-v)+f[i+3]*v)))));
        double rad=Math.floor(f[6]*300/255.0+60)*v*Math.PI/180;
        double[] matrix={Math.cos(rad),-Math.sin(rad),Math.sin(rad),Math.cos(rad)};
        for(double q:matrix)out.append(hexFraction(Math.abs(round2(q))));
        return out.append("00").toString();
    }
    private static String hexFraction(double x){
        if(x==0)return "";
        StringBuilder s=new StringBuilder(Long.toHexString((long)x));double frac=x-(long)x;
        for(int n=0;n<32&&frac>0;n++){frac*=16;int i=(int)frac;frac-=i;s.append(Integer.toHexString(i));}
        return s.toString();
    }
    String id(String method,String path,long now)throws Exception{
        int time=(int)(now/1000-1682924400L);
        byte[] hash=MessageDigest.getInstance("SHA-256").digest((method+"!"+path+"!"+time+"obfiowerehiring"+animation).getBytes(StandardCharsets.UTF_8));
        byte[] payload=new byte[key.length+22];int random=RANDOM.nextInt(256);payload[0]=(byte)random;
        for(int i=0;i<key.length;i++)payload[i+1]=(byte)(key[i]^random);
        for(int i=0;i<4;i++)payload[key.length+1+i]=(byte)(((time>>>(8*i))&255)^random);
        for(int i=0;i<16;i++)payload[key.length+5+i]=(byte)(hash[i]^random);
        payload[payload.length-1]=(byte)(3^random);
        return Base64.getEncoder().withoutPadding().encodeToString(payload);
    }
}
