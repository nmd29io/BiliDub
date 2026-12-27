package io.nmd29.wvttsbridge.narration;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Conservative: suppress only explicitly marked singing/music, never guess from ordinary dialogue. */
public final class MusicCue {
    private static final String NOTES="♪♫♬♩♭♯🎵🎶";
    private static final Pattern NOTE_EDGE=Pattern.compile("^(?:[♪♫♬♩♭♯🎵🎶])|(?:[♪♫♬♩♭♯🎵🎶])$");
    private static final Pattern ANNOTATED=Pattern.compile("^(?:\\[([^\\]]{1,50})\\]|\\(([^)]{1,50})\\)|【([^】]{1,50})】|（([^）]{1,50})）)(?:[\\s:：-]*)(.*)$");
    private static final Pattern LABEL=Pattern.compile("(?i)(?:music(?: playing| starts| continues| ends)?|background music|bgm|instrumental(?: music)?|song(?: lyrics)?|lyrics?|singing|sings|humming|音乐(?:响起|结束|播放|持续)?|音樂(?:響起|結束|播放|持續)?|背景音乐|背景音樂|歌曲|歌词|歌詞|唱歌|歌声|歌聲|哼唱|配乐|配樂|伴奏|纯音乐|純音樂|nhạc(?: nền| đang phát)?|âm nhạc|lời (?:bài )?hát|tiếng hát|đang hát|hát|音楽|歌唱|歌詞|BGM)");
    public static boolean isMusic(String text){
        if(text==null)return false;
        String s=Normalizer.normalize(text,Normalizer.Form.NFKC).trim();
        if(s.isEmpty())return false;
        if(NOTE_EDGE.matcher(s).find())return true;
        java.util.regex.Matcher m=ANNOTATED.matcher(s);
        if(m.matches()){
            for(int i=1;i<=4;i++){String tag=m.group(i);if(tag!=null&&LABEL.matcher(tag.trim()).matches())return true;}
        }
        // Unbracketed standalone labels emitted by some automatic subtitle tracks.
        return LABEL.matcher(s).matches();
    }
    static boolean onlyNotes(String text){
        if(text==null)return false;String s=text.trim();
        return !s.isEmpty()&&s.codePoints().allMatch(cp->Character.isWhitespace(cp)||NOTES.indexOf(cp)>=0||cp==0xfe0f);
    }
    public static String display(String original,String text,boolean marked){
        String out=text==null?original:text;
        if(marked&&text!=null&&!NOTE_EDGE.matcher(out.trim()).find()&&!out.isEmpty())return "♪ "+out;
        return out;
    }
}
