package io.nmd29.wvttsbridge.catalog;

import java.util.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

final class PlatformSnapshotTest {
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        long now=System.currentTimeMillis();
        List<VideoListItem> x=Arrays.asList(new XTimeline.Row("Video\nAuthor · 1:02:03","https://x.com/i/status/123456/video/1","","https://pbs.twimg.com/media/abc.jpg","alice","Alice","https://pbs.twimg.com/profile_images/123/a.jpg"),XTimeline.Row.account("Alice","alice"));
        PlatformSnapshot s=new PlatformSnapshot(x,"cursor++/=",1,-42,now,Collections.emptyList(),"");
        byte[] data=s.encode();
        PlatformSnapshot restored=PlatformSnapshot.decode(data,true,now);
        check(restored.rows.size()==2&&restored.rows.get(1).handle().equals("alice")&&restored.first==1&&restored.top==-42&&restored.cursor.equals("cursor++/="),"X snapshot roundtrip");
        check(restored.rows.get(0).cover().equals(x.get(0).cover()),"thumbnail retained");
        check(restored.rows.get(0).durationLabel().equals("1:02:03")&&restored.rows.get(1).durationLabel().isEmpty(),"cached X video duration, no account badge");
        check(new XTimeline.Row("No length\nAuthor","https://x.com/i/status/123456/video/1","","").durationLabel().isEmpty(),"unknown X duration stays hidden");
        check(restored.rows.get(0).authorKey().equals("alice"),"X video author identity retained");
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
        List<VideoListItem> b=Collections.singletonList(new BiliFeed.Item("BV1234567890","Video","Author","","1:00","123","456",5,"99","https://i0.hdslb.com/bfs/face/a.jpg"));
        PlatformSnapshot library=new PlatformSnapshot(b,"2",0,0,now,Collections.singletonList(new CatalogPort.Folder("123","Saved")),"123");
        PlatformSnapshot copy=PlatformSnapshot.decode(library.encode(),false,now);
        check(copy.folder.equals("123")&&copy.folders.size()==1&&copy.rows.get(0).key().equals("BV1234567890"),"Bilibili library roundtrip");
        check(copy.rows.get(0).authorKey().equals("99"),"Bili author filter identity retained");
        System.out.println("PASS persistent platform snapshots, account scope, cursor, scroll, TTL and URL safety");
    }
}
