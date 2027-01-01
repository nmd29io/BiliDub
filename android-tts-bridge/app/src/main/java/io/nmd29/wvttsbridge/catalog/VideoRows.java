package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;

import io.nmd29.wvttsbridge.player_ui.SubtitleBadge;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
import io.nmd29.wvttsbridge.shell.TextActions;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.player_ui.VideoLayout;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;
import io.nmd29.wvttsbridge.R;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.function.IntConsumer;

/** One native recycled ListView row, optionally containing two independently actionable cards.
 * Preview and live lists share geometry; only the supplied image binding differs.
 */
public abstract class VideoRows extends BaseAdapter {
    public static final String EXPLORE="explore",HISTORY="history",RELATED="related";
    public final Activity host;
    public VideoLayout layout;
    private final int thumbWidth,thumbHeight,titleLines,titleSize;
    private final boolean history;
    private final IntConsumer click,longClick;
    public VideoRows(Activity host,VideoLayout layout,int thumbWidth,int thumbHeight,int titleLines,int titleSize,boolean history,IntConsumer click,IntConsumer longClick){
        this.host=host;this.layout=layout;this.thumbWidth=thumbWidth;this.thumbHeight=thumbHeight;this.titleLines=titleLines;this.titleSize=titleSize;this.history=history;this.click=click;this.longClick=longClick;
    }
    public abstract int size();
    public abstract Object entry(int i);
    public abstract long stableId(int i);
    private final java.util.Set<String> originals=new java.util.HashSet<>();
    protected void bindToggle(int i,TextView link){}
    final void titleAction(TextView link,VideoListItem item,String translated){titleAction(link,item,translated,false,false,null);}
    final void titleAction(TextView link,VideoListItem item,String translated,boolean eligible,boolean loading,Runnable request){titleAction(link,item.key(),item.title(),translated,eligible,loading,request);}
    protected final void titleAction(TextView link,String key,String original,String translated,boolean eligible,boolean loading,Runnable request){
        titleAction(link,key,original,translated,"",null,eligible,loading,request);
    }
    protected final void titleAction(TextView link,String key,String original,String translated,String originalAuthor,String translatedAuthor,boolean eligible,boolean loading,Runnable request){
        boolean show=translated!=null&&!original.equals(translated)||translatedAuthor!=null&&!originalAuthor.equals(translatedAuthor);
        link.setVisibility(show||eligible?View.VISIBLE:View.GONE);
        if(link instanceof PlayerIconButton){PlayerIconButton icon=(PlayerIconButton)link;icon.busy(loading);icon.crossed(!loading&&(!show||originals.contains(key)));icon.setTextColor(loading||show&&!originals.contains(key)?UiStyle.accent(link.getContext()):UiStyle.inactive(link.getContext()));}
        else{link.setText(loading?"":show?(originals.contains(key)?"Dịch":"Gốc"):"Dịch");UiStyle.busy(link,loading,"Đang dịch tiêu đề và tác giả");}
        if(!loading)link.setContentDescription(show?(originals.contains(key)?"Xem bản dịch":"Xem bản gốc"):"Dịch tiêu đề và tác giả");
        link.setEnabled(!loading);link.setOnClickListener(v->{if(show){if(!originals.add(key))originals.remove(key);notifyDataSetChanged();}else if(request!=null){originals.remove(key);request.run();}});
    }
    final String shownTitle(VideoListItem item,String translation){
        return shownTitle(item.key(),item.title(),translation);
    }
    protected final String shownTitle(String key,String original,String translation){return translation==null||originals.contains(key)?original:translation;}
    protected final String shownMetadata(String key,String metadata,String author,String translated){
        return io.nmd29.wvttsbridge.history_storage.TitleRepository.authorMetadata(metadata,author,shownTitle(key,author,translated));
    }
    public abstract String title(int i);
    public abstract String detail(int i);
    public abstract void cover(int i,ImageView image);
    boolean hasCoverSlot(int i){return true;}
    boolean accountAvatar(){return false;}
    int subtitleState(int i){return -1;}
    protected boolean selected(int i){return false;}
    protected int watchedPercent(int i){Object data=entry(i);if(data instanceof WatchEntry){WatchEntry w=(WatchEntry)data;return w.duration>0?(int)(100*w.position/w.duration):0;}return 0;}
    public static VideoLayout preference(Activity a,String key){return VideoLayout.parse(a.getSharedPreferences("video_layouts",0).getString(key,EXPLORE.equals(key)?"GRID":"LIST"));}
    public static void save(Activity a,String key,VideoLayout value){a.getSharedPreferences("video_layouts",0).edit().putString(key,value.name()).apply();}
    public static PlayerIconButton chooser(Activity a,String label,java.util.function.Supplier<VideoLayout> selected,java.util.function.Consumer<VideoLayout> apply){
        PlayerIconButton b=new PlayerIconButton(a,PlayerIconButton.LAYOUT,"Bố cục "+label);b.setTextColor(UiStyle.accent(a));b.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        b.setOnClickListener(v->UiDialogs.menu(a).setTitle("Bố cục "+label).setSingleChoiceItems(new String[]{"Danh sách","Thẻ lớn","Lưới 2 cột"},selected.get().ordinal(),(d,i)->{d.dismiss();apply.accept(VideoLayout.values()[i]);}).setNegativeButton("Đóng",null).show());
        UiDialogs.quickSwitch(b,delta->{int next=Math.floorMod(selected.get().ordinal()+delta,VideoLayout.values().length);apply.accept(VideoLayout.values()[next]);});
        return b;
    }
    public static PlayerIconButton autoTranslate(Activity a,String key,Runnable refresh){
        PlayerIconButton b=new PlayerIconButton(a,PlayerIconButton.TRANSLATE,"Tự dịch tiêu đề");b.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        Runnable state=()->{boolean on=io.nmd29.wvttsbridge.history_storage.TitleRepository.enabled(a,key);
            b.crossed(!on);b.setTextColor(on?UiStyle.accent(a):UiStyle.inactive(a));b.setContentDescription((on?"Tắt":"Bật")+" tự dịch danh sách · giữ để chỉnh bộ dịch");b.setTooltipText(b.getContentDescription());};
        b.setOnClickListener(v->{io.nmd29.wvttsbridge.history_storage.TitleRepository.setEnabled(a,key,!io.nmd29.wvttsbridge.history_storage.TitleRepository.enabled(a,key));state.run();refresh.run();});
        b.setOnLongClickListener(v->{io.nmd29.wvttsbridge.narration.TtsChoices.quickTranslation(a,()->{state.run();refresh.run();});return true;});
        b.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){AutoCloseable subscription;
            public void onViewAttachedToWindow(View view){state.run();subscription=io.nmd29.wvttsbridge.shell.AppEvents.observe(change->{if(change==io.nmd29.wvttsbridge.shell.AppEvents.Change.TITLE_LIST)state.run();});}
            public void onViewDetachedFromWindow(View view){io.nmd29.wvttsbridge.shell.AppEvents.forget(subscription);subscription=null;}
        });
        state.run();return b;
    }
    public int firstItem(ListView list){return layout.item(Math.max(0,list.getFirstVisiblePosition()-list.getHeaderViewsCount()));}
    public void restore(ListView list,int item,int offset){list.setSelectionFromTop(list.getHeaderViewsCount()+layout.row(Math.min(Math.max(0,item),Math.max(0,size()-1))),offset);}
    public void change(ListView list,VideoLayout next){
        if(next==layout)return;
        int first=list.getFirstVisiblePosition(),header=list.getHeaderViewsCount(),item=firstItem(list);
        View child=list.getChildAt(0);int top=child==null?0:child.getTop();
        layout=next;notifyDataSetChanged();
        if(first<header)list.setSelectionFromTop(first,top);else if(size()>0)restore(list,item,Math.max(0,top));
    }
    @Override public int getCount(){return layout.rows(size());}
    @Override public Object getItem(int row){return entry(layout.item(row));}
    @Override public long getItemId(int row){return stableId(layout.item(row));}
    @Override public boolean hasStableIds(){return true;}
    @Override public int getViewTypeCount(){return VideoLayout.values().length;}
    @Override public int getItemViewType(int row){return layout.ordinal();}
    boolean activate(int row,boolean longPress){
        if(layout==VideoLayout.GRID||row<0||layout.item(row)>=size())return false;
        int index=layout.item(row);
        if(longPress&&hasVideoOptions(index))return showVideoOptions(index);
        IntConsumer action=longPress?longClick:click;if(action==null)return false;
        action.accept(index);return true;
    }
    /** Shared menu actions; contextual adapters may append only their supported operations. */
    public static final class CardActions{
        private final java.util.List<CharSequence> labels=new java.util.ArrayList<>();
        private final java.util.List<Runnable> actions=new java.util.ArrayList<>();
        public void add(String label,Runnable action){labels.add(label);actions.add(action);}
    }
    protected boolean optionsAllowed(int index){return !host.isFinishing()&&!host.isDestroyed();}
    protected void extraOptions(int index,CardActions actions){}
    protected String openOptionLabel(int index){return entry(index) instanceof WatchEntry?"Xem tiếp":"Mở video";}
    private boolean hasVideoOptions(int index){
        if(click==null||index<0||index>=size()||accountAvatar())return false;
        Object item=entry(index);return item instanceof WatchEntry||item instanceof SeriesInfo.Episode||item instanceof VideoListItem&&!((VideoListItem)item).url().isEmpty();
    }
    private String optionUrl(Object data){
        String url="";
        if(data instanceof VideoListItem)url=((VideoListItem)data).url();
        else if(data instanceof WatchEntry)url=((WatchEntry)data).url;
        else if(data instanceof SeriesInfo.Episode){
            String route=((SeriesInfo.Episode)data).route;
            if(route.matches("/video/BV[0-9A-Za-z]{10}/?(?:\\?p=[1-9][0-9]*)?")||route.matches("/bangumi/play/ep[1-9][0-9]*/?"))url="https://www.bilibili.com"+route;
        }
        return url.isEmpty()?"":WebVideoMetadata.publicLink(url,url);
    }
    private static boolean sameOptionTarget(Object a,Object b){
        if(a==b)return true;
        if(a instanceof VideoListItem&&b instanceof VideoListItem){VideoListItem x=(VideoListItem)a,y=(VideoListItem)b;return x.key().equals(y.key())&&x.url().equals(y.url())&&x.timelineCid().equals(y.timelineCid());}
        if(a instanceof WatchEntry&&b instanceof WatchEntry){WatchEntry x=(WatchEntry)a,y=(WatchEntry)b;return x.url.equals(y.url)&&x.aid.equals(y.aid)&&x.cid.equals(y.cid);}
        if(a instanceof SeriesInfo.Episode&&b instanceof SeriesInfo.Episode){SeriesInfo.Episode x=(SeriesInfo.Episode)a,y=(SeriesInfo.Episode)b;return x.route.equals(y.route)&&x.cid.equals(y.cid);}
        return false;
    }
    private boolean currentOption(int index,Object data){return index>=0&&index<size()&&sameOptionTarget(entry(index),data)&&optionsAllowed(index);}
    private void addSocialOptions(CardActions menu,Object data,String url,java.util.function.BooleanSupplier allowed){
        java.util.regex.Matcher bili=java.util.regex.Pattern.compile("https://www\\.bilibili\\.com/video/(BV[0-9A-Za-z]{10})/?(?:\\?p=[1-9][0-9]*)?").matcher(url);
        if(bili.matches()){
            String bvid=bili.group(1),aid=data instanceof BiliFeed.Item?((BiliFeed.Item)data).aid:data instanceof WatchEntry?((WatchEntry)data).aid:"";
            SocialProvider.Bili provider=(SocialProvider.Bili)SocialProvider.bili(host);
            menu.add("Thêm vào Xem sau",()->SocialControls.quickWatchLater(host,provider,bvid,allowed));
            menu.add("Thêm vào danh sách đã lưu",()->SocialControls.quickAdd(host,provider,aid,bvid,SocialProvider.Kind.SAVE,allowed));
            menu.add("Thích video",()->SocialControls.quickAdd(host,provider,aid,bvid,SocialProvider.Kind.LIKE,allowed));
        }else if(XMetadata.videoUrl(url)){
            String id=url.substring("https://x.com/i/status/".length(),url.lastIndexOf("/video/"));
            SocialProvider provider=SocialProvider.x(host);
            menu.add("Lưu vào Đã lưu (Xem sau)",()->SocialControls.quickAdd(host,provider,id,"",SocialProvider.Kind.SAVE,allowed));
            menu.add("Thích video",()->SocialControls.quickAdd(host,provider,id,"",SocialProvider.Kind.LIKE,allowed));
        }
    }
    private boolean showVideoOptions(int index){
        if(!hasVideoOptions(index)||!optionsAllowed(index))return false;
        final Object data=entry(index);final String label=title(index),url=optionUrl(data);
        final String information=videoInformation(data,label,url);
        java.util.function.BooleanSupplier allowed=()->currentOption(index,data);
        CardActions menu=new CardActions();
        if(!selected(index))menu.add(openOptionLabel(index),()->click.accept(index));
        addSocialOptions(menu,data,url,allowed);extraOptions(index,menu);
        menu.add("Thông tin video",()->showVideoInformation(information));
        if(!url.isEmpty()){
            menu.add("Sao chép link",()->TextActions.copy(host,url));
            menu.add("Chia sẻ",()->{
                try{host.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,url),"Chia sẻ video"));}
                catch(android.content.ActivityNotFoundException|SecurityException ignored){Toast.makeText(host,"Không thể chia sẻ video",Toast.LENGTH_SHORT).show();}
            });
        }
        if(longClick!=null)menu.add("Tùy chọn khác",()->longClick.accept(index));
        UiDialogs.menu(host).setTitle(label.length()>96?label.substring(0,96)+"…":label).setItems(menu.labels.toArray(new CharSequence[0]),(d,n)->{
            if(n>=0&&n<menu.actions.size()&&allowed.getAsBoolean())menu.actions.get(n).run();
        }).show();
        return true;
    }
    private String videoInformation(Object data,String shown,String url){
        String original="",author="",duration=ThumbnailStatus.durationLabel(data),account="";long views=-1,published=0;
        StringBuilder info=new StringBuilder(shown);
        if(data instanceof VideoListItem){
            VideoListItem r=(VideoListItem)data;original=r.originalTitle();author=r.originalAuthor();views=r.viewCount();published=r.publishedAt();
            if(r instanceof XTimeline.Row&&!r.authorKey().isEmpty())account="@"+r.authorKey();
            else if(r instanceof BiliFeed.Item&&!r.authorKey().isEmpty())account="UID "+r.authorKey();
        }else if(data instanceof WatchEntry){WatchEntry w=(WatchEntry)data;original=w.title;author=w.author;views=w.views;published=w.published;}
        else if(data instanceof SeriesInfo.Episode){SeriesInfo.Episode e=(SeriesInfo.Episode)data;original=e.title;author=e.author;views=e.views;published=e.published;}
        if(!original.isEmpty()&&!original.equals(shown))info.append("\n\nTiêu đề gốc: ").append(original);
        if(!author.isEmpty())info.append("\nTác giả: ").append(author);
        if(!account.isEmpty())info.append("\nTài khoản: ").append(account);
        if(views>=0)info.append(XMetadata.videoUrl(url)?"\nLượt xem bài đăng: ":"\nLượt xem: ").append(java.text.NumberFormat.getIntegerInstance(new java.util.Locale("vi","VN")).format(views));
        if(published>0&&published<=System.currentTimeMillis()/1000)info.append("\nNgày đăng: ").append(dateTime(published*1000));
        if(!duration.isEmpty())info.append("\nThời lượng: ").append(duration);
        if(data instanceof WatchEntry){
            WatchEntry w=(WatchEntry)data;
            if(w.duration>0)info.append("\nĐã xem: ").append(BiliFeed.clock((long)w.position)).append(" / ").append(BiliFeed.clock((long)w.duration));
            if(w.at>0)info.append("\nLần xem gần nhất: ").append(dateTime(w.at));
        }
        if(data instanceof WebVideoMetadata.Item){String description=((WebVideoMetadata.Item)data).description;if(!description.isEmpty())info.append("\n\n").append(description);}
        if(!url.isEmpty())info.append("\n\n").append(url);
        return info.toString();
    }
    private static String dateTime(long millis){return new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",new java.util.Locale("vi","VN")).format(new java.util.Date(millis));}
    private void showVideoInformation(String information){
        TextView content=UiStyle.textView(host);content.setText(information);content.setTextSize(15);content.setTextIsSelectable(true);content.setPadding(dp(20),dp(8),dp(20),dp(16));
        ScrollView scroll=new ScrollView(host);scroll.addView(content);
        UiDialogs.show(host,UiDialogs.sheet(host,"Thông tin video",scroll,"Đóng"));
    }
    public int dp(int value){return UiStyle.dp(host,value);}
    @Override public View getView(int position,View old,ViewGroup parent){
        Row row=old instanceof Row&&((Row)old).mode==layout?(Row)old:new Row(layout);
        for(int c=0;c<layout.columns;c++){
            int index=layout.item(position)+c;Card card=(Card)row.getChildAt(c);
            if(index>=size()){card.subtitleBadge.clear();card.setVisibility(View.INVISIBLE);card.setOnClickListener(null);card.setOnLongClickListener(null);card.image.setImageDrawable(null);card.image.setTag(null);card.more.setVisibility(View.GONE);card.more.setOnClickListener(null);continue;}
            bindCard(card,index);
            boolean individual=layout==VideoLayout.GRID&&click!=null;
            card.setOnClickListener(individual?v->{if(index<size())click.accept(index);}:null);
            boolean contextual=hasVideoOptions(index)||longClick!=null;
            card.setOnLongClickListener(individual&&contextual?v->{if(index>=size())return false;if(hasVideoOptions(index))return showVideoOptions(index);if(longClick!=null){longClick.accept(index);return true;}return false;}:null);
            card.setClickable(individual);card.setLongClickable(individual&&contextual);card.setFocusable(false);
        }
        return row;
    }
    private void bindCard(Card card,int index){
            card.setVisibility(View.VISIBLE);card.title.setText(title(index));
            if(click!=null){
                TextActions.bind(host,card.title);card.title.setFocusable(false);
                card.title.setOnClickListener(v->{if(index<size())click.accept(index);});
            }
            bindToggle(index,card.toggle);card.updateTitleInsets();Object data=entry(index);
            boolean options=hasVideoOptions(index);card.more.setVisibility(options?View.VISIBLE:View.GONE);
            card.more.setOnClickListener(options?v->{if(currentOption(index,data))showVideoOptions(index);}:null);
            card.setBackgroundColor(selected(index)?UiStyle.surface(host):android.graphics.Color.TRANSPARENT);
            bindTiming(card,index,detail(index));card.coverFrame.setVisibility(hasCoverSlot(index)?View.VISIBLE:View.GONE);cover(index,card.image);card.syncPortraitInfo();card.subtitle(subtitleState(index),data);
    }
    // A horizontally scrolling shelf uses exactly the grid card, without a second renderer.
    View compactCard(View old,int index){
        Card card=old instanceof Card?(Card)old:new Card(VideoLayout.GRID);
        bindCard(card,index);card.setClickable(true);
        card.setOnClickListener(v->{if(click!=null&&index<size())click.accept(index);});
        card.setOnLongClickListener(hasVideoOptions(index)?v->showVideoOptions(index):null);
        return card;
    }
    void refreshCompactBadge(View view,int index){
        if(view instanceof Card&&index>=0&&index<size())((Card)view).subtitle(subtitleState(index),entry(index));
    }
    public int firstItem(StreamList list){return layout.item(list.first());}
    public void restore(StreamList list,int item,int offset){
        list.restore(layout.row(Math.min(Math.max(0,item),Math.max(0,size()-1))),offset);
    }
    public void change(StreamList list,VideoLayout next){
        if(next==layout)return;
        int item=firstItem(list);View child=list.getChildAt(0);
        int top=child==null?0:child.getTop();
        layout=next;notifyDataSetChanged();if(size()>0)restore(list,item,top);
    }
    private void bindTiming(Card card,int index,String metadata){
        Object data=entry(index);
        int watched=watchedPercent(index);
        card.watched.setVisibility(watched>0?View.VISIBLE:View.GONE);card.watched.setProgress(Math.max(0,Math.min(100,watched)));
        String duration=ThumbnailStatus.durationLabel(data);
        boolean badge=!duration.isEmpty()&&hasCoverSlot(index);
        card.status.bindDuration(duration,badge);
        if(badge){
            if(metadata.endsWith(" · "+duration))metadata=metadata.substring(0,metadata.length()-duration.length()-3);
            else if(metadata.equals(duration))metadata="";
        }
        card.bindMetadata(data,metadata);
    }
    public void updateDetail(StreamList list,int logical,String text){
        View row=list.row(layout.row(logical));
        if(row instanceof Row&&((Row)row).mode==layout&&logical<size())bindTiming((Card)((Row)row).getChildAt(logical%layout.columns),logical,text);
    }
    public void refreshSubtitleBadges(StreamList list){
        for(int pos=list.first();pos<=list.last();pos++){
            View row=list.row(pos);if(!(row instanceof Row)||((Row)row).mode!=layout)continue;
            for(int c=0;c<layout.columns;c++){int i=layout.item(pos)+c;if(i<size())((Card)((Row)row).getChildAt(c)).subtitle(subtitleState(i),entry(i));}
        }
    }
    private final class Row extends LinearLayout {
        final VideoLayout mode;
        Row(VideoLayout mode){
            super(host);this.mode=mode;setGravity(Gravity.TOP);setOrientation(HORIZONTAL);setBaselineAligned(false);
            for(int i=0;i<mode.columns;i++){Card card=new Card(mode);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);if(i>0)params.leftMargin=dp(8);params.bottomMargin=dp(8);addView(card,params);}
        }
    }
    private final class Card extends LinearLayout {
        final ImageView image;final FrameLayout coverFrame;final com.google.android.material.progressindicator.LinearProgressIndicator watched;final TextView title,detail,toggle;final PlayerIconButton more;final SubtitleBadge subtitleBadge;final ThumbnailStatus status;
        final LinearLayout meta;final boolean horizontal,avatar;private boolean portraitInfo;
        private android.graphics.drawable.Drawable viewCountIcon;private int viewCountTint;
        Card(VideoLayout mode){
            super(host);UiStyle.retainPalette(this);horizontal=mode==VideoLayout.LIST;avatar=accountAvatar();
            setOrientation(horizontal?HORIZONTAL:VERTICAL);setBaselineAligned(false);setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.TOP);
            setBackground(UiStyle.ripple(host,android.graphics.Color.TRANSPARENT,12));setClipToOutline(true);
            if(horizontal)setPadding(0,dp(4),0,dp(4));
            image=horizontal&&avatar?new ImageView(host):new AspectCover(host,avatar);
            image.setScaleType(avatar?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
            coverFrame=new FrameLayout(host);if(avatar)UiStyle.avatar(image);else UiStyle.thumb(coverFrame);
            coverFrame.addView(image,new FrameLayout.LayoutParams(-1,horizontal&&avatar?-1:-2));
            status=new ThumbnailStatus(host);subtitleBadge=status.badge;coverFrame.addView(status,new FrameLayout.LayoutParams(-1,-1));if(accountAvatar())status.setVisibility(GONE);
            {
                watched=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(host));
                watched.setIndicatorColor(UiStyle.accent(host));watched.setTrackColor(0x99757575);watched.setTrackThickness(dp(3));watched.setTrackCornerRadius(0);
                watched.setIndicatorTrackGapSize(0);watched.setTrackStopIndicatorSize(0);
                coverFrame.addView(watched,new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            }
            addView(coverFrame,horizontal?new LinearLayout.LayoutParams(dp(thumbWidth),avatar?dp(thumbHeight):-2):new LinearLayout.LayoutParams(-1,-2));
            meta=new LinearLayout(host);meta.setOrientation(VERTICAL);meta.setPadding(dp(8),horizontal?0:dp(6),dp(4),0);
            addView(meta,horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
            title=UiStyle.textView(host);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));title.setLineSpacing(dp(1),1f);title.setTextColor(UiStyle.text(host));title.setTextSize(mode==VideoLayout.GRID?14:horizontal?titleSize:16);title.setMaxLines(horizontal?titleLines:2);if(mode==VideoLayout.GRID)title.setLines(2);title.setEllipsize(TextUtils.TruncateAt.END);FrameLayout titleRow=new FrameLayout(host);meta.addView(titleRow,new LinearLayout.LayoutParams(-1,-2));titleRow.addView(title,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.START));
            LinearLayout metaLine=new LinearLayout(host);metaLine.setGravity(Gravity.BOTTOM|Gravity.END);meta.addView(metaLine,new LinearLayout.LayoutParams(-1,-2));
            detail=UiStyle.textView(host);detail.setTextSize(12);detail.setTextColor(UiStyle.secondary(host));detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);metaLine.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
            more=new PlayerIconButton(host,PlayerIconButton.MORE,"Tùy chọn video");more.setBackgroundColor(android.graphics.Color.TRANSPARENT);more.setFocusable(false);more.setMinWidth(0);more.setMinHeight(0);more.setPadding(0,0,0,0);more.setTextColor(UiStyle.secondary(host));more.setVisibility(GONE);metaLine.addView(more,new LinearLayout.LayoutParams(dp(40),dp(40)));
            toggle=new PlayerIconButton(host,PlayerIconButton.TRANSLATE,"Dịch tiêu đề");toggle.setBackgroundColor(android.graphics.Color.TRANSPARENT);toggle.setFocusable(false);toggle.setTextSize(12);toggle.setTextColor(UiStyle.accent(host));toggle.setVisibility(GONE);toggle.setPadding(dp(6),0,dp(6),0);toggle.setMinWidth(dp(44));toggle.setGravity(Gravity.CENTER);titleRow.addView(toggle,new FrameLayout.LayoutParams(dp(40),dp(36),Gravity.TOP|Gravity.END));
            if(image instanceof AspectCover)((AspectCover)image).aspectChanged=this::syncPortraitInfo;
        }
        /** Move the very same metadata view, only for portrait covers in the stacked layouts. */
        void syncPortraitInfo(){
            boolean overlay=!horizontal&&!avatar&&coverFrame.getVisibility()==VISIBLE&&((AspectCover)image).portrait();
            if(overlay!=portraitInfo){
                portraitInfo=overlay;
                ((ViewGroup)meta.getParent()).removeView(meta);
                if(overlay){
                    FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
                    bounds.bottomMargin=dp(3); // leave the watched progress rail unobstructed
                    meta.setPadding(dp(8),dp(8),dp(4),dp(4));
                    coverFrame.removeView(status);
                    status.inline(true);
                    meta.addView(status,0,new LinearLayout.LayoutParams(-1,-2));
                    meta.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x99000000,0xe9000000,0xf2000000}));
                    coverFrame.addView(meta,bounds);
                }else{
                    meta.removeView(status);
                    status.inline(false);
                    coverFrame.addView(status,1,new FrameLayout.LayoutParams(-1,-1));
                    meta.setPadding(dp(8),horizontal?0:dp(6),dp(4),0);meta.setBackground(null);
                    addView(meta,horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
                    UiStyle.tintText(title,UiStyle.text(host));UiStyle.tintText(detail,UiStyle.secondary(host));more.setTextColor(UiStyle.secondary(host));
                }
            }
            applyPortraitTextColors();
        }
        private void applyPortraitTextColors(){
            if(portraitInfo){UiStyle.tintText(title,0xfffafafa);UiStyle.tintText(detail,0xffe5e5e5);UiStyle.tintText(more,0xffe5e5e5);}
            if(viewCountIcon!=null&&viewCountTint!=detail.getCurrentTextColor()){
                viewCountTint=detail.getCurrentTextColor();viewCountIcon.setTint(viewCountTint);detail.invalidate();
            }
        }
        void bindMetadata(Object data,String metadata){
            // Keep domain/accessibility wording intact; only replace the view count field in the visual label.
            long views=data instanceof VideoListItem?((VideoListItem)data).viewCount():
                data instanceof WatchEntry?((WatchEntry)data).views:data instanceof SeriesInfo.Episode?((SeriesInfo.Episode)data).views:-1;
            String count=views>=0?BiliFeed.compactViews(views):"";
            String countLabel=count+" lượt xem";
            int at=metadata.lastIndexOf(" · "+countLabel);
            if(at>=0)at+=3;
            else if(metadata.equals(countLabel)||metadata.startsWith(countLabel+" · "))at=0;
            int end=at+countLabel.length();
            viewCountIcon=null;
            if(!count.isEmpty()&&at>=0&&(end==metadata.length()||metadata.startsWith(" · ",end))){
                android.graphics.drawable.Drawable icon=UiStyle.iconDrawable(host,"play",R.drawable.glyph_play);
                if(icon!=null){
                    viewCountIcon=icon.mutate();viewCountTint=detail.getCurrentTextColor();viewCountIcon.setTint(viewCountTint);
                    int size=dp(12);viewCountIcon.setBounds(0,0,size,size);
                    android.text.SpannableString label=new android.text.SpannableString(metadata.substring(0,at)+"\ufffc "+count+metadata.substring(end));
                    label.setSpan(new android.text.style.ImageSpan(viewCountIcon,android.text.style.ImageSpan.ALIGN_BASELINE),at,at+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    detail.setText(label);detail.setContentDescription(metadata);
                }else{detail.setText(metadata);detail.setContentDescription(null);}
            }else{detail.setText(metadata);detail.setContentDescription(null);}
            detail.setVisibility(metadata.isEmpty()?View.GONE:View.VISIBLE);
        }
        // Measure the title once at its final width, independently of the icon height.
        // Recycled cards must reclaim the reserved space whenever translation is hidden.
        void updateTitleInsets(){
            FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)title.getLayoutParams();
            int end=toggle.getVisibility()==VISIBLE?dp(44):0;
            if(params.getMarginEnd()!=end){params.setMarginEnd(end);title.setLayoutParams(params);}
        }
        @Override protected void onMeasure(int w,int h){
            applyPortraitTextColors();
            if(MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED){
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)coverFrame.getLayoutParams();
                if(horizontal){
                    int width=avatar?dp(48):Math.min(dp(thumbWidth),Math.max(1,MeasureSpec.getSize(w)*42/100));
                    lp.width=width;lp.height=avatar?width:((AspectCover)image).heightForWidth(width);
                }else if(!avatar&&MeasureSpec.getMode(w)==MeasureSpec.EXACTLY){
                    int width=Math.max(1,MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight());
                    // Exact frame bounds keep the overlay from expanding the thumbnail.
                    lp.height=((AspectCover)image).heightForWidth(width);
                }else lp.height=ViewGroup.LayoutParams.WRAP_CONTENT;
            }
            super.onMeasure(w,h);
        }
        void subtitle(int state,Object item){if(!accountAvatar())subtitleBadge.bind(item,state);}
    }
    private static final class AspectCover extends ImageView{
        private final boolean avatar;
        private Runnable aspectChanged;
        AspectCover(android.content.Context c,boolean avatar){super(c);this.avatar=avatar;}
        boolean portrait(){
            android.graphics.drawable.Drawable drawable=getDrawable();
            return !avatar&&drawable!=null&&VideoLayout.portraitThumbnail(drawable.getIntrinsicWidth(),drawable.getIntrinsicHeight());
        }
        int heightForWidth(int width){
            android.graphics.drawable.Drawable drawable=getDrawable();
            int iw=avatar||drawable==null?0:drawable.getIntrinsicWidth();
            int ih=avatar||drawable==null?0:drawable.getIntrinsicHeight();
            return VideoLayout.thumbnailHeight(width,iw,ih);
        }
        @Override public void setImageDrawable(android.graphics.drawable.Drawable drawable){
            super.setImageDrawable(drawable);if(aspectChanged!=null)aspectChanged.run();
        }
        @Override public void setImageBitmap(android.graphics.Bitmap bitmap){
            super.setImageBitmap(bitmap);if(aspectChanged!=null)aspectChanged.run();
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int width=MeasureSpec.getSize(widthSpec);
            super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(heightForWidth(width),MeasureSpec.EXACTLY));
        }
    }
}
