package io.nmd29.wvttsbridge;

import org.json.JSONObject;
import java.util.Locale;

/** Immutable persisted watch entry. Original title is preserved; translation is a projection. */
final class WatchEntry implements TitleRef {
    final String url,title,cover,aid,cid;final VideoId videoId;final double duration,position;final long at;
    WatchEntry(String url,String title,double duration,double position,long at){
        this(url,title,duration,position,at,"","","");
    }
    WatchEntry(String url,String title,double duration,double position,long at,String cover,String aid,String cid){
        this.videoId=VideoId.parse(url);this.cover=videoId!=null&&videoId.isX()?XMetadata.cover(cover):BiliFeed.cover(cover);this.aid=aid.matches("[0-9]{1,20}")?aid:"";this.cid=cid.matches("[0-9]{1,20}")?cid:"";
        this.url=videoId==null?url:videoId.url();this.title=TitleRef.normalize(title);
        this.duration=Double.isFinite(duration)?Math.max(0,duration):0;
        this.position=Double.isFinite(position)?Math.max(0,Math.min(this.duration,position)):0;this.at=at;
    }
    public String titleId(){return url;}
    public String originalTitle(){return title;}
    public boolean multilingual(){return videoId!=null&&videoId.isX();}
    boolean matches(String query,String display){
        return (title+" "+display+" "+url).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }
    JSONObject json()throws Exception{return new JSONObject().put("url",url).put("title",title).put("duration",duration).put("position",position).put("at",at).put("cover",cover).put("aid",aid).put("cid",cid);}
    static WatchEntry parse(JSONObject j){return new WatchEntry(j.optString("url"),j.optString("title"),j.optDouble("duration",0),j.optDouble("position",0),j.optLong("at",0),j.optString("cover",""),j.optString("aid",""),j.optString("cid",""));}
}
