package io.nmd29.wvttsbridge.catalog;

import java.net.URI;
import java.util.*;

/** In-memory discovery only. Hints never establish playback authorization or media validity. */
final class WebMediaResolverV2 {
    static final int MAX_CANDIDATES=24,MAX_FRAME_DEPTH=3,MAX_FRAME_FETCHES=6;
    private WebMediaResolverV2(){}
    static boolean segment(String url){
        try{
            String path=new URI(url).getPath().toLowerCase(Locale.ROOT);
            return path.matches(".*\\.(ts|m4s|cmfv|cmfa|m2ts)$");
        }catch(Exception ignored){return false;}
    }
    static String format(String url){
        try{
            String p=new URI(url).getPath().toLowerCase(Locale.ROOT);
            if(p.endsWith(".m3u8"))return "HLS";
            if(p.endsWith(".mpd"))return "DASH";
            if(p.matches(".*\\.(mp4|webm|m4v|mov|mkv|ogv)$"))return "file";
        }catch(Exception ignored){}
        return "";
    }
    static String mime(String raw){
        if(raw==null)return "";
        String type=raw.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
        switch(type){
            case "application/vnd.apple.mpegurl":case "application/x-mpegurl":case "audio/mpegurl":case "audio/x-mpegurl":return "HLS";
            case "application/dash+xml":return "DASH";
            case "video/mp4":case "video/webm":case "video/x-matroska":case "video/quicktime":case "video/ogg":case "video/x-m4v":return "file";
            default:return "";
        }
    }
    static String hint(String url,String declaredMime){
        if(segment(url))return "";
        String kind=format(url);
        return kind.isEmpty()?mime(declaredMime):kind;
    }
    static String requestHint(String url,Map<String,String> headers){
        if(segment(url))return "";
        String kind=format(url);
        if(!kind.isEmpty()||headers==null)return kind;
        for(Map.Entry<String,String> h:headers.entrySet())if("accept".equalsIgnoreCase(h.getKey())&&h.getValue()!=null)
            for(String raw:h.getValue().split(",")){
                String next=mime(raw);
                if(next.isEmpty())continue;
                boolean acceptable=true;
                for(String part:raw.split(";"))if(part.trim().toLowerCase(Locale.ROOT).startsWith("q=")){
                    try{double q=Double.parseDouble(part.trim().substring(2));if(!(q>0&&q<=1))acceptable=false;}catch(NumberFormatException e){acceptable=false;}
                }
                if(!acceptable)continue;
                if(!kind.isEmpty()&&!kind.equals(next))return "";
                kind=next;
            }
        return kind;
    }
    static final class Candidate{
        final String url,kind,referrer;
        final int depth;
        Candidate(String url,String kind,String referrer,int depth){
            this.url=url;this.kind=kind;this.referrer=WebPlaybackContext.checked(referrer);this.depth=depth;
        }
        Candidate merge(Candidate other){
            // Conflicting contexts must not widen referrer policy; hints remain non-authoritative.
            return new Candidate(url,kind.equals(other.kind)?kind:"",referrer.equals(other.referrer)?referrer:"",Math.min(depth,other.depth));
        }
    }
    static final class Registry{
        private final LinkedHashMap<String,Candidate> values=new LinkedHashMap<>();
        private long epoch;
        synchronized long epoch(){return epoch;}
        synchronized void reset(){epoch++;values.clear();}
        synchronized boolean add(long ticket,Candidate candidate){
            if(ticket!=epoch||candidate.url.isEmpty()||segment(candidate.url))return false;
            Candidate old=values.get(candidate.url);
            if(old==null&&values.size()>=MAX_CANDIDATES)return false;
            values.put(candidate.url,old==null?candidate:old.merge(candidate));
            return true;
        }
        synchronized List<Candidate> snapshot(){return new ArrayList<>(values.values());}
        synchronized Candidate get(long ticket,String url){return ticket==epoch?values.get(url):null;}
    }
    static final class Frame{
        final String url;final int depth;
        Frame(String url,int depth){this.url=url;this.depth=depth;}
    }
    static final class FrameQueue{
        private final String scope;
        private final Set<String> visited=new HashSet<>();
        private final ArrayDeque<Frame> queue=new ArrayDeque<>();
        private int fetched;
        FrameQueue(String root){scope=WebPlaybackContext.origin(root);visited.add(root);}
        boolean inScope(String url){return !scope.isEmpty()&&scope.equals(WebPlaybackContext.origin(url));}
        void offer(List<String> links,int parentDepth){
            if(parentDepth>=MAX_FRAME_DEPTH)return;
            for(String link:links)if(fetched+queue.size()<MAX_FRAME_FETCHES&&inScope(link)&&visited.add(link))queue.add(new Frame(link,parentDepth+1));
        }
        Frame next(){Frame f=queue.poll();if(f!=null)fetched++;return f;}
        // Redirect targets count as visited, including aliases of previously parsed pages.
        void visited(String url){visited.add(url);queue.removeIf(f->f.url.equals(url));}
    }
}
