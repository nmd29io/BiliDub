package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;

import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import android.widget.*;
import android.view.*;
import java.util.Locale;
import java.util.function.Consumer;

/** Shared UI for video and author interactions. A single cache/in-flight operation
 * per entity projects confirmed state into every currently visible control. */
public final class SocialControls implements AutoCloseable {
    public final LinearLayout view;
    private final Activity host;
    private final SocialProvider provider;
    private final String post,author;
    private final Button like,save,follow;
    private final Consumer<SocialProvider.Author> profile;
    private final AutoCloseable events;
    private String scope="";
    private boolean closed,active;
    private SocialProvider.Author displayed;
    private TextView followLabel,likeLabel;
    private long likeCount=-1;private Boolean observedLike;
    public SocialControls(Activity host,SocialProvider provider,String post,String author,Consumer<SocialProvider.Author> profile){
        this.host=host;this.provider=provider;this.post=post;this.author=author;this.profile=profile;
        view=new LinearLayout(host);view.setGravity(Gravity.CENTER_VERTICAL);
        like=post.isEmpty()?null:button("Thích",SocialProvider.Kind.LIKE);
        save=post.isEmpty()?null:button("Lưu",SocialProvider.Kind.SAVE);
        follow=author.isEmpty()?null:button("Theo dõi",SocialProvider.Kind.FOLLOW);
        events=AppEvents.observe(change->{if(change==AppEvents.Change.SOCIAL_STATE&&active&&!closed)render();});
        render();
    }
    private Button button(String title,SocialProvider.Kind kind){
        PlayerIconButton b=new PlayerIconButton(host,kind==SocialProvider.Kind.LIKE?("X".equalsIgnoreCase(provider.platform())?PlayerIconButton.HEART:PlayerIconButton.THUMB_UP):kind==SocialProvider.Kind.SAVE?PlayerIconButton.BOOKMARK:PlayerIconButton.USER_ADD,title);b.setBackground(UiStyle.ripple(host,android.graphics.Color.TRANSPARENT,12));b.setMinWidth(0);b.setMinimumWidth(0);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,UiStyle.dp(host,40),1);bp.setMargins(UiStyle.dp(host,2),0,UiStyle.dp(host,2),0);view.addView(b,bp);b.setOnClickListener(v->click(kind));return b;
    }
    public void attachFollow(LinearLayout owner){
        if(follow!=null&&follow.getParent()==view){view.removeView(follow);owner.addView(follow,new LinearLayout.LayoutParams(UiStyle.dp(host,52),UiStyle.dp(host,48)));}
    }
    /** Player-only compact action row; preserve the shared confirmed-state buttons. */
    public void compact(View avatar,View share,long likes){
        view.removeAllViews();likeCount=likes;
        if(avatar!=null){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(UiStyle.dp(host,40),UiStyle.dp(host,40));lp.setMarginEnd(UiStyle.dp(host,4));view.addView(avatar,lp);}
        if(follow!=null)followLabel=compactGroup(follow,"Theo dõi");
        if(like!=null)likeLabel=compactGroup(like,count(likeCount));
        if(save!=null)view.addView(save,new LinearLayout.LayoutParams(UiStyle.dp(host,44),UiStyle.dp(host,48)));
        if(share!=null)view.addView(share,new LinearLayout.LayoutParams(UiStyle.dp(host,44),UiStyle.dp(host,48)));
        render();
    }
    private String count(long value){return value<0?"—":value<10000?java.text.NumberFormat.getIntegerInstance().format(value):value<1000000?String.format(Locale.ROOT,"%.1fK",value/1000.0):String.format(Locale.ROOT,"%.1fM",value/1000000.0);}
    private TextView compactGroup(Button button,String label){
        LinearLayout group=new LinearLayout(host);group.setGravity(Gravity.CENTER_VERTICAL);
        group.addView(button,new LinearLayout.LayoutParams(UiStyle.dp(host,38),UiStyle.dp(host,48)));
        TextView caption=UiStyle.textView(host);caption.setTextSize(12);caption.setSingleLine(true);caption.setTextColor(UiStyle.text(host));caption.setText(label);caption.setPadding(0,0,UiStyle.dp(host,6),0);caption.setOnClickListener(v->button.performClick());
        group.addView(caption,new LinearLayout.LayoutParams(-2,-2));view.addView(group,new LinearLayout.LayoutParams(-2,UiStyle.dp(host,48)));return caption;
    }
    private String key(boolean isAuthor){
        String id=isAuthor?author.toLowerCase(Locale.ROOT):post;
        return SocialRepository.key(provider.platform(),scope,isAuthor?"author":"video",id);
    }
    private SocialProvider.Post post(){return (SocialProvider.Post)SocialRepository.get(key(false));}
    private SocialProvider.Author author(){return (SocialProvider.Author)SocialRepository.get(key(true));}
    private boolean sameScope(){return !closed&&scope.equals(provider.scope());}
    private boolean current(){return active&&sameScope();}
    private void display(Button b,Boolean state,String off,String on,boolean pending,boolean allowed){
        if(b==null)return;
        boolean busy=pending&&state==null;
        PlayerIconButton icon=(PlayerIconButton)b;icon.busy(busy);icon.filled(Boolean.TRUE.equals(state));
        String label=busy?"Đang cập nhật "+off:Boolean.TRUE.equals(state)?on:off;
        icon.setContentDescription(label);icon.setTooltipText(label);
        b.setEnabled(current()&&!pending&&allowed);
        b.setAlpha(Boolean.TRUE.equals(state)?1f:.85f);
        b.setTextColor(Boolean.TRUE.equals(state)?UiStyle.accent(host):UiStyle.text(host));
    }
    private void render(){
        SocialProvider.Post p=sameScope()?post():null;SocialProvider.Author a=sameScope()?author():null;
        boolean postBusy=SocialRepository.pending(key(false)),authorBusy=SocialRepository.pending(key(true));
        display(like,p==null?null:p.liked,"Thích","Đã thích",postBusy,true);
        display(save,p==null?null:p.saved,"Lưu","Đã lưu",postBusy,true);
        int relation=a==null?-1:a.relation;
        display(follow,relation<0?null:BiliCommunity.followed(relation),"Theo dõi","Đã theo dõi",authorBusy,relation!=-2&&relation!=128&&relation!=1);
        if(follow!=null&&(!authorBusy||relation!=-1)){
            ((PlayerIconButton)follow).icon(BiliCommunity.followed(relation)?PlayerIconButton.USER_CHECK:PlayerIconButton.USER_ADD);
            String label=relation==-2?"Kênh của bạn":relation==128?"Không khả dụng":relation==1?"Theo dõi riêng":null;
            if(label!=null){follow.setContentDescription(label);follow.setTooltipText(label);}
        }
        if(followLabel!=null)followLabel.setText(BiliCommunity.followed(relation)?"Đã theo dõi":"Theo dõi");
        if(likeLabel!=null){
            Boolean confirmed=p==null?null:p.liked;
            if(confirmed!=null){if(observedLike!=null&&!observedLike.equals(confirmed)&&likeCount>=0)likeCount=Math.max(0,likeCount+(confirmed?1:-1));observedLike=confirmed;}
            likeLabel.setText(count(likeCount));
        }
        if(a!=null&&profile!=null&&current()&&a!=displayed){displayed=a;profile.accept(a);}
    }
    public void active(boolean value){
        if(closed)return;
        String next=provider.scope();boolean changed=!next.equals(scope)||active!=value;
        if(!next.equals(scope)){displayed=null;observedLike=null;}scope=next;active=value;
        if(value&&changed){
            if(!author.isEmpty())request(true,false,null);
            if(!post.isEmpty()&&provider.signed())request(false,false,null);
        }
        render();
    }
    private void click(SocialProvider.Kind kind){
        if(!current())return;
        if(!provider.signed()){Toast.makeText(host,"Đăng nhập trong Cài đặt để tương tác",Toast.LENGTH_SHORT).show();return;}
        boolean isAuthor=kind==SocialProvider.Kind.FOLLOW;
        if(SocialRepository.pending(key(isAuthor)))return;
        if(isAuthor){
            SocialProvider.Author a=author();
            if(a==null||a.relation==-1){
                String expected=scope;
                androidx.appcompat.app.AlertDialog.Builder dialog=UiDialogs.alert(host);
                dialog.setMessage("Chưa xác minh trạng thái theo dõi.")
                    .setNeutralButton("Kiểm tra lại",(d,i)->{if(current()&&expected.equals(scope))request(true,true,null);}).setNegativeButton("Hủy",null);
                if(provider.explicitUnknownFollow()){
                    SocialProvider.Author before=a==null?new SocialProvider.Author(author,"","","",-1,-1,-1):a;
                    dialog.setPositiveButton("Theo dõi",(d,i)->{if(current()&&expected.equals(scope))request(true,true,()->provider.follow(author,before,true,expected));});
                }
                dialog.show();return;
            }
            if(!BiliCommunity.canModify(a.relation))return;
            boolean on=!BiliCommunity.followed(a.relation);
            String expected=scope;
            Runnable change=()->{if(current()&&expected.equals(scope))request(true,true,()->provider.follow(author,a,on,expected));};
            if(on)change.run();else UiDialogs.alert(host).setMessage("Bỏ theo dõi tài khoản này?")
                .setPositiveButton("Bỏ theo dõi",(d,i)->change.run()).setNegativeButton("Hủy",null).show();
            return;
        }
        SocialProvider.Post p=post();Boolean state=p==null?null:kind==SocialProvider.Kind.LIKE?p.liked:p.saved;
        if(state==null){request(false,true,null);return;}
        String expected=scope;
        if(kind==SocialProvider.Kind.SAVE&&provider.folderSave()){
            if(p.folders.isEmpty()){Toast.makeText(host,"Không có thư mục lưu khả dụng",Toast.LENGTH_SHORT).show();return;}
            String[] labels=new String[p.folders.size()];
            for(int n=0;n<labels.length;n++){SocialProvider.Folder item=p.folders.get(n);labels[n]=(item.selected?"✓ ":"")+item.title;}
            UiDialogs.menu(host).setTitle("Lưu vào thư mục").setItems(labels,(d,i)->{
                if(!current()||!expected.equals(scope))return;SocialProvider.Folder item=p.folders.get(i);
                request(false,true,()->provider.changePost(kind,post,!item.selected,item.id,expected));
            }).setNegativeButton("Hủy",null).show();
        }else request(false,true,()->provider.changePost(kind,post,!state,"",expected));
    }
    private void request(boolean isAuthor,boolean force,java.util.concurrent.Callable<Object> mutation){
        if(!current())return;
        final String expected=scope;
        submit(host,provider,expected,key(isAuthor),force,mutation!=null?mutation:()->isAuthor?provider.author(author):provider.post(post),(confirmed,error)->{
            if(current()&&scope.equals(expected)&&error&&mutation!=null)
                Toast.makeText(host,"Chưa xác nhận thao tác · chạm để kiểm tra lại",Toast.LENGTH_LONG).show();
        });
    }
    private static boolean submit(Activity host,SocialProvider provider,String expected,String key,boolean force,
            java.util.concurrent.Callable<Object> work,java.util.function.BiConsumer<Object,Boolean> done){
        if(!expected.equals(provider.scope())||!SocialRepository.begin(key,force))return false;
        AppEvents.publish(AppEvents.Change.SOCIAL_STATE);
        new Thread(()->{
            Object result=null;boolean failed=false;
            try{
                if(!expected.equals(provider.scope()))throw new java.io.IOException("Phiên thay đổi");
                result=work.call();if(!expected.equals(provider.scope()))result=null;
            }catch(Exception e){failed=true;BridgeLog.add("Tương tác · "+provider.platform()+" · "+e.getClass().getSimpleName());}
            final Object confirmed=result;final boolean error=failed;
            host.runOnUiThread(()->{
                Object valid=expected.equals(provider.scope())?confirmed:null;
                SocialRepository.finish(key,valid==null?null:mergeConfirmed(SocialRepository.get(key),valid));
                AppEvents.publish(AppEvents.Change.SOCIAL_STATE);
                done.accept(valid,error||valid==null);
            });
        },"social-state").start();return true;
    }
    private static boolean ready(Activity host,SocialProvider provider,java.util.function.BooleanSupplier allowed){
        if(!allowed.getAsBoolean()||host.isFinishing()||host.isDestroyed())return false;
        if(!provider.signed()){notice(host,"Đăng nhập trong Cài đặt để tương tác");return false;}
        return true;
    }
    private static void notice(Activity host,String text){if(!host.isFinishing()&&!host.isDestroyed())Toast.makeText(host,text,Toast.LENGTH_SHORT).show();}
    /** Explicit add-only actions. Read account state only after the user taps. */
    static void quickAdd(Activity host,SocialProvider provider,String post,String bvid,SocialProvider.Kind kind,java.util.function.BooleanSupplier allowed){
        if(!ready(host,provider,allowed))return;
        final String expected=provider.scope();
        if(post.isEmpty()&&provider instanceof SocialProvider.Bili&&!bvid.isEmpty()){
            String key=SocialRepository.key(provider.platform(),expected,"aid",bvid);
            if(!submit(host,provider,expected,key,false,()->((SocialProvider.Bili)provider).resolveAid(bvid,expected),(result,error)->{
                if(!allowed.getAsBoolean()||!expected.equals(provider.scope()))return;
                if(error||!(result instanceof String))notice(host,"Không xác định được video");
                else quickAddResolved(host,provider,(String)result,expected,kind,allowed);
            })){
                Object cached=SocialRepository.get(key);
                if(cached instanceof String&&!SocialRepository.pending(key))quickAddResolved(host,provider,(String)cached,expected,kind,allowed);
                else notice(host,"Đang xác định video");
            }
        }else if(!post.isEmpty())quickAddResolved(host,provider,post,expected,kind,allowed);
    }
    private static void quickAddResolved(Activity host,SocialProvider provider,String post,String expected,SocialProvider.Kind kind,java.util.function.BooleanSupplier allowed){
        if(!ready(host,provider,allowed)||!expected.equals(provider.scope()))return;
        String key=SocialRepository.key(provider.platform(),expected,"video",post);
        java.util.function.BiConsumer<Object,Boolean> loaded=(result,error)->{
            if(!allowed.getAsBoolean()||!expected.equals(provider.scope())||host.isFinishing()||host.isDestroyed())return;
            if(error||!(result instanceof SocialProvider.Post)){notice(host,"Chưa xác minh được trạng thái video");return;}
            SocialProvider.Post p=(SocialProvider.Post)result;
            if(kind==SocialProvider.Kind.SAVE&&provider.folderSave()){
                if(p.folders.isEmpty()){notice(host,"Không có thư mục lưu khả dụng");return;}
                String[] labels=new String[p.folders.size()];for(int n=0;n<labels.length;n++){SocialProvider.Folder item=p.folders.get(n);labels[n]=(item.selected?"✓ ":"")+item.title;}
                UiDialogs.menu(host).setTitle("Thêm vào danh sách đã lưu").setItems(labels,(d,i)->{
                    if(!allowed.getAsBoolean()||!expected.equals(provider.scope()))return;
                    SocialProvider.Folder item=p.folders.get(i);
                    if(item.selected){notice(host,"Video đã có trong danh sách");return;}
                    quickChange(host,provider,post,expected,key,kind,item.id,allowed);
                }).show();
            }else{
                Boolean state=kind==SocialProvider.Kind.LIKE?p.liked:p.saved;
                if(state==null){notice(host,"Chưa xác minh được trạng thái video");return;}
                if(state){notice(host,kind==SocialProvider.Kind.LIKE?"Đã thích video":"Video đã được lưu");return;}
                quickChange(host,provider,post,expected,key,kind,"",allowed);
            }
        };
        if(!submit(host,provider,expected,key,true,()->provider.post(post),loaded))notice(host,"Đang cập nhật video · thử lại sau");
    }
    private static void quickChange(Activity host,SocialProvider provider,String post,String expected,String key,SocialProvider.Kind kind,String folder,java.util.function.BooleanSupplier allowed){
        if(!ready(host,provider,allowed)||!expected.equals(provider.scope()))return;
        if(!submit(host,provider,expected,key,true,()->provider.changePost(kind,post,true,folder,expected),(result,error)->{
            if(expected.equals(provider.scope()))notice(host,error?"Chưa xác nhận thao tác":kind==SocialProvider.Kind.LIKE?"Đã thích video":"Đã thêm vào danh sách");
        }))notice(host,"Đang cập nhật video · thử lại sau");
    }
    static void quickWatchLater(Activity host,SocialProvider.Bili provider,String bvid,java.util.function.BooleanSupplier allowed){
        if(!ready(host,provider,allowed))return;
        String expected=provider.scope(),key=SocialRepository.key(provider.platform(),expected,"watch-later",bvid);
        if(!submit(host,provider,expected,key,true,()->{provider.watchLater(bvid,expected);return Boolean.TRUE;},(result,error)->{
            if(expected.equals(provider.scope()))notice(host,error?"Chưa xác nhận thêm vào Xem sau":"Đã thêm vào Xem sau");
        }))notice(host,"Đang thêm vào Xem sau");
    }
    /** Missing fields from a partial read are not negative confirmations. */
    private static Object mergeConfirmed(Object before,Object next){
        if(before instanceof SocialProvider.Post&&next instanceof SocialProvider.Post){
            SocialProvider.Post a=(SocialProvider.Post)before,b=(SocialProvider.Post)next;
            return new SocialProvider.Post(b.liked!=null?b.liked:a.liked,b.saved!=null?b.saved:a.saved,b.saved==null&&b.folders.isEmpty()?a.folders:b.folders);
        }
        if(before instanceof SocialProvider.Author&&next instanceof SocialProvider.Author){
            SocialProvider.Author a=(SocialProvider.Author)before,b=(SocialProvider.Author)next;
            return new SocialProvider.Author(b.id,b.name.isEmpty()?a.name:b.name,b.bio.isEmpty()?a.bio:b.bio,b.cover.isEmpty()?a.cover:b.cover,b.follows<0?a.follows:b.follows,b.followers<0?a.followers:b.followers,b.relation==-1?a.relation:b.relation);
        }
        return next;
    }
    public void close(){if(closed)return;closed=true;active=false;AppEvents.forget(events);}
}
