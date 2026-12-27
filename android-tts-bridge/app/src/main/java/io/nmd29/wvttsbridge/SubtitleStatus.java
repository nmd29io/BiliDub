package io.nmd29.wvttsbridge;

import android.content.Context;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Account and exact BV/aid/CID/part scope. URLs are short-lived memory hints, never persisted. */
final class SubtitleStatus {
    static final long HAS_TTL=24*60*60*1000L,NONE_TTL=20*60*1000L,URL_TTL=2*60*1000L;
    private static final LinkedHashMap<String,Record> MEMORY=new LinkedHashMap<>(16,.75f,true);
    static final class Record {
        final String bvid,aid,cid;final int part,state;final long time,epoch;
        final BiliSubtitle.Availability hint;
        Record(TrackInfo i,BiliSubtitle.Availability a,long epoch){this(i.bvid,i.aid,i.cid,i.part,a.state,System.currentTimeMillis(),epoch,a);}
        Record(String b,String a,String c,int p,int s,long t,long e,BiliSubtitle.Availability h){bvid=b;aid=a;cid=c;part=p;state=s;time=t;epoch=e;hint=h;}
        boolean fresh(long now){return FeedCache.usable(epoch)&&time<=now&&now-time<=(state==BiliSubtitle.Availability.HAS?HAS_TTL:NONE_TTL);}
        boolean matches(String a,String c,int p){return part==p&&(a.isEmpty()||aid.equals(a))&&(c.isEmpty()||cid.equals(c));}
        BiliSubtitle.Availability playbackHint(){
            if(state==BiliSubtitle.Availability.NONE)return new BiliSubtitle.Availability(state,"",Collections.emptyList());
            return System.currentTimeMillis()-time<=URL_TTL?hint:null;
        }
    }
    private static String key(String scope,String bvid,int part){return CueContext.hash("subtitle-status-v1",scope,bvid,Integer.toString(part));}
    private static synchronized Record memory(String key){Record r=MEMORY.get(key);if(r!=null&&!r.fresh(System.currentTimeMillis())){MEMORY.remove(key);return null;}if(r!=null&&r.hint!=null&&System.currentTimeMillis()-r.time>URL_TTL){r=new Record(r.bvid,r.aid,r.cid,r.part,r.state,r.time,r.epoch,null);MEMORY.put(key,r);}return r;}
    private static synchronized void remember(String key,Record r){MEMORY.put(key,r);while(MEMORY.size()>512)MEMORY.remove(MEMORY.keySet().iterator().next());}
    static int state(String scope,VideoListItem row){return row instanceof BiliFeed.Item?state(scope,(BiliFeed.Item)row):-1;}
    static int state(String scope,BiliFeed.Item i){Record r=memory(key(scope,i.id,1));return r!=null&&r.matches(i.aid,i.cid,1)?r.state:BiliSubtitle.Availability.UNKNOWN;}
    static Record read(Context c,String scope,String b,String a,String cid,int part){
        String k=key(scope,b,part);Record r=memory(k);
        if(r!=null)return r.matches(a,cid,part)?r:null;
        long epoch=FeedCache.epoch();
        try{
            byte[] bytes=FeedCache.subtitleStatus(c,k);if(bytes==null)return null;
            JSONObject j=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            int state=j.getInt("state");if(state!=BiliSubtitle.Availability.HAS&&state!=BiliSubtitle.Availability.NONE)return null;
            r=new Record(j.getString("bv"),j.getString("aid"),j.getString("cid"),j.getInt("part"),state,j.getLong("time"),epoch,null);
            if(!r.bvid.equals(b)||!r.aid.matches("[1-9][0-9]{0,19}")||!r.cid.matches("[1-9][0-9]{0,19}")||!r.matches(a,cid,part)||!r.fresh(System.currentTimeMillis()))return null;
            remember(k,r);return r;
        }catch(Exception e){return null;}
    }
    static void save(Context c,String scope,TrackInfo i,BiliSubtitle.Availability a,long epoch){
        if(a.state==BiliSubtitle.Availability.UNKNOWN||!FeedCache.usable(epoch)||!scope.equals(BiliAccountStore.feedScope(c)))return;
        Record r=new Record(i,a,epoch);String k=key(scope,i.bvid,i.part);remember(k,r);
        try{JSONObject j=new JSONObject().put("bv",i.bvid).put("aid",i.aid).put("cid",i.cid).put("part",i.part).put("state",r.state).put("time",r.time);
            FeedCache.subtitleStatus(c,k,j.toString().getBytes(StandardCharsets.UTF_8),epoch);
        }catch(Exception ignored){}
    }
}
