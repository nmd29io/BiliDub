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
        boolean show=translated!=null&&!original.equals(translated);
        link.setVisibility(show||eligible?View.VISIBLE:View.GONE);
        if(link instanceof PlayerIconButton){PlayerIconButton icon=(PlayerIconButton)link;icon.busy(loading);icon.crossed(!loading&&(!show||originals.contains(key)));icon.setTextColor(loading||show&&!originals.contains(key)?UiStyle.accent(link.getContext()):UiStyle.inactive(link.getContext()));}
        else{link.setText(loading?"":show?(originals.contains(key)?"Dịch":"Gốc"):"Dịch");UiStyle.busy(link,loading,"Đang dịch tiêu đề");}
        if(!loading)link.setContentDescription(show?(originals.contains(key)?"Xem bản dịch":"Xem bản gốc"):"Dịch tiêu đề này");
        link.setEnabled(!loading);link.setOnClickListener(v->{if(show){if(!originals.add(key))originals.remove(key);notifyDataSetChanged();}else if(request!=null){originals.remove(key);request.run();}});
    }
    final String shownTitle(VideoListItem item,String translation){
        return shownTitle(item.key(),item.title(),translation);
    }
    protected final String shownTitle(String key,String original,String translation){return translation==null||originals.contains(key)?original:translation;}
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
        IntConsumer action=longPress?longClick:click;if(action==null)return false;
        action.accept(layout.item(row));return true;
    }
    public int dp(int value){return UiStyle.dp(host,value);}
    @Override public View getView(int position,View old,ViewGroup parent){
        Row row=old instanceof Row&&((Row)old).mode==layout?(Row)old:new Row(layout);
        for(int c=0;c<layout.columns;c++){
            int index=layout.item(position)+c;Card card=(Card)row.getChildAt(c);
            if(index>=size()){card.subtitleBadge.clear();card.setVisibility(View.INVISIBLE);card.setOnClickListener(null);card.setOnLongClickListener(null);card.image.setImageDrawable(null);card.image.setTag(null);continue;}
            bindCard(card,index);
            boolean individual=layout==VideoLayout.GRID&&click!=null;
            card.setOnClickListener(individual?v->{if(index<size())click.accept(index);}:null);
            card.setOnLongClickListener(individual&&longClick!=null?v->{if(index>=size())return false;longClick.accept(index);return true;}:null);
            card.setClickable(individual);card.setLongClickable(individual&&longClick!=null);card.setFocusable(false);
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
            card.setBackgroundColor(selected(index)?UiStyle.surface(host):android.graphics.Color.TRANSPARENT);
            bindTiming(card,index,detail(index));card.coverFrame.setVisibility(hasCoverSlot(index)?View.VISIBLE:View.GONE);cover(index,card.image);card.syncPortraitInfo();card.subtitle(subtitleState(index),data);
    }
    // A horizontally scrolling shelf uses exactly the grid card, without a second renderer.
    View compactCard(View old,int index){
        Card card=old instanceof Card?(Card)old:new Card(VideoLayout.GRID);
        bindCard(card,index);card.setClickable(true);
        card.setOnClickListener(v->{if(click!=null&&index<size())click.accept(index);});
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
            else if(data instanceof XTimeline.Row)metadata=metadata.replace(" · "+duration+" · "," · ");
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
        final ImageView image;final FrameLayout coverFrame;final com.google.android.material.progressindicator.LinearProgressIndicator watched;final TextView title,detail,toggle;final SubtitleBadge subtitleBadge;final ThumbnailStatus status;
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
            LinearLayout metaLine=new LinearLayout(host);metaLine.setGravity(Gravity.CENTER_VERTICAL);meta.addView(metaLine,new LinearLayout.LayoutParams(-1,-2));
            detail=UiStyle.textView(host);detail.setTextSize(12);detail.setTextColor(UiStyle.secondary(host));detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);metaLine.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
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
                    bounds.bottomMargin=dp(36); // keep the existing bottom badge/duration strip clear
                    meta.setPadding(dp(8),dp(18),dp(4),dp(4));
                    meta.setBackground(new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x99000000,0xe9000000,0xf2000000}));
                    coverFrame.addView(meta,bounds);
                }else{
                    meta.setPadding(dp(8),horizontal?0:dp(6),dp(4),0);meta.setBackground(null);
                    addView(meta,horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
                    UiStyle.tintText(title,UiStyle.text(host));UiStyle.tintText(detail,UiStyle.secondary(host));
                }
            }
            applyPortraitTextColors();
        }
        private void applyPortraitTextColors(){
            if(portraitInfo){UiStyle.tintText(title,0xfffafafa);UiStyle.tintText(detail,0xffe5e5e5);}
            if(viewCountIcon!=null&&viewCountTint!=detail.getCurrentTextColor()){
                viewCountTint=detail.getCurrentTextColor();viewCountIcon.setTint(viewCountTint);detail.invalidate();
            }
        }
        void bindMetadata(Object data,String metadata){
            // Keep the domain label and accessibility wording intact; replace only its leading visual label.
            long views=data instanceof BiliFeed.Item?((BiliFeed.Item)data).views:
                data instanceof WatchEntry?((WatchEntry)data).views:data instanceof SeriesInfo.Episode?((SeriesInfo.Episode)data).views:-1;
            String count=views>=0?BiliFeed.compactViews(views):"";
            String prefix=count+" lượt xem";
            viewCountIcon=null;
            if(!count.isEmpty()&&(metadata.equals(prefix)||metadata.startsWith(prefix+" · "))){
                android.graphics.drawable.Drawable icon=UiStyle.iconDrawable(host,"play",R.drawable.glyph_play);
                if(icon!=null){
                    viewCountIcon=icon.mutate();viewCountTint=detail.getCurrentTextColor();viewCountIcon.setTint(viewCountTint);
                    int size=dp(12);viewCountIcon.setBounds(0,0,size,size);
                    android.text.SpannableString label=new android.text.SpannableString("\ufffc "+count+metadata.substring(prefix.length()));
                    label.setSpan(new android.text.style.ImageSpan(viewCountIcon,android.text.style.ImageSpan.ALIGN_BASELINE),0,1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
