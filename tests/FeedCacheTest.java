package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.runtime.PiperModels;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.json.*;
final class FeedCacheTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception{
   String scope="test-account",query="游戏";
   String guest=FeedCache.key("guest",BiliFeed.Mode.SEARCH,query);
   String account=FeedCache.key(scope,BiliFeed.Mode.SEARCH,query);
   check(!guest.equals(account),"isolate account");
   check(!account.equals(FeedCache.key(scope,BiliFeed.Mode.SEARCH,"another")),"query isolation");
   check(!account.equals(FeedCache.key(scope,BiliFeed.Mode.FOLLOWING,query)),"mode isolation");
   List<BiliFeed.Item> items=Arrays.asList(new BiliFeed.Item("BV1hLUhzVEgE","中文","author","https://i0.hdslb.com/a.jpg","1:05","123","456"),
     new BiliFeed.Item("BV1v3y6zAEnF","video","author","https://i0.hdslb.com/b.jpg",""));
   long now=System.currentTimeMillis();
   FeedCache.Snapshot snapshot=new FeedCache.Snapshot(items,"cursor_123",3,true,1,-15,now);
   FeedCache.Snapshot restored=FeedCache.Snapshot.parse(snapshot.json());
   check(restored.items.size()==2&&restored.page==3&&restored.more&&restored.cursor.equals("cursor_123"),"pagination restored");
   check(restored.items.get(0).cid.equals("456")&&restored.items.get(0).aid.equals("123"),"CID roundtrip");
   JSONObject legacy=snapshot.json();JSONArray old=legacy.getJSONArray("items").getJSONArray(0);old.remove(6);old.remove(5);check(FeedCache.Snapshot.parse(legacy).items.get(0).cid.isEmpty(),"legacy feed remains readable");
   check(restored.first==1&&restored.top==-15&&restored.updated==now,"scroll and timestamp preserved");
   check(restored.stale(now+16*60*1000)&&!restored.expired(now+16*60*1000),"stale is available");
   check(restored.expired(now+8L*24*3600*1000),"expired snapshots rejected");
   Map<String,String> titles=new HashMap<>();titles.put(items.get(0).id,"Tiêu đề dịch");
   FeedCache.Snapshot session=new FeedCache.Snapshot(items,"cursor_123",3,true,1,-15,now,titles,"translator-A","2 video");
   titles.clear();
   check("Tiêu đề dịch".equals(session.titles.get(items.get(0).id))&&session.titleProfile.equals("translator-A")&&session.presentation.equals("2 video"),"in-memory handoff preserves translated title and status");
   FeedCache.Snapshot disk=FeedCache.Snapshot.parse(session.json());
   check(disk.titles.isEmpty()&&disk.titleProfile.isEmpty()&&disk.presentation.isEmpty()&&disk.first==1&&disk.top==-15,"UI handoff is transient, existing disk schema unchanged");
   JSONObject bad=snapshot.json();bad.getJSONArray("items").getJSONArray(0).put(3,"https://evil.test/cover.jpg");
   check(FeedCache.Snapshot.parse(bad).items.get(0).cover.isEmpty(),"cached cover validated");
   File tmp=Files.createTempDirectory("feed-cache").toFile();
   try{
     byte[] bytes=snapshot.json().toString().getBytes("UTF-8");
     FeedCache.writeBlob(tmp,account,bytes,2048,2);
     check(Arrays.equals(bytes,FeedCache.readBlob(tmp,account,2048)),"disk snapshot roundtrip");
     check(FeedCache.readBlob(tmp,account,1)==null,"bounded reads");
     FeedCache.writeBlob(tmp,guest,new byte[20],2048,2);
     FeedCache.writeBlob(tmp,FeedCache.key(scope,BiliFeed.Mode.POPULAR,""),new byte[20],2048,2);
     check(tmp.listFiles().length<=2,"bounded entry count");
     FeedCache.writeBlob(tmp,"../unsafe",bytes,2048,2);check(!new File(tmp,"../unsafe").exists(),"path traversal rejected");
   }finally{PiperModels.erase(tmp);}
   System.out.println("PASS feed snapshot, account/query isolation, scroll/cursor restore, stale/expiry, bounded disk and cover validation");
 }
}
