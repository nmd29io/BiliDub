package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.player_ui.PlayerDialogs;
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
    void bindToggle(int i,TextView link){}
    final void titleAction(TextView link,VideoListItem item,String translated){
        boolean show=translated!=null&&!item.title().equals(translated);
        link.setVisibility(show?View.VISIBLE:View.GONE);
        link.setText(originals.contains(item.key())?"Xem bản dịch":"Xem bản gốc");
        link.setOnClickListener(v->{if(!originals.add(item.key()))originals.remove(item.key());notifyDataSetChanged();});
    }
    final String shownTitle(VideoListItem item,String translation){
        return translation==null||originals.contains(item.key())?item.title():translation;
    }
    public abstract String title(int i);
    public abstract String detail(int i);
    public abstract void cover(int i,ImageView image);
    boolean hasCoverSlot(int i){return true;}
    int subtitleState(int i){return -1;}
    public static VideoLayout preference(Activity a,String key){return VideoLayout.parse(a.getSharedPreferences("video_layouts",0).getString(key,EXPLORE.equals(key)?"GRID":"LIST"));}
    public static void save(Activity a,String key,VideoLayout value){a.getSharedPreferences("video_layouts",0).edit().putString(key,value.name()).apply();}
    public static PlayerIconButton chooser(Activity a,String label,java.util.function.Supplier<VideoLayout> selected,java.util.function.Consumer<VideoLayout> apply){
        PlayerIconButton b=new PlayerIconButton(a,PlayerIconButton.LAYOUT,"Bố cục "+label);b.setTextColor(UiStyle.accent(a));b.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        b.setOnClickListener(v->new PlayerDialogs.Builder(a).setTitle("Bố cục "+label).setSingleChoiceItems(new String[]{"Danh sách","Thẻ lớn","Lưới 2 cột"},selected.get().ordinal(),(d,i)->{d.dismiss();apply.accept(VideoLayout.values()[i]);}).setNegativeButton("Đóng",null).show());
        return b;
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
        IntConsumer action=longPress?longClick:click;if(action==null)return false;
        action.accept(layout.item(row));return true;
    }
    public int dp(int value){return UiStyle.dp(host,value);}
    @Override public View getView(int position,View old,ViewGroup parent){
        Row row=old instanceof Row&&((Row)old).mode==layout?(Row)old:new Row(layout);row.applyStyle();
        for(int c=0;c<layout.columns;c++){
            int index=layout.item(position)+c;Card card=(Card)row.getChildAt(c);
            if(index>=size()){card.setVisibility(View.INVISIBLE);card.setOnClickListener(null);card.setOnLongClickListener(null);card.image.setImageDrawable(null);card.image.setTag(null);continue;}
            card.setVisibility(View.VISIBLE);card.title.setText(title(index));
            if(click!=null){
                TextActions.bind(host,card.title);card.title.setFocusable(false);
                card.title.setOnClickListener(v->{if(index<size())click.accept(index);});
            }
            bindToggle(index,card.toggle);Object data=entry(index);
            if(card.watched!=null&&data instanceof WatchEntry){
                WatchEntry e=(WatchEntry)data;
                card.watched.setVisibility(e.duration>0&&e.position>0?View.VISIBLE:View.GONE);
                card.watched.setProgress(e.duration>0?(int)(100*e.position/e.duration):0);
            }
            String duration=data instanceof BiliFeed.Item?((BiliFeed.Item)data).duration:"";
            boolean badge=!duration.isEmpty()&&hasCoverSlot(index);
            card.durationBadge.setVisibility(badge?View.VISIBLE:View.GONE);
            card.durationBadge.setText(duration);
            String metadata=detail(index);
            if(badge&&metadata.endsWith(" · "+duration))metadata=metadata.substring(0,metadata.length()-duration.length()-3);
            else if(badge&&metadata.equals(duration))metadata="";
            card.detail.setText(metadata);card.coverFrame.setVisibility(hasCoverSlot(index)?View.VISIBLE:View.GONE);cover(index,card.image);card.subtitle(subtitleState(index));
            boolean individual=layout==VideoLayout.GRID&&click!=null;
            card.setOnClickListener(individual?v->{if(index<size())click.accept(index);}:null);
            card.setOnLongClickListener(individual&&longClick!=null?v->{if(index>=size())return false;longClick.accept(index);return true;}:null);
            card.setClickable(individual);card.setLongClickable(individual&&longClick!=null);card.setFocusable(false);
        }
        return row;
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
    public void updateDetail(StreamList list,int logical,String text){
        View row=list.row(layout.row(logical));
        if(row instanceof Row&&((Row)row).mode==layout)((Card)((Row)row).getChildAt(logical%layout.columns)).detail.setText(text);
    }
    void refreshSubtitleBadges(StreamList list){
        for(int pos=list.first();pos<=list.last();pos++){
            View row=list.row(pos);if(!(row instanceof Row)||((Row)row).mode!=layout)continue;
            for(int c=0;c<layout.columns;c++){int i=layout.item(pos)+c;if(i<size())((Card)((Row)row).getChildAt(c)).subtitle(subtitleState(i));}
        }
    }
    /** Pure visual restyle of already attached cards: no adapter rebind, covers, requests or scroll changes. */
    public static void applyVisibleUi(View view){
        if(view instanceof VideoRows.Row){((VideoRows.Row)view).applyStyle();return;}
        if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++)applyVisibleUi(g.getChildAt(i));}
    }
    private final class Row extends LinearLayout {
        final VideoLayout mode;private Object revision;
        Row(VideoLayout mode){
            super(host);this.mode=mode;setGravity(Gravity.TOP);setOrientation(HORIZONTAL);
            for(int i=0;i<mode.columns;i++){Card card=new Card(mode);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);if(i>0)params.leftMargin=dp(8);params.bottomMargin=dp(10);addView(card,params);}
        }
        void applyStyle(){
            Object next=UiStyle.uiRevision(host);if(revision==next)return;revision=next;
            int gap=dp(UiStyle.uiNumber(host,"cardGapDp")),bottom=dp(UiStyle.uiNumber(host,"cardBottomGapDp"));
            for(int i=0;i<getChildCount();i++){Card c=(Card)getChildAt(i);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)c.getLayoutParams();p.leftMargin=i==0?0:gap;p.bottomMargin=bottom;c.setLayoutParams(p);c.applyStyle();}
        }
    }
    private final class Card extends LinearLayout {
        final ImageView image;final FrameLayout coverFrame;final android.widget.ProgressBar watched;final TextView title,detail,subtitleBadge,toggle,durationBadge;
        final LinearLayout meta;final VideoLayout mode;private int badgeState=-1;private boolean showBadge=true;
        Card(VideoLayout mode){
            super(host);this.mode=mode;boolean horizontal=mode==VideoLayout.LIST;
            setOrientation(horizontal?HORIZONTAL:VERTICAL);setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.TOP);
            setBackground(UiStyle.ripple(host,UiStyle.surface(host),18));setClipToOutline(true);
            if(horizontal)setPadding(dp(6),dp(6),dp(6),dp(6));
            image=horizontal?new ImageView(host):new AspectCover(host);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(image);
            coverFrame=new FrameLayout(host);
            coverFrame.addView(image,new FrameLayout.LayoutParams(-1,horizontal?-1:-2));
            subtitleBadge=new TextView(host);subtitleBadge.setTextSize(10);subtitleBadge.setTypeface(null,android.graphics.Typeface.BOLD);subtitleBadge.setGravity(Gravity.CENTER);
            subtitleBadge.setPadding(dp(5),dp(2),dp(5),dp(2));subtitleBadge.setBackground(UiStyle.rounded(host,0xc924292e,4));
            subtitleBadge.setVisibility(View.GONE);FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);badge.setMargins(dp(5),0,dp(5),dp(5));coverFrame.addView(subtitleBadge,badge);
            durationBadge=new TextView(host);durationBadge.setTextSize(11);durationBadge.setTextColor(0xffffffff);
            durationBadge.setPadding(dp(5),dp(2),dp(5),dp(2));durationBadge.setBackground(UiStyle.rounded(host,0xcc121416,4));
            FrameLayout.LayoutParams durationLayout=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
            durationLayout.setMargins(dp(4),0,dp(5),dp(5));coverFrame.addView(durationBadge,durationLayout);
            if(history){
                watched=new android.widget.ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
                watched.setProgressTintList(android.content.res.ColorStateList.valueOf(UiStyle.accent(host)));
                watched.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x99ffffff));
                coverFrame.addView(watched,new FrameLayout.LayoutParams(-1,dp(4),Gravity.BOTTOM));
            }else watched=null;
            addView(coverFrame,horizontal?new LinearLayout.LayoutParams(dp(thumbWidth),dp(thumbHeight)):new LinearLayout.LayoutParams(-1,-2));
            meta=new LinearLayout(host);meta.setOrientation(VERTICAL);meta.setPadding(dp(10),horizontal?0:dp(10),dp(9),horizontal?0:dp(10));
            addView(meta,horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
            title=new TextView(host);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));title.setLineSpacing(dp(2),1f);title.setTextSize(mode==VideoLayout.GRID?15:horizontal?titleSize:18);if(history)title.setTextColor(UiStyle.dark(host)?0xffe4e9ea:0xff202124);title.setMaxLines(horizontal?titleLines:mode==VideoLayout.GRID?3:2);if(mode==VideoLayout.GRID)title.setLines(3);title.setEllipsize(TextUtils.TruncateAt.END);meta.addView(title,new LinearLayout.LayoutParams(-1,-2));
            detail=new TextView(host);detail.setPadding(0,dp(4),0,0);detail.setTextSize(13);if(history)detail.setTextColor(UiStyle.dark(host)?0xffe4e9ea:0xff202124);detail.setMaxLines(2);if(mode==VideoLayout.GRID)detail.setLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);detail.setAlpha(.76f);meta.addView(detail,new LinearLayout.LayoutParams(-1,-2));
            toggle=new TextView(host);toggle.setFocusable(false);toggle.setTextSize(12);toggle.setTextColor(UiStyle.accent(host));toggle.setVisibility(GONE);toggle.setPadding(0,dp(8),dp(6),dp(8));toggle.setMinHeight(dp(40));toggle.setGravity(Gravity.CENTER_VERTICAL);meta.addView(toggle);
        }
        void applyStyle(){
            setBackground(UiStyle.ripple(host,UiStyle.surface(host),UiStyle.uiNumber(host,"cardCornerDp")));UiStyle.thumb(image);
            UiStyle.orderViews(this,"video.card",coverFrame,meta);UiStyle.orderViews(meta,"video.details",title,detail,toggle);
            float scale=UiStyle.uiNumber(host,"cardTextScalePct")/100f;
            title.setTextSize((mode==VideoLayout.GRID?15:mode==VideoLayout.LIST?titleSize:18)*scale);
            detail.setTextSize(13*scale);toggle.setTextSize(12*scale);detail.setVisibility(UiStyle.uiFlag(host,"cardMetadata")?View.VISIBLE:View.GONE);
            showBadge=UiStyle.uiFlag(host,"cardSubtitleBadge");subtitle(badgeState);
        }
        void subtitle(int state){
            badgeState=state;subtitleBadge.setVisibility(!showBadge||state<0?View.GONE:View.VISIBLE);
            subtitleBadge.setText(state==2?"CC ×":"CC");
            subtitleBadge.setTextColor(state==1?0xffbbfff0:state==2?0xffeeeeee:0xff929ca3);
            subtitleBadge.setContentDescription(state==1?"Có phụ đề tiếng Trung hoặc tiếng Việt":state==2?"Không có phụ đề khả dụng":"Chưa xác định phụ đề");
        }
    }
    private static final class AspectCover extends ImageView{
        AspectCover(android.content.Context c){super(c);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int width=MeasureSpec.getSize(widthSpec);super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,width*9/16),MeasureSpec.EXACTLY));
        }
    }
}
