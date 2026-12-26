package io.nmd29.wvttsbridge;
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
        return n<3600?HistoryRepository.stamp(n):String.format(Locale.ROOT,"%d:%02d:%02d",n/3600,n/60%60,n%60);
    }
    static String summary(WatchEntry e){
        String date=HistoryRepository.date(e.at);
        return date+" · "+duration(e.position)+" / "+duration(e.duration);
    }
}

