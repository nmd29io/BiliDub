package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.AppEvents;
import io.nmd29.wvttsbridge.history_storage.FeedCache;

import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.playback.PlayerMediaView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import io.nmd29.wvttsbridge.subtitle_asr.SubtitleFeedChecks;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** One retained paginated list for every platform, including feeds, author videos, related and libraries.
 * The wrapper owns search/account controls; this panel owns rows, requests and lifecycle.
 */
public final class PlatformVideoPanel {
    public final LinearLayout view;
    private final Activity host;
    private final boolean related;
    private final PlayerMediaView relatedMedia;
    private final String channelId;
    private final CatalogMode.Platform platform;
    private final CatalogPort.Access catalog;
    private final CatalogMode initialMode;
    private final CatalogMode biliMode;
    private final CatalogMode feedMode;
    private int feedPage;private SubtitleFeedChecks subtitleChecks;
    private final Button folderButton;
    private List<CatalogPort.Folder> folders=Collections.emptyList();
    private String folder="";

    private final SwipeRefreshLayout pull;
    private final String excludedStatus;
    private final int limit;
    private final StreamList list;
    private final TextView status;
    private final Button more,refresh;
    private final PlayerIconButton layout,autoTranslate;
    private final PlatformVideoRows adapter;
    private final List<VideoListItem> rows=new ArrayList<>(),visibleRows=new ArrayList<>();private final boolean followingList;private LinearLayout authors;private String selectedAuthor="";
    private final LinkedHashMap<String,VideoListItem> authorEntries=new LinkedHashMap<>();
    private final LinkedHashMap<String,ChannelState> channelStates=new LinkedHashMap<>();
    private static final class ChannelState {
        final List<VideoListItem> rows;final String cursor;final int page,first,top;final long updated;
        ChannelState(List<VideoListItem> rows,String cursor,int page,int first,int top,long updated){this.rows=new ArrayList<>(rows);this.cursor=cursor;this.page=page;this.first=first;this.top=top;this.updated=updated;}
    }
    private String authorCacheKey(){return PlatformSnapshot.key(xSource()?"x":"bili",scope,"FOLLOWING_CHANNEL",selectedAuthor,"");}
    private void selectAuthor(String key){
        if(key.equals(selectedAuthor))return;
        remember();cancel();stopRestore();
        View child=list.getChildAt(0);
        if(loaded)channelStates.put(selectedAuthor,new ChannelState(rows,cursor,feedPage,adapter.firstItem(list),child==null?0:child.getTop(),updated));
        while(channelStates.size()>20)channelStates.remove(channelStates.keySet().iterator().next());
        selectedAuthor=key;rows.clear();seen.clear();cursor="";feedPage=0;updated=0;loaded=false;retry=false;
        ChannelState saved=channelStates.get(key);
        if(saved!=null){rows.addAll(saved.rows);for(VideoListItem row:rows)seen.add(row.key());cursor=saved.cursor;feedPage=saved.page;updated=saved.updated;loaded=true;}
        projectRows();message(rows.size()+" video");finish();
        if(saved!=null){adapter.restore(list,saved.first,saved.top);list.post(this::checkVisibleSubtitles);}else{scrollTop();if(active)restoreOrLoad();}
    }
    private final Set<String> seen=new HashSet<>();
    private CatalogMode mode;
    private String query,cursor="",scope="";
    private boolean active,loaded,closed,retryReset,retry;
    private AutoCloseable job;
    private long cacheEpoch=-1,updated,restoreTicket;
    private boolean restoring;
    private final AutoCloseable cacheEvents;
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable saveScroll=this::remember;

