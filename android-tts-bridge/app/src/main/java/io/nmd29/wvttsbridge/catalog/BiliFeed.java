package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.shared.MediaClock;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
import java.io.IOException;
import java.util.*;
import okhttp3.HttpUrl;
import org.json.*;

/** Public web JSON endpoints, only video entries with validated identifiers. */
public final class BiliFeed {
    public enum Mode {RECOMMEND, FOLLOWING, POPULAR, SEARCH, RELATED}
    public static final String RECOMMEND="/x/web-interface/wbi/index/top/feed/rcmd",POPULAR="/x/web-interface/popular",
        SEARCH="/x/web-interface/wbi/search/type",RELATED="/x/web-interface/archive/related",FOLLOWING="/x/polymer/web-dynamic/v1/feed/all";
    static boolean isEndpoint(HttpUrl u){return BiliCookie.api(u)&&Arrays.asList(RECOMMEND,POPULAR,SEARCH,RELATED,FOLLOWING).contains(u.encodedPath());}
    public static HttpUrl endpoint(Mode mode,String query,int page){
        if(page<1||page>100)throw new IllegalArgumentException("Trang không hợp lệ");
        String path=mode==Mode.FOLLOWING?FOLLOWING:mode==Mode.RECOMMEND?RECOMMEND:mode==Mode.POPULAR?POPULAR:mode==Mode.SEARCH?SEARCH:RELATED;
        HttpUrl.Builder b=Objects.requireNonNull(HttpUrl.parse("https://api.bilibili.com"+path)).newBuilder();
        switch(mode){
            case RECOMMEND: b.addQueryParameter("ps","12").addQueryParameter("fresh_idx",""+page).addQueryParameter("fresh_idx_1h",""+page).addQueryParameter("brush",""+page).addQueryParameter("fresh_type","4").addQueryParameter("feed_version","V8").addQueryParameter("homepage_ver","1").addQueryParameter("web_location","1430650");break;
            case FOLLOWING:
                if(query==null||query.length()>512||!query.matches("[A-Za-z0-9_.,:+/=-]*")||(page>1&&query.isEmpty()))throw new IllegalArgumentException("Phân trang theo dõi không hợp lệ");
                b.addQueryParameter("type","video").addQueryParameter("platform","web").addQueryParameter("features","itemOpusStyle,listOnlyfans,opusBigCover");
                if(!query.isEmpty())b.addQueryParameter("offset",query);
                break;
            case POPULAR: b.addQueryParameter("ps","20").addQueryParameter("pn",""+page);break;
            case SEARCH:
                if(query==null||query.trim().isEmpty()||query.length()>100)throw new IllegalArgumentException("Nhập từ khóa (tối đa 100 ký tự)");
                b.addQueryParameter("search_type","video").addQueryParameter("keyword",query.trim()).addQueryParameter("page",""+page);break;
            case RELATED:
                if(query==null||!query.matches("BV[0-9A-Za-z]{10}"))throw new IllegalArgumentException("Video liên quan chưa khả dụng");
                b.addQueryParameter("bvid",query);break;
        }
        return b.build();
    }
    public static final class Item implements VideoListItem {
        public final String id,title,author,cover,duration,aid,cid;public final long views,published;public final String authorMid,avatar;
        public Item(String id,String title,String author,String cover,String duration){this(id,title,author,cover,duration,"","");}
        public Item(String id,String title,String author,String cover,String duration,String aid,String cid){this(id,title,author,cover,duration,aid,cid,-1);}
        public Item(String id,String title,String author,String cover,String duration,String aid,String cid,long views){this(id,title,author,cover,duration,aid,cid,views,"","");}
        public Item(String id,String title,String author,String cover,String duration,String aid,String cid,long views,String authorMid,String avatar){this(id,title,author,cover,duration,aid,cid,views,authorMid,avatar,0);}
        public Item(String id,String title,String author,String cover,String duration,String aid,String cid,long views,String authorMid,String avatar,long published){this.published=published;this.authorMid=number(authorMid);this.avatar=BiliFeed.cover(avatar);this.views=views;this.id=id;this.title=title;this.author=author;this.cover=cover;this.duration=normalizeDuration(duration);this.aid=number(aid);this.cid=number(cid);}
        private static String number(String raw){return raw!=null&&raw.matches("[1-9][0-9]{0,19}")?raw:"";}
        public String titleId(){return id;}
        public String originalTitle(){return title;}
        public String key(){return id;}
        public String title(){return title;}
        public String detail(){return metadata(author,views,published,duration); }
        public String durationLabel(){return duration;}
        public String timelineCid(){return cid;}
        public String url(){return "https://www.bilibili.com/video/"+id+"/";}
        public String cover(){return cover;}
        public String authorKey(){return authorMid;}public String authorName(){return author;}public String authorAvatar(){return avatar;}
    }
    public static final class Page {
        public final List<Item> items;public final boolean more;public final String cursor;
        public Page(List<Item> items,boolean more){this(items,more,"");}
        public Page(List<Item> items,boolean more,String cursor){this.items=items;this.more=more;this.cursor=cursor;}
    }
    public static String clean(String v){return TitleRef.clean(v);}
    public static String cover(String raw){
        if(raw==null||raw.length()>2048)return "";
        HttpUrl u=HttpUrl.parse(raw.startsWith("//")?"https:"+raw:raw);
        if(u==null||(!u.host().equals("hdslb.com")&&!u.host().endsWith(".hdslb.com"))||!u.username().isEmpty()||!u.password().isEmpty()||u.port()!=(u.isHttps()?443:80))return "";
        return u.newBuilder().scheme("https").port(443).fragment(null).build().toString();
    }
    public static long views(JSONObject row){
        JSONObject stat=row.optJSONObject("stat");
        long value=stat==null?-1:parseViewCount(stat.opt("view"));
        if(value<0&&stat!=null)value=parseViewCount(stat.opt("play"));
        if(value<0)value=parseViewCount(row.opt("play"));
        JSONObject counts=row.optJSONObject("cnt_info");
        if(value<0&&counts!=null)value=parseViewCount(counts.opt("play"));
        return value;
    }
    /** Dynamic feed archive.stat.play is often a display string, e.g. "1.2万".
        Normalize known units without treating absent/invalid values as zero. */
    static long parseViewCount(Object raw){
        if(raw instanceof Integer||raw instanceof Long||raw instanceof Short||raw instanceof Byte)
            return Math.max(-1,((Number)raw).longValue());
        try{
            if(raw instanceof Number){
                long value=new java.math.BigDecimal(raw.toString()).longValueExact();
                return Math.max(-1,value);
            }
            if(!(raw instanceof String))return -1;
            String text=((String)raw).trim();
            if(text.matches("[0-9]{1,19}"))return Long.parseLong(text);
            if(text.length()<2||text.length()>30)return -1;
            char suffix=text.charAt(text.length()-1);
            long unit=suffix=='万'||suffix=='萬'?10_000:suffix=='亿'||suffix=='億'?100_000_000:0;
            String number=text.substring(0,text.length()-1);
            if(unit==0||!number.matches("[0-9]{1,19}(?:\\.[0-9]{1,8})?"))return -1;
            return new java.math.BigDecimal(number).multiply(java.math.BigDecimal.valueOf(unit)).longValueExact();
        }catch(ArithmeticException|NumberFormatException ignored){return -1;}
    }
    private static long publication(JSONObject row){
        long published=row.optLong("pubdate",0);
        return published>0?published:Math.max(0,row.optLong("pub_time",0));
    }
    public static String relativeDate(long published,long now){
        if(published<=0||published>now)return "";
        long age=now-published;
        if(age<60)return "Vừa đăng";
        if(age<3600)return age/60+" phút trước";
        if(age<86400)return age/3600+" giờ trước";
        if(age<30*86400L)return age/86400+" ngày trước";
        if(age<365*86400L)return age/(30*86400L)+" tháng trước";
        return age/(365*86400L)+" năm trước";
    }
    /** Compact list counts; numeric API counts are preserved, upstream abbreviations are approximate. */
    public static String compactViews(long views){
        if(views<0)return "";
        if(views<1000)return Long.toString(views);
        long unit=views<1_000_000?1000:views<1_000_000_000?1_000_000:1_000_000_000;
        long tenths=Math.round(views/(unit/10.0));
        if(tenths>=10000&&unit<1_000_000_000){unit*=1000;tenths=Math.round(views/(unit/10.0));}
        return (tenths/10)+(tenths%10==0?"":","+(tenths%10))+(unit==1000?"K":unit==1_000_000?"M":"B");
    }
    public static String metadata(String author,long views,long published,String duration){
        java.util.List<String> parts=new ArrayList<>();
        // Stats and date stay ahead of a potentially long creator name so narrow
        // cards cannot truncate every publication timestamp.
        if(views>=0)parts.add(compactViews(views)+" lượt xem");
        String date=relativeDate(published,System.currentTimeMillis()/1000);
        if(!date.isEmpty())parts.add(date);
        if(!author.isEmpty())parts.add(author);
        if(!duration.isEmpty())parts.add(duration);
        return String.join(" · ",parts);
    }
    public static String clock(long seconds){return MediaClock.format(seconds);}
    static String normalizeDuration(String value){
        if(value!=null&&value.matches("[0-9]{2,5}:[0-5][0-9]")){
            int minutes=Integer.parseInt(value.substring(0,value.indexOf(':')));
            if(minutes>=60)return clock(minutes*60L+Integer.parseInt(value.substring(value.length()-2)));
        }
        return value;
    }
    public static String duration(JSONObject obj){
        Object raw=obj.opt("duration");
        if(raw instanceof Number){long s=((Number)raw).longValue();if(s<0||s>1000000)return "";return clock(s);}
        String d=obj.optString("duration");return d.matches("[0-9]{1,4}:[0-9]{2}(:[0-9]{2})?")?normalizeDuration(d):"";
    }
    public static Page parse(Mode mode,JSONObject root,int page)throws Exception{
        int code=root.optInt("code",-999);
        if(code!=0)throw new IOException("Bilibili API "+code+(code==-101?" · Kiểm tra đăng nhập":code==-412||code==-352?" · Truy cập bị giới hạn, thử lại sau":""));
        JSONObject body=root.optJSONObject("data");JSONArray arr;
        if(mode==Mode.RELATED)arr=root.optJSONArray("data");
        else if(body==null)throw new IOException("Bilibili · Thiếu dữ liệu");
        else arr=body.optJSONArray(mode==Mode.FOLLOWING?"items":mode==Mode.RECOMMEND?"item":mode==Mode.SEARCH?"result":"list");
        if(arr==null)arr=new JSONArray();
        List<Item> result=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int i=0;i<arr.length()&&i<100;i++){
            JSONObject o=arr.optJSONObject(i);if(o==null)continue;
            if(mode==Mode.RECOMMEND&&!"av".equals(o.optString("goto")))continue;
            if(mode==Mode.SEARCH&&!"video".equals(o.optString("type","video")))continue;
            if(mode==Mode.FOLLOWING){
                if(!"DYNAMIC_TYPE_AV".equals(o.optString("type")))continue;
                JSONObject modules=o.optJSONObject("modules"),dynamic=modules==null?null:modules.optJSONObject("module_dynamic");
                JSONObject major=dynamic==null?null:dynamic.optJSONObject("major"),archive=major==null?null:major.optJSONObject("archive");
                if(archive==null)continue;
                String id=archive.optString("bvid"),title=clean(archive.optString("title"));
                if(!id.matches("BV[0-9A-Za-z]{10}")||title.isEmpty()||!ids.add(id))continue;
                JSONObject author=modules.optJSONObject("module_author");String name=author==null?"":clean(author.optString("name"));
                String duration=archive.optString("duration_text");
                if(!duration.matches("[0-9]{1,4}:[0-9]{2}(:[0-9]{2})?"))duration="";
                result.add(new Item(id,title,name,cover(archive.optString("cover")),duration,archive.optString("aid"),archive.optString("cid"),views(archive),author==null?"":author.optString("mid"),author==null?"":author.optString("face"),author==null?0:author.optLong("pub_ts")));continue;
            }
            String id=o.optString("bvid");
            if(!id.matches("BV[0-9A-Za-z]{10}"))continue;
            String title=clean(o.optString("title"));if(title.isEmpty()||!ids.add(id))continue;
            JSONObject owner=o.optJSONObject("owner");String author=clean(owner==null?o.optString("author"):owner.optString("name"));
            result.add(new Item(id,title,author,cover(o.optString("pic")),duration(o),o.optString("aid",o.optString("id")),o.optString("cid"),views(o),owner==null?o.optString("mid"):owner.optString("mid"),owner==null?"":owner.optString("face"),publication(o)));
        }
        boolean more=mode!=Mode.RELATED&&page<100&&arr.length()>0;
        if(mode==Mode.POPULAR&&body.optBoolean("no_more"))more=false;
        if(mode==Mode.SEARCH&&body.has("numPages")&&page>=body.optInt("numPages"))more=false;
        if(mode==Mode.FOLLOWING){
            String next=body.optString("offset","");
            boolean valid=next.length()<=512&&next.matches("[A-Za-z0-9_.,:+/=-]+");
            return new Page(Collections.unmodifiableList(result),page<100&&body.optBoolean("has_more")&&valid,valid?next:"");
        }
        return new Page(Collections.unmodifiableList(result),more);
    }
}
