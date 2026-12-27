package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.player_ui.GesturePolicy;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;
final class ResumePolicyTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        String url="https://www.bilibili.com/video/BV1hLUhzVEgE/";
        VideoId id=VideoId.parse(url+"?p=1&spm=xyz");
        WatchEntry saved=new WatchEntry(url,"title",828,285,1,"","100","200");
        check(ResumePolicy.position(saved,id,"100","200",828)==285);
        check(ResumePolicy.position(saved,VideoId.parse(url+"?p=2"),"100","200",828)==0);
        check(ResumePolicy.position(saved,id,"100","201",828)==0);
        check(ResumePolicy.position(saved,id,"100","200",200)==0);
        check(ResumePolicy.position(null,id,"100","200",828)==0);
        check(ResumePolicy.position(new WatchEntry(url,"title",828,828,1),id,"100","200",828)==0);
        check(ResumePolicy.position(new WatchEntry("https://www.bilibili.com/video/av100/","title",828,77,1),id,"100","200",828)==77);
        check(GesturePolicy.minimize(5,50,45));
        check(!GesturePolicy.minimize(70,50,45));
        check(!GesturePolicy.minimize(5,-70,45));
        check(!GesturePolicy.minimize(0,10,45));
    }
}
