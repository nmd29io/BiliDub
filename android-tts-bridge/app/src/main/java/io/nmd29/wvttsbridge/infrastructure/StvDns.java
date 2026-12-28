package io.nmd29.wvttsbridge.infrastructure;

import io.nmd29.wvttsbridge.narration.Softsub;

import java.net.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import okhttp3.*;
import org.json.*;

/** Scoped DNS-over-HTTPS for the selected translation endpoint(s).
 * The HTTPS connection retains its original host, SNI and certificate verification.
 */
public final class StvDns implements Dns {
    static final String RESOLVER_HOST="cloudflare-dns.com";
    static final String ENDPOINT="https://"+RESOLVER_HOST+"/dns-query";
    private final OkHttpClient resolver;private final Predicate<String> allowed;
    private volatile Call activeCall;
    private static final Map<String,Entry> cache=new LinkedHashMap<>();
    private static final class Entry {
        final List<InetAddress> addresses;final long until;
        Entry(List<InetAddress> addresses,long seconds){this.addresses=Collections.unmodifiableList(new ArrayList<>(addresses));until=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);}
    }
    public StvDns(){this(StvDns::stv);}
    public StvDns(String hostname){this(host->hostname.equalsIgnoreCase(host)&&publicName(host));}
    private StvDns(Predicate<String> allowed){this(new OkHttpClient.Builder().dns(StvDns::bootstrap).callTimeout(6,TimeUnit.SECONDS).connectTimeout(4,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build(),allowed);}
    static boolean publicName(String host){return host.contains(".")&&!host.matches("[0-9.]+")&&!host.contains(":")&&!host.endsWith(".local")&&!host.endsWith(".localhost")&&!host.endsWith(".internal")&&!host.endsWith(".lan")&&!host.endsWith(".home.arpa");}
    /** Avoid depending on system DNS to locate the resolver itself, retaining its TLS hostname. */
    static List<InetAddress> bootstrap(String hostname)throws UnknownHostException{
        if(!RESOLVER_HOST.equalsIgnoreCase(hostname))throw new UnknownHostException(hostname);
        return Arrays.asList(InetAddress.getByAddress(new byte[]{1,1,1,1}),
                             InetAddress.getByAddress(new byte[]{1,0,0,1}));
    }
    public StvDns(OkHttpClient resolver){this(resolver,StvDns::stv);}
    private StvDns(OkHttpClient resolver,Predicate<String> allowed){this.resolver=resolver;this.allowed=allowed;}
    public void cancel(){NetworkCleanup.cancelSnapshot(resolver,activeCall);}
    public static boolean stv(String host){return Softsub.STV_PRIMARY.equals(host)||Softsub.STV_BACKUP.equals(host);}
    // Parse an IPv4 literal without ever doing a secondary name resolution.
    static InetAddress publicIpv4(String ip)throws Exception {
        String[] parts=ip.split("\\.",-1);if(parts.length!=4)throw new IOException("Invalid IPv4");
        byte[] address=new byte[4];int[] n=new int[4];
        for(int i=0;i<4;i++){if(!parts[i].matches("(0|[1-9][0-9]{0,2})"))throw new IOException("Invalid IPv4");n[i]=Integer.parseInt(parts[i]);if(n[i]>255)throw new IOException("Invalid IPv4");address[i]=(byte)n[i];}
        int a=n[0],b=n[1],c=n[2];
        if(a==0||a==10||a==127||a>=224||a==169&&b==254||a==172&&b>=16&&b<=31||a==192&&(b==168||b==0||b==2)||a==100&&b>=64&&b<=127||a==198&&(b==18||b==19||b==51&&c==100)||a==203&&b==0&&c==113)throw new IOException("Non-public DNS answer");
        return InetAddress.getByAddress(address);
    }
    @Override public List<InetAddress> lookup(String hostname)throws UnknownHostException {
        if(!allowed.test(hostname))return Dns.SYSTEM.lookup(hostname);
        if(Thread.currentThread().isInterrupted())throw new UnknownHostException("DoH cancelled");
        synchronized(cache){Entry e=cache.get(hostname);if(e!=null&&System.nanoTime()<e.until)return e.addresses;}
        try{
            HttpUrl url=HttpUrl.parse(ENDPOINT).newBuilder().addQueryParameter("name",hostname).addQueryParameter("type","A").build();
            Request req=new Request.Builder().url(url).header("Accept","application/dns-json").build();
            Call call=resolver.newCall(req);activeCall=call;
            try(Response response=call.execute()){
                if(!response.isSuccessful())throw new IOException("Cloudflare DNS HTTP "+response.code());
                if(response.body()==null||response.body().source().request(65537))throw new IOException("Invalid DNS response size");
                JSONObject json=new JSONObject(response.body().string());
                if(json.optInt("Status",-1)!=0||json.optBoolean("TC"))throw new IOException("Cloudflare DNS status "+json.optInt("Status",-1));
                JSONArray questions=json.getJSONArray("Question");JSONObject question=questions.getJSONObject(0);
                if(questions.length()!=1||!hostname.equalsIgnoreCase(question.getString("name").replaceFirst("\\.$",""))||question.getInt("type")!=1)throw new IOException("Mismatched DNS question");
                JSONArray answers=json.getJSONArray("Answer");List<InetAddress> addresses=new ArrayList<>();long ttl=300;
                for(int i=0;i<answers.length();i++){
                    JSONObject answer=answers.getJSONObject(i);
                    if(answer.optInt("type")!=1)continue;
                    try{InetAddress ip=publicIpv4(answer.getString("data"));if(!addresses.contains(ip))addresses.add(ip);ttl=Math.min(ttl,Math.max(0,answer.optLong("TTL",0)));}catch(Exception ignored){}
                    if(addresses.size()>=8)break;
                }
                if(addresses.isEmpty())throw new IOException("Không có địa chỉ IPv4 công cộng");
                Entry entry=new Entry(addresses,ttl);
                synchronized(cache){cache.put(hostname,entry);while(cache.size()>64)cache.remove(cache.keySet().iterator().next());}
                BridgeLog.add("Dịch · DNS Cloudflare · "+hostname+" → "+addresses.get(0).getHostAddress());
                return entry.addresses;
            }finally{if(activeCall==call)activeCall=null;}
        }catch(Exception e){
            UnknownHostException failure=new UnknownHostException("DNS Cloudflare · "+hostname+" · "+Softsub.reason(e));failure.initCause(e);throw failure;
        }
    }
}
