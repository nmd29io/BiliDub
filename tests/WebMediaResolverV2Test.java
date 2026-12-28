package io.nmd29.wvttsbridge.catalog;

import java.util.*;

public final class WebMediaResolverV2Test {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static final String ROOT="https://example.com/root",REF="https://example.com/";
    static WebMediaResolverV2.Candidate candidate(String url,String kind,String ref){return new WebMediaResolverV2.Candidate(url,kind,ref,0);}
    public static void main(String[] args){
        check(WebMediaResolverV2.format(REF+"manifest.m3u8?quality=1").equals("HLS"),"suffix");
        check(WebMediaResolverV2.hint(REF+"get","application/dash+xml").equals("DASH"),"declared MIME");
        check(WebMediaResolverV2.requestHint(REF+"get",Map.of("Accept","*/*, application/vnd.apple.mpegurl;q=0.9")).equals("HLS"),"explicit request hint");
        check(WebMediaResolverV2.requestHint(REF+"get",Map.of("Accept","video/mp4;q=0")).isEmpty(),"excluded MIME");
        check(WebMediaResolverV2.requestHint(REF+"get",Map.of("Accept","application/dash+xml,video/mp4")).isEmpty(),"ambiguous MIME");
        check(WebMediaResolverV2.requestHint(REF+"get",Map.of("Accept","*/*")).isEmpty(),"generic Accept");
        check(WebMediaResolverV2.hint(REF+"segment.m4s","video/mp4").isEmpty(),"fragment");
        check(WebMediaResolverV2.hint(REF+"segment.ts","video/mp4").isEmpty(),"transport fragment");
        WebMediaResolverV2.Registry r=new WebMediaResolverV2.Registry();long epoch=r.epoch();
        check(r.add(epoch,candidate(REF+"manifest","HLS",REF)),"first candidate");
        check(r.add(epoch,candidate(REF+"manifest","HLS","")),"duplicate");
        check(r.snapshot().size()==1&&r.get(epoch,REF+"manifest").referrer.isEmpty(),"restrictive context wins");
        for(int i=0;i<30;i++)r.add(epoch,candidate(REF+i+".mp4","file",REF));
        check(r.snapshot().size()==24,"candidate limit");
        r.reset();
        check(!r.add(epoch,candidate(REF+"old.mp4","file",REF))&&r.get(epoch,REF+"manifest")==null&&r.snapshot().isEmpty(),"navigation invalidation");
        check(r.add(r.epoch(),candidate(REF+"new.mp4","file",REF)),"new navigation");
        WebMediaResolverV2.FrameQueue q=new WebMediaResolverV2.FrameQueue(ROOT);
        q.offer(List.of(ROOT,REF+"a","https://other.example/player",REF+"a"),0);
        WebMediaResolverV2.Frame a=q.next();
        check(a!=null&&a.depth==1&&a.url.equals(REF+"a"),"same origin, duplicate and root cycle");
        q.offer(List.of(REF+"b",ROOT),a.depth);
        WebMediaResolverV2.Frame b=q.next();q.offer(List.of(REF+"c"),b.depth);
        WebMediaResolverV2.Frame c=q.next();q.offer(List.of(REF+"too-deep"),c.depth);
        check(c.depth==3&&q.next()==null,"depth cap");
        q=new WebMediaResolverV2.FrameQueue(ROOT);
        List<String> many=new ArrayList<>();for(int i=0;i<20;i++)many.add(REF+"f"+i);
        q.offer(many,0);int count=0;while(q.next()!=null)count++;
        check(count==6,"global frame cap");
        check(!q.inScope("https://other.example/player")&&!q.inScope("http://example.com/player"),"redirect scope");
        System.out.println("PASS Web Media Resolver v2 MIME, fragments, candidate limit, navigation epoch, context conflict, nested frame and scope bounds");
    }
}
