package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.CueContext;

import java.util.*;
import java.net.URI;
import org.json.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;

/** Public metadata only. No JavaScript, embedded player execution or stream fetching. */
public final class WebVideoMetadata {
    public static final int MAX_ROWS=200,MAX_BODY=2*1024*1024;
    public static String text(String value,int max){if(value==null)return "";String s=value.replaceAll("[\\p{Cntrl}\\s]+"," ").trim();return s.length()>max?s.substring(0,max):s;}
    public static String url(String base,String raw){
        if(raw==null||raw.length()>4096||raw.trim().isEmpty())return "";
        try{
            URI u=new URI(base).resolve(raw.trim()).normalize();
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getPort()!=-1&&u.getPort()!=443)return "";
            String host=u.getHost().toLowerCase(Locale.ROOT);
            if(host.equals("localhost")||host.endsWith(".local")||host.endsWith(".localhost")||!host.contains(".")||host.matches("[0-9.]+")||host.contains(":"))return "";
            String result=u.toASCIIString();int fragment=result.indexOf('#');return fragment<0?result:result.substring(0,fragment);
        }catch(Exception ignored){return "";}
    }
    public static String publicLink(String base,String raw){
        String u=url(base,raw);
        if(u.isEmpty())return "";
        // Do not save URLs carrying apparent authentication or signed-media credentials.
        try{String q=new URI(u).getQuery();if(q!=null&&q.matches("(?is).*(?:^|&)(?:access_token|token|auth|authorization|key|api[_-]?key|password|session|signature|sig|expires|policy|x-amz-[^=]+|x-goog-[^=]+)=[^&]*.*"))return "";}catch(Exception e){return "";}
        return u;
    }
    static boolean mediaLink(String u){try{return new URI(u).getPath().toLowerCase(Locale.ROOT).matches(".*\\.(?:mp4|webm|m3u8|mpd|mov|m4v|mkv|ogv)$");}catch(Exception e){return false;}}
    public static final class Item implements VideoListItem{
        public final String page,title,cover,description,duration,kind,media;
        public Item(String page,String title,String cover,String desc,String duration,String kind,String media){
            this.page=page;this.title=text(title,250);this.cover=cover;description=text(desc,1800);this.duration=BiliFeed.normalizeDuration(text(duration,40));this.kind=text(kind,40);this.media=media;
        }
        public String key(){return page;}
        public String title(){return title;}
        public String detail(){String host="";try{host=new URI(page).getHost();}catch(Exception ignored){}return host+(kind.isEmpty()?"":" · "+kind)+(duration.isEmpty()?"":" · "+duration);}
        public String durationLabel(){return duration.matches("[0-9]{1,5}:[0-5][0-9](:[0-5][0-9])?")?duration:"";}
        public String url(){return page;}
        public String cover(){return cover;}
        public String titleId(){return CueContext.hash("web-title-v1",page);}
        public String originalTitle(){return title;}
        public boolean multilingual(){return true;}
        public boolean webCover(){return true;}
    }
    public static final class Selectors{
        public final String item,title,link,image;
        public Selectors(String item,String title,String link,String image){this.item=text(item,300);this.title=text(title,300);this.link=text(link,300);this.image=text(image,300);}
        public boolean custom(){return !item.isEmpty();}
        public void validate(){Document d=Jsoup.parse("<div></div>");for(String s:new String[]{item,title,link,image})if(!s.isEmpty())d.select(s);}
    }
    public static final class Result{
        public final List<Item> rows;final List<String> feeds;public final boolean feed;
        public Result(List<Item> rows,List<String> feeds,boolean feed){this.rows=rows;this.feeds=feeds;this.feed=feed;}
    }
    private static String first(String... v){for(String s:v)if(s!=null&&!s.trim().isEmpty())return s;return "";}
    private static String meta(Document d,String... names){for(String name:names){Element e=d.selectFirst("meta[property="+name+"],meta[name="+name+"]");if(e!=null&&!e.attr("content").isEmpty())return e.attr("content");}return "";}
    private static String str(JSONObject j,String key){Object o=j.opt(key);if(o instanceof String)return (String)o;if(o instanceof JSONArray){JSONArray a=(JSONArray)o;return a.length()>0?scalar(a.opt(0)):"";}return scalar(o);}
    private static String scalar(Object o){if(o instanceof String)return (String)o;if(o instanceof JSONObject){JSONObject j=(JSONObject)o;return first(j.optString("url"),j.optString("contentUrl"),j.optString("@id"));}return "";}
    private static String kind(JSONObject j){Object t=j.opt("@type");JSONArray a=t instanceof JSONArray?(JSONArray)t:new JSONArray().put(t);for(int i=0;i<a.length();i++){String s=a.optString(i);s=s.replaceFirst("^https?://schema.org/","");if(Arrays.asList("VideoObject","Movie","TVSeries","TVEpisode","TVSeason").contains(s))return s;}return "";}
    private static String duration(String raw){try{long seconds=java.time.Duration.parse(raw).getSeconds();return seconds>0&&seconds<7*86400?String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60):"";}catch(Exception ignored){if(raw.matches("[0-9]{1,6}")){long n=Long.parseLong(raw);return n>0&&n<7*86400?String.format(Locale.ROOT,"%d:%02d",n/60,n%60):"";}if(raw.matches("[0-9]{1,5}(:[0-9]{2}){1,2}"))return raw;return "";}}
    private static void add(Map<String,Item> out,Item item){if(out.size()<MAX_ROWS&&!item.page.isEmpty()&&!item.title.isEmpty())out.putIfAbsent(item.page,item);}
    private static String plain(String s){return s.isEmpty()?"":Jsoup.parseBodyFragment(s.substring(0,Math.min(12000,s.length()))).text();}
    private static Item structured(JSONObject j,String base,String fallback,String inherited){
        String k=kind(j);if(k.isEmpty())return null;
        String page=publicLink(base,first(str(j,"url"),str(j,"mainEntityOfPage"),inherited,fallback));
        if(page.isEmpty()){String id=str(j,"@id");if(!id.startsWith("#"))page=publicLink(base,id);}
        return new Item(page,first(str(j,"name"),str(j,"headline")),publicLink(base,first(str(j,"thumbnailUrl"),str(j,"image"))),plain(str(j,"description")),duration(str(j,"duration")),k,url(base,str(j,"contentUrl")));
    }
    private static void walk(Object node,String base,String fallback,String inherited,int depth,int[] count,Map<String,Item> rows){
        if(node==null||depth>12||++count[0]>1800||rows.size()>=MAX_ROWS)return;
        if(node instanceof JSONArray){JSONArray a=(JSONArray)node;for(int i=0;i<a.length()&&count[0]<1800;i++)walk(a.opt(i),base,fallback,inherited,depth+1,count,rows);}
        else if(node instanceof JSONObject){JSONObject j=(JSONObject)node;Item item=structured(j,base,fallback,inherited);if(item!=null)add(rows,item);
            String own=first(str(j,"url"),inherited);
            for(String key:new String[]{"@graph","mainEntity","itemListElement","item","video","episode","containsSeason","hasPart","subjectOf"})walk(j.opt(key),base,fallback,own,depth+1,count,rows);
        }
    }
    private static boolean boundedJson(String source){
        if(source.length()>512*1024)return false;
        int depth=0;boolean quoted=false,escape=false;
        for(int i=0;i<source.length();i++){char c=source.charAt(i);if(quoted){if(escape)escape=false;else if(c=='\\')escape=true;else if(c=='"')quoted=false;}else if(c=='"')quoted=true;else if(c=='{'||c=='['){if(++depth>48)return false;}else if(c=='}'||c==']'){if(--depth<0)return false;}}
        return depth==0&&!quoted;
    }
    private static Map<String,Item> structured(Document d,String base,String fallback){
        Map<String,Item> rows=new LinkedHashMap<>();int[] count={0};
        for(Element s:d.select("script[type=application/ld+json]")){if(!boundedJson(s.data())||count[0]>1800)continue;try{walk(new JSONTokener(s.data()).nextValue(),base,fallback,"",0,count,rows);}catch(Exception ignored){}}
        return rows;
    }
    private static Element child(Element e,String selector){if(selector.isEmpty())return null;return e.is(selector)?e:e.selectFirst(selector);}
    private static String attr(Element e,String... keys){if(e==null)return "";for(String key:keys){String val=e.attr(key);if(!val.isEmpty())return val;}return "";}
    private static String label(Element e){return e==null?"":first(attr(e,"title","aria-label","alt"),e.text());}
    private static Item htmlCard(Element e,String base,Selectors s,boolean custom){
        Element a=child(e,custom&&!s.link.isEmpty()?s.link:"a[href]"),img=child(e,custom&&!s.image.isEmpty()?s.image:"img");
        Element heading=child(e,custom&&!s.title.isEmpty()?s.title:"h1,h2,h3,h4,[itemprop=name]");
        String page=publicLink(base,attr(a,"href","data-href"));String title=first(label(heading),label(a),label(img));
        return new Item(page,title,publicLink(base,attr(img,"data-src","data-original","src")),"","","Video","");
    }
    public static Result parse(String html,String base,Selectors selectors){
        if(html==null||html.length()>MAX_BODY)throw new IllegalArgumentException("Document too large");
        String sample=html.substring(0,Math.min(8192,html.length())).replaceFirst("^\\uFEFF","").trim();
        if(sample.matches("(?is)^(?:<\\?xml[^>]*>\\s*|<!--.*?-->\\s*)*<(?:rss|feed|rdf:RDF)(?:\\s|>).*"))return rss(Jsoup.parse(html,base,Parser.xmlParser()),base);
        Document d=Jsoup.parse(html,base);Map<String,Item> rows=structured(d,base,"");
        ArrayList<String> feeds=new ArrayList<>();
        for(Element link:d.select("link[rel=alternate][href]")){String type=link.attr("type").toLowerCase(Locale.ROOT);if(type.contains("rss")||type.contains("atom")||type.contains("rdf")){String u=publicLink(base,link.attr("href"));if(!u.isEmpty()&&!feeds.contains(u)&&feeds.size()<5)feeds.add(u);}}
        if(selectors.custom()){rows.clear();for(Element e:d.select(selectors.item)){add(rows,htmlCard(e,base,selectors,true));if(rows.size()>=MAX_ROWS)break;}}
        else for(Element e:d.select("a[href]:has(img),[itemtype*=VideoObject]")){
            String path=attr(e,"href","data-href").toLowerCase(Locale.ROOT);
            if(e.hasAttr("itemtype")||path.matches(".*(?:/watch|/video|/movie|/film|/episode|/anime|/play|/phim|/xem|/ep[-/]|\\.mp4).*"))add(rows,htmlCard(e,base,selectors,false));
            if(rows.size()>=MAX_ROWS)break;
        }
        if(rows.isEmpty()&&(!structured(d,base,base).isEmpty()||!meta(d,"og:video","og:video:url","twitter:player").isEmpty()||d.selectFirst("video")!=null||meta(d,"og:type").startsWith("video")))add(rows,detail(d,base));
        return new Result(new ArrayList<>(rows.values()),feeds,false);
    }
    public static Item detail(String html,String base){return detail(Jsoup.parse(html,base),base);}
    private static String htmlMedia(Document d,String base,Element video){
        String u=url(base,attr(video,"src"));if(!u.isEmpty())return u;
        String micro=attr(d.selectFirst("[itemprop=contentUrl]"),"content","href","src");u=url(base,micro);if(!u.isEmpty())return u;
        u=url(base,meta(d,"og:video:secure_url","og:video:url","og:video"));
        String type=meta(d,"og:video:type").toLowerCase(Locale.ROOT);
        return mediaLink(u)||type.startsWith("video/")||type.contains("mpegurl")||type.contains("dash+xml")?u:"";
    }
    private static Item detail(Document d,String base){
        Map<String,Item> found=structured(d,base,base);Item j=found.get(base);if(j==null&&found.size()==1)j=found.values().iterator().next();
        Element video=d.selectFirst("video[src],video source[src]"),canon=d.selectFirst("link[rel=canonical][href]");
        String canonical=publicLink(base,first(attr(canon,"href"),meta(d,"og:url"),base));if(canonical.isEmpty())canonical=base;
        return new Item(canonical,first(j==null?"":j.title,meta(d,"og:title","twitter:title"),d.title()),
            first(j==null?"":j.cover,publicLink(base,first(meta(d,"og:image","twitter:image"),attr(d.selectFirst("video[poster]"),"poster")))),
            first(j==null?"":j.description,meta(d,"og:description","twitter:description","description")),
            first(j==null?"":j.duration,duration(meta(d,"video:duration"))),j==null?(meta(d,"og:type").equals("video.movie")?"Movie":"Video"):j.kind,
            first(j==null?"":j.media,htmlMedia(d,base,video)));
    }
    private static Element tag(Element e,String... names){for(Element child:e.children())for(String n:names)if(child.tagName().equalsIgnoreCase(n))return child;return null;}
    private static String tagText(Element e,String... names){Element t=tag(e,names);return t==null?"":t.text();}
    private static Result rss(Document d,String base){
        Map<String,Item> rows=new LinkedHashMap<>();
        for(Element e:d.getAllElements()){
            if(!"item".equalsIgnoreCase(e.tagName())&&!"entry".equalsIgnoreCase(e.tagName()))continue;
            String page="",media="",cover="",duration="",title=tagText(e,"title"),desc=tagText(e,"description","summary","content");
            boolean video=false;
            for(Element n:e.getAllElements()){
                String tag=n.tagName().toLowerCase(Locale.ROOT);int colon=tag.indexOf(':');if(colon>0){String ns=tag.substring(0,colon);for(Element ancestor=n;ancestor!=null;ancestor=ancestor.parent())if(ancestor.hasAttr("xmlns:"+ns)){if(ancestor.attr("xmlns:"+ns).equals("http://search.yahoo.com/mrss/"))tag="media:"+tag.substring(colon+1);break;}}String type=n.attr("type").toLowerCase(Locale.ROOT),medium=n.attr("medium");
                if(tag.equals("link")&&n.parent()==e){String rel=n.attr("rel");if(rel.isEmpty()||rel.equals("alternate"))page=first(page,publicLink(base,first(n.attr("href"),n.text())));}
                if(tag.equals("enclosure")||tag.equals("media:content")||tag.equals("link")&&"enclosure".equals(n.attr("rel"))){
                    String u=url(base,first(n.attr("url"),n.attr("href")));if(type.startsWith("video/")||medium.equals("video")||mediaLink(u)||type.contains("mpegurl")||type.contains("dash+xml")){video=true;media=first(media,u);duration=first(duration,duration(n.attr("duration")));}
                }
                if(tag.equals("media:thumbnail"))cover=first(cover,publicLink(base,n.attr("url")));
                if(tag.equals("media:player")){video=true;page=first(page,publicLink(base,n.attr("url")));}
                if(tag.equals("media:title"))title=first(title,n.text());
                if(tag.equals("media:description"))desc=first(desc,n.text());
            }
            if(!video&&!mediaLink(page)&&!page.matches("(?i).*(?:/watch[/?]|/video[s]?[/=?]|/movie[s]?/|/episode[s]?/|/anime/|/phim/|/xem/|/status/).*"))continue;
            if(page.isEmpty())page=publicLink(base,mediaLink(media)&&!media.contains("?")?media:"");
            add(rows,new Item(page,title,cover,plain(desc),duration,"Video",media));if(rows.size()>=MAX_ROWS)break;
        }
        return new Result(new ArrayList<>(rows.values()),Collections.emptyList(),true);
    }
}
