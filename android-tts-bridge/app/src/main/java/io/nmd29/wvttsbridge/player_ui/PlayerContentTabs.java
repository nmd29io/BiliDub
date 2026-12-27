package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.shell.NativeMotion;
import io.nmd29.wvttsbridge.shell.SwipePager;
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
    private final SwipePager pager;
    private final TabLayout bar;
    private boolean syncing;
    private View handle;
    private final View[] pages;
    private final String[] names;
    private final String surface;
    private int[] order;
    private boolean swipeEnabled=true;
    private final Runnable beforeSelect;
    private final IntConsumer selected;
    private int active, target=-1;
    private float offset;
    private ValueAnimator motion;

    public PlayerContentTabs(Context c,View info,View comments,View transcript,View series,String seriesLabel,Runnable beforeSelect,IntConsumer selected){
        this(c,series==null?new View[]{info,comments,transcript}:new View[]{info,comments,transcript,series},
            series==null?new String[]{"Thông tin","Bình luận","Chép lời"}:new String[]{"Thông tin","Bình luận","Chép lời",seriesLabel},"player.tabs",beforeSelect,selected);
    }
    public PlayerContentTabs(Context c,View[] pages,String[] names,String surface,Runnable beforeSelect,IntConsumer selected){
        super(c);setOrientation(VERTICAL);this.beforeSelect=beforeSelect;this.selected=selected;
        this.pages=pages;this.names=names.clone();this.surface=surface;
        order=new int[pages.length];for(int i=0;i<order.length;i++)order[i]=i;
        bar=new TabLayout(UiStyle.material(c));
        bar.setTabMode(TabLayout.MODE_FIXED);bar.setTabGravity(TabLayout.GRAVITY_FILL);
        bar.setBackgroundColor(UiStyle.bg(c));bar.setSelectedTabIndicatorColor(UiStyle.accent(c));
        bar.setTabTextColors(UiStyle.dark(c)?0xffe4e9ea:0xff273138,UiStyle.accent(c));
        addView(bar,new LayoutParams(-1,dp(48)));

        body=new FrameLayout(c);addView(body,new LayoutParams(-1,0,1));
        pager=new SwipePager(c,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){int next=adjacent(direction);if(!swipeEnabled||next<0)return false;begin(next);return true;}
            public boolean busy(){return motion!=null;}
            public void drag(float dx){move(dx);}
            public void release(float speed,boolean cancelled){finish(!cancelled&&SwipePager.commit(pager,offset,speed));}
        });
        body.addView(pager,new FrameLayout.LayoutParams(-1,-1));
        for(View page:pages)pager.addView(page,new FrameLayout.LayoutParams(-1,-1));
        pager.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)cancel();});
        bar.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){if(!syncing){beforeSelect.run();select(order[tab.getPosition()]);}}
            public void onTabReselected(TabLayout.Tab tab){if(!syncing){beforeSelect.run();select(order[tab.getPosition()]);}}
            public void onTabUnselected(TabLayout.Tab tab){}
        });
        applyUiLayout();
    }
    /** Visible order changes without changing stable logical page IDs or invoking selected callbacks. */
    public void applyUiLayout(){
        cancel();java.util.List<String> ids=UiStyle.defaultOrder(surface),desired=UiStyle.uiOrder(getContext(),surface);
        int[] next=new int[pages.length];int count=0;
        for(String id:desired){int logical=ids.indexOf(id);if(logical>=0&&logical<pages.length)next[count++]=logical;}
        if(count!=pages.length)throw new IllegalStateException("Missing native tab: "+surface);
        syncing=true;
        try{
            order=next;bar.removeAllTabs();
            for(int logical:order){String name=names[logical];bar.addTab(bar.newTab().setText(name).setContentDescription("Chép lời".equals(name)?"Bản chép lời":name),false);}
            android.view.ViewGroup.LayoutParams p=bar.getLayoutParams();p.height=dp(UiStyle.uiNumber(getContext(),"tabHeightDp"));bar.setLayoutParams(p);
            swipeEnabled=UiStyle.uiFlag(getContext(),"tabSwipe");
        }finally{syncing=false;}
        update();
    }
    private int positionOf(int logical){for(int i=0;i<order.length;i++)if(order[i]==logical)return i;return 0;}
    private int adjacent(int direction){int pos=positionOf(active)+direction;return pos<0||pos>=order.length?-1:order[pos];}
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void fullscreenHandle(Runnable dismiss,View.OnTouchListener touch){TextView grip=new TextView(getContext());grip.setText("━━━━");grip.setTextSize(13);grip.setGravity(Gravity.CENTER);grip.setContentDescription("Vuốt để ẩn panel");grip.setOnClickListener(v->dismiss.run());grip.setOnTouchListener(touch);handle=grip;addView(grip,0,new LayoutParams(-1,dp(28)));grip.setVisibility(GONE);}
    void fullscreenHandleVisible(boolean visible){if(handle!=null)handle.setVisibility(visible?VISIBLE:GONE);}
    void sheetOpen(boolean open){pager.setImportantForAccessibility(open?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    void barVisible(boolean show){int visibility=show?VISIBLE:GONE;if(bar.getVisibility()!=visibility){cancel();bar.setVisibility(visibility);}}
    private void begin(int index){target=index;offset=0;pages[target].setVisibility(VISIBLE);pages[target].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);move(0);}
    public void selectPage(int index){cancel();if(index>=0&&index<pages.length)complete(index);}
    public boolean handlesSwipe(int direction,float rawX,float rawY){
        int next=adjacent(direction);
        if(!swipeEnabled||next<0||!pager.isShown())return false;
        int[] at=new int[2];pager.getLocationOnScreen(at);
        return rawX>=at[0]&&rawX<at[0]+pager.getWidth()&&rawY>=at[1]&&rawY<at[1]+pager.getHeight();
    }
    public void select(int index){
        cancel();if(index==active)return;
        begin(index);finish(true);
    }
    private void move(float dx){
        if(target<0)return;
        int w=pager.getWidth(),direction=positionOf(target)>positionOf(active)?1:-1;
        offset=direction>0?Math.max(-w,Math.min(0,dx)):Math.min(w,Math.max(0,dx));
        pages[active].setTranslationX(offset);pages[target].setTranslationX(offset+direction*w);
        float fraction=w==0?0:Math.abs(offset)/w;underline(positionOf(active)+(positionOf(target)-positionOf(active))*fraction);
    }
    private void finish(boolean commit){
        if(target<0)return;
        int dest=commit?target:active;float end=commit?(positionOf(target)>positionOf(active)?-1:1)*pager.getWidth():0;
        if(!NativeMotion.enabled()||pager.getWidth()==0){complete(dest);return;}
        motion=SwipePager.settle(offset,end,this::move,()->{motion=null;complete(dest);});motion.start();
    }
    private void complete(int dest){boolean changed=active!=dest;active=dest;target=-1;offset=0;update();if(changed)selected.accept(active);}
    public void cancel(){if(motion!=null){motion.cancel();motion=null;}target=-1;offset=0;update();}
    private void update(){
        for(int i=0;i<pages.length;i++){
            pages[i].setTranslationX(0);pages[i].setVisibility(i==active?VISIBLE:INVISIBLE);
            pages[i].setImportantForAccessibility(i==active?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        syncing=true;
        try{
            if(bar.getTabCount()>0){int pos=positionOf(active);if(bar.getSelectedTabPosition()!=pos)bar.selectTab(bar.getTabAt(pos),false);underline(pos);}
        }finally{syncing=false;}
    }
    private void underline(float position){
        float f=Math.max(0,Math.min(pages.length-1,position));
        bar.setScrollPosition((int)f,f-(int)f,true);
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);if(visibility!=VISIBLE&&pager!=null)cancel();}
    @Override protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
}
