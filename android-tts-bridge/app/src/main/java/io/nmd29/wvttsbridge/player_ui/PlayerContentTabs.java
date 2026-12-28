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
    private int active, target=-1;
    private float offset;
    private ValueAnimator motion;

    public PlayerContentTabs(Context c,View info,View comments,View transcript,View series,String seriesLabel,Runnable beforeSelect,IntConsumer selected){
        this(c,series==null?new View[]{info,comments,transcript}:new View[]{info,comments,transcript,series},
            series==null?new String[]{"Thông tin","Bình luận","Chép lời"}:new String[]{"Thông tin","Bình luận","Chép lời",seriesLabel},beforeSelect,selected);
    }
    public PlayerContentTabs(Context c,View[] pages,String[] names,Runnable beforeSelect,IntConsumer selected){
        super(c);setOrientation(VERTICAL);this.beforeSelect=beforeSelect;this.selected=selected;
        this.pages=pages;
        bar=new TabLayout(UiStyle.material(c));
        bar.setTabMode(TabLayout.MODE_FIXED);bar.setTabGravity(TabLayout.GRAVITY_FILL);
        bar.setBackgroundColor(UiStyle.bg(c));bar.setSelectedTabIndicatorColor(UiStyle.accent(c));
        bar.setTabTextColors(UiStyle.dark(c)?0xffe4e9ea:0xff273138,UiStyle.accent(c));
        addView(bar,new LayoutParams(-1,dp(UiStyle.COMPACT_TAB)));
        for(String name:names){
            bar.addTab(bar.newTab().setText(name).setContentDescription("Chép lời".equals(name)?"Bản chép lời":name));
        }
        body=new FrameLayout(c);addView(body,new LayoutParams(-1,0,1));
        pager=new SwipePager(c,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){int next=active+direction;if(next<0||next>=pages.length)return false;begin(next);return true;}
            public boolean busy(){return motion!=null;}
            public void drag(float dx){move(dx);}
            public void release(float speed,boolean cancelled){finish(!cancelled&&SwipePager.commit(pager,offset,speed));}
        });
        body.addView(pager,new FrameLayout.LayoutParams(-1,-1));
        for(View page:pages)pager.addView(page,new FrameLayout.LayoutParams(-1,-1));
        pager.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)cancel();});
        bar.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){if(!syncing){beforeSelect.run();select(tab.getPosition());}}
            public void onTabReselected(TabLayout.Tab tab){if(!syncing){cancel();reselected.accept(active);UiStyle.scrollTop(pages[active]);}}
            public void onTabUnselected(TabLayout.Tab tab){}
        });
        update();
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void fullscreenHandle(Runnable dismiss,View.OnTouchListener touch){TextView grip=new TextView(getContext());grip.setText("Nội dung");grip.setTextSize(15);grip.setGravity(Gravity.CENTER);grip.setContentDescription("Vuốt để ẩn panel");grip.setOnClickListener(v->dismiss.run());grip.setOnTouchListener(touch);handle=grip;addView(grip,0,new LayoutParams(-1,dp(28)));grip.setVisibility(GONE);}
    void fullscreenHandleVisible(boolean visible){if(handle!=null)handle.setVisibility(visible?VISIBLE:GONE);}
    void sheetOpen(boolean open){pager.setImportantForAccessibility(open?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    void barVisible(boolean show){int visibility=show?VISIBLE:GONE;if(bar.getVisibility()!=visibility){cancel();bar.setVisibility(visibility);}}
    private void begin(int index){target=index;offset=0;pages[target].setVisibility(VISIBLE);pages[target].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);move(0);}
    public void selectPage(int index){cancel();if(index>=0&&index<pages.length)complete(index);}
    public boolean handlesSwipe(int direction,float rawX,float rawY){
        int next=active+direction;
        if(next<0||next>=pages.length||!pager.isShown())return false;
        int[] at=new int[2];pager.getLocationOnScreen(at);
        return rawX>=at[0]&&rawX<at[0]+pager.getWidth()&&rawY>=at[1]&&rawY<at[1]+pager.getHeight();
    }
    public void select(int index){
        cancel();if(index==active)return;
        begin(index);finish(true);
    }
    private void move(float dx){
        if(target<0)return;
        int w=pager.getWidth(),direction=target>active?1:-1;
        offset=direction>0?Math.max(-w,Math.min(0,dx)):Math.min(w,Math.max(0,dx));
        pages[active].setTranslationX(offset);pages[target].setTranslationX(offset+direction*w);
        float fraction=w==0?0:Math.abs(offset)/w;underline(active+(target-active)*fraction);
    }
    private void finish(boolean commit){
        if(target<0)return;
        int dest=commit?target:active;float end=commit?(target>active?-1:1)*pager.getWidth():0;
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
            if(bar.getSelectedTabPosition()!=active)bar.selectTab(bar.getTabAt(active),false);
            underline(active);
        }finally{syncing=false;}
    }
    private void underline(float position){
        float f=Math.max(0,Math.min(pages.length-1,position));
        bar.setScrollPosition((int)f,f-(int)f,true);
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);if(visibility!=VISIBLE&&pager!=null)cancel();}
    @Override protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
}
