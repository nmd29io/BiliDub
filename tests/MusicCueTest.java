package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.catalog.BiliSource;
import org.json.*;
import java.util.concurrent.atomic.*;
class MusicCueTest {
 static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
 static void waitFor(java.util.function.BooleanSupplier test)throws Exception{for(int i=0;i<300&&!test.getAsBoolean();i++)Thread.sleep(5);check(test.getAsBoolean(),"timeout");}
 public static void main(String[] args)throws Exception{
  for(String s:new String[]{"♪ 今天很开心 ♪","♫ 夜色","歌词","【音乐】","（背景音乐）","[Music]","[singing] lyrics","[BGM]","🎵 la la","(nhạc nền)"})check(MusicCue.isMusic(s),"music: "+s);
  for(String s:new String[]{"你喜欢音乐吗？","Tôi thích nhạc","[小明] 你好","这首歌曲不错","他说，唱歌吧","Mua vé ca nhạc","Music lesson"})check(!MusicCue.isMusic(s),"dialogue: "+s);
  check(MusicCue.onlyNotes("♪ 🎶"),"symbols only");
  check(!MusicCue.onlyNotes("♪ 有歌词"),"notes and text");
  JSONArray cues=BiliSource.cues(new JSONArray().put(new JSONObject().put("from",0).put("to",2).put("content","ordinary").put("type","lyrics")),10);
  check(cues.getJSONArray(0).optBoolean(3),"metadata music flag");
  AtomicLong clock=new AtomicLong();AtomicInteger songs=new AtomicInteger(),speech=new AtomicInteger(),musicSpeech=new AtomicInteger();
  PlaybackTest out=new PlaybackTest();
  Playback p=new Playback(new Playback.Renderer(){
   public byte[] render(String lang,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception{
    String s=lines.getString(0);if(MusicCue.isMusic(s))musicSpeech.incrementAndGet();else speech.incrementAndGet();
    translated.accept("VI:"+s);return new byte[]{7};
   }
   public void translateOnly(String lang,JSONArray lines,java.util.function.Consumer<String> translated)throws Exception{
    songs.incrementAndGet();translated.accept("VI:"+lines.getString(0));
   }
  },out,clock::get,(a,b,c,d,e)->{});
  try{
   p.setSkipMusic(true);
   String id=p.load("zh",new JSONArray("[[0,5,'♪ song'],[5,10,'dialogue']]"));
   p.sync(NativePlaybackTest.state(id,1,0,true));
   waitFor(()->p.row(id,0).text!=null&&p.row(id,1).text!=null);
   check(songs.get()==1&&musicSpeech.get()==0,"never synthesize marked lyric");
   check(p.row(id,0).music&&!p.row(id,0).failed,"silent cue is successful");
   check(!p.speechActive()&&!out.action.startsWith("play"),"music never ducks or plays TTS");
   clock.set(5000);p.sync(NativePlaybackTest.state(id,2,5,true));
   waitFor(()->p.speechActive());check(out.action.equals("play7"),"normal dialogue spoken");
   p.sync(NativePlaybackTest.state(id,3,0,false).put("seek",true));
   p.setSkipMusic(false);
   waitFor(()->musicSpeech.get()>0);
   check("VI:dialogue".equals(p.row(id,1).text),"toggle retains previous translation");
   p.setSkipMusic(true);
   waitFor(()->songs.get()>1);
   check(!p.speechActive(),"toggle on stops active speech");
  }finally{p.close();}
  System.out.println("PASS music marker and metadata, translated silent cue, normal speech, toggle/cache isolation and ducking");
 }
}
