package io.nmd29.wvttsbridge.infrastructure;

import io.nmd29.wvttsbridge.narration.Settings;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;

class StvDnsTest {
 public static void main(String[] args)throws Exception {
  AtomicInteger count=new AtomicInteger();
  OkHttpClient fixture=new OkHttpClient.Builder().addInterceptor(chain->{
   count.incrementAndGet();HttpUrl url=chain.request().url();
   if(!url.isHttps()||!"cloudflare-dns.com".equals(url.host())||!"/dns-query".equals(url.encodedPath())||!"A".equals(url.queryParameter("type"))||!"application/dns-json".equals(chain.request().header("Accept"))||!"sangtacviet.com".equals(url.queryParameter("name")))throw new AssertionError("wrong resolver");
   String json="{\"Status\":0,\"TC\":false,\"Question\":[{\"name\":\"sangtacviet.com.\",\"type\":1}],\"Answer\":[{\"type\":1,\"TTL\":300,\"data\":\"127.0.0.1\"},{\"type\":1,\"TTL\":300,\"data\":\"103.82.20.93\"}]}";
   return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/dns-json"),json)).build();
  }).build();
  List<InetAddress> bootstrap=StvDns.bootstrap("cloudflare-dns.com");
  if(bootstrap.size()!=2||!"1.1.1.1".equals(bootstrap.get(0).getHostAddress())||!"1.0.0.1".equals(bootstrap.get(1).getHostAddress()))throw new AssertionError("Cloudflare bootstrap");
  try{StvDns.bootstrap("unrelated.example");throw new AssertionError("bootstrap scope");}catch(UnknownHostException expected){}
  StvDns dns=new StvDns(fixture);
  if(dns.lookup("sangtacviet.com").size()!=1||!"103.82.20.93".equals(dns.lookup("sangtacviet.com").get(0).getHostAddress())||count.get()!=1)throw new AssertionError("cache/public address");
  dns.lookup("localhost");if(StvDns.publicName("192.168.1.2")||StvDns.publicName("foo.local")||StvDns.publicName("localhost")||!StvDns.publicName("index-translate.bilibili.com"))throw new AssertionError("public API DNS scope");if(count.get()!=1)throw new AssertionError("DNS scope");
  for(String ip:Arrays.asList("127.0.0.1","0.0.0.0","192.168.1.2","10.0.0.1","169.254.169.254","::1","evil.example","256.0.0.1")){
   boolean refused=false;try{StvDns.publicIpv4(ip);}catch(Exception e){refused=true;}if(!refused)throw new AssertionError(ip);
  }
  java.io.File dir=Files.createTempDirectory("stv-settings").toFile();
  try{if(!Settings.load(dir).stvDoh||!Settings.load(dir).apiDoh)throw new AssertionError("Cloudflare by default");Settings.setApiDoh(dir,false);if(Settings.load(dir).apiDoh||!Settings.load(dir).stvDoh)throw new AssertionError("independent DNS settings");Settings.setStvDoh(dir,false);if(Settings.load(dir).stvDoh)throw new AssertionError("system DNS preference lost");Settings.setStvDoh(dir,true);Settings.select(dir,Settings.STV);if(!Settings.load(dir).stvDoh)throw new AssertionError("DNS option lost");Settings.select(dir,Settings.INDEX);if(!Settings.load(dir).stvDoh)throw new AssertionError("DNS option lost");}
  finally{Files.deleteIfExists(new java.io.File(dir,"settings.json").toPath());Files.deleteIfExists(dir.toPath());}
  System.out.println("PASS STV scoped DoH, public addresses only, TTL cache, default and explicit preference persistence");
 }
}
