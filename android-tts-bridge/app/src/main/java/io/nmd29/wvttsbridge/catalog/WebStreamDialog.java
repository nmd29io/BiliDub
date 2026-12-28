package io.nmd29.wvttsbridge.catalog;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.MainActivity;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;

import android.app.*;
import android.os.*;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import java.io.ByteArrayInputStream;

/** Explicit user-driven discovery. The WebView is a detector, never the application playback engine. */
public final class WebStreamDialog {
    private final Activity host;private final Consumer<VideoOpenRequest> open;private final Handler ui=new Handler(Looper.getMainLooper());
    private final LinearLayout box,choices;private final TextView status;private final AlertDialog dialog;
    private WebStreamResolver job;private AlertDialog detector;
    private boolean closed;private long generation;
    private WebStreamResolver.Page page;private WebVideoMetadata.Item item;
    private final ArrayList<WebStreamResolver.Episode> inherited=new ArrayList<>();
    public static void showEpisode(Activity host,PlayerMediaView media,SeriesInfo.Episode episode,Consumer<VideoOpenRequest> open){
        ArrayList<WebStreamResolver.Episode> eps=new ArrayList<>();
        for(SeriesInfo.Episode e:media.series().episodes)if(!WebStreamResolver.clean(e.page).isEmpty())eps.add(new WebStreamResolver.Episode(e.page,e.title));
        if(!WebStreamResolver.clean(episode.page).isEmpty())show(host,new WebVideoMetadata.Item(episode.page,episode.title,media.cover(),media.description(),"","Web",""),eps,open);
    }
    public static AlertDialog show(Activity a,WebVideoMetadata.Item item,List<WebStreamResolver.Episode> episodes,Consumer<VideoOpenRequest> open){
        return new WebStreamDialog(a,item,episodes,open).dialog;
    }
    public static AlertDialog show(Activity a,String raw,Consumer<VideoOpenRequest> open){return show(a,new WebVideoMetadata.Item(raw,raw,"","","","Web",""),Collections.emptyList(),open);}
    private WebStreamDialog(Activity a,WebVideoMetadata.Item item,List<WebStreamResolver.Episode> episodes,Consumer<VideoOpenRequest> open){
        host=a;this.open=open;this.item=item;inherited.addAll(episodes);
        box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(16),dp(4),dp(16),dp(8));
        status=new TextView(a);status.setTextSize(14);box.addView(status);
        choices=new LinearLayout(a);choices.setOrientation(1);box.addView(choices);
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        dialog=UiDialogs.alert(a).setTitle(item.title).setView(scroll).setNeutralButton("Sao chép trang",(d,i)->copy()).setNegativeButton("Đóng",null).create();
        dialog.setOnDismissListener(d->{closed=true;cancel();if(detector!=null)detector.dismiss();});dialog.show();if(a instanceof MainActivity)((MainActivity)a).trackUiDialog(dialog);discover(item);
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private void copy(){ClipboardManager c=(ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);if(c!=null)c.setPrimaryClip(ClipData.newPlainText("Trang video",item.page));}
    private Button button(String title,Runnable click){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(host));b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->{if(!closed)click.run();});return b;}
    private void cancel(){generation++;if(job!=null)job.close();job=null;}
    private WebStreamResolver.Page merged(WebStreamResolver.Page p){
        LinkedHashMap<String,WebStreamResolver.Episode> map=new LinkedHashMap<>();
        for(WebStreamResolver.Episode e:inherited)if(map.size()<WebStreamResolver.MAX_EPISODES)map.put(e.page,e);
        for(WebStreamResolver.Episode e:p.episodes)if(map.size()<WebStreamResolver.MAX_EPISODES)map.put(e.page,e);
        inherited.clear();inherited.addAll(map.values());return new WebStreamResolver.Page(p.item,new ArrayList<>(inherited),p.candidates,p.frames,p.referrers,p.details);
    }
    private void discover(WebVideoMetadata.Item next){
        cancel();item=next;dialog.setTitle(next.title);choices.removeAllViews();UiStyle.status(status,next.detail()+"\n"+next.description+"\n\nĐang tìm danh sách tập và media…");
        final WebStreamResolver resolver=new WebStreamResolver();job=resolver;final long ticket=generation;
        new Thread(()->{try(WebStreamResolver r=resolver){WebStreamResolver.Page p=r.discover(next);ui.post(()->{if(current(ticket)){job=null;page=merged(p);item=page.item;render("");}});}catch(Exception e){ui.post(()->{if(current(ticket)){job=null;page=merged(new WebStreamResolver.Page(next,Collections.emptyList(),next.media.isEmpty()?Collections.emptyList():Collections.singletonList(next.media),Collections.emptyList()));render("Không đọc được HTML · thử phát hiện qua WebView.");}});}},"web-discover").start();
    }
    private boolean current(long ticket){return !closed&&generation==ticket&&!host.isDestroyed();}
    private void render(String message){
        dialog.setTitle(item.title);UiStyle.status(status,item.detail()+"\n"+item.description+"\n\n"+(message.isEmpty()?"Chọn tập hoặc luồng media công khai.":message));choices.removeAllViews();
        if(!page.episodes.isEmpty()){
            ArrayList<WebStreamResolver.Episode> eps=new ArrayList<>(page.episodes);choices.addView(button("Danh sách tập ("+eps.size()+")",()->{
                String[] labels=new String[eps.size()];for(int i=0;i<labels.length;i++)labels[i]=eps.get(i).title+(eps.get(i).page.equals(item.page)?" · hiện tại":"");
                AlertDialog list=UiDialogs.alert(host).setTitle("Chọn tập").setItems(labels,(d,i)->{WebStreamResolver.Episode e=eps.get(i);discover(new WebVideoMetadata.Item(e.page,e.title,item.cover,item.description,"","Web",""));}).setNegativeButton("Đóng",null).show();
                if(host instanceof MainActivity)((MainActivity)host).trackUiDialog(list);
            }));
        }
        for(int i=0;i<page.candidates.size();i++){String u=page.candidates.get(i);String type=page.kind(u);choices.addView(button("Phát MPV · "+(type.isEmpty()?"media":type)+" "+(i+1)+(page.depth(u)>0?" · iframe":""),()->validate(u)));}
        choices.addView(button("Phát hiện media qua WebView",this::intercept));
    }
    private void validate(String candidate){validate(candidate,page.referrer(candidate),page.kind(candidate));}
    private void validate(String candidate,String referrer,String kind){
        cancel();final long ticket=generation;final WebStreamResolver resolver=new WebStreamResolver();job=resolver;final WebStreamResolver.Page target=page;
        choices.removeAllViews();UiStyle.status(status,"Đang kiểm tra media công khai, VOD và định dạng…");
        new Thread(()->{try(WebStreamResolver r=resolver){WebStreamResolver.Prepared prepared=r.validate(target,candidate,referrer,kind);ui.post(()->{
            if(!current(ticket))return;job=null;WebStreamResolver.remember(prepared);dialog.dismiss();open.accept(VideoOpenRequest.open(prepared.page));
        });}catch(Exception e){ui.post(()->{if(current(ticket)){job=null;render("Không mở được media · "+(e instanceof java.io.IOException?e.getMessage():"định dạng không hỗ trợ"));}});}},"web-validate").start();
    }
    private void intercept(){
        if(page==null)return;
        if(WebStreamResolver.clean(item.page).isEmpty())return;
        AlertDialog consent=UiDialogs.alert(host).setTitle("Phát hiện media").setMessage("Mở trang trong WebView. Chạm nút phát trên trang rồi chọn luồng công khai phát bằng MPV. Không đăng nhập, nhập thông tin cá nhân hoặc sử dụng nội dung không có quyền truy cập.").setNegativeButton("Hủy",null).setPositiveButton("Mở WebView",(d,i)->detect()).show();
        if(host instanceof MainActivity)((MainActivity)host).trackUiDialog(consent);
    }
    private void detect(){
        if(closed)return;
        final String webPage=item.page; final long ticket=generation;
        LinearLayout layout=new LinearLayout(host);layout.setOrientation(1);
        TextView hint=new TextView(host);hint.setPadding(dp(12),dp(8),dp(12),dp(8));hint.setText("Chạm phát trên trang · 0 luồng");layout.addView(hint);
        Button select=button("Chọn luồng MPV",()->{});select.setEnabled(false);layout.addView(select);
        WebView web=new WebView(host);layout.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        WebSettings cfg=web.getSettings();cfg.setJavaScriptEnabled(true);cfg.setDomStorageEnabled(false);cfg.setAllowFileAccess(false);cfg.setAllowContentAccess(false);cfg.setAllowFileAccessFromFileURLs(false);cfg.setAllowUniversalAccessFromFileURLs(false);cfg.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);cfg.setMediaPlaybackRequiresUserGesture(true);cfg.setSupportMultipleWindows(false);cfg.setJavaScriptCanOpenWindowsAutomatically(false);cfg.setSaveFormData(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        WebMediaResolverV2.Registry observed=new WebMediaResolverV2.Registry();Map<String,Boolean> hosts=new java.util.concurrent.ConcurrentHashMap<>();java.util.concurrent.atomic.AtomicBoolean done=new java.util.concurrent.atomic.AtomicBoolean();
        AlertDialog browser=UiDialogs.alert(host).setTitle("Phát hiện media công khai").setView(layout).setNegativeButton("Đóng",null).create();
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon){
                observed.reset();select.setEnabled(false);hint.setText("Chạm phát trên trang · 0 luồng");
                if(WebStreamResolver.clean(url).isEmpty()||!WebStreamResolver.sameOrigin(webPage,url)){v.stopLoading();browser.dismiss();}
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){String u=req.getUrl().toString();return WebStreamResolver.clean(u).isEmpty()||req.isForMainFrame()&&!WebStreamResolver.sameOrigin(webPage,u);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                long navigation=observed.epoch();
                String u=req.getUrl().toString();String clean=WebStreamResolver.clean(u);
                // DNS validation runs on the request worker, not UI. Only the public referrer origin may be retained; no cookies, auth or response bodies.
                if(clean.isEmpty()||hosts.size()>128)return blocked();
                String h=req.getUrl().getHost();if(h==null)return blocked();
                Boolean allowed=hosts.get(h);if(allowed==null){allowed=WebStreamResolver.publicHost(clean);hosts.put(h,allowed);}
                if(!allowed||done.get())return blocked();
                if("GET".equals(req.getMethod())&&!req.isForMainFrame()){
                    String kind=WebMediaResolverV2.requestHint(clean,req.getRequestHeaders());
                    if(!kind.isEmpty()){
                        String referrer=WebPlaybackContext.observed(req.getRequestHeaders());
                        WebMediaResolverV2.Candidate candidate=new WebMediaResolverV2.Candidate(clean,kind,referrer,0);
                        ui.post(()->{if(!done.get()&&current(ticket)&&observed.add(navigation,candidate)){
                            hint.setText("Đã phát hiện "+observed.snapshot().size()+" luồng · chọn để kiểm tra");select.setEnabled(true);
                        }});
                    }
                }
                return null;
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){browser.dismiss();return true;}
            @Override public void onReceivedClientCertRequest(WebView v,ClientCertRequest request){request.cancel();}
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,android.net.http.SslError e){h.cancel();}
            @Override public void onReceivedHttpAuthRequest(WebView v,HttpAuthHandler h,String host,String realm){h.cancel();}
        });
        web.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}@Override public boolean onShowFileChooser(WebView v,android.webkit.ValueCallback<android.net.Uri[]> cb,FileChooserParams p){cb.onReceiveValue(null);return true;}});
        detector=browser;browser.setOnDismissListener(d->{detector=null;if(done.compareAndSet(false,true)){observed.reset();web.stopLoading();web.onPause();web.setWebViewClient(null);layout.removeView(web);web.destroy();}});
        select.setOnClickListener(v->{
            long navigation=observed.epoch();List<WebMediaResolverV2.Candidate> candidates=observed.snapshot();
            if(candidates.isEmpty())return;
            String[] labels=new String[candidates.size()];
            for(int i=0;i<labels.length;i++){
                WebMediaResolverV2.Candidate c=candidates.get(i);
                labels[i]=(c.kind.isEmpty()?"media":c.kind)+" · "+NativeMedia.cdnHost(c.url)+" · "+(i+1);
            }
            AlertDialog pick=UiDialogs.alert(host).setTitle("Luồng phát hiện được").setItems(labels,(d,i)->{
                WebMediaResolverV2.Candidate latest=observed.get(navigation,candidates.get(i).url);
                if(latest!=null&&!done.get()&&current(ticket)){browser.dismiss();validate(latest.url,latest.referrer,latest.kind);}
                else if(!done.get())hint.setText("Trang đã thay đổi · chọn lại luồng");
            }).setNegativeButton("Hủy",null).show();
            if(host instanceof MainActivity)((MainActivity)host).trackUiDialog(pick);
        });
        browser.show();if(host instanceof MainActivity)((MainActivity)host).trackUiDialog(browser);
        if(browser.getWindow()!=null)browser.getWindow().setLayout(-1,Math.round(host.getResources().getDisplayMetrics().heightPixels*.8f));
        web.loadUrl(webPage);
    }
    private static WebResourceResponse blocked(){return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
}


