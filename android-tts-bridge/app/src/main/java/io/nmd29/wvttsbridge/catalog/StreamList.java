package io.nmd29.wvttsbridge.catalog;

import android.content.Context;
import android.database.DataSetObserver;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import java.util.function.IntConsumer;

/** Share row binding with read-only previews without duplicating fetches or cache state. */
public final class StreamList extends RecyclerView {
    private final LinearLayoutManager layout;
    private final BaseAdapter source;
    private final View header,footer;
    private final Rows rows=new Rows();
    private final Runnable refresh=rows::notifyDataSetChanged;
    public StreamList(Context c,BaseAdapter adapter,View more,IntConsumer click){
        this(c,adapter,null,more,click);
    }
    public StreamList(Context c,BaseAdapter adapter,View header,View more,IntConsumer click){
        super(c);
        source=adapter;this.header=header;footer=more;
        layout=new LinearLayoutManager(c);setLayoutManager(layout);
        setItemAnimator(null);setAdapter(rows);
        source.registerDataSetObserver(new DataSetObserver(){
            @Override public void onChanged(){
                removeCallbacks(refresh);
                if(isComputingLayout())post(refresh);else refresh.run();
            }
        });
        rows.click=click;
    }
    private int offset(){return header==null?0:1;}
    public int first(){return Math.max(0,layout.findFirstVisibleItemPosition()-offset());}
    public int last(){return layout.findLastVisibleItemPosition()-offset();}
    public View row(int position){
        View v=layout.findViewByPosition(position+offset());
        return v instanceof FrameLayout?((FrameLayout)v).getChildAt(0):null;
    }
    public void restore(int position,int top){layout.scrollToPositionWithOffset(position+offset(),top);}
    private static final class Holder extends ViewHolder {
        final FrameLayout box;
        Holder(FrameLayout v){super(v);box=v;}
    }
    private final class Rows extends RecyclerView.Adapter<Holder>{
        IntConsumer click;
        @Override public int getItemCount(){return offset()+source.getCount()+(footer==null?0:1);}
        @Override public int getItemViewType(int pos){return pos<offset()?101:pos-offset()==source.getCount()?100:source.getItemViewType(pos-offset());}
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            FrameLayout box=new FrameLayout(getContext());
            box.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            Holder holder=new Holder(box);
            if(type<100){
                box.setOnClickListener(v->{
                    int i=holder.getBindingAdapterPosition()-offset();if(i<0||i>=source.getCount())return;
                    if(click!=null)click.accept(i);else if(source instanceof VideoRows)((VideoRows)source).activate(i,false);
                });
                if(source instanceof VideoRows)box.setOnLongClickListener(v->((VideoRows)source).activate(holder.getBindingAdapterPosition()-offset(),true));
                if(click==null&&!(source instanceof VideoRows))box.setClickable(false);
            }
            return holder;
        }
        @Override public void onBindViewHolder(Holder h,int i){
            View old=h.box.getChildAt(0);
            View next=i<offset()?header:i-offset()==source.getCount()?footer:source.getView(i-offset(),old,h.box);
            if(next!=old){
                h.box.removeAllViews();
                if(next.getParent() instanceof ViewGroup)((ViewGroup)next.getParent()).removeView(next);
                h.box.addView(next,new FrameLayout.LayoutParams(-1,-2));
            }
        }
    }
}
