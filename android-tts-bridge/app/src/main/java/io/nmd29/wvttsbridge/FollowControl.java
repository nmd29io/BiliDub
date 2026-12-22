package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Button;
import android.widget.Toast;

/** One confirmed account mutation at a time, never optimistic and never retried automatically. */
final class FollowControl {
    final Button button;
    private final Activity host;
    private final String mid;
    private String scope="";
    private int state=-1,generation;
    private BiliSource job;
    private boolean closed,loaded;
    FollowControl(Activity host,String mid){
        this.host=host;this.mid=mid;
        button=new Button(host);button.setAllCaps(false);button.setTextSize(13);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setOnClickListener(v->click());render();
    }
    private void render(){
        if("guest".equals(scope)){button.setText("Theo dõi");button.setEnabled(true);return;}
        button.setText(job!=null?"Đang tải…":state==-2?"Kênh của bạn":BiliCommunity.followed(state)?"Đã theo dõi":state==128?"Đã chặn":state==0?"Theo dõi":"Theo dõi · thử lại");
        button.setEnabled(job==null&&(state==-1||BiliCommunity.canModify(state)));
    }
    void show(){
        if(closed)return;String next=BiliAccountStore.feedScope(host);
        if(!scope.equals(next)){cancel();scope=next;state=-1;loaded=false;}
        if("guest".equals(scope)){render();return;}
        if(job==null&&!loaded)load(null);
    }
    private void click(){
        if(closed||job!=null)return;
        if(!scope.equals(BiliAccountStore.feedScope(host))){show();return;}
        if("guest".equals(scope)){Toast.makeText(host,"Đăng nhập trong Cài đặt → Tài khoản Bilibili",Toast.LENGTH_LONG).show();return;}
        if(!BiliCommunity.canModify(state)){show();return;}
        if(BiliCommunity.followed(state)){
            String confirmedScope=scope;
            new AlertDialog.Builder(host).setMessage("Bỏ theo dõi kênh này?").setPositiveButton("Bỏ theo dõi",(d,i)->{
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
                int result=source.followStatus(mid);
                host.runOnUiThread(()->{
                    if(!accept(token,expected))return;
                    job=null;loaded=result!=-1;state=result;render();
                });
            }catch(Exception ex){host.runOnUiThread(()->{
                if(!accept(token,expected))return;
                job=null;loaded=false;state=-1;render();
                if(follow!=null)Toast.makeText(host,"Chưa xác nhận được thay đổi · tải lại trạng thái",Toast.LENGTH_LONG).show();
                BridgeLog.add("Theo dõi · "+ex.getClass().getSimpleName());
            });}finally{source.close();}
        },"bilidub-follow").start();
    }
    private boolean accept(int token,String expected){if(closed||token!=generation)return false;if(!expected.equals(BiliAccountStore.feedScope(host))){job=null;show();return false;}return true;}
    private void cancel(){generation++;if(job!=null){job.close();job=null;}}
    void close(){closed=true;cancel();}
}
