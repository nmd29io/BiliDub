package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.widget.*;
import android.view.*;
import java.util.function.Consumer;

/** A single active request per control group. No optimistic state, no automatic POST retry. */
final class XInteractionControls implements AutoCloseable {
    final LinearLayout view;
    private final Activity host;
    private final String post,handle;
    private final Button like,save,follow;
    private final Consumer<XActions.Profile> profile;
    private XActions.Profile info;
    private Boolean liked,saved,following;
    private String scope="";
    private XSource job;
    private boolean closed,active,loaded;
    XInteractionControls(Activity host,String post,String handle,Consumer<XActions.Profile> profile){
        this.host=host;this.post=post;this.handle=handle;this.profile=profile;
        view=new LinearLayout(host);view.setGravity(Gravity.CENTER_VERTICAL);
        like=post.isEmpty()?null:button("Thích",XActions.Kind.LIKE);
        save=post.isEmpty()?null:button("Lưu",XActions.Kind.BOOKMARK);
        follow=handle.isEmpty()?null:button("Theo dõi",XActions.Kind.FOLLOW);
        render();
    }
    private Button button(String title,XActions.Kind kind){
        Button b=new Button(host);b.setAllCaps(false);b.setText(title);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);
        view.addView(b,new LinearLayout.LayoutParams(0,UiStyle.dp(host,44),1));b.setOnClickListener(v->click(kind));return b;
    }
    private void display(Button b,Boolean state,String off,String on,boolean available){
        if(b==null)return;b.setText(state==null?off+" · kiểm tra":state?on:off);
        b.setEnabled(active&&job==null&&available);b.setAlpha(Boolean.TRUE.equals(state)?1f:.85f);
        if(Boolean.TRUE.equals(state))b.setTextColor(UiStyle.accent(host));else b.setTextColor(UiStyle.dark(host)?0xffe4e9ea:0xff273138);
    }
    private void render(){
        boolean signed=XSessionStore.present(host),allowed=signed&&job==null;
        display(like,liked,"♡ Thích","♥ Đã thích",allowed);display(save,saved,"Lưu","Đã lưu",allowed);
        display(follow,following,"Theo dõi","Đang theo dõi",allowed&&(info==null||!info.restricted));
        if(follow!=null&&info!=null&&info.id.equals(ownId))follow.setEnabled(false);
        if(job!=null){if(like!=null)like.setEnabled(false);if(save!=null)save.setEnabled(false);if(follow!=null)follow.setEnabled(false);}
    }
    private String ownId="";
    private void click(XActions.Kind kind){
        if(closed||!active||job!=null||!scope.equals(XSessionStore.scope(host)))return;
        Boolean state=kind==XActions.Kind.LIKE?liked:kind==XActions.Kind.BOOKMARK?saved:following;
        if(state==null){load(null,false);return;}
        if(kind==XActions.Kind.FOLLOW&&(info==null||info.id.equals(ownId)||info.restricted))return;
        load(kind,!state);
    }
    void active(boolean on){
        if(closed)return;String next=XSessionStore.scope(host);
        if(!next.equals(scope)){cancel();scope=next;loaded=false;liked=saved=following=null;info=null;ownId="";}
        if(active==on){if(on&&!loaded&&job==null)load(null,false);return;}
        active=on;if(on){if(!loaded)load(null,false);}else{cancel();loaded=false;liked=saved=following=null;}
        render();
    }
    private void cancel(){XSource s=job;job=null;if(s!=null)s.close();}
    private void load(XActions.Kind kind,boolean on){
        if(!active||closed||job!=null)return;
        final String expectedScope=scope;
        final XSession session;
        try{session=XSessionStore.read(host);}catch(Exception e){loaded=true;render();return;}
        if(session==null&&handle.isEmpty()){loaded=true;render();return;}
        if(kind!=null&&session==null)return;
        ownId=session==null?"":session.userId;
        final XSource source=new XSource(session);job=source;render();
        final String expected=info==null?"":info.id;
        new Thread(()->{
            XActions.Profile fetched=null;XActions.TweetState tweet=null;Boolean confirmed=null;String error="";
            try(XSource r=source){
                if(!expectedScope.equals(XSessionStore.scope(host)))throw new java.io.IOException("X · tài khoản đã đổi");
                if(kind==XActions.Kind.FOLLOW)confirmed=r.changeFollow(handle,expected,on);
                else if(kind!=null)confirmed=r.changeTweet(kind,post,on);
                else {
                    // Independent read failures must not disable a different supported control.
                    if(!handle.isEmpty())try{fetched=r.profile(handle);}catch(Exception ex){error="X · chưa đọc được hồ sơ";}
                    if(!post.isEmpty()&&session!=null)try{tweet=r.tweetState(post);}catch(Exception ex){error="X · chưa đọc được trạng thái bài";}
                }
            }catch(Exception ex){error="X · chưa xác nhận thao tác, chạm lại để kiểm tra";}
            final XActions.Profile p=fetched;final XActions.TweetState t=tweet;final Boolean ok=confirmed;final String msg=error;
            host.runOnUiThread(()->{
                // Even if the UI was closed, a confirmed/uncertain write must invalidate its account snapshots.
                if(kind!=null&&expectedScope.equals(XSessionStore.scope(host)))XSocialRefresh.changed(host,expectedScope,kind);
                if(closed||job!=source||!active||!scope.equals(expectedScope)||!expectedScope.equals(XSessionStore.scope(host)))return;
                job=null;loaded=true;
                if(kind==null){info=p;following=p==null||session==null?null:p.following;if(p!=null&&profile!=null)profile.accept(p);liked=t==null?null:t.liked;saved=t==null?null:t.saved;}
                else if(kind==XActions.Kind.FOLLOW)following=ok;else if(kind==XActions.Kind.LIKE)liked=ok;else saved=ok;
                if(kind!=null&&!msg.isEmpty())Toast.makeText(host,msg,Toast.LENGTH_LONG).show();
                if(kind==null&&p==null&&t==null&&!msg.isEmpty())Toast.makeText(host,msg,Toast.LENGTH_SHORT).show();
                render();
            });
        },"x-interaction").start();
    }
    public void close(){closed=true;cancel();}
}
