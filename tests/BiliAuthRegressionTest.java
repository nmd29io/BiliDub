package io.nmd29.wvttsbridge;
import java.io.IOException;
import okhttp3.HttpUrl;
import org.json.JSONObject;

public final class BiliAuthRegressionTest {
    private static final HttpUrl INPUT=BiliPlaySessionTest.VIDEO;
    private static int failures;
    interface Case { void run() throws Exception; }
    static void run(String name, Case test) {
        try { test.run(); System.out.println("PASS "+name); }
        catch(Exception|AssertionError e) { failures++; System.out.println("FAIL "+name+" ["+e.getClass().getSimpleName()+"]"); }
    }
    static void require(boolean b) { if(!b) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        run("guest can resolve even if nav is unavailable", () -> {
            int[] plays={0};
            BiliPlaySession session=new BiliPlaySession("",(url,max,cookie,ref)->{
                if(url.equals(BiliLogin.NAV)) throw new IOException("nav unavailable");
                require(cookie.isEmpty()); require(url.encodedPath().equals("/x/player/playurl"));
                plays[0]++; return BiliPlaySessionTest.streams(false);
            },s->{});
            session.get(INPUT,4096); require(plays[0]==1);
        });
        run("guest does not need WBI key from nav", () -> {
            BiliPlaySession session=new BiliPlaySession("",(url,max,cookie,ref)->{
                if(url.equals(BiliLogin.NAV)) return new JSONObject("{code:-101,data:{isLogin:false}}");
                require(cookie.isEmpty()); require(url.encodedPath().equals("/x/player/playurl"));
                return BiliPlaySessionTest.streams(false);
            },s->{});
            session.get(INPUT,4096);
        });
        run("expired session uses anonymous credentials only", () -> {
            BiliPlaySession session=new BiliPlaySession(BiliPlaySessionTest.COOKIE,(url,max,cookie,ref)->{
                if(url.equals(BiliLogin.NAV)) return BiliPlaySessionTest.nav(false);
                require(cookie.isEmpty()); require(url.encodedPath().equals("/x/player/playurl"));
                return BiliPlaySessionTest.streams(false);
            },s->{});
            session.get(INPUT,4096);
        });
        run("valid session still uses WBI and authorized qn", () -> {
            BiliPlaySession session=new BiliPlaySession(BiliPlaySessionTest.COOKIE,(url,max,cookie,ref)->{
                require(cookie.equals(BiliPlaySessionTest.COOKIE));
                if(url.equals(BiliLogin.NAV)) return BiliPlaySessionTest.nav(true);
                require(url.encodedPath().equals("/x/player/wbi/playurl"));
                require("80".equals(url.queryParameter("qn")));
                return BiliPlaySessionTest.streams(false);
            },s->{});
            session.get(INPUT,4096);
        });
        if(failures>0) throw new AssertionError(failures+" authentication regressions against old guest behavior");
    }
}
