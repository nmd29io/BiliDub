package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.function.IntConsumer;

/** One native recycled ListView row, optionally containing two independently actionable cards.
 * Preview and live lists share geometry; only the supplied image binding differs.
 */
abstract class VideoRows extends BaseAdapter {
    static final String EXPLORE="explore",HISTORY="history",RELATED="related";
    final Activity host;
    VideoLayout layout;
    private final int thumbWidth,thumbHeight,titleLines,titleSize;
    private final boolean history;
    private final IntConsumer click,longClick;
    VideoRows(Activity host,VideoLayout layout,int thumbWidth,int thumbHeight,int titleLines,int titleSize,boolean history,IntConsumer click,IntConsumer longClick){
        this.host=host;this.layout=layout;this.thumbWidth=thumbWidth;this.thumbHeight=thumbHeight;this.titleLines=titleLines;this.titleSize=titleSize;this.history=history;this.click=click;this.longClick=longClick;
    }
    abstract int size();
    abstract Object entry(int i);
    abstract long stableId(int i);
    abstract String title(int i);
    abstract String detail(int i);
    abstract void cover(int i,ImageView image);
    boolean hasCoverSlot(int i){return true;}
    static VideoLayout preference(Activity a,String key){return VideoLayout.parse(a.getSharedPreferences("video_layouts",0).getString(key,"LIST"));}
    static void save(Activity a,String key,VideoLayout value){a.getSharedPreferences("video_layouts",0).edit().putString(key,value.name()).apply();}
    static PlayerIconButton chooser(Activity a,String label,java.util.function.Supplier<VideoLayout> selected,java.util.function.Consumer<VideoLayout> apply){
        PlayerIconButton b=new PlayerIconButton(a,PlayerIconButton.LAYOUT,"Bố cục "+label);b.setTextColor(UiStyle.accent(a));b.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        b.setOnClickListener(v->new PlayerDialogs.Builder(a).setTitle("Bố cục "+label).setSingleChoiceItems(new String[]{"Danh sách","Thẻ lớn","Lưới 2 cột"},selected.get().ordinal(),(d,i)->{d.dismiss();apply.accept(VideoLayout.values()[i]);}).setNegativeButton("Đóng",null).show());
        return b;
    }
    int firstItem(ListView list){return layout.item(Math.max(0,list.getFirstVisiblePosition()-list.getHeaderViewsCount()));}
    void restore(ListView list,int item,int offset){list.setSelectionFromTop(list.getHeaderViewsCount()+layout.row(Math.min(Math.max(0,item),Math.max(0,size()-1))),offset);}
    void change(ListView list,VideoLayout next){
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
    int dp(int value){return UiStyle.dp(host,value);}
    @Override public View getView(int position,View old,ViewGroup parent){
        Row row=old instanceof Row&&((Row)old).mode==layout?(Row)old:new Row(layout);
        for(int c=0;c<layout.columns;c++){
            int index=layout.item(position)+c;Card card=(Card)row.getChildAt(c);
            if(index>=size()){card.setVisibility(View.INVISIBLE);card.setOnClickListener(null);card.setOnLongClickListener(null);card.image.setImageDrawable(null);card.image.setTag(null);continue;}
            card.setVisibility(View.VISIBLE);card.title.setText(title(index));card.detail.setText(detail(index));card.image.setVisibility(hasCoverSlot(index)?View.VISIBLE:View.GONE);cover(index,card.image);
            boolean individual=layout==VideoLayout.GRID&&click!=null;
            card.setOnClickListener(individual?v->{if(index<size())click.accept(index);}:null);
            card.setOnLongClickListener(individual&&longClick!=null?v->{if(index>=size())return false;longClick.accept(index);return true;}:null);
            card.setClickable(individual);card.setLongClickable(individual&&longClick!=null);card.setFocusable(false);
        }
        return row;
    }
    void updateDetail(ListView list,int logical,String text){
        int rowIndex=list.getHeaderViewsCount()+layout.row(logical)-list.getFirstVisiblePosition();
        View row=list.getChildAt(rowIndex);
        if(row instanceof Row){Card card=(Card)((Row)row).getChildAt(logical%layout.columns);card.detail.setText(text);}
    }
    private final class Row extends LinearLayout {
        final VideoLayout mode;
        Row(VideoLayout mode){
            super(host);this.mode=mode;setGravity(Gravity.TOP);setOrientation(HORIZONTAL);
            for(int i=0;i<mode.columns;i++){Card card=new Card(mode);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);if(i>0)params.leftMargin=dp(8);addView(card,params);}
        }
    }
    private final class Card extends LinearLayout {
        final ImageView image;final TextView title,detail;
        Card(VideoLayout mode){
            super(host);boolean horizontal=mode==VideoLayout.LIST;
            setOrientation(horizontal?HORIZONTAL:VERTICAL);setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.TOP);
            setPadding(0,dp(history?6:8),0,dp(history?6:8));
            image=horizontal?new ImageView(host):new AspectCover(host);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);if(!history||!horizontal)UiStyle.thumb(image);
            addView(image,horizontal?new LinearLayout.LayoutParams(dp(thumbWidth),dp(thumbHeight)):new LinearLayout.LayoutParams(-1,-2));
            LinearLayout meta=new LinearLayout(host);meta.setOrientation(VERTICAL);meta.setPadding(horizontal?dp(10):0,horizontal?0:dp(6),0,0);
            addView(meta,horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
            title=new TextView(host);title.setTextSize(mode==VideoLayout.GRID?14:titleSize);if(history)title.setTextColor(UiStyle.dark(host)?0xffe4e9ea:0xff202124);title.setMaxLines(horizontal?titleLines:2);if(mode==VideoLayout.GRID)title.setLines(2);title.setEllipsize(TextUtils.TruncateAt.END);meta.addView(title,new LinearLayout.LayoutParams(-1,-2));
            detail=new TextView(host);detail.setTextSize(12);if(history)detail.setTextColor(UiStyle.dark(host)?0xffe4e9ea:0xff202124);detail.setMaxLines(mode==VideoLayout.GRID?1:2);if(mode==VideoLayout.GRID)detail.setLines(1);detail.setEllipsize(TextUtils.TruncateAt.END);if(!history)detail.setAlpha(.75f);meta.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private static final class AspectCover extends ImageView{
        AspectCover(android.content.Context c){super(c);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int width=MeasureSpec.getSize(widthSpec);super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,width*9/16),MeasureSpec.EXACTLY));
        }
    }
}
