package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.history_storage.TitleRef;

import org.json.*;
import java.util.*;

/** Optional metadata only, never creates or modifies a stream URL. */
public final class SeriesInfo {
    public final String title;
    public final List<Episode> episodes;
    public static final class Episode implements TitleRef {
        public final String route,title,cover,cid,page; public final long seconds,published,views;public final String author;
        public String titleId(){return route;}
        public String originalTitle(){return title;}
        public String originalAuthor(){return author;}
        public String detail(){return BiliFeed.metadata(author,views,published,seconds>0?BiliFeed.clock(seconds):"");}
        public Episode(JSONObject x){route=x.optString("route");page=x.optString("page");title=x.optString("title");cover=x.optString("cover");cid=x.optString("cid");seconds=x.optLong("seconds");published=x.optLong("published");views=x.optLong("views",-1);author=x.optString("author");}
    }
    public SeriesInfo(JSONObject meta){
        JSONObject s=meta.optJSONObject("series");title=s==null?"":s.optString("title");
        ArrayList<Episode> list=new ArrayList<>();JSONArray a=s==null?null:s.optJSONArray("episodes");
        if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&!x.optString("route").isEmpty())list.add(new Episode(x));}
        episodes=Collections.unmodifiableList(list);
    }
    public int current(String route,String cid){
        for(int i=0;i<episodes.size();i++)if(episodes.get(i).route.equals(route)||(!cid.isEmpty()&&cid.equals(episodes.get(i).cid)))return i;return -1;
    }
    private static void append(JSONArray list,Set<String> seen,String route,String title,String cover,String cid,long seconds,JSONObject metadata)throws JSONException{
        if(seen.add(route)) list.put(new JSONObject().put("route",route).put("title",title).put("cover",BiliFeed.cover(cover)).put("cid",cid).put("seconds",Math.max(0,seconds)).put("published",metadata==null?0:metadata.optLong("pubdate",metadata.optLong("pub_time"))).put("views",metadata==null?-1:BiliFeed.views(metadata)).put("author",metadata==null||metadata.optJSONObject("owner")==null?"":metadata.optJSONObject("owner").optString("name")));
    }
    public static void video(JSONObject meta,JSONObject info,JSONArray pages,String bvid)throws JSONException{
        JSONObject s=info.optJSONObject("ugc_season");JSONArray list=new JSONArray();Set<String> seen=new HashSet<>();
        String name=s==null?"":s.optString("title");
        JSONArray groups=s==null?null:s.optJSONArray("sections");
        if(groups!=null)for(int g=0;g<groups.length();g++){
            JSONObject group=groups.optJSONObject(g);JSONArray eps=group==null?null:group.optJSONArray("episodes");if(eps==null)continue;
            for(int i=0;i<eps.length();i++){
                JSONObject e=eps.optJSONObject(i);if(e==null)continue;JSONObject arc=e.optJSONObject("arc"),p=e.optJSONObject("page");
                String bv=e.optString("bvid");if(!bv.matches("BV[0-9A-Za-z]{10}"))continue;
                int part=p==null?1:Math.max(1,p.optInt("page",1));String cid=e.optString("cid",p==null?"":p.optString("cid"));
                append(list,seen,"/video/"+bv+"/?p="+part,e.optString("title",arc==null?bv:arc.optString("title",bv)),arc==null?"":arc.optString("pic"),cid,p==null?(arc==null?0:arc.optLong("duration")):p.optLong("duration"),arc);
            }
        }
        if(list.length()<2&&pages.length()>1){list=new JSONArray();seen.clear();name=info.optString("title","Các phần");
            for(int i=0;i<pages.length();i++){JSONObject p=pages.optJSONObject(i);if(p==null)continue;
                append(list,seen,"/video/"+bvid+"/?p="+p.optInt("page",i+1),p.optString("part","Phần "+p.optInt("page",i+1)),info.optString("pic"),p.optString("cid"),p.optLong("duration"),info);}
        }
        if(list.length()>1)meta.put("series",new JSONObject().put("title",name.isEmpty()?"Series":name).put("episodes",list));
        JSONObject owner=info.optJSONObject("owner"),stat=info.optJSONObject("stat");
        if(owner!=null)meta.put("author",owner.optString("name"));
        if(stat!=null)meta.put("views",stat.optLong("view",-1));
        meta.put("published",info.optLong("pubdate"));
    }
    static void bangumi(JSONObject meta,JSONObject season)throws JSONException{
        JSONArray list=new JSONArray();Set<String> seen=new HashSet<>();
        addPgc(list,seen,season.optJSONArray("episodes"));
        for(String key:new String[]{"section","sections"}){JSONArray groups=season.optJSONArray(key);if(groups==null)continue;for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);if(g!=null)addPgc(list,seen,g.optJSONArray("episodes"));}}
        if(list.length()>1)meta.put("series",new JSONObject().put("title",season.optString("title","Bangumi")).put("episodes",list));
    }
    private static void addPgc(JSONArray list,Set<String> seen,JSONArray eps)throws JSONException{
        if(eps==null)return;for(int i=0;i<eps.length();i++){JSONObject e=eps.optJSONObject(i);if(e==null)continue;String id=e.optString("id");if(!id.matches("[0-9]+"))continue;
            append(list,seen,"/bangumi/play/ep"+id,(e.optString("title")+" "+e.optString("long_title")).trim(),e.optString("cover"),e.optString("cid"),e.optLong("duration")/1000,e);}
    }
}
