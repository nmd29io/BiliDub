package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.catalog.BiliFeed;
import io.nmd29.wvttsbridge.playback.VideoId;
import io.nmd29.wvttsbridge.catalog.XMetadata;

import org.json.JSONObject;
import java.util.Locale;

/** Immutable persisted watch entry. Original title is preserved; translation is a projection. */
public final class WatchEntry implements TitleRef {
    public final String url,title,cover,aid,cid;public final VideoId videoId;public final double duration,position;public final long at,published,views;public final String author;
    public WatchEntry(String url,String title,double duration,double position,long at){
        this(url,title,duration,position,at,"","","");
    }
    public WatchEntry(String url,String title,double duration,double position,long at,String cover,String aid,String cid){
        this(url,title,duration,position,at,cover,aid,cid,0,-1,"");
    }
    public WatchEntry(String url,String title,double duration,double position,long at,String cover,String aid,String cid,long published,long views,String author){
        this.views=views;this.author=author;
        this.videoId=VideoId.parse(url);this.published=published>0?published:videoId!=null&&videoId.isX()?XMetadata.publishedUrl(videoId.url()):0;this.cover=videoId!=null&&videoId.isX()?XMetadata.cover(cover):BiliFeed.cover(cover);this.aid=aid.matches("[1-9][0-9]{0,19}")?aid:"";this.cid=cid.matches("[1-9][0-9]{0,19}")?cid:"";
        this.url=videoId==null?url:videoId.url();this.title=TitleRef.normalize(title);
        this.duration=Double.isFinite(duration)?Math.max(0,duration):0;
        this.position=Double.isFinite(position)?Math.max(0,Math.min(this.duration,position)):0;this.at=at;
    }
    static WatchEntry fromBiliHistory(JSONObject row,String url,double duration,double position,long at,String aid,String cid){
        return new WatchEntry(url,row.optString("title"),duration,position,at,row.optString("cover"),aid,cid,BiliFeed.publication(row),BiliFeed.views(row),BiliFeed.clean(row.optString("author_name")));
    }
    public String publication(){return BiliFeed.metadata(author,views,published,"");}
    public String cardMetadata(){
        String value=publication();if(!value.isEmpty()||at<=0)return value;
        String date=BiliFeed.relativeDate(at/1000,System.currentTimeMillis()/1000);
        return date.isEmpty()?"":date.equals("Vừa đăng")?"Vừa xem":"Đã xem "+date;
    }
    public String titleId(){return url;}
    public String originalTitle(){return title;}
    public String originalAuthor(){return author;}
    public boolean multilingual(){return videoId!=null&&videoId.isX();}
    public boolean matches(String query,String display){
        return (title+" "+display+" "+url).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
    /** A history API row may omit identifiers; retain known metadata only for the same timeline. */
    WatchEntry withMissingIdentityFrom(WatchEntry old){
        if(old==null||!url.equals(old.url)||duration<=0||old.duration<=0||Math.abs(duration-old.duration)>3||
            (!aid.isEmpty()&&!old.aid.isEmpty()&&!aid.equals(old.aid))||(!cid.isEmpty()&&!old.cid.isEmpty()&&!cid.equals(old.cid)))return this;
        return new WatchEntry(url,title,duration,position,at,cover.isEmpty()?old.cover:cover,aid.isEmpty()?old.aid:aid,cid.isEmpty()?old.cid:cid,published>0?published:old.published,views>=0?views:old.views,author.isEmpty()?old.author:author);
    }
    public JSONObject json()throws Exception{return new JSONObject().put("url",url).put("title",title).put("duration",duration).put("position",position).put("at",at).put("cover",cover).put("aid",aid).put("cid",cid).put("published",published).put("views",views).put("author",author);}
    public static WatchEntry parse(JSONObject j){return new WatchEntry(j.optString("url"),j.optString("title"),j.optDouble("duration",0),j.optDouble("position",0),j.optLong("at",0),j.optString("cover",""),j.optString("aid",""),j.optString("cid",""),j.optLong("published"),j.optLong("views",-1),j.optString("author"));}
}
