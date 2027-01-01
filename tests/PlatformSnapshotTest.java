package io.nmd29.wvttsbridge.catalog;

import java.util.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

final class PlatformSnapshotTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        long now=System.currentTimeMillis();
        List<VideoListItem> x=Arrays.asList(new XTimeline.Row("Video\nAuthor · 1:02:03","https://x.com/i/status/123456/video/1","","https://pbs.twimg.com/media/abc.jpg","alice","Alice","https://pbs.twimg.com/profile_images/123/a.jpg",12345),XTimeline.Row.account("Alice","alice"));
        PlatformSnapshot s=new PlatformSnapshot(x,"cursor++/=",1,-42,now,Collections.emptyList(),"");
        byte[] data=s.encode();
        PlatformSnapshot restored=PlatformSnapshot.decode(data,true,now);
        check(restored.rows.size()==2&&restored.rows.get(1).handle().equals("alice")&&restored.first==1&&restored.top==-42&&restored.cursor.equals("cursor++/="),"X snapshot roundtrip");
        check(restored.rows.get(0).cover().equals(x.get(0).cover()),"thumbnail retained");
        check(restored.rows.get(0).durationLabel().equals("1:02:03")&&restored.rows.get(1).durationLabel().isEmpty(),"cached X video duration, no account badge");
        check(new XTimeline.Row("No length\nAuthor","https://x.com/i/status/123456/video/1","","").durationLabel().isEmpty(),"unknown X duration stays hidden");
        check(restored.rows.get(0).authorKey().equals("alice"),"X video author identity retained");
        check(restored.rows.get(0).viewCount()==12345&&restored.rows.get(1).viewCount()==-1&&restored.rows.get(0).detail().startsWith("Alice · 12,3K lượt xem"),"X exact views survive cached feed");
        for(int length:new int[]{4,7}){
            JSONObject legacy=new JSONObject(new String(data,StandardCharsets.UTF_8));
            JSONArray rows=legacy.getJSONArray("rows");
            for(int i=0;i<rows.length();i++){JSONArray row=rows.getJSONArray(i);while(row.length()>length)row.remove(row.length()-1);}
            PlatformSnapshot previousX=PlatformSnapshot.decode(legacy.toString().getBytes(StandardCharsets.UTF_8),true,now);
            check(previousX.rows.get(0).viewCount()==-1&&previousX.rows.get(0).durationLabel().equals("1:02:03")&&previousX.rows.get(1).handle().equals("alice"),"legacy X snapshots stay readable");
        }
        check(PlatformSnapshot.decode(data,true,now+8L*24*60*60*1000)==null,"expiry");
        String key=PlatformSnapshot.key("x","account-A","FOR_YOU","","");
        check(!key.equals(PlatformSnapshot.key("x","account-B","FOR_YOU","","")),"account isolation");
        check(!key.equals(PlatformSnapshot.key("bili","account-A","FOR_YOU","","")),"platform isolation");
        check(!key.equals(PlatformSnapshot.key("x","account-A","FOLLOWING","","")),"mode isolation");
        check(!PlatformSnapshot.key("bili","account-A","SAVED","","1").equals(PlatformSnapshot.key("bili","account-A","SAVED","","2")),"folder isolation");
        JSONObject tampered=new JSONObject(new String(data,StandardCharsets.UTF_8));
        tampered.getJSONArray("rows").getJSONArray(0).put(1,"https://video.twimg.com/secret.mp4?token=abc");
        boolean rejected=false;try{PlatformSnapshot.decode(tampered.toString().getBytes(StandardCharsets.UTF_8),true,now);}catch(Exception e){rejected=true;}
        check(rejected,"reject playback URL");
        long published=now/1000-4*86400;
        List<VideoListItem> b=Collections.singletonList(new BiliFeed.Item("BV1234567890","Video","Author","","1:00","123","456",8081,"99","https://i0.hdslb.com/bfs/face/a.jpg",published));
        PlatformSnapshot library=new PlatformSnapshot(b,"2",0,0,now,Collections.singletonList(new CatalogPort.Folder("123","Saved")),"123");
        PlatformSnapshot copy=PlatformSnapshot.decode(library.encode(),false,now);
        check(copy.folder.equals("123")&&copy.folders.size()==1&&copy.rows.get(0).key().equals("BV1234567890"),"Bilibili library roundtrip");
        check(copy.rows.get(0).authorKey().equals("99"),"Bili author filter identity retained");
        check(((BiliFeed.Item)copy.rows.get(0)).published==published&&((BiliFeed.Item)copy.rows.get(0)).views==8081,
            "Bili publication and exact views survive cached feed");
        check(copy.rows.get(0).detail().startsWith("Author · 8,1K lượt xem · 4 ngày trước"),"author ahead of compact views and date");
        // Pre-183 snapshots have ten columns. Missing publication remains unknown.
        JSONObject old=new JSONObject(new String(library.encode(),StandardCharsets.UTF_8));
        old.getJSONArray("rows").getJSONArray(0).remove(10);
        PlatformSnapshot previous=PlatformSnapshot.decode(old.toString().getBytes(StandardCharsets.UTF_8),false,now);
        check(((BiliFeed.Item)previous.rows.get(0)).published==0&&((BiliFeed.Item)previous.rows.get(0)).views==8081,"old snapshot stays readable");
        JSONObject popular=new JSONObject().put("code",0).put("data",new JSONObject().put("no_more",true)
            .put("list",new JSONArray().put(new JSONObject().put("bvid","BV1234567890").put("title","Popular")
            .put("pubdate",published).put("stat",new JSONObject().put("view",3736642)))));
        BiliFeed.Item item=BiliFeed.parse(BiliFeed.Mode.POPULAR,popular,1).items.get(0);
        check(item.published==published&&item.views==3736642&&item.detail().startsWith("3,7M lượt xem · 4 ngày trước"),"popular publication and count");
        popular.getJSONObject("data").getJSONArray("list").getJSONObject(0).put("pubdate",0).put("pub_time",published);
        check(BiliFeed.parse(BiliFeed.Mode.POPULAR,popular,1).items.get(0).published==published,"zero pubdate falls back to pub_time");
        check(BiliFeed.compactViews(-1).isEmpty()&&BiliFeed.compactViews(0).equals("0")&&BiliFeed.compactViews(999).equals("999"),"unknown and small views");
        check(BiliFeed.compactViews(1000).equals("1K")&&BiliFeed.compactViews(20104).equals("20,1K")&&BiliFeed.compactViews(999999).equals("1M"),"K rounding and promotion");
        check(BiliFeed.compactViews(1351887).equals("1,4M")&&BiliFeed.compactViews(1_250_000_000L).equals("1,3B"),"millions and billions");
        JSONObject archive=new JSONObject().put("bvid","BV1234567890").put("title","Following")
            .put("duration_text","1:08").put("stat",new JSONObject().put("play","1.2万"));
        JSONObject modules=new JSONObject().put("module_dynamic",new JSONObject().put("major",new JSONObject().put("archive",archive)))
            .put("module_author",new JSONObject().put("name","Creator").put("pub_ts",published));
        JSONObject dynamic=new JSONObject().put("type","DYNAMIC_TYPE_AV").put("modules",modules);
        JSONObject following=new JSONObject().put("code",0).put("data",new JSONObject().put("items",new JSONArray().put(dynamic)));
        BiliFeed.Item followed=BiliFeed.parse(BiliFeed.Mode.FOLLOWING,following,1).items.get(0);
        check(followed.views==12000&&followed.detail().startsWith("Creator · 12K lượt xem · 4 ngày trước"),"following compact Chinese views");
        PlatformSnapshot followedCache=new PlatformSnapshot(Collections.singletonList(followed),"",0,0,now,Collections.emptyList(),"");
        check(PlatformSnapshot.decode(followedCache.encode(),false,now).rows.get(0).detail().startsWith("Creator · 12K lượt xem"),"following count survives account cache");
        check(BiliFeed.views(new JSONObject().put("stat",new JSONObject().put("play","135.2万")))==1352000,"million views");
        check(BiliFeed.views(new JSONObject().put("stat",new JSONObject().put("play","1.3亿")))==130000000,"hundred million views");
        check(BiliFeed.parseViewCount("1.2萬")==12000&&BiliFeed.parseViewCount("1.2億")==120000000,"traditional units");
        check(BiliFeed.parseViewCount("8081")==8081&&BiliFeed.parseViewCount("0")==0&&BiliFeed.parseViewCount(0)==0,"integer and genuine zero");
        check(BiliFeed.parseViewCount("--")==-1&&BiliFeed.parseViewCount(null)==-1&&BiliFeed.parseViewCount("NaN")==-1&&BiliFeed.parseViewCount("-1万")==-1&&BiliFeed.parseViewCount("9999999999999999999亿")==-1,"unknown, malformed and overflow");
        check(BiliFeed.views(new JSONObject().put("stat",new JSONObject().put("view",0).put("play","1.2万")))==0,"exact count takes priority");
        check(BiliFeed.views(new JSONObject().put("stat",new JSONObject().put("view","--")).put("play",8081))==8081,"valid fallback count");
        archive.getJSONObject("stat").put("play","--");
        followed=BiliFeed.parse(BiliFeed.Mode.FOLLOWING,following,1).items.get(0);
        check(followed.views==-1&&!followed.detail().contains("lượt xem"),"unknown following count omitted");
        System.out.println("PASS persistent platform snapshots, account scope, cursor, scroll, TTL, following views and URL safety");
    }
}
