package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;

import android.app.Activity;
import android.os.Bundle;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.widget.*;

/** WebView for interactive first-party X login only. No JS bridge or credential forms. */
public final class XLoginActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(io.nmd29.wvttsbridge.shell.UiStyle.themed(base));}
    private WebView web;
    private TextView status;
    private boolean done,leaving;
    private static final String LOGIN="https://x.com/i/flow/login";
    private static boolean allowed(Uri uri){
        return uri!=null&&"https".equalsIgnoreCase(uri.getScheme())&&("x.com".equalsIgnoreCase(uri.getHost())||"twitter.com".equalsIgnoreCase(uri.getHost()))&&uri.getUserInfo()==null&&(uri.getPort()==-1||uri.getPort()==443);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);
        status=new TextView(this);status.setText("Đăng nhập trên trang X chính thức. BiliDub không lưu mật khẩu.");status.setPadding(12,12,12,12);root.addView(status);
        LinearLayout actions=new LinearLayout(this);
        Button cancel=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(this));cancel.setText("Hủy");cancel.setOnClickListener(v->finish());actions.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        Button complete=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(this));complete.setText("Hoàn tất");complete.setOnClickListener(v->complete(true));actions.addView(complete,new LinearLayout.LayoutParams(0,-2,1));root.addView(actions);
        web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);settings.setCacheMode(WebSettings.LOAD_NO_CACHE);settings.setSaveFormData(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                if(!req.isForMainFrame())return false;
                if(allowed(req.getUrl()))return false;
                status.setText("Chỉ hỗ trợ đăng nhập trực tiếp bằng X; liên kết ngoài đã bị chặn.");return true;
            }
            @Override public void onPageFinished(WebView view,String url){checkHome(url);}
            @Override public void doUpdateVisitedHistory(WebView view,String url,boolean reload){checkHome(url);}
            @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError error){if(req.isForMainFrame())status.setText("Không mở được trang đăng nhập X · kiểm tra mạng rồi thử lại.");}
        });
        CookieManager cookies=CookieManager.getInstance();cookies.setAcceptCookie(true);cookies.setAcceptThirdPartyCookies(web,false);
        // BiliDub has no other WebView; Bilibili's native cookies are stored separately.
        cookies.removeAllCookies(ignored->{if(!leaving&&web!=null){cookies.flush();WebStorage.getInstance().deleteAllData();web.loadUrl(LOGIN);}});
    }
    private void checkHome(String url){
        if(url==null||done||leaving)return;Uri uri=Uri.parse(url);
        if(allowed(uri)&&"/home".equals(uri.getPath()))complete(false);
    }
    private void complete(boolean explicit){
        if(done||leaving||web==null)return;
        Uri uri=Uri.parse(web.getUrl()==null?"":web.getUrl());
        if(!allowed(uri)||!"/home".equals(uri.getPath())){if(explicit)status.setText("Hãy hoàn tất đăng nhập rồi trở về trang chủ X.");return;}
        XSession session=XSession.parse(CookieManager.getInstance().getCookie("https://x.com/"));
        if(session==null){if(explicit)status.setText("X chưa cấp phiên đăng nhập đầy đủ. Thử lại sau khi trang chủ tải xong.");return;}
        done=true;
        try{XSessionStore.save(this,session);BridgeLog.add("X · đã lưu phiên đăng nhập");setResult(RESULT_OK);finish();}
        catch(Exception e){done=false;status.setText("Không lưu được phiên bảo mật. Thử lại.");}
    }
    @Override protected void onDestroy(){
        leaving=true;if(web!=null){web.stopLoading();web.loadUrl("about:blank");web.clearHistory();web.clearCache(true);web.destroy();web=null;}
        CookieManager.getInstance().removeAllCookies(ignored->CookieManager.getInstance().flush());WebStorage.getInstance().deleteAllData();
        super.onDestroy();
    }
}
