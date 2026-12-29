package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.shared.MediaClock;
import java.util.*;

final class HistoryViewModel {
    static List<WatchEntry> filter(List<WatchEntry> all,Map<String,String> titles,String query){
        String q=query.trim();
        List<WatchEntry> result=new ArrayList<>();
        for(WatchEntry e:all)if(e.matches(q,titles.getOrDefault(e.url,e.title)))result.add(e);
        return result;
    }
    static List<WatchEntry> platform(List<WatchEntry> rows,boolean x){
        List<WatchEntry> out=new ArrayList<>();for(WatchEntry e:rows)if(e.videoId!=null&&e.videoId.isX()==x)out.add(e);return out;
    }
    static boolean sameStructure(List<WatchEntry> before,List<WatchEntry> after){
        if(before.size()!=after.size())return false;
        for(int i=0;i<before.size();i++){
            WatchEntry a=before.get(i),b=after.get(i);
            if(!a.url.equals(b.url)||!a.title.equals(b.title)||!a.cover.equals(b.cover))return false;
        }
        return true;
    }
    static String duration(double seconds){
        int n=(int)Math.max(0,seconds);
        return MediaClock.format(n);
    }
    static String cardSummary(WatchEntry e){String publication=e.publication();return publication.isEmpty()?summary(e):publication;}
    static String summary(WatchEntry e){
        String date=e.at<=0?"":new java.text.SimpleDateFormat("dd/MM/yyyy · HH:mm",new Locale("vi","VN")).format(new Date(e.at));
        String publication=e.publication();return (publication.isEmpty()?"":publication+"\n")+date+" · "+duration(e.position)+" / "+duration(e.duration);
    }
}

