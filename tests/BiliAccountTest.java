package io.nmd29.wvttsbridge.catalog;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import okhttp3.HttpUrl;
import org.json.*;
class BiliAccountTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void reject(String raw){try{BiliCookie.normalize(raw);throw new AssertionError("accepted invalid");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args)throws Exception{
        String normalized=BiliCookie.normalize("Cookie: ignored=value; SESSDATA=fake%2Ctest; DedeUserID=123; bili_jct=fixture");
        check(normalized.equals("SESSDATA=fake%2Ctest; bili_jct=fixture; DedeUserID=123"),"allowlist");
        reject("bili_jct=abc");reject("SESSDATA=one\r\nCookie: injected");reject("SESSDATA=x y");reject("SESSDATA=x; DedeUserID=abc");
        check(BiliCookie.api(HttpUrl.parse("https://api.bilibili.com/x/player/playurl")),"api TLS");
        for(String u:new String[]{"http://api.bilibili.com/x","https://api.bilibili.com.evil.test/x","https://a.bilivideo.com/video","https://b23.tv/test","https://sangtacviet.com/x","https://api.bilibili.com:444/x"})
            check(!BiliCookie.api(HttpUrl.parse(u)),"no credential leak");
        HttpUrl passport=HttpUrl.parse("https://passport.bilibili.com/x/passport-login/web/qrcode/poll");
        Map<String,String> out=new HashMap<>();BiliCookie.collect(out,passport,Arrays.asList("SESSDATA=fixture%2Cabc; Domain=.bilibili.com; Path=/; Secure; HttpOnly","bili_jct=fixture; Path=/; Secure","foreign=secret"));
        check(BiliCookie.header(out).equals("SESSDATA=fixture%2Cabc; bili_jct=fixture"),"Set-Cookie");
        Map<String,String> legacy=new HashMap<>();BiliCookie.query(legacy,HttpUrl.parse("https://www.bilibili.com/?SESSDATA=abc%2C123&DedeUserID=12"));
        check(BiliCookie.header(legacy).equals("SESSDATA=abc%2C123; DedeUserID=12"),"legacy success URL");
        check(BiliCookie.crossDomain(HttpUrl.parse("https://passport.biligame.com/x/passport-login/web/crossDomain?ticket=fake")),"official ticket");
        check(!BiliCookie.crossDomain(HttpUrl.parse("https://passport.biligame.com.evil.test/x/passport-login/web/crossDomain?ticket=fake")),"foreign ticket");
        check(!BiliLogin.account(new JSONObject("{code:-101}")).valid,"expired");
        BiliLogin.Account a=BiliLogin.account(new JSONObject("{code:0,data:{isLogin:true,uname:'Fixture',vipStatus:1}}"));
        check(a.valid&&a.vip&&a.name.equals("Fixture"),"verified account");
        JSONObject nav=new JSONObject("{data:{wbi_img:{img_url:'https://i0.hdslb.com/bfs/wbi/7cd084941338484aae1ad9425b84077c.png',sub_url:'https://i0.hdslb.com/bfs/wbi/4932caff0ff746eab6f01bf08b70ac45.png'}}}");
        String key=BiliWbi.key(nav);check(key.equals("ea1db124af3c7062474693fa704f4ff8"),"WBI fixture");
        HttpUrl signed=BiliWbi.sign(HttpUrl.parse("https://api.bilibili.com/x/player/playurl?qn=80&cid=123&bvid=BV1hLUhzVEgE"),key,1700000000);
        check(signed.encodedPath().equals("/x/player/wbi/playurl")&&signed.queryParameter("w_rid").matches("[a-f0-9]{32}"),"signed path");
        String fixture="https://www.bilibili.com/h5-app/passport/login/scan?key=example1234567890";
        boolean[][] qr=LoginQr.encode(fixture);StringBuilder matrix=new StringBuilder();for(boolean[] row:qr){for(boolean b:row)matrix.append(b?'1':'0');matrix.append('\n');}
        StringBuilder sha=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(matrix.toString().getBytes(StandardCharsets.UTF_8)))sha.append(String.format(Locale.ROOT,"%02x",b&255));
        check(sha.toString().equals("a46583123923217207647cb02d1aa8ba98773b4acda541d2fa5001b1170f2007"),"QR matches independent encoder");
        char[] max=new char[271];Arrays.fill(max,'a');check(LoginQr.encode(new String(max)).length==57,"QR capacity");
        System.out.println("PASS cookie normalization/scope, official QR ticket/cookie parsing, account expiry, WBI and independent QR matrix");
    }
}