    public PlatformVideoPanel(Activity host,CatalogMode.Platform platform,CatalogMode initial,Consumer<VideoListItem> select){this(host,null,null,null,"",platform,initial,select);}
    public PlatformVideoPanel(Activity host,PlayerMediaView media,View header,LinearLayout heading,Consumer<String> open){this(host,header,heading,media,"",media.isX()?CatalogMode.Platform.X:CatalogMode.Platform.BILIBILI,CatalogMode.RELATED,row->open.accept(row.url()));}
    public PlatformVideoPanel(Activity host,String channelId,Consumer<VideoListItem> select){this(host,null,null,null,channelId,CatalogMode.Platform.BILIBILI,CatalogMode.CHANNEL,select);}
    private PlatformVideoPanel(Activity host,View header,LinearLayout heading,PlayerMediaView media,String channelId,CatalogMode.Platform platform,CatalogMode initial,Consumer<VideoListItem> select){
        this.platform=platform;followingList=initial==CatalogMode.FOLLOWING;catalog=PlatformCatalog.access(host,platform);
        CatalogMode biliMode=platform==CatalogMode.Platform.BILIBILI&&(initial==CatalogMode.LIKES||initial==CatalogMode.SAVED)?initial:null;
        CatalogMode feedMode=platform==CatalogMode.Platform.BILIBILI&&initial.biliFeed()&&initial!=CatalogMode.RELATED?initial:null;
        this.host=host;this.biliMode=biliMode;this.feedMode=feedMode;this.channelId=channelId;related=media!=null;relatedMedia=media;limit=initial==CatalogMode.FOLLOWED_USERS&&platform==CatalogMode.Platform.BILIBILI?CatalogPort.MAX_ACCOUNT_ROWS:related?50:feedMode!=null?300:500;
        excludedStatus=related?media.relatedId():"";
        mode=initialMode=feedMode!=null||biliMode!=null?null:initial==CatalogMode.RELATED||initial==CatalogMode.CHANNEL?CatalogMode.PROFILE:initial;query="";
        view=new LinearLayout(host);UiStyle.retainPalette(view);view.setOrientation(1);view.setBackgroundColor(UiStyle.bg(host));
        if(heading==null){heading=new LinearLayout(host);heading.setGravity(Gravity.CENTER_VERTICAL);view.addView(heading);}
        LinearLayout footer=new LinearLayout(host);footer.setOrientation(1);
        status=UiStyle.textView(host);status.setTextSize(related?12:13);status.setPadding(dp(8),dp(3),dp(5),dp(3));status.setTextColor(UiStyle.secondary(host));
        if(related)footer.addView(status);else heading.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout buttons=new LinearLayout(host);
        refresh=new PlayerIconButton(host,PlayerIconButton.REFRESH,"Làm mới");refresh.setTextColor(UiStyle.accent(host));refresh.setBackgroundColor(android.graphics.Color.TRANSPARENT);refresh.setOnClickListener(v->load(true));more=button("Tải thêm",()->load(retry?retryReset:false));more.setVisibility(View.GONE);
        buttons.addView(more);footer.addView(buttons);
        adapter=new PlatformVideoRows(host,visibleRows,related?VideoRows.RELATED:biliMode!=null||initial==CatalogMode.LIKES||initial==CatalogMode.BOOKMARKS?VideoRows.HISTORY:VideoRows.EXPLORE,platform.name()+"."+initial.name(),this::accountScope,i->{if(active&&scope.equals(accountScope())&&i>=0&&i<visibleRows.size())select.accept(visibleRows.get(i));},this::rowOptions);
        list=new StreamList(host,adapter,header,footer,null);list.setNestedScrollingEnabled(true);list.setPadding(dp(UiStyle.COMPACT_GUTTER),0,dp(UiStyle.COMPACT_GUTTER),0);list.setClipToPadding(false);adapter.attach(list);
        layout=adapter.chooser(related?"Video liên quan":biliMode!=null||initial==CatalogMode.LIKES||initial==CatalogMode.BOOKMARKS?"Thư viện":"Khám phá");autoTranslate=adapter.autoTranslate();heading.addView(autoTranslate,new LinearLayout.LayoutParams(dp(44),dp(44)));heading.addView(layout,new LinearLayout.LayoutParams(dp(44),dp(44)));heading.addView(refresh,new LinearLayout.LayoutParams(dp(44),dp(44)));
        folderButton=biliMode==CatalogMode.SAVED?button("Thư mục ▾",this::chooseFolder):null;
        if(folderButton!=null){folderButton.setEnabled(false);view.addView(folderButton);}
        if(followingList){HorizontalScrollView strip=new HorizontalScrollView(host);strip.setHorizontalScrollBarEnabled(false);authors=new LinearLayout(host);authors.setGravity(Gravity.CENTER_VERTICAL);strip.addView(authors);view.addView(strip,new LinearLayout.LayoutParams(-1,dp(76)));strip.setVisibility(View.GONE);}
        pull=related||initial==CatalogMode.CHANNEL||initial==CatalogMode.PROFILE?null:UiStyle.pullRefresh(host,list,()->active&&!closed&&job==null,()->load(true));
        view.addView(pull==null?list:pull,new LinearLayout.LayoutParams(-1,0,1));
        cacheEvents=AppEvents.observe(change->{if(!closed&&change==AppEvents.Change.FEED_CACHE){prepareScope();if(active){adapter.active(true);restoreOrLoad();}}else if(!closed&&!related&&scope.equals(accountScope())&&(xSource()&&XSocialRefresh.relevant(mode,change)||biliMode==CatalogMode.LIKES&&change==AppEvents.Change.BILI_LIKE||biliMode==CatalogMode.SAVED&&change==AppEvents.Change.BILI_SAVE)){stopRestore();cancel();updated=0;loaded=false;FeedCache.removePlatform(host,cacheKey());if(active)load(true);}});
        list.addOnScrollListener(new androidx.recyclerview.widget.RecyclerView.OnScrollListener(){
            @Override public void onScrollStateChanged(androidx.recyclerview.widget.RecyclerView v,int state){
                if(state==0){ui.removeCallbacks(saveScroll);ui.postDelayed(saveScroll,150);}checkVisibleSubtitles();
            }
            @Override public void onScrolled(androidx.recyclerview.widget.RecyclerView v,int dx,int dy){
                checkVisibleSubtitles();
                if(dy>0&&active&&(!related||xSource())&&job==null&&!restoring&&!retry&&!cursor.isEmpty()&&list.last()>=adapter.getCount()-4)
                    ui.post(()->{if(active&&job==null&&!restoring&&!retry&&!cursor.isEmpty()&&list.getScrollState()!=0)load(false);});
            }
        });
    }
    private void projectRows(){
        if(followingList&&selectedAuthor.isEmpty())for(VideoListItem row:rows)if(!row.authorKey().isEmpty()&&authorEntries.size()<50)authorEntries.putIfAbsent(row.authorKey(),row);
        visibleRows.clear();visibleRows.addAll(rows);
        adapter.rowsChanged();updateAuthors();
    }
    private void updateAuthors(){
        if(authors==null)return;
        java.util.Map<String,VideoListItem> items=authorEntries;
        boolean allChannels=!xSource()&&signedIn();
        ((View)authors.getParent()).setVisibility(items.isEmpty()&&!allChannels?View.GONE:View.VISIBLE);authors.removeAllViews();
        if(allChannels){Button channels=UiStyle.textAction(host);channels.setText("Kênh");channels.setContentDescription("Tất cả kênh đang theo dõi");channels.setOnClickListener(v->showFollowedChannels());authors.addView(channels,new LinearLayout.LayoutParams(dp(74),dp(72)));}
        authorChip("", "Tất cả","");
        VideoListItem selected=allChannels?items.get(selectedAuthor):null;
        if(selected!=null)authorChip(selected.authorKey(),selected.authorName(),selected.authorAvatar());
        for(VideoListItem row:items.values())if(row!=selected)authorChip(row.authorKey(),row.authorName(),row.authorAvatar());
    }
    private boolean biliFollowAccounts(){return !xSource()&&initialMode==CatalogMode.FOLLOWED_USERS;}
    /** Reuse the existing paginated account list. Only open this source on demand. */
    private void showFollowedChannels(){
        if(closed||!active||xSource()||!signedIn()||!scope.equals(accountScope()))return;
        final String session=scope;
        final com.google.android.material.bottomsheet.BottomSheetDialog[] dialog={null};
        PlatformVideoPanel picker=new PlatformVideoPanel(host,CatalogMode.Platform.BILIBILI,CatalogMode.FOLLOWED_USERS,row->{
            if(closed||!active||!scope.equals(session)||!session.equals(accountScope())||row.authorKey().isEmpty())return;
            String key=row.authorKey();
            if(!authorEntries.containsKey(key)&&authorEntries.size()>=50)authorEntries.remove(authorEntries.keySet().iterator().next());
            authorEntries.put(key,row);
            if(dialog[0]!=null)dialog[0].dismiss();
            if(key.equals(selectedAuthor))updateAuthors();else selectAuthor(key);
            authors.post(()->{if(authors.getParent() instanceof HorizontalScrollView)((HorizontalScrollView)authors.getParent()).scrollTo(0,0);});
        });
        picker.view.setMinimumHeight((int)(host.getResources().getDisplayMetrics().heightPixels*.55f));
        dialog[0]=UiDialogs.sheet(host,"Kênh đang theo dõi",picker.view,"Đóng");
        dialog[0].setOnDismissListener(d->picker.close());
        if(UiDialogs.show(host,dialog[0]))picker.active(true);else picker.close();
    }
    private void authorChip(String key,String name,String cover){
        LinearLayout item=new LinearLayout(host);item.setOrientation(1);item.setGravity(Gravity.CENTER);
        item.setBackground(UiStyle.ripple(host,selectedAuthor.equals(key)?UiStyle.surface(host):android.graphics.Color.TRANSPARENT,12));
        if(!cover.isEmpty()){
            ImageView image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.avatar(image);item.addView(image,new LinearLayout.LayoutParams(dp(40),dp(40)));io.nmd29.wvttsbridge.history_storage.CoverLoader.bind(image,cover);
        }else{TextView initial=UiStyle.textView(host);initial.setText(key.isEmpty()?"≡":name.isEmpty()?"?":new String(Character.toChars(name.codePointAt(0))));initial.setGravity(Gravity.CENTER);initial.setBackground(UiStyle.rounded(host,UiStyle.surface(host),24));item.addView(initial,new LinearLayout.LayoutParams(dp(40),dp(40)));}
        TextView label=UiStyle.textView(host);label.setText(name.isEmpty()?key:name);label.setMaxLines(1);label.setTextSize(11);label.setEllipsize(android.text.TextUtils.TruncateAt.END);label.setGravity(Gravity.CENTER);item.addView(label,new LinearLayout.LayoutParams(-1,-2));authors.addView(item,new LinearLayout.LayoutParams(dp(74),dp(72)));item.setContentDescription("Lọc video · "+label.getText());item.setOnClickListener(v->selectAuthor(key));
    }
    private boolean xSource(){return platform==CatalogMode.Platform.X;}
    private String accountScope(){return catalog.scope();}
    private boolean signedIn(){return catalog.signedIn();}
    private void rowOptions(int i){
        if(!active||!scope.equals(accountScope())||i<0||i>=visibleRows.size()||visibleRows.get(i).url().isEmpty())return;
        String url=visibleRows.get(i).url();
        UiDialogs.menu(host).setItems(new String[]{"Sao chép link","Chia sẻ"},(d,n)->{
            if(n==0){android.content.ClipboardManager clipboard=(android.content.ClipboardManager)host.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Video",url));Toast.makeText(host,"Đã sao chép link",Toast.LENGTH_SHORT).show();}
            else host.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,url),"Chia sẻ video"));
        }).show();
    }
    private void checkVisibleSubtitles(){
        if(subtitleChecks==null||!active||!scope.equals(accountScope())||!FeedCache.usable(cacheEpoch)||!list.isShown())return;
        List<VideoListItem> visible=new ArrayList<>();
        int from=adapter.layout.item(list.first()),to=adapter.layout.item(Math.max(0,list.last()))+adapter.layout.columns;
        for(int i=from;i<Math.min(visibleRows.size(),to);i++)visible.add(visibleRows.get(i));
        subtitleChecks.visible(visible);
    }
    private boolean staleFollowing(long at){return feedMode==CatalogMode.FOLLOWING&&at<FeedCache.followingChangedAt(host,scope);}
    private void updateFolder(){
        if(folderButton==null)return;
        String label="Thư mục";for(CatalogPort.Folder f:folders)if(f.id.equals(folder))label=f.title;
        folderButton.setText(label+" ▾");folderButton.setEnabled(active&&!folders.isEmpty()&&job==null);
    }
    private void chooseFolder(){
        if(!active||!scope.equals(accountScope())||folders.isEmpty()||job!=null)return;
        String[] names=new String[folders.size()];int selected=-1;
        for(int i=0;i<names.length;i++){names[i]=folders.get(i).title;if(folders.get(i).id.equals(folder))selected=i;}
        final List<CatalogPort.Folder> choices=folders;final String session=scope;
        UiDialogs.menu(host).setTitle("Đã lưu").setSingleChoiceItems(names,selected,(dialog,i)->{
            dialog.dismiss();if(active&&session.equals(accountScope())&&choices==folders&&!folder.equals(choices.get(i).id)){
                remember();folder=choices.get(i).id;rememberFolder();clear();restoreOrLoad();
            }
        }).setNegativeButton("Đóng",null).show();
    }
    public CatalogMode mode(){return mode;}
    public void message(String text){UiStyle.status(status,text);}
    public void inset(int px){list.setClipToPadding(false);list.setPadding(dp(UiStyle.COMPACT_GUTTER),0,dp(UiStyle.COMPACT_GUTTER),px);}
    public void select(CatalogMode value,String text){
        if(closed||related||biliMode!=null||!channelId.isEmpty())return;
        boolean changed=prepareScope();if(!changed&&mode==value&&java.util.Objects.equals(query,text)){if(active&&!loaded&&job==null&&!restoring)restoreOrLoad();return;}remember();clear();mode=value;query=text;updateLayout();
        if(active)restoreOrLoad();
    }
    void selectBiliQuery(String text){
        if(closed||feedMode!=CatalogMode.SEARCH)return;
        prepareScope();if(query.equals(text))return;remember();clear();query=text;
        if(active)restoreOrLoad();
    }
    private void updateLayout(){
        boolean accounts=CatalogMode.accounts(mode);
        layout.setVisibility(accounts?View.GONE:View.VISIBLE);autoTranslate.setVisibility(accounts?View.GONE:View.VISIBLE);adapter.accounts(accounts);
    }
    public boolean prepareScope(){
        String next=accountScope();
        long epoch=FeedCache.epoch();boolean changed=!next.equals(scope);
        if(!changed&&cacheEpoch==epoch)return false;
        if(subtitleChecks!=null)subtitleChecks.suspend();scope=next;cacheEpoch=epoch;clear();message("");
        if(!xSource()&&!biliFollowAccounts())subtitleChecks=new SubtitleFeedChecks(host,()->adapter.refreshSubtitleBadges(list));
        if(changed&&!related){mode=initialMode;query="";folders=Collections.emptyList();folder=folderButton==null?"":nav().getString(folderKey(),"");updateLayout();updateFolder();}
        return changed;
    }
    public void active(boolean value){
        if(closed)return;
        prepareScope();
        if(value&&staleFollowing(updated)&&loaded){loaded=false;updated=0;}
        if(active==value&&(!value||loaded||job!=null||restoring))return;
        active=value;adapter.active(value);
        if(value){if(!loaded&&!restoring&&!retry)restoreOrLoad();else {updateFolder();list.post(this::checkVisibleSubtitles);}}
        else {if(subtitleChecks!=null)subtitleChecks.suspend();remember();stopRestore();if(job!=null){cancel();message(rows.isEmpty()?"Đã dừng tải · chạm Làm mới":"Đã dừng tải thêm");}finish();}
    }
    private android.content.SharedPreferences nav(){return host.getSharedPreferences("platform_nav",0);}
    private String folderKey(){return "folder-"+scope;}
    private void rememberFolder(){if(folderButton!=null&&scope.equals(accountScope()))nav().edit().putString(folderKey(),folder).apply();}
    private String cacheKey(){return PlatformSnapshot.key(xSource()?"x":"bili",scope,!channelId.isEmpty()?"CHANNEL":biliMode==null?mode.name():biliMode.name(),channelId.isEmpty()?query:channelId,folder);}
    private boolean cacheable(){
        if(biliFollowAccounts())return false; // private current roster, not a video snapshot
        if(feedMode!=null)return feedMode!=CatalogMode.SEARCH||!query.isEmpty();
        if(related)return false;if(!channelId.isEmpty())return true;
        return (signedIn()||mode==CatalogMode.PROFILE)&&!(xSource()&&(mode==CatalogMode.VIDEO_SEARCH||mode==CatalogMode.PEOPLE_SEARCH||mode==CatalogMode.PROFILE)&&query.isEmpty());
    }
    private void remember(){
        ui.removeCallbacks(saveScroll);
        if(!loaded||updated<=0||staleFollowing(updated)||!cacheable()||!scope.equals(accountScope())||!FeedCache.usable(cacheEpoch))return;
        View child=list.getChildAt(0);int top=child==null?0:child.getTop();
        rememberAt(adapter.firstItem(list),top);
    }
    private void rememberAt(int first,int top){
        if(!loaded||updated<=0||staleFollowing(updated)||!cacheable()||!scope.equals(accountScope())||!FeedCache.usable(cacheEpoch))return;
        if(!selectedAuthor.isEmpty()){
            try{FeedCache.savePlatform(host,authorCacheKey(),new PlatformSnapshot(rows,cursor,first,top,updated,Collections.emptyList(),"").encode(),cacheEpoch);}catch(Exception ignored){}return;
        }
        if(feedMode!=null){if(feedPage<1)return;
            FeedCache.saveCatalog(host,FeedCache.key(scope,feedMode,query),rows,feedMode==CatalogMode.FOLLOWING?cursor:"",feedPage,!cursor.isEmpty(),first,top,updated,cacheEpoch);return;}
        try{PlatformSnapshot snap=new PlatformSnapshot(rows,cursor,first,top,updated,folders,folder);
            FeedCache.savePlatform(host,cacheKey(),snap.encode(),cacheEpoch);
        }catch(Exception ignored){}
    }
    private void stopRestore(){restoreTicket++;restoring=false;}
    private void restoreOrLoad(){
        if(!active||closed||restoring)return;
        if(!selectedAuthor.isEmpty()){
            final String author=selectedAuthor,session=scope,key=authorCacheKey();final long token=++restoreTicket,epoch=cacheEpoch;
            restoring=true;message("Đang đọc cache…");
            FeedCache.readPlatform(host,key,epoch,data->ui.post(()->{
                if(closed||!active||token!=restoreTicket||!author.equals(selectedAuthor))return;restoring=false;
                if(!session.equals(accountScope())||!FeedCache.usable(epoch))return;
                try{PlatformSnapshot snap=PlatformSnapshot.decode(data,xSource(),System.currentTimeMillis());
                    if(snap!=null&&!staleFollowing(snap.updated)){
                        rows.clear();seen.clear();for(VideoListItem row:snap.rows)if(seen.add(row.key()))rows.add(row);
                        cursor=snap.cursor;updated=snap.updated;loaded=true;feedPage=1;projectRows();message(rows.size()+" video · Cache");adapter.restore(list,snap.first,snap.top);finish();list.post(this::checkVisibleSubtitles);return;
                    }
                }catch(Exception ignored){}load(true);
            }));return;
        }
        if(related&&!xSource()||feedMode!=null&&cacheable()){
            final CatalogMode cachedMode=related?CatalogMode.RELATED:feedMode;final String cachedQuery=related?relatedMedia.bvid():query;
            final long token=++restoreTicket,epoch=cacheEpoch;final String session=scope;
            restoring=true;message("Đang đọc cache…");
            FeedCache.read(host,FeedCache.key(session,cachedMode,cachedQuery),hit->ui.post(()->{
                if(closed||!active||token!=restoreTicket)return;restoring=false;
                if(!session.equals(accountScope())||!FeedCache.usable(epoch))return;
                if(hit==null){load(true);return;}
                rows.clear();seen.clear();for(VideoListItem row:hit.items)if(!row.key().equals(excludedStatus)&&rows.size()<limit&&seen.add(row.key()))rows.add(row);
                loaded=true;updated=hit.updated;feedPage=hit.page;
                cursor=hit.more?(feedMode==CatalogMode.FOLLOWING?hit.cursor:String.valueOf(feedPage+1)):"";
                message(rows.size()+(related?" video liên quan":" video")+" · Cache");projectRows();
                if(!related)adapter.restore(list,hit.first,hit.top);finish();if(staleFollowing(updated))load(true);else list.post(this::checkVisibleSubtitles);
            }));return;
        }
        if(!cacheable()){load(true);return;}
        final long token=++restoreTicket,epoch=cacheEpoch;final String key=cacheKey(),session=scope;
        restoring=true;message("Đang đọc cache…");
        FeedCache.readPlatform(host,key,epoch,data->ui.post(()->{
            if(closed||!active||token!=restoreTicket)return;restoring=false;
            if(!scope.equals(session)||!session.equals(accountScope())||!FeedCache.usable(epoch)||!key.equals(cacheKey()))return;
            try{
                PlatformSnapshot snap=PlatformSnapshot.decode(data,xSource(), System.currentTimeMillis());
                if(snap!=null&&snap.folder.equals(folder)){
                    rows.clear();seen.clear();for(VideoListItem row:snap.rows)if(seen.add(row.key()))rows.add(row);
                    cursor=snap.cursor;folders=snap.folders;folder=snap.folder;updated=snap.updated;loaded=true;
                    message(rows.size()+" mục · đã lưu");projectRows();adapter.restore(list,snap.first,snap.top);finish();list.post(this::checkVisibleSubtitles);return;
                }
            }catch(Exception ignored){}
            load(true);
        }));
    }
    private void clear(){stopRestore();cancel();ui.removeCallbacks(saveScroll);rows.clear();visibleRows.clear();selectedAuthor="";authorEntries.clear();channelStates.clear();seen.clear();updateAuthors();cursor="";loaded=false;feedPage=0;updated=0;retry=false;adapter.reset();buttons();}
    private void cancel(){AutoCloseable previous=job;job=null;closeSource(previous);}
    private static void closeSource(AutoCloseable source){if(source!=null)try{source.close();}catch(Exception ignored){}}
    private void finish(){buttons();if(pull!=null)pull.setRefreshing(false);}
    private void buttons(){refresh.setEnabled(true);more.setEnabled(true);more.setText(retry?"Thử lại":"Tải thêm");more.setVisibility(cursor.isEmpty()&&!retry?View.GONE:View.VISIBLE);updateFolder();}
    private boolean current(AutoCloseable source,String session){return !closed&&active&&job==source&&scope.equals(session)&&session.equals(accountScope())&&FeedCache.usable(cacheEpoch);}
    private void load(boolean reset){
        if(closed||!active||!reset&&(job!=null||cursor.isEmpty()&&!retry))return;
        if(related&&!xSource()&&!relatedMedia.bvid().matches("BV[0-9A-Za-z]{10}")){loaded=true;message("Không có định danh video liên quan");finish();refresh.setVisibility(View.GONE);return;}
        if(related&&xSource()&&!relatedMedia.postId().matches("[1-9][0-9]{0,19}")){loaded=true;message("X · không xác định được ID bài đăng");finish();return;}
        if(prepareScope()){reset=true;adapter.active(true);}
        if(reset){stopRestore();cancel();}retry=false;refresh.setVisibility(View.VISIBLE);layout.setVisibility(CatalogMode.accounts(mode)?View.GONE:View.VISIBLE);autoTranslate.setVisibility(layout.getVisibility());
        if(!related&&(feedMode==CatalogMode.SEARCH||mode==CatalogMode.VIDEO_SEARCH||mode==CatalogMode.PEOPLE_SEARCH)&&query.isEmpty()){
            loaded=true;message("");finish();refresh.setVisibility(View.GONE);layout.setVisibility(View.GONE);autoTranslate.setVisibility(View.GONE);return;
        }
        if(related&&xSource()&&!signedIn()){loaded=true;message("Đăng nhập X trong Cài đặt để xem video liên quan.");finish();return;}
        if(!related&&channelId.isEmpty()&&(feedMode==CatalogMode.FOLLOWING||feedMode==null&&(biliMode!=null||mode!=CatalogMode.PROFILE))&&!signedIn()){
            loaded=true;message(!xSource()?"Đăng nhập Bilibili trong Cài đặt.":"Đăng nhập X trong Cài đặt để xem mục này.");finish();return;
        }
        if(!related&&channelId.isEmpty()&&mode==CatalogMode.PROFILE&&query.isEmpty()){loaded=true;message("Chưa xác định được tác giả.");finish();return;}
        final String next=reset?"":cursor,sessionScope=scope,q=query,author=selectedAuthor;final CatalogMode requestMode=mode;final int requestedPage=reset?1:feedPage+1;final long followRevision=FeedCache.followingChangedAt(host,scope);
        final CatalogPort source;
        try{source=catalog.open();}
        catch(Exception e){message("Không đọc được phiên · đăng nhập lại");loaded=true;finish();return;}
        final boolean firstPage=reset;final String selectedFolder=folder;final List<CatalogPort.Folder> cachedFolders=folders;
        job=source;refresh.setEnabled(false);more.setVisibility(View.GONE);updateFolder();message("Đang tải…");
        new Thread(()->{
            try(AutoCloseable ignored=source){
                if(!sessionScope.equals(accountScope()))throw new java.io.IOException("Tài khoản đã đổi");
                CatalogMode kind=!author.isEmpty()?(xSource()?CatalogMode.PROFILE:CatalogMode.CHANNEL):related?CatalogMode.RELATED:!channelId.isEmpty()?CatalogMode.CHANNEL:feedMode!=null?feedMode:biliMode!=null?biliMode:requestMode;
                String subject=!author.isEmpty()?author:related?relatedMedia.relatedId():!channelId.isEmpty()?channelId:q;
                CatalogPort.Page result=source.videos(new CatalogPort.Query(kind,subject,next,requestedPage,firstPage,selectedFolder,cachedFolders,related&&xSource()?relatedMedia.authorId():""));
                final List<CatalogPort.Folder> newFolders=result.folders;final String newFolder=result.folder;
                final List<? extends VideoListItem> items=result.rows;final String after=result.cursor;
                host.runOnUiThread(()->{
                    if(!current(source,sessionScope))return;
                    job=null;if((feedMode==CatalogMode.FOLLOWING||biliFollowAccounts())&&followRevision!=FeedCache.followingChangedAt(host,scope)){load(true);return;}loaded=true;feedPage=requestedPage;folders=newFolders;folder=newFolder;rememberFolder();
                    if(firstPage){rows.clear();seen.clear();}
                    updated=System.currentTimeMillis();
                    for(VideoListItem row:items){
                        if(rows.size()>=limit)break;
                        if(related&&excludedStatus.equals(row.key()))continue;
                        if(seen.add(row.key()))rows.add(row);
                    }
                    cursor=rows.size()>=limit||next.equals(after)?"":after;
                    message((rows.isEmpty()?"Không có mục phù hợp":rows.size()+(related?" video liên quan":CatalogMode.accounts(requestMode)?" tài khoản":biliMode==CatalogMode.LIKES?" video thích gần đây":" video"))+
                        (items.isEmpty()?" · trang này không có kết quả phù hợp":""));
                    projectRows();if(firstPage&&!related)list.restore(0,0);finish();list.post(this::checkVisibleSubtitles);
                    if(related&&!xSource()){

                        FeedCache.saveCatalog(host,FeedCache.key(sessionScope,CatalogMode.RELATED,relatedMedia.bvid()),rows,"",1,false,0,0,updated,cacheEpoch);
                    }else if(firstPage)rememberAt(0,0);else remember();
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!current(source,sessionScope))return;
                job=null;loaded=!rows.isEmpty();retry=true;retryReset=firstPage;String detail=e.getMessage();
                message(detail!=null&&(detail.startsWith("X · ")||detail.startsWith("Bilibili · "))?detail:(xSource()?"X":"Bilibili")+" · không tải được · "+e.getClass().getSimpleName());finish();
            });}
        },"platform-video-list").start();
    }
    /** The list keeps ownership of scrolling; one size change per vertical gesture. */
    public View contentList(){return list;}
    public void scrollTop(){list.scrollToPosition(0);}
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable run){Button b=UiStyle.action(host);b.setText(label);b.setAllCaps(false);b.setTextSize(13);b.setOnClickListener(v->run.run());return b;}
    public void close(){if(closed)return;if(subtitleChecks!=null)subtitleChecks.suspend();remember();closed=true;AppEvents.forget(cacheEvents);stopRestore();ui.removeCallbacks(saveScroll);cancel();rows.clear();visibleRows.clear();seen.clear();adapter.reset();adapter.close();finish();}
}

