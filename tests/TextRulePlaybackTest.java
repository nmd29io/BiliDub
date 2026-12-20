package io.nmd29.wvttsbridge;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;
final class TextRulePlaybackTest {
    public static void main(String[] args)throws Exception{
        AtomicLong now=new AtomicLong(100);
        AdaptivePlaybackTest.Output out=new AdaptivePlaybackTest.Output();
        Map<String,Integer> count=new ConcurrentHashMap<>();
        Playback.Renderer renderer=new Playback.Renderer(){
            public byte[] render(String l,JSONArray a,java.util.function.Consumer<String> c)throws Exception{return renderContext(l,a,null,c,SpeechTextRules.create(false,"",false,""));}
            public byte[] renderContext(String l,JSONArray a,CueContext ctx,java.util.function.Consumer<String> c,SpeechTextRules r)throws Exception{
                String raw=a.getString(0);c.accept(raw);count.merge(raw,1,Integer::sum);
                return SpeechSyncTest.wav(1000);
            }
        };
        Playback p=new Playback(renderer,out,now::get,null);
        try{
            String id=p.load("zh",new JSONArray("[[0,1,\"đang đọc\"],[2,3,\"binh tuyến\"],[4,6,\"không đổi\"]]"));
            p.sync(AdaptivePlaybackTest.state(id,1,0,true,false,false,1));
            AdaptivePlaybackTest.waitFor(()->out.current==0&&count.size()==3);
            int stops=out.stops;
            p.setTextRules(SpeechTextRules.create(false,"",true,"binh tuyến => wave lính"),false);
            AdaptivePlaybackTest.waitFor(()->count.getOrDefault("binh tuyến",0)==2);
            SpeechSyncTest.check(out.current==0&&out.stops==stops,"active voice retained");
            SpeechSyncTest.check(count.get("không đổi")==1,"unaffected cache retained");
            SpeechTextRulesTest.eq(p.row(id,1).text,"wave lính");
            p.setTextRules(SpeechTextRules.create(false,"",false,""),false);
            AdaptivePlaybackTest.waitFor(()->count.getOrDefault("binh tuyến",0)==3);
            SpeechTextRulesTest.eq(p.row(id,1).text,"binh tuyến");
            SpeechSyncTest.check(out.current==0&&out.stops==stops,"original preserved");
            System.out.println("PASS selective audio invalidation, raw translation and active narration");
        }finally{p.close();}
    }
}
