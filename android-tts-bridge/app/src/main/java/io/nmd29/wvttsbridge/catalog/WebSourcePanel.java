package io.nmd29.wvttsbridge.catalog;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Native source management / discovery; existing video row, thumbnail, title and cache infrastructure. */
public final class WebSourcePanel {
    public final LinearLayout view;
    private final Activity host;
    private final Consumer<VideoOpenRequest> open;
    private final WebCatalogAccess catalog;
    private final List<WebSource.Config> sources=new ArrayList<>();
    private final List<VideoListItem> rows=new ArrayList<>();
    private final ListView list;
    private final PlatformVideoRows adapter;
    private final SwipeRefreshLayout pull;
    private final Button picker,refresh;
    private final TextView status;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable scroll=this::remember;
    private final AutoCloseable events;
    private WebSource.Config selected;
    private WebCatalogAccess.Request job;
    private AlertDialog detailDialog;
    private boolean active,closed,loaded,restoring;
    private long generation,updated,epoch=-1;
    public WebSourcePanel(Activity host,Consumer<VideoOpenRequest> open){
        this.host=host;this.open=open;catalog=new WebCatalogAccess(host);sources.addAll(catalog.sources());
        String saved=catalog.selected();for(WebSource.Config c:sources)if(saved.equals(c.id))selected=c;if(selected==null&&!sources.isEmpty())selected=sources.get(0);
        view=new LinearLayout(host);view.setOrientation(1);view.setBackgroundColor(UiStyle.bg(host));
        LinearLayout heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);view.addView(heading);
        picker=button("Nguồn web ▾",this::choose);heading.addView(picker,new LinearLayout.LayoutParams(0,dp(48),1));
        heading.addView(button("Thêm",()->edit(null)),new LinearLayout.LayoutParams(-2,dp(48)));
        heading.addView(button("Quản lý",this::manage),new LinearLayout.LayoutParams(-2,dp(48)));
        LinearLayout controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER_VERTICAL);view.addView(controls);
        status=new TextView(host);status.setTextSize(13);status.setPadding(dp(8),dp(5),dp(4),dp(5));controls.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        refresh=button("Làm mới",this::load);controls.addView(refresh);
        list=new ListView(host);list.setDividerHeight(dp(1));list.setNestedScrollingEnabled(true);
        adapter=new PlatformVideoRows(host,list,rows,VideoRows.EXPLORE,"WEB",this::scope,i->{if(active&&i>=0&&i<rows.size())inspect((WebVideoMetadata.Item)rows.get(i));});
        controls.addView(adapter.autoTranslate(),new LinearLayout.LayoutParams(dp(44),dp(44)));
        controls.addView(adapter.chooser("Khám phá web"),new LinearLayout.LayoutParams(dp(44),dp(44)));
        pull=UiStyle.pullRefresh(host,list,()->active&&!closed&&selected!=null&&job==null&&!restoring,this::load);
        view.addView(pull,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnScrollListener(new AbsListView.OnScrollListener(){public void onScrollStateChanged(AbsListView v,int state){if(state==SCROLL_STATE_IDLE){ui.removeCallbacks(scroll);ui.postDelayed(scroll,150);}}public void onScroll(AbsListView v,int first,int visible,int count){}});
        events=AppEvents.observe(change->{if(change==AppEvents.Change.FEED_CACHE&&!closed){reset();if(active)restore();}});
        label();
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String title,Runnable click){Button b=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(host));b.setText(title);b.setAllCaps(false);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setOnClickListener(v->{if(active&&!closed)click.run();});return b;}
    private String scope(){return selected==null?"web:none":selected.key();}
    private void label(){picker.setText(selected==null?"Nguồn web ▾":selected.name+" ▾");refresh.setEnabled(selected!=null&&job==null&&!restoring);if(selected==null)UiStyle.status(status,"Thêm website hoặc RSS video (HTTPS)");}
    public void scrollTop(){list.setSelection(0);}
    public void inset(int px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}
    public void active(boolean value){
        if(closed)return;
        if(!value){remember();active=false;adapter.active(false);cancel();return;}
        if(epoch!=FeedCache.epoch())reset();
        active=true;adapter.active(true);if(!loaded&&!restoring&&job==null)restore();
    }
    private void cancel(){generation++;restoring=false;if(job!=null){job.close();job=null;}closeDetail();ui.removeCallbacks(scroll);pull.setRefreshing(false);label();}
    private void reset(){cancel();rows.clear();loaded=false;updated=0;epoch=FeedCache.epoch();adapter.reset();if(active)adapter.active(true);}
    private void remember(){
        ui.removeCallbacks(scroll);
        if(!loaded||selected==null||updated<=0||!FeedCache.usable(epoch))return;
        View child=list.getChildAt(0);catalog.save(selected.key(),rows,adapter.firstItem(list),child==null?0:child.getTop(),updated,epoch);
    }
    private void restore(){
        label();if(!active||closed||selected==null)return;
        final long token=++generation;epoch=FeedCache.epoch();final long expected=epoch;final String key=selected.key();restoring=true;label();UiStyle.status(status,"Đang đọc cache…");
        catalog.read(key,expected,snap->ui.post(()->{
            if(!current(token,expected,key))return;restoring=false;
            if(snap!=null){
                rows.clear();rows.addAll(snap.rows);loaded=true;updated=snap.updated;adapter.rowsChanged();adapter.restore(list,snap.first,snap.top);UiStyle.status(status,rows.size()+" video · đã lưu");label();return;
            }
            load();
        }));
    }
    private boolean current(long token,long e,String key){return active&&!closed&&generation==token&&selected!=null&&selected.key().equals(key)&&FeedCache.usable(e);}
    private void load(){
        if(!active||closed||selected==null)return;
        if(epoch!=FeedCache.epoch())reset();
        if(job!=null)job.close();closeDetail();restoring=false;final long token=++generation,expected=epoch;final WebSource.Config config=selected;final WebCatalogAccess.Request request=catalog.open();job=request;label();UiStyle.status(status,"Đang tải…");
        new Thread(()->{try(WebCatalogAccess.Request ignored=request){
            List<? extends VideoListItem> result=request.browse(config);
            ui.post(()->{if(!current(token,expected,config.key()))return;job=null;loaded=true;
                rows.clear();rows.addAll(result);updated=System.currentTimeMillis();UiStyle.status(status,rows.size()+" video"+(rows.isEmpty()?" · thử RSS hoặc CSS selector":""));adapter.reset();adapter.rowsChanged();list.setSelection(0);pull.setRefreshing(false);label();remember();});
        }catch(Exception e){ui.post(()->{if(!current(token,expected,config.key()))return;job=null;loaded=!rows.isEmpty();UiStyle.status(status,"Không tải được · giữ danh sách cũ");pull.setRefreshing(false);label();});}},"web-source").start();
    }
    private void persist(){catalog.persist(sources,selected);}
    private void select(WebSource.Config config){remember();selected=config;persist();reset();label();if(active)restore();}
    public void choose(){
        if(sources.isEmpty()){edit(null);return;}
        String[] names=new String[sources.size()];for(int i=0;i<names.length;i++)names[i]=sources.get(i).name;
        UiDialogs.menu(host).setTitle("Nguồn web").setSingleChoiceItems(names,sources.indexOf(selected),(d,i)->{d.dismiss();if(i<sources.size()&&sources.get(i)!=selected)select(sources.get(i));}).setNegativeButton("Đóng",null).setPositiveButton("Thêm nguồn",(d,i)->edit(null)).show();
    }
    private void manage(){
        if(sources.isEmpty()){edit(null);return;}
        String[] names=new String[sources.size()];for(int i=0;i<names.length;i++)names[i]=sources.get(i).name;
        UiDialogs.menu(host).setTitle("Quản lý nguồn").setItems(names,(d,i)->{WebSource.Config c=sources.get(i);UiDialogs.menu(host).setTitle(c.name).setItems(new String[]{"Sửa nguồn","Xóa nguồn"},(dd,k)->{if(k==0)edit(c);else UiDialogs.alert(host).setMessage("Xóa nguồn và cache danh sách của nguồn này?").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(x,y)->remove(c)).show();}).show();}).setNegativeButton("Đóng",null).show();
    }
    private void remove(WebSource.Config c){boolean was=selected==c;if(was){reset();selected=null;}sources.remove(c);catalog.remove(c.key());if(was&&!sources.isEmpty())selected=sources.get(0);persist();if(was){reset();label();if(active)restore();}}
    private EditText field(LinearLayout box,String hint,String value){EditText e=UiStyle.input(host);e.setTextSize(14);e.setSingleLine(true);e.setHint(hint);e.setText(value);box.addView(e);return e;}
    private void edit(WebSource.Config old){
        if(old==null&&sources.size()>=WebSource.MAX_SOURCES){Toast.makeText(host,"Tối đa "+WebSource.MAX_SOURCES+" nguồn",Toast.LENGTH_SHORT).show();return;}
        LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(18),dp(4),dp(18),dp(8));
        EditText name=field(box,"Tên nguồn",old==null?"":old.name),url=field(box,"https://website hoặc RSS",old==null?"":old.url);
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        TextView hint=new TextView(host);hint.setText("CSS selector tùy chọn. Để trống mục video để tự nhận diện RSS / JSON-LD / HTML.");box.addView(hint);
        EditText item=field(box,"Mục video, ví dụ .video-card",old==null?"":old.selectors.item),title=field(box,"Tiêu đề, ví dụ h3",old==null?"":old.selectors.title),link=field(box,"Liên kết, ví dụ a[href]",old==null?"":old.selectors.link),image=field(box,"Ảnh, ví dụ img",old==null?"":old.selectors.image);
        ScrollView scroll=new ScrollView(host);scroll.addView(box);AlertDialog dialog=UiDialogs.alert(host).setTitle(old==null?"Thêm nguồn web":"Sửa nguồn").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();if(!UiDialogs.show(host,dialog))return;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            WebSource.Config c=new WebSource.Config(old==null?UUID.randomUUID().toString():old.id,name.getText().toString(),url.getText().toString().trim(),new WebVideoMetadata.Selectors(item.getText().toString(),title.getText().toString(),link.getText().toString(),image.getText().toString()));
            if(old==null)sources.add(c);else{int at=sources.indexOf(old);if(at<0)return;sources.set(at,c);}
            select(c);if(old!=null&&!old.key().equals(c.key()))catalog.remove(old.key());dialog.dismiss();
        }catch(Exception e){UiStyle.inputError(url,"Kiểm tra tên, HTTPS và CSS selector");}});
    }
    private void copy(String value){ClipboardManager clipboard=(ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("Link video",value));Toast.makeText(host,"Đã sao chép",Toast.LENGTH_SHORT).show();}
    private void inspect(WebVideoMetadata.Item item){
        if(VideoLink.platform(item.page)){open.accept(VideoOpenRequest.open(item.page));return;}
        closeDetail();detailDialog=WebStreamDialog.show(host,item,Collections.emptyList(),open);
    }
    private void closeDetail(){AlertDialog d=detailDialog;detailDialog=null;if(d!=null)d.dismiss();}
    public void close(){if(closed)return;remember();active=false;closed=true;cancel();adapter.close();AppEvents.forget(events);}
}
