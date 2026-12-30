package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.NativeMotion;
import androidx.viewpager2.widget.ViewPager2;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.tabs.TabLayoutMediator;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.animation.ValueAnimator;
import com.google.android.material.tabs.TabLayout;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Portrait controls below the video: persistent pages, with presentation-only swipe previews. */
public final class PlayerContentTabs extends LinearLayout {
    static final int INFO=0,COMMENTS=1,TRANSCRIPT=2,SERIES=3;
    public final FrameLayout body;
    private final ViewPager2 pager;
    private final TabLayout bar;
    private boolean syncing;
    private View handle;
    private View.OnTouchListener titleTouch;private boolean titleCandidate,titleOwned;private float titleX,titleY;
    void titleDrag(View.OnTouchListener touch){titleTouch=touch;}
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(titleTouch!=null){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                int[] xy=new int[2];bar.getLocationOnScreen(xy);titleX=e.getRawX();titleY=e.getRawY();
                titleOwned=false;titleCandidate=bar.isShown()&&titleX>=xy[0]&&titleX<xy[0]+bar.getWidth()&&titleY>=xy[1]&&titleY<xy[1]+bar.getHeight();
                if(titleCandidate)titleCandidate=titleTouch.onTouch(bar,e);
            }else if(titleCandidate&&action==MotionEvent.ACTION_MOVE){
                float dx=Math.abs(e.getRawX()-titleX),dy=Math.abs(e.getRawY()-titleY);
                if(!titleOwned&&dx>dp(8)&&dx>=dy)titleCandidate=false;
                if(titleCandidate&&!titleOwned&&dy>dp(8)&&dy>dx*1.5f){
                    titleOwned=true;MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                }
                if(titleOwned){titleTouch.onTouch(bar,e);return true;}
            }else if(titleCandidate&&(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN)){
                boolean owned=titleOwned;titleCandidate=titleOwned=false;titleTouch.onTouch(bar,e);if(owned)return true;
            }
        }
        return super.dispatchTouchEvent(e);
    }
    private final View[] pages;
    private final Runnable beforeSelect;
    private final IntConsumer selected;private IntConsumer reselected=i->{};
    public void onReselected(IntConsumer callback){reselected=callback;}
    private int active;

    public PlayerContentTabs(Context c,View info,View comments,View transcript,View series,String seriesLabel,Runnable beforeSelect,IntConsumer selected){
        this(c,series==null?new View[]{info,comments,transcript}:new View[]{info,comments,transcript,series},
            series==null?new String[]{"Thông tin","Bình luận","Chép lời"}:new String[]{"Thông tin","Bình luận","Chép lời",seriesLabel},beforeSelect,selected);
    }
    public PlayerContentTabs(Context c,View[] pages,String[] names,Runnable beforeSelect,IntConsumer selected){
        super(c);setOrientation(VERTICAL);this.beforeSelect=beforeSelect;this.selected=selected;
        this.pages=pages;
        bar=new TabLayout(UiStyle.material(c));UiStyle.tintWidget(bar);
        bar.setTabMode(TabLayout.MODE_FIXED);bar.setTabGravity(TabLayout.GRAVITY_FILL);
        bar.setBackgroundColor(UiStyle.bg(c));bar.setSelectedTabIndicatorColor(UiStyle.accent(c));
        bar.setTabTextColors(UiStyle.dark(c)?0xffe4e9ea:0xff273138,UiStyle.accent(c));
        addView(bar,new LayoutParams(-1,dp(UiStyle.COMPACT_TAB)));
        body=new FrameLayout(c);addView(body,new LayoutParams(-1,0,1));
        pager=new ViewPager2(c);pager.setOffscreenPageLimit(Math.max(1,pages.length-1));pager.setUserInputEnabled(pages.length>1);
        pager.setAdapter(new RecyclerView.Adapter<PageHolder>(){
            public int getItemCount(){return pages.length;}
            public PageHolder onCreateViewHolder(ViewGroup parent,int type){FrameLayout frame=new FrameLayout(parent.getContext());frame.setLayoutParams(new RecyclerView.LayoutParams(-1,-1));return new PageHolder(frame);}
            public void onBindViewHolder(PageHolder holder,int i){FrameLayout frame=(FrameLayout)holder.itemView;frame.removeAllViews();View page=pages[i];if(page.getParent() instanceof ViewGroup)((ViewGroup)page.getParent()).removeView(page);frame.addView(page,new FrameLayout.LayoutParams(-1,-1));}
            public void onViewRecycled(PageHolder holder){((FrameLayout)holder.itemView).removeAllViews();}
        });
        body.addView(pager,new FrameLayout.LayoutParams(-1,-1));
        new TabLayoutMediator(bar,pager,(tab,i)->tab.setText(names[i]).setContentDescription("Chép lời".equals(names[i])?"Bản chép lời":names[i])).attach();
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback(){
            public void onPageScrollStateChanged(int state){if(state==ViewPager2.SCROLL_STATE_IDLE)commitPage();}
            public void onPageSelected(int position){if(pager.getScrollState()==ViewPager2.SCROLL_STATE_IDLE)commitPage();}
        });
        bar.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){}
            public void onTabReselected(TabLayout.Tab tab){if(!syncing){reselected.accept(active);UiStyle.scrollTop(pages[active]);}}
            public void onTabUnselected(TabLayout.Tab tab){}
        });
    }
    private static final class PageHolder extends RecyclerView.ViewHolder {PageHolder(View view){super(view);}}
    private void commitPage(){int dest=pager.getCurrentItem();if(dest!=active){active=dest;if(!syncing)beforeSelect.run();if(active==dest)selected.accept(active);}}
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void fullscreenHandle(Runnable dismiss,View.OnTouchListener touch){TextView grip=new TextView(getContext());grip.setText("Nội dung");grip.setTextSize(15);grip.setGravity(Gravity.CENTER);grip.setContentDescription("Vuốt để ẩn panel");grip.setOnClickListener(v->dismiss.run());grip.setOnTouchListener(touch);handle=grip;addView(grip,0,new LayoutParams(-1,dp(28)));grip.setVisibility(GONE);}
    void fullscreenHandleVisible(boolean visible){if(handle!=null)handle.setVisibility(visible?VISIBLE:GONE);}
    void sheetOpen(boolean open){pager.setUserInputEnabled(!open&&pages.length>1);pager.setImportantForAccessibility(open?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    void barVisible(boolean show){int visibility=show?VISIBLE:GONE;if(bar.getVisibility()!=visibility){cancel();bar.setVisibility(visibility);}}
    public void selectPage(int index){if(index<0||index>=pages.length)return;syncing=true;try{pager.setCurrentItem(index,false);commitPage();}finally{syncing=false;}}
    public boolean handlesSwipe(int direction,float rawX,float rawY){
        int next=active+direction;if(next<0||next>=pages.length||!pager.isShown())return false;
        int[] at=new int[2];pager.getLocationOnScreen(at);
        return rawX>=at[0]&&rawX<at[0]+pager.getWidth()&&rawY>=at[1]&&rawY<at[1]+pager.getHeight();
    }
    public void select(int index){if(index>=0&&index<pages.length)pager.setCurrentItem(index,NativeMotion.enabled());}
    public void cancel(){if(pager!=null&&pager.getScrollState()!=ViewPager2.SCROLL_STATE_IDLE)pager.setCurrentItem(active,false);}
}
