package io.nmd29.wvttsbridge;

import android.app.*;
import android.widget.*;
import android.view.*;
import java.util.function.Consumer;

/** Native profile and paginated account lists, using the existing video panel and cache. */
final class XAccountPanel implements AutoCloseable {
    final LinearLayout view;
    private final Activity host;private final Consumer<String> open;
    private final TextView name,bio,counts;private final ImageView avatar;
    private final LinearLayout actions,tabs;
    private final PlatformVideoPanel list;
    private XInteractionControls controls;
    private String handle="";
    private boolean active,closed;private String scope="";
    private XTimeline.Mode mode=XTimeline.Mode.PROFILE;
    XAccountPanel(Activity host,String handle,Consumer<String> open){
        this.host=host;this.open=open;view=new LinearLayout(host);view.setOrientation(1);
        LinearLayout head=new LinearLayout(host);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(10),dp(4),dp(10),0);view.addView(head);avatar=new ImageView(host);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);head.addView(avatar,new LinearLayout.LayoutParams(dp(44),dp(44)));name=new TextView(host);name.setTextSize(18);name.setPadding(dp(10),0,0,0);head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        bio=new TextView(host);bio.setPadding(dp(10),0,dp(10),0);bio.setMaxLines(2);view.addView(bio);
        counts=new TextView(host);counts.setPadding(dp(10),0,dp(10),0);view.addView(counts);
        actions=new LinearLayout(host);head.addView(actions,new LinearLayout.LayoutParams(dp(112),dp(44)));
        tabs=new LinearLayout(host);view.addView(tabs);
        list=new PlatformVideoPanel(host,XTimeline.Mode.PROFILE,r->{if(!r.url().isEmpty())open.accept(r.url());else if(!r.handle().isEmpty())selectProfile(r.handle());});
        view.addView(list.view,new LinearLayout.LayoutParams(-1,0,1));
        selectProfile(handle);
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private void tab(String label,XTimeline.Mode next){Button b=new Button(host);b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setText(label);b.setTag(next);NativeTabs.style(b,false);b.setPadding(0,0,0,0);tabs.addView(b,new LinearLayout.LayoutParams(0,dp(44),1));b.setOnClickListener(v->mode(next));}
    private void mode(XTimeline.Mode next){mode=next;for(int i=0;i<tabs.getChildCount();i++){Button b=(Button)tabs.getChildAt(i);NativeTabs.style(b,next==b.getTag());}list.select(next,handle);if(active)list.active(true);}
    private void selectProfile(String next){
        if(closed||!next.isEmpty()&&!next.matches("[A-Za-z0-9_]{1,15}"))return;
        handle=next;avatar.setImageDrawable(null);avatar.setTag(null);avatar.setVisibility(View.GONE);name.setText(next.isEmpty()?"Tài khoản của bạn":"@"+next);bio.setText("");counts.setText("");
        if(controls!=null)controls.close();controls=null;actions.removeAllViews();tabs.removeAllViews();
        if(!next.isEmpty()){
            controls=new XInteractionControls(host,"",next,p->{if(handle.equalsIgnoreCase(p.handle)){name.setText(p.name+" · @"+p.handle);if(!p.cover.isEmpty()){avatar.setVisibility(View.VISIBLE);CoverLoader.bind(avatar,p.cover,FeedCache.epoch());}bio.setText(p.bio);counts.setText((p.follows<0?"":p.follows+" đang theo dõi")+(p.followers<0?"":" · "+p.followers+" người theo dõi"));}});
            actions.addView(controls.view,new LinearLayout.LayoutParams(-1,-2));tab("Video",XTimeline.Mode.PROFILE);
            if(active)controls.active(true);
        }
        tab("Đang theo dõi",XTimeline.Mode.FOLLOWED_USERS);tab("Người theo dõi",XTimeline.Mode.FOLLOWERS);
        mode(next.isEmpty()?XTimeline.Mode.FOLLOWED_USERS:XTimeline.Mode.PROFILE);
    }
    void active(boolean value){if(closed)return;active=value;if(controls!=null)controls.active(value);String next=XSessionStore.scope(host);if(!scope.equals(next)){scope=next;list.select(mode,handle);}list.active(value);}
    public void close(){if(closed)return;closed=true;if(controls!=null)controls.close();list.close();}
    static void show(Activity host,String handle,Consumer<String> open){
        final AlertDialog[] holder=new AlertDialog[1];XAccountPanel panel=new XAccountPanel(host,handle,url->{if(holder[0]!=null)holder[0].dismiss();open.accept(url);});
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Tài khoản X").setView(panel.view).setNegativeButton("Đóng",null).create();holder[0]=dialog;
        dialog.setOnDismissListener(d->panel.close());dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,(int)(host.getResources().getDisplayMetrics().heightPixels*.82));
        if(host instanceof MainActivity)((MainActivity)host).trackUiDialog(dialog);panel.active(true);
    }
}
