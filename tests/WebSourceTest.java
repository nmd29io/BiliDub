package io.nmd29.wvttsbridge.catalog;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class WebSourceTest{
    static final String BASE="https://example.com/catalog";
    static final WebVideoMetadata.Selectors AUTO=new WebVideoMetadata.Selectors("","","","");
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static WebVideoMetadata.Item one(String input){WebVideoMetadata.Result r=WebVideoMetadata.parse(input,BASE,AUTO);check(r.rows.size()==1,"one row, got "+r.rows.size());return r.rows.get(0);}
    public static void main(String[] args)throws Exception{
        WebVideoMetadata.Item og=one("<html><head><meta property='og:type' content='video.other'><meta property='og:title' content='Open Graph &amp; test'><meta property='og:image' content='/poster.jpg'><meta property='og:video' content='/movie.mp4'><meta name='description' content='About'></head></html>");
        check(og.title.equals("Open Graph & test")&&og.cover.equals("https://example.com/poster.jpg")&&og.media.endsWith("movie.mp4")&&og.description.equals("About"),"Open Graph and relative URLs");
        WebVideoMetadata.Item ld=one("<script type='application/ld+json'>{\"@type\":\"VideoObject\",\"name\":\"JSON video\",\"thumbnailUrl\":[\"/a.jpg\"],\"duration\":\"PT2M5S\",\"contentUrl\":\"https://media.example.com/video.m3u8?token=secret\"}</script>");
        check(ld.title.equals("JSON video")&&ld.duration.equals("2:05")&&ld.media.contains("token=secret"),"detail JSON-LD / content URL");
        String list="<script type='application/ld+json'>{\"@graph\":[{\"@type\":\"ItemList\",\"itemListElement\":[{\"@type\":\"ListItem\",\"item\":{\"@type\":\"Movie\",\"url\":\"/movie/1\",\"name\":\"Film\"}},{\"@type\":\"ListItem\",\"item\":{\"@type\":[\"Thing\",\"TVEpisode\"],\"url\":\"/episode/2\",\"name\":\"Episode\"}}]}]}</script>";
        WebVideoMetadata.Result structured=WebVideoMetadata.parse(list,BASE,AUTO);
        check(structured.rows.size()==2&&structured.rows.get(1).kind.equals("TVEpisode"),"ItemList graph");
        WebVideoMetadata.Item twitter=WebVideoMetadata.detail("<meta name='twitter:title' content='Twitter card'><meta name='twitter:image' content='/x.png'><video poster='/fallback.png'><source src='/clip.webm'></video>",BASE);
        check(twitter.title.equals("Twitter card")&&twitter.media.endsWith(".webm")&&twitter.cover.endsWith("x.png"),"Twitter and DOM fallback");
        WebVideoMetadata.Result rss=WebVideoMetadata.parse("<?xml version='1.0'?><rss xmlns:media='http://search.yahoo.com/mrss/'><channel><item><title>Episode</title><link>https://example.com/watch?id=1</link><media:content url='https://cdn.example.com/video.mp4' type='video/mp4' duration='120'/><media:thumbnail url='/rss.jpg'/><description>&lt;b&gt;Hello&lt;/b&gt;</description></item><item><title>News</title><link>https://example.com/news/1</link></item></channel></rss>",BASE,AUTO);
        check(rss.feed&&rss.rows.size()==1&&rss.rows.get(0).cover.endsWith("rss.jpg")&&rss.rows.get(0).duration.equals("2:00")&&rss.rows.get(0).description.equals("Hello"),"RSS media only");
        WebVideoMetadata.Item atom=one("<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Atom</title><link rel='alternate' href='/watch/2'/><link rel='enclosure' href='https://cdn.example.com/v' type='video/mp4'/></entry></feed>");
        check(atom.title.equals("Atom")&&atom.media.endsWith("/v"),"Atom enclosure with no suffix");
        WebVideoMetadata.Result discover=WebVideoMetadata.parse("<link rel='alternate' type='application/atom+xml' href='/feed.xml'><a href='/watch/3'><img src='/poster.jpg' alt='Video 3'></a><a href='/login'><img alt='Login' src='/logo.png'></a>",BASE,AUTO);
        check(discover.feeds.size()==1&&discover.feeds.get(0).endsWith("/feed.xml")&&discover.rows.size()==1,"feed discovery and conservative card detection");
        WebVideoMetadata.Selectors css=new WebVideoMetadata.Selectors(".card","h3","a","img");css.validate();
        WebVideoMetadata.Result custom=WebVideoMetadata.parse("<article class='card'><h3>Custom</h3><a href='/detail/1'><img data-src='/lazy.jpg'></a></article>",BASE,css);
        check(custom.rows.size()==1&&custom.rows.get(0).title.equals("Custom")&&custom.rows.get(0).cover.endsWith("lazy.jpg"),"CSS custom + lazy image");
        check(WebVideoMetadata.url(BASE,"http://example.com").isEmpty()&&WebVideoMetadata.url(BASE,"https://127.0.0.1/").isEmpty()&&WebVideoMetadata.url(BASE,"https://a:b@example.com").isEmpty()&&WebVideoMetadata.url(BASE,"javascript:alert(1)").isEmpty(),"unsafe URL rejection");
        check(WebVideoMetadata.publicLink(BASE,"/watch?id=1&token=secret").isEmpty()&&WebVideoMetadata.publicLink(BASE,"/watch?signature=secret").isEmpty(),"auth URL rejection");
        check(!WebSource.publicAddress(InetAddress.getByName("127.0.0.1"))&&!WebSource.publicAddress(InetAddress.getByName("192.168.1.1"))&&!WebSource.publicAddress(InetAddress.getByName("100.64.1.2"))&&!WebSource.publicAddress(InetAddress.getByName("fc00::1"))&&WebSource.publicAddress(InetAddress.getByName("8.8.8.8")),"public DNS addresses only");
        check(WebSource.next(BASE,"http://example.com/x").isEmpty()&&WebSource.next(BASE,"/next").equals("https://example.com/next"),"redirect policy");
        String id=UUID.randomUUID().toString();WebSource.Config cfg=new WebSource.Config(id,"Source",BASE,css);
        check(cfg.key().equals(WebSource.Config.read(cfg.json()).key())&&!cfg.key().equals(new WebSource.Config(id,"Source",BASE,AUTO).key()),"config persisted and cache keyed by selectors");
        long now=System.currentTimeMillis();WebSnapshot snap=new WebSnapshot(Arrays.asList(ld,og),1,-31,now);byte[] encoded=snap.encode();
        check(!new String(encoded,StandardCharsets.UTF_8).contains("secret")&&!new String(encoded,StandardCharsets.UTF_8).contains("movie.mp4"),"no stream URL in snapshot");
        WebSnapshot decoded=WebSnapshot.decode(new WebSnapshot(Arrays.asList(ld),0,-31,now).encode(),now);
        check(decoded.rows.size()==1&&decoded.rows.get(0).media.isEmpty()&&decoded.top==-31,"snapshot roundtrip");
        check(WebSnapshot.decode(encoded,now+8L*86400000)==null,"TTL");
        WebVideoMetadata.Item timed=new WebVideoMetadata.Item(BASE,"Example","","","358:15","Video","");
        check(timed.durationLabel().equals("5:58:15")&&timed.detail().endsWith(" · 5:58:15")&&timed.viewCount()==-1,"shared duration badge and unknown views");
        WebVideoMetadata.Item direct=new WebVideoMetadata.Item("https://cdn.example.com/only.mp4","Direct","","","","Video","https://cdn.example.com/only.mp4");
        check(WebSnapshot.decode(new WebSnapshot(Arrays.asList(direct),0,0,now).encode(),now)==null,"re-fetch a direct-only feed rather than restore an empty incomplete cache");
        check(WebVideoMetadata.detail("<meta property='og:video' content='/embed/player.html'><meta property='og:video:type' content='text/html'>",BASE).media.isEmpty(),"do not mislabel HTML embed as direct media");
        String deep="[".repeat(64)+"0"+"]".repeat(64);
        check(WebVideoMetadata.parse("<script type='application/ld+json'>"+deep+"</script>",BASE,AUTO).rows.isEmpty(),"deep JSON rejected safely");
        StringBuilder many=new StringBuilder();for(int i=0;i<300;i++)many.append("<a href='/watch/").append(i).append("'><img alt='Video'></a>");
        check(WebVideoMetadata.parse(many.toString(),BASE,AUTO).rows.size()==WebVideoMetadata.MAX_ROWS,"row bound");
        System.out.println("PASS web OG/JSON-LD/DOM/RSS/Atom/Media RSS, CSS, URL/DNS guards, config/cache scope, time and limits");
    }
}
