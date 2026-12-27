package io.nmd29.wvttsbridge;

import android.app.Activity;

import android.widget.Button;
import android.widget.Toast;

/** One confirmed account mutation at a time, never optimistic and never retried automatically. */
final class FollowControl {
    final Button button;
    private final Activity host;
    private final String mid;
    private String scope="",statusError="";
    private int state=-1,generation;
    private BiliSource job;
    private boolean closed,loaded;
    FollowControl(Activity host,String mid){
        this.host=host;this.mid=mid;
        button=new Button(host);button.setAllCaps(false);button.setTextSize(13);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setOnClickListener(v->click());render();
    }
    private Button mirror;
    void bindMirror(Button target){mirror=target;target.setOnClickListener(v->click());render();}
    private void render(){renderPrimary();if(mirror!=null){mirror.setText(button.getText());mirror.setEnabled(button.isEnabled());}}
    private void renderPrimary(){
        if("guest".equals(scope)){button.setText("Theo dõi");button.setEnabled(true);return;}
        button.setText(job!=null?"Đang tải…":state==-2?"Kênh của bạn":BiliCommunity.followed(state)?"Đã theo dõi":state==128?"Đã chặn":state==1?"Theo dõi riêng":state==0?"Theo dõi":"Theo dõi…");
        button.setEnabled(job==null&&(state==-1||BiliCommunity.canModify(state)));
    }
    void show(){
        if(closed)return;String next=BiliAccountStore.feedScope(host);
        if(!scope.equals(next)){cancel();scope=next;state=-1;loaded=false;statusError="";}
        if("guest".equals(scope)){render();return;}
        if(job==null&&!loaded)load(null);
    }
    private void click(){
        if(closed||job!=null)return;
        if(!scope.equals(BiliAccountStore.feedScope(host))){show();return;}
        if("guest".equals(scope)){Toast.makeText(host,"Đăng nhập trong Cài đặt → Tài khoản Bilibili",Toast.LENGTH_LONG).show();return;}
        if(state==-1){
            String confirmedScope=scope;
            new PlayerDialogs.Builder(host).setMessage("Chưa đọc được trạng thái theo dõi"+(statusError.isEmpty()?"":" · "+statusError)+". Bạn muốn theo dõi kênh này hay kiểm tra lại?")
                .setPositiveButton("Theo dõi",(d,i)->{if(confirmedScope.equals(BiliAccountStore.feedScope(host))&&confirmedScope.equals(scope))load(true);else show();})
                .setNeutralButton("Kiểm tra lại",(d,i)->{if(confirmedScope.equals(BiliAccountStore.feedScope(host))&&confirmedScope.equals(scope))load(null);else show();})
                .setNegativeButton("Hủy",null).show();return;
        }
        if(!BiliCommunity.canModify(state))return;
        if(BiliCommunity.followed(state)){
            String confirmedScope=scope;
            new PlayerDialogs.Builder(host).setMessage("Bỏ theo dõi kênh này?").setPositiveButton("Bỏ theo dõi",(d,i)->{
                if(confirmedScope.equals(BiliAccountStore.feedScope(host))&&confirmedScope.equals(scope))load(false);else show();
            }).setNegativeButton("Hủy",null).show();
        }else load(true);
    }
    private void load(Boolean follow){
        if(closed||job!=null)return;
        String expected=scope;int token=++generation;
        BiliSource source=new BiliSource(host);job=source;render();
        new Thread(()->{
            try{
                if(!expected.equals(BiliAccountStore.feedScope(host)))throw new java.io.IOException("Phiên thay đổi");
                if(follow!=null)source.followChannel(mid,follow,expected);
                int confirmed;
                try{confirmed=source.followStatus(mid);}
                catch(Exception readFailure){
                    if(follow==null)throw readFailure;
                    // POST returned code 0. Never retry it because the readback failed.
                    BridgeLog.add("Theo dõi · đã xác nhận POST · đọc lại: "+BiliCommunity.followError(readFailure));
                    confirmed=follow?2:0;
                }
                final int result=confirmed;
                host.runOnUiThread(()->{
                    if(!accept(token,expected))return;
                    job=null;loaded=result!=-1;state=result;statusError="";render();
                });
            }catch(Exception ex){host.runOnUiThread(()->{
                if(!accept(token,expected))return;
                job=null;loaded=true;state=-1;statusError=BiliCommunity.followError(ex);render();
                if(follow!=null)Toast.makeText(host,"Chưa xác nhận theo dõi · "+statusError,Toast.LENGTH_LONG).show();
                BridgeLog.add("Theo dõi · "+(follow==null?"đọc trạng thái":"thay đổi")+" · "+statusError);
            });}finally{source.close();}
        },"bilidub-follow").start();
    }
    private boolean accept(int token,String expected){if(closed||token!=generation)return false;if(!expected.equals(BiliAccountStore.feedScope(host))){job=null;show();return false;}return true;}
    private void cancel(){generation++;if(job!=null){job.close();job=null;}}
    void close(){closed=true;mirror=null;cancel();}
}
