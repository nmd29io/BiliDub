package io.nmd29.wvttsbridge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Portrait controls below the video: persistent pages, with presentation-only swipe previews. */
final class PlayerContentTabs extends LinearLayout {
    static final int INFO=0,COMMENTS=1,TRANSCRIPT=2,SERIES=3;
    final FrameLayout body;
    private final SwipePager pager;
    private final LinearLayout bar;private View handle;
    private final FrameLayout rail;
    private final View indicator;
    private final TextView[] labels;
    private final View[] pages;
    private final Runnable beforeSelect;
    private final IntConsumer selected;
    private int active, target=-1;
    private float offset;
    private ValueAnimator motion;

    PlayerContentTabs(Context c,View info,View comments,View transcript,View series,String seriesLabel,Runnable beforeSelect,IntConsumer selected){
        this(c,series==null?new View[]{info,comments,transcript}:new View[]{info,comments,transcript,series},
            series==null?new String[]{"Thông tin","Bình luận","Chép lời"}:new String[]{"Thông tin","Bình luận","Chép lời",seriesLabel},beforeSelect,selected);
    }
    PlayerContentTabs(Context c,View[] pages,String[] names,Runnable beforeSelect,IntConsumer selected){
        super(c);setOrientation(VERTICAL);this.beforeSelect=beforeSelect;this.selected=selected;
        this.pages=pages;
        bar=new LinearLayout(c);bar.setGravity(Gravity.CENTER_VERTICAL);addView(bar,new LayoutParams(-1,dp(36)));
        rail=new FrameLayout(c);bar.addView(rail,new LayoutParams(0,-1,1));
        LinearLayout buttons=new LinearLayout(c);rail.addView(buttons,new FrameLayout.LayoutParams(-1,-1));
        labels=new TextView[pages.length];
        for(int i=0;i<labels.length;i++){
            final int index=i;TextView label=new TextView(c);labels[i]=label;
            label.setText(names[i]);label.setTextSize(pages.length==4?13:14);label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);label.setContentDescription("Chép lời".equals(names[i])?"Bản chép lời":label.getText());label.setEllipsize(android.text.TextUtils.TruncateAt.END);label.setOnClickListener(v->{beforeSelect.run();select(index);});
            buttons.addView(label,new LayoutParams(0,-1,1));
        }
        indicator=new View(c);indicator.setBackground(UiStyle.rounded(c,UiStyle.accent(c),3));rail.addView(indicator,new FrameLayout.LayoutParams(1,dp(3),Gravity.BOTTOM|Gravity.LEFT));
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
        rail.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->underline(active));
        update();
    }
    private int dp(int n){return UiStyle.dp(getContext(),n);}
    void fullscreenHandle(Runnable dismiss,View.OnTouchListener touch){TextView grip=new TextView(getContext());grip.setText("━━━━");grip.setTextSize(13);grip.setGravity(Gravity.CENTER);grip.setContentDescription("Vuốt để ẩn panel");grip.setOnClickListener(v->dismiss.run());grip.setOnTouchListener(touch);handle=grip;addView(grip,0,new LayoutParams(-1,dp(28)));grip.setVisibility(GONE);}
    void fullscreenHandleVisible(boolean visible){if(handle!=null)handle.setVisibility(visible?VISIBLE:GONE);}
    void sheetOpen(boolean open){pager.setImportantForAccessibility(open?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    void barVisible(boolean show){int visibility=show?VISIBLE:GONE;if(bar.getVisibility()!=visibility){cancel();bar.setVisibility(visibility);}}
    private void begin(int index){target=index;offset=0;pages[target].setVisibility(VISIBLE);pages[target].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);move(0);}
    void selectPage(int index){cancel();if(index>=0&&index<pages.length)complete(index);}
    boolean handlesSwipe(int direction,float rawX,float rawY){
        int next=active+direction;
        if(next<0||next>=pages.length||!pager.isShown())return false;
        int[] at=new int[2];pager.getLocationOnScreen(at);
        return rawX>=at[0]&&rawX<at[0]+pager.getWidth()&&rawY>=at[1]&&rawY<at[1]+pager.getHeight();
    }
    void select(int index){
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
    void cancel(){if(motion!=null){motion.cancel();motion=null;}target=-1;offset=0;update();}
    private void update(){
        for(int i=0;i<pages.length;i++){
            pages[i].setTranslationX(0);pages[i].setVisibility(i==active?VISIBLE:INVISIBLE);
            pages[i].setImportantForAccessibility(i==active?IMPORTANT_FOR_ACCESSIBILITY_AUTO:IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            labels[i].setSelected(i==active);labels[i].setTextColor(i==active?UiStyle.accent(getContext()):(UiStyle.dark(getContext())?0xffe4e9ea:0xff273138));
        }
        underline(active);
    }
    private void underline(float position){
        float f=Math.max(0,Math.min(pages.length-1,position));
        float width=rail.getWidth()/(float)pages.length;indicator.setTranslationX(width*f);
        indicator.setPivotX(0);indicator.setScaleX(width);
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);if(visibility!=VISIBLE&&pager!=null)cancel();}
    @Override protected void onDetachedFromWindow(){cancel();super.onDetachedFromWindow();}
}
