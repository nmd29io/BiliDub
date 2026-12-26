package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** One paginated list for X explorer/related videos and account libraries.
 * The wrapper owns search/account controls; this panel owns rows, requests and lifecycle.
 */
final class PlatformVideoPanel {
    final LinearLayout view;
    private final Activity host;
    private final boolean related;
    private final XTimeline.Mode initialMode;
    private final BiliLibrary.Mode biliMode;
    private final Button folderButton;
    private List<BiliLibrary.Folder> folders=Collections.emptyList();
    private String folder="";

    private final PullRefreshLayout pull;
    private final String excludedStatus;
    private final int limit;
    private final ListView list;
    private final TextView status;
    private final Button more,refresh;
    private final PlayerIconButton layout;
    private final PlatformVideoRows adapter;
    private final List<VideoListItem> rows=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private XTimeline.Mode mode;
    private String query,cursor="",scope="";
    private boolean active,loaded,closed;
    private AutoCloseable job;
    private long cacheEpoch=-1,updated,restoreTicket;
    private boolean restoring;
    private final AutoCloseable cacheEvents;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable saveScroll=this::remember;

    PlatformVideoPanel(Activity host,XTimeline.Mode initial,Consumer<VideoListItem> select){
        this(host,null,null,null,initial,null,select);
    }
    PlatformVideoPanel(Activity host,BiliLibrary.Mode initial,Consumer<VideoListItem> select){
        this(host,null,null,null,null,initial,select);
    }
    PlatformVideoPanel(Activity host,NativeMedia media,View header,LinearLayout heading,Consumer<String> open){
        this(host,header,heading,media,XTimeline.Mode.PROFILE,null,row->open.accept(row.url()));
    }
    private PlatformVideoPanel(Activity host,View header,LinearLayout heading,NativeMedia media,XTimeline.Mode initial,BiliLibrary.Mode biliMode,Consumer<VideoListItem> select){
        this.host=host;this.biliMode=biliMode;related=media!=null;limit=related?300:500;
        String[] id=related?XSource.identity(media.videoId.url()):null;
        excludedStatus=id==null?"":id[0];
        mode=initialMode=initial;query=related?media.xHandle:"";
        view=new LinearLayout(host);view.setOrientation(1);view.setBackgroundColor(UiStyle.bg(host));
        if(heading==null){heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);view.addView(heading);}
        list=new ListView(host);list.setDividerHeight(dp(1));list.setNestedScrollingEnabled(true);
        if(header!=null)list.addHeaderView(header,null,false);
        LinearLayout footer=new LinearLayout(host);footer.setOrientation(1);
        status=new TextView(host);status.setTextSize(related?12:13);status.setPadding(dp(5),dp(6),dp(5),dp(6));
        if(related)footer.addView(status);else heading.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout buttons=new LinearLayout(host);
        refresh=button("Làm mới",()->load(true));more=button("Tải thêm",()->load(false));more.setVisibility(View.GONE);
        buttons.addView(refresh);buttons.addView(more);footer.addView(buttons);list.addFooterView(footer,null,false);
        adapter=new PlatformVideoRows(host,list,rows,related?VideoRows.RELATED:biliMode!=null||initial==XTimeline.Mode.LIKES||initial==XTimeline.Mode.BOOKMARKS?VideoRows.HISTORY:VideoRows.EXPLORE,this::accountScope,i->{if(active&&scope.equals(accountScope())&&i>=0&&i<rows.size())select.accept(rows.get(i));});
        layout=adapter.chooser(related?"Video liên quan":biliMode!=null||initial==XTimeline.Mode.LIKES||initial==XTimeline.Mode.BOOKMARKS?"Thư viện":"Khám phá");heading.addView(layout,new LinearLayout.LayoutParams(dp(44),dp(44)));
        folderButton=biliMode==BiliLibrary.Mode.SAVED?button("Thư mục ▾",this::chooseFolder):null;
        if(folderButton!=null){folderButton.setEnabled(false);view.addView(folderButton);}
        pull=related?null:new PullRefreshLayout(host,list,()->active&&!closed&&job==null,()->load(true));
        view.addView(pull==null?list:pull,new LinearLayout.LayoutParams(-1,0,1));
        cacheEvents=AppEvents.observe(change->{if(!closed&&change==AppEvents.Change.FEED_CACHE){prepareScope();if(active){adapter.active(true);restoreOrLoad();}}else if(!closed&&biliMode==null&&XSocialRefresh.relevant(mode,change)&&scope.equals(accountScope())){stopRestore();cancel();updated=0;loaded=false;FeedCache.removePlatform(host,cacheKey());if(active)load(true);}});
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView v,int state){if(state==SCROLL_STATE_IDLE){ui.removeCallbacks(saveScroll);ui.postDelayed(saveScroll,150);}}
            public void onScroll(AbsListView v,int first,int visible,int total){}
        });
    }
    private String accountScope(){return biliMode==null?XSessionStore.scope(host):BiliAccountStore.feedScope(host);}
    private boolean signedIn(){return biliMode==null?XSessionStore.present(host):BiliAccountStore.exists(host);}
    private void updateFolder(){
        if(folderButton==null)return;
        String label="Thư mục";for(BiliLibrary.Folder f:folders)if(f.id.equals(folder))label=f.title;
        folderButton.setText(label+" ▾");folderButton.setEnabled(active&&!folders.isEmpty()&&job==null);
    }
    private void chooseFolder(){
        if(!active||!scope.equals(accountScope())||folders.isEmpty()||job!=null)return;
        String[] names=new String[folders.size()];int selected=-1;
        for(int i=0;i<names.length;i++){names[i]=folders.get(i).title;if(folders.get(i).id.equals(folder))selected=i;}
        final List<BiliLibrary.Folder> choices=folders;final String session=scope;
        new android.app.AlertDialog.Builder(host).setTitle("Đã lưu").setSingleChoiceItems(names,selected,(dialog,i)->{
            dialog.dismiss();if(active&&session.equals(accountScope())&&choices==folders&&!folder.equals(choices.get(i).id)){
                remember();folder=choices.get(i).id;rememberFolder();clear();restoreOrLoad();
            }
        }).setNegativeButton("Đóng",null).show();
    }
    XTimeline.Mode mode(){return mode;}
    void message(String text){status.setText(text);}
    void inset(int px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}
    void select(XTimeline.Mode value,String text){
        if(closed||related||biliMode!=null)return;
        prepareScope();remember();clear();mode=value;query=text;updateLayout();
        if(active)restoreOrLoad();
    }
    private void updateLayout(){
        boolean accounts=XTimeline.accounts(mode);
        layout.setVisibility(accounts?View.GONE:View.VISIBLE);adapter.accounts(accounts);
    }
    boolean prepareScope(){
        String next=accountScope();
        long epoch=FeedCache.epoch();boolean changed=!next.equals(scope);
        if(!changed&&cacheEpoch==epoch)return false;
        scope=next;cacheEpoch=epoch;clear();message("");
        if(changed&&!related){mode=initialMode;query="";folders=Collections.emptyList();folder=folderButton==null?"":nav().getString(folderKey(),"");updateLayout();updateFolder();}
        return changed;
    }
    void active(boolean value){
        if(closed)return;
        prepareScope();
        if(active==value&&(!value||loaded||job!=null||restoring))return;
        active=value;adapter.active(value);
        if(value){if(!loaded&&!restoring)restoreOrLoad();else updateFolder();}
        else {remember();stopRestore();if(job!=null){cancel();message(rows.isEmpty()?"Đã dừng tải · chạm Làm mới":"Đã dừng tải thêm");}finish();}
    }
    private android.content.SharedPreferences nav(){return host.getSharedPreferences("platform_nav",0);}
    private String folderKey(){return "folder-"+scope;}
    private void rememberFolder(){if(folderButton!=null&&scope.equals(accountScope()))nav().edit().putString(folderKey(),folder).apply();}
    private String cacheKey(){return PlatformSnapshot.key(biliMode==null?"x":"bili",scope,biliMode==null?mode.name():biliMode.name(),query,folder);}
    private boolean cacheable(){return !related&&(signedIn()||mode==XTimeline.Mode.PROFILE)&&!(biliMode==null&&(mode==XTimeline.Mode.VIDEO_SEARCH||mode==XTimeline.Mode.PEOPLE_SEARCH||mode==XTimeline.Mode.PROFILE)&&query.isEmpty());}
    private void remember(){
        ui.removeCallbacks(saveScroll);
        if(!loaded||updated<=0||!cacheable()||!scope.equals(accountScope())||!FeedCache.usable(cacheEpoch))return;
        View child=list.getChildAt(0);int top=child==null?0:child.getTop();
        rememberAt(adapter.firstItem(list),top);
    }
    private void rememberAt(int first,int top){
        if(!loaded||updated<=0||!cacheable()||!scope.equals(accountScope())||!FeedCache.usable(cacheEpoch))return;
        try{PlatformSnapshot snap=new PlatformSnapshot(rows,cursor,first,top,updated,folders,folder);
            FeedCache.savePlatform(host,cacheKey(),snap.encode(),cacheEpoch);
        }catch(Exception ignored){}
    }
    private void stopRestore(){restoreTicket++;restoring=false;}
    private void restoreOrLoad(){
        if(!active||closed||restoring)return;
        if(!cacheable()){load(true);return;}
        final long token=++restoreTicket,epoch=cacheEpoch;final String key=cacheKey(),session=scope;
        restoring=true;message("Đang đọc cache…");
        FeedCache.readPlatform(host,key,epoch,data->ui.post(()->{
            if(closed||!active||token!=restoreTicket)return;restoring=false;
            if(!scope.equals(session)||!session.equals(accountScope())||!FeedCache.usable(epoch)||!key.equals(cacheKey()))return;
            try{
                PlatformSnapshot snap=PlatformSnapshot.decode(data,biliMode==null, System.currentTimeMillis());
                if(snap!=null&&snap.folder.equals(folder)){
                    rows.clear();seen.clear();for(VideoListItem row:snap.rows)if(seen.add(row.key()))rows.add(row);
                    cursor=snap.cursor;folders=snap.folders;folder=snap.folder;updated=snap.updated;loaded=true;
                    message(rows.size()+" mục · đã lưu");adapter.rowsChanged();adapter.restore(list,snap.first,snap.top);finish();return;
                }
            }catch(Exception ignored){}
            load(true);
        }));
    }
    private void clear(){stopRestore();cancel();ui.removeCallbacks(saveScroll);rows.clear();seen.clear();cursor="";loaded=false;updated=0;adapter.reset();buttons();}
    private void cancel(){AutoCloseable previous=job;job=null;closeSource(previous);}
    private static void closeSource(AutoCloseable source){if(source!=null)try{source.close();}catch(Exception ignored){}}
    private void finish(){buttons();if(pull!=null)pull.finish();}
    private void buttons(){refresh.setEnabled(true);more.setEnabled(true);more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);updateFolder();}
    private boolean current(AutoCloseable source,String session){return !closed&&active&&job==source&&scope.equals(session)&&session.equals(accountScope())&&FeedCache.usable(cacheEpoch);}
    private void load(boolean reset){
        if(closed||!active||!reset&&(job!=null||cursor.isEmpty()))return;
        if(prepareScope()){reset=true;adapter.active(true);}
        if(reset){stopRestore();cancel();}refresh.setVisibility(View.VISIBLE);layout.setVisibility(XTimeline.accounts(mode)?View.GONE:View.VISIBLE);
        if((mode==XTimeline.Mode.VIDEO_SEARCH||mode==XTimeline.Mode.PEOPLE_SEARCH)&&query.isEmpty()){
            loaded=true;message("");finish();refresh.setVisibility(View.GONE);layout.setVisibility(View.GONE);return;
        }
        if((biliMode!=null||mode!=XTimeline.Mode.PROFILE)&&!signedIn()){
            loaded=true;message(biliMode!=null?"Đăng nhập Bilibili trong Cài đặt.":"Đăng nhập X trong Cài đặt để xem mục này.");finish();return;
        }
        if(mode==XTimeline.Mode.PROFILE&&query.isEmpty()){loaded=true;message("Chưa xác định được tác giả.");finish();return;}
        final String next=reset?"":cursor,sessionScope=scope,q=query;final XTimeline.Mode requestMode=mode;
        final AutoCloseable source;
        try{source=biliMode==null?new XSource(XSessionStore.read(host)):new BiliSource(host);}
        catch(Exception e){message("Không đọc được phiên · đăng nhập lại");loaded=true;finish();return;}
        final boolean firstPage=reset;final String selectedFolder=folder;final List<BiliLibrary.Folder> cachedFolders=folders;
        job=source;refresh.setEnabled(false);more.setVisibility(View.GONE);updateFolder();message("Đang tải…");
        new Thread(()->{
            try(AutoCloseable ignored=source){
                if(!sessionScope.equals(accountScope()))throw new java.io.IOException("Tài khoản đã đổi");
                List<BiliLibrary.Folder> available=cachedFolders;String chosen=selectedFolder;
                List<? extends VideoListItem> result;String nextCursor;
                if(source instanceof XSource){
                    XTimeline.Page page=((XSource)source).browse(requestMode,q,next);result=page.rows;nextCursor=page.cursor;
                }else{
                    BiliSource bili=(BiliSource)source;
                    if(biliMode==BiliLibrary.Mode.SAVED&&(available.isEmpty()||firstPage)){
                        available=bili.libraryFolders();boolean found=false;for(BiliLibrary.Folder f:available)if(f.id.equals(chosen))found=true;
                        if(!found&&!available.isEmpty())chosen=available.get(0).id;
                    }
                    if(!sessionScope.equals(accountScope()))throw new java.io.IOException("Tài khoản đã đổi");
                    int page=next.isEmpty()?1:Integer.parseInt(next);
                    BiliFeed.Page data=bili.library(biliMode,chosen,page);result=data.items;nextCursor=data.more?String.valueOf(page+1):"";
                }
                final List<BiliLibrary.Folder> newFolders=available;final String newFolder=chosen;
                final List<? extends VideoListItem> items=result;final String after=nextCursor;
                host.runOnUiThread(()->{
                    if(!current(source,sessionScope))return;
                    job=null;loaded=true;folders=newFolders;folder=newFolder;rememberFolder();
                    if(firstPage){rows.clear();seen.clear();}
                    updated=System.currentTimeMillis();
                    for(VideoListItem row:items){
                        if(rows.size()>=limit)break;
                        if(related){String[] id=XSource.identity(row.url());if(id!=null&&excludedStatus.equals(id[0]))continue;}
                        if(seen.add(row.key()))rows.add(row);
                    }
                    cursor=rows.size()>=limit||next.equals(after)?"":after;
                    message(rows.size()+(related?" video khác của @"+q:XTimeline.accounts(requestMode)?" tài khoản":biliMode==BiliLibrary.Mode.LIKES?" video thích gần đây":" video")+
                        (items.isEmpty()?" · trang này không có kết quả phù hợp":""));
                    adapter.rowsChanged();if(firstPage)list.setSelection(0);finish();if(firstPage)rememberAt(0,0);else remember();
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!current(source,sessionScope))return;
                job=null;loaded=true;String detail=e.getMessage();
                message(detail!=null&&(detail.startsWith("X · ")||detail.startsWith("Bilibili · "))?detail:(biliMode==null?"X":"Bilibili")+" · không tải được · "+e.getClass().getSimpleName());finish();
            });}
        },"platform-video-list").start();
    }
    /** The list keeps ownership of scrolling; one size change per vertical gesture. */
    void portraitCollapse(Consumer<Boolean> resize){portraitCollapse(list,resize);}
    static void portraitCollapse(ListView list,Consumer<Boolean> resize){
        final float[] point=new float[2];final boolean[] state=new boolean[2];
        list.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:point[0]=e.getRawX();point[1]=e.getRawY();state[0]=!list.canScrollVertically(-1);state[1]=false;break;
                case MotionEvent.ACTION_POINTER_DOWN:state[1]=true;break;
                case MotionEvent.ACTION_MOVE:
                    float dx=e.getRawX()-point[0],dy=e.getRawY()-point[1];
                    int direction=GesturePolicy.portraitContentResize(dx,dy,Math.round(36*list.getResources().getDisplayMetrics().density),state[0]);
                    if(!state[1]&&direction!=0){state[1]=true;resize.accept(direction>0);}
                    break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:state[1]=true;break;
            }
            return false;
        });
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable run){Button b=new Button(host);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setOnClickListener(v->run.run());return b;}
    void close(){if(closed)return;remember();closed=true;AppEvents.forget(cacheEvents);stopRestore();ui.removeCallbacks(saveScroll);cancel();rows.clear();seen.clear();adapter.reset();adapter.close();finish();}
}

