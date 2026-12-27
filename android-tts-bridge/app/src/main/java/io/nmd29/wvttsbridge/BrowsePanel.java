package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.Consumer;

/** The same four native pages are used by the launcher and by the mini-player. */
final class BrowsePanel {
    static final int EXPLORE=0,FOLLOWING=1,HISTORY=2,SETTINGS=3;
    final LinearLayout view;
    private final SwipePager content;
    private final CollapsingHeaderLayout scrollingHeader;
    private final Activity a;
    private final HomePanel settings;
    private final Consumer<VideoOpenRequest> open;
    private final TextView title; private final LinearLayout header; private final Button searchIcon;
    private final Button[] nav=new Button[4];
    private final View highlight; private final FrameLayout navFrame;
    private android.animation.ObjectAnimator highlightMotion;
    private View outgoingPage,dragPreview;
    private int dragTarget=-1;private float dragOffset;private android.animation.ValueAnimator dragMotion;
    int navHeight(){return navFrame.getHeight()>0?navFrame.getHeight()+dp(1):dp(65);}
    private final String[] labels={"Khám phá","Theo dõi","Thư viện","Cá nhân"};
    private int page=EXPLORE;
    private int bottomInset;
    void inset(int px){bottomInset=px;if(following!=null)following.inset(px+dp(56));if(feed!=null)feed.inset(px+dp(56));if(xFeed!=null)xFeed.inset(px+dp(56));if(webFeed!=null)webFeed.inset(px+dp(56));if(history!=null)history.inset(px+dp(56));if(xHistory!=null)xHistory.inset(px+dp(56));settings.body.setPadding(dp(16),dp(18),dp(16),dp(18)+px+dp(56));}
    private boolean active;
    private FeedPanel feed,following;
    private XProfilePanel xFeed;private boolean xPlatform;
    private WebSourcePanel webFeed;private boolean webPlatform;
    private LibraryPanel history,xHistory;
    private LibraryPanel library(){return xPlatform?xHistory:history;}
    BrowsePanel(Activity a,HomePanel settings,Consumer<VideoOpenRequest> open){
        this.a=a;this.settings=settings;this.open=open;
        xPlatform=TtsChoices.prefs(a).getBoolean("browseX",false);webPlatform=TtsChoices.prefs(a).getBoolean("browseWeb",false);android.content.SharedPreferences prefs=TtsChoices.prefs(a);
        int old=prefs.getInt("browsePage",0);
        page=Math.max(EXPLORE,Math.min(SETTINGS,prefs.getInt("browsePageV2",old==2?SETTINGS:old==1?HISTORY:EXPLORE)));
        if(!prefs.contains("browsePageV2")){
            if(page==EXPLORE&&!xPlatform&&!webPlatform&&"FOLLOWING".equals(a.getSharedPreferences("feed_nav",0).getString(FeedCache.scope(a)+"-mode","")))page=FOLLOWING;
            prefs.edit().putInt("browsePageV2",page).apply();
        }
        view=new LinearLayout(a);view.setOrientation(1);
        view.setBackgroundColor(UiStyle.bg(a));
        header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),dp(4),dp(8),dp(4));
        title=new TextView(a);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTextSize(20);title.setTypeface(null,Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));title.setGravity(Gravity.CENTER_VERTICAL);title.setOnClickListener(v->{if(page==EXPLORE||page==HISTORY)choosePlatform();});
        searchIcon=icon(PlayerIconButton.SEARCH,"Tìm kiếm",()->{if(page!=EXPLORE)select(EXPLORE);if(webPlatform){if(webFeed!=null)webFeed.choose();}else if(xPlatform){if(xFeed!=null)xFeed.focus();}else if(feed!=null)feed.openSearch();});searchIcon.setBackground(UiStyle.ripple(a,UiStyle.surface(a),24));header.addView(searchIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));Button link=icon(PlayerIconButton.LINK,"Mở link",this::linkDialog);header.addView(link,new LinearLayout.LayoutParams(dp(48),dp(48)));
        content=new SwipePager(a,new SwipePager.Host(){
            public boolean canStart(int direction,float x,float y){
                int target=page+direction;return active&&target>=EXPLORE&&target<=SETTINGS
                    &&!(page==EXPLORE&&!webPlatform&&xPlatform&&xFeed!=null&&xFeed.handlesSwipe(direction,x,y))
                    &&!(page==EXPLORE&&!webPlatform&&!xPlatform&&feed!=null&&feed.handlesSwipe(direction,x,y))&&!(page==HISTORY&&library()!=null&&library().handlesSwipe(direction,x,y));
            }
            public boolean busy(){return outgoingPage!=null||dragMotion!=null;}
            public void drag(float dx){dragPage(dx);}
            public void release(float speed,boolean cancelled){releasePage(speed,cancelled);}
        });scrollingHeader=new CollapsingHeaderLayout(a,header,content,dp(56));view.addView(scrollingHeader,new LinearLayout.LayoutParams(-1,0,1));
        View line=new View(a);line.setBackgroundColor(0x22777777);view.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        navFrame=new FrameLayout(a);navFrame.setBackgroundColor(UiStyle.bg(a));highlight=new View(a);highlight.setBackground(UiStyle.rounded(a,UiStyle.surface(a),26));
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(0,dp(32),Gravity.TOP|Gravity.LEFT);hp.topMargin=dp(4);navFrame.addView(highlight,hp);
        LinearLayout bar=new LinearLayout(a);bar.setPadding(dp(8),dp(4),dp(8),dp(4));
        for(int i=0;i<nav.length;i++){final int target=i;Button b=button(labels[i],()->select(target));b.setTextSize(12);b.setGravity(Gravity.CENTER);b.setPadding(0,dp(4),0,dp(4));b.setCompoundDrawablePadding(dp(2));b.setSingleLine(true);nav[i]=b;bar.addView(b,new LinearLayout.LayoutParams(0,dp(56),1));}
        navFrame.addView(bar,new FrameLayout.LayoutParams(-1,-2));view.addView(navFrame,new LinearLayout.LayoutParams(-1,dp(64)));bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)moveHighlight(false);});style();
    }
    private Button icon(int glyph,String label,Runnable action){Button b=new PlayerIconButton(a,glyph,label);b.setBackground(UiStyle.ripple(a,Color.TRANSPARENT,12));b.setOnClickListener(v->action.run());return b;}
    private int theme(int attr,int fallback){android.util.TypedValue t=new android.util.TypedValue();return a.getTheme().resolveAttribute(attr,t,true)?t.data:fallback;}
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private Button button(String text,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(text);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);b.setOnClickListener(v->action.run());return b;}
    private void style(){
        searchIcon.setVisibility(page==EXPLORE&&!webPlatform?View.VISIBLE:View.GONE);
        title.setText(page==EXPLORE?(webPlatform?"BiliDub · Web ▾":xPlatform?"BiliDub · X ▾":"BiliDub · Bilibili ▾"):page==HISTORY?(xPlatform?"Thư viện · X ▾":"Thư viện · Bilibili ▾"):page==FOLLOWING?"Theo dõi · Bilibili":labels[page]);
        title.setClickable(page==EXPLORE||page==HISTORY);title.setContentDescription(title.isClickable()?"Chọn nền tảng · "+(page==EXPLORE&&webPlatform?"Web":xPlatform?"X":"Bilibili"):labels[page]);
        for(int i=0;i<nav.length;i++){
            Button b=nav[i];NativeTabs.style(b,i==page);b.setBackground(UiStyle.ripple(a,Color.TRANSPARENT,12));
            b.setCompoundDrawablesWithIntrinsicBounds(null,new BottomTabIcon(a,i,b.getCurrentTextColor()),null,null);
        }
    }
    private void moveHighlight(boolean animate){
        Button target=nav[page];if(target.getWidth()==0)return;
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)highlight.getLayoutParams();if(p.width!=target.getWidth()){p.width=target.getWidth();highlight.setLayoutParams(p);}
        if(highlightMotion!=null)highlightMotion.cancel();
        if(animate&&NativeMotion.enabled()){highlightMotion=android.animation.ObjectAnimator.ofFloat(highlight,View.TRANSLATION_X,target.getLeft());highlightMotion.setDuration(180);highlightMotion.setInterpolator(new android.view.animation.DecelerateInterpolator());highlightMotion.start();}else highlight.setTranslationX(target.getLeft());
    }
    void select(int target){
        if(target<EXPLORE||target>SETTINGS)return;
        cancelPageSwipe();if(target==page)return;
        finishSlide();int direction=Integer.signum(target-page);View previous=content.getChildAt(0);
        if(following!=null)following.suspend();if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);
        page=target;rememberNavigation();style();moveHighlight(true);
        if(!active){content.removeAllViews();return;}
        boolean slide=previous!=null&&content.getWidth()>0&&NativeMotion.enabled()&&view.isShown();
        if(slide)outgoingPage=previous;else content.removeAllViews();
        attach();View next=content.getChildAt(content.getChildCount()-1);
        if(slide&&next!=null&&next!=previous){
            int width=content.getWidth();next.setTranslationX(width*direction);
            previous.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            android.view.animation.Interpolator ease=new android.view.animation.DecelerateInterpolator();
            previous.animate().translationX(-width*direction).setInterpolator(ease).setDuration(220).start();
            next.animate().translationX(0).setInterpolator(ease).setDuration(220).withEndAction(this::finishSlide).start();
        }else finishSlide();
    }
    private void finishSlide(){
        View old=outgoingPage;outgoingPage=null;
        if(old!=null){NativeMotion.reset(old);old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);content.removeView(old);}
        View current=content.getChildAt(0);if(current!=null)NativeMotion.reset(current);
    }
    private View pagePreview(int target){
        if(target==EXPLORE&&!webPlatform&&xPlatform&&xFeed!=null)xFeed.prepareScope();
        if(target==HISTORY&&library()!=null)library().prepareScope();
        View cached=target==FOLLOWING?(following!=null&&following.validScope()?following.view:null):target==EXPLORE?(webPlatform?(webFeed==null?null:webFeed.view):xPlatform?(xFeed==null?null:xFeed.view):(feed!=null&&feed.validScope()?feed.view:null)):target==HISTORY?(library()==null?null:library().view):settings.view;
        if(cached!=null&&cached.getParent()==null)return cached;
        TextView placeholder=new TextView(a);placeholder.setText(labels[target]);placeholder.setGravity(Gravity.CENTER);placeholder.setBackgroundColor(UiStyle.bg(a));return placeholder;
    }
    private void dragPage(float dx){
        int direction=PageSwipePolicy.direction(dx),target=page+direction;
        if(direction==0||target<EXPLORE||target>SETTINGS){clearDragPreview();dragOffset=0;View current=content.getChildAt(0);if(current!=null)current.setTranslationX(0);highlight.setTranslationX(nav[page].getLeft());return;}
        if(dragTarget!=target){
            clearDragPreview();dragTarget=target;dragPreview=pagePreview(target);
            dragPreview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            content.addView(dragPreview,new FrameLayout.LayoutParams(-1,-1));
        }
        dragOffset=dx;positionDrag(dx,direction);
    }
    private void positionDrag(float dx,int direction){
        View current=content.getChildAt(0);if(current!=null)current.setTranslationX(dx);
        if(dragPreview!=null)dragPreview.setTranslationX(dx+direction*content.getWidth());
        if(dragTarget>=0&&content.getWidth()>0){float progress=Math.min(1,Math.abs(dx)/content.getWidth());highlight.setTranslationX(nav[page].getLeft()+(nav[dragTarget].getLeft()-nav[page].getLeft())*progress);}
    }
    private void releasePage(float speed,boolean cancelled){
        final int target=dragTarget;final float from=dragOffset;final int direction=PageSwipePolicy.direction(from);
        boolean commit=!cancelled&&target>=0&&SwipePager.commit(content,from,speed);
        if(target<0||!NativeMotion.enabled()){finishPageSwipe(commit?target:-1);return;}
        dragMotion=SwipePager.settle(from,commit?Math.signum(from)*content.getWidth():0,dx->positionDrag(dx,direction),()->{dragMotion=null;finishPageSwipe(commit?target:-1);});dragMotion.start();
    }
    private void clearDragPreview(){
        if(dragPreview!=null){NativeMotion.reset(dragPreview);dragPreview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);content.removeView(dragPreview);}
        dragPreview=null;dragTarget=-1;
    }
    private void finishPageSwipe(int target){
        clearDragPreview();dragOffset=0;View current=content.getChildAt(0);if(current!=null)NativeMotion.reset(current);
        if(target>=0&&target!=page){
            if(following!=null)following.suspend();if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);
            page=target;rememberNavigation();style();content.removeAllViews();if(active)attach();
        }
        moveHighlight(false);
    }
    private void cancelPageSwipe(){if(dragMotion!=null){dragMotion.cancel();dragMotion=null;}if(dragPreview!=null||dragOffset!=0)finishPageSwipe(-1);}
    boolean back(){if(page==SETTINGS&&settings.back())return true;if(page==HISTORY&&library()!=null&&library().back())return true;if(page==EXPLORE)return !webPlatform&&(xPlatform?xFeed!=null&&xFeed.back():feed!=null&&feed.back());select(EXPLORE);return true;}
    void active(boolean visible){
        if(active==visible)return;active=visible;
        if(visible){attach();}
        else {cancelPageSwipe();finishSlide();if(following!=null)following.suspend();if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);}
    }
    private void attach(){
        scrollingHeader.allow(page!=SETTINGS);settings.body.setPadding(dp(16),dp(18),dp(16),dp(18)+bottomInset+dp(56));
        if(page==FOLLOWING){
            if(following!=null&&!following.validScope()){content.removeView(following.view);following.close();following=null;}
            if(following==null)following=FeedPanel.following(a,raw->open.accept(VideoOpenRequest.open(raw)));
            else following.resume();
            following.inset(bottomInset+dp(56));
            if(following.view.getParent()!=content){
                if(outgoingPage==null)content.removeAllViews();
                content.addView(following.view,new FrameLayout.LayoutParams(-1,-1));
            }
            return;
        }
        if(page==EXPLORE){
            if(webPlatform){
                if(webFeed==null)webFeed=new WebSourcePanel(a,open);
                webFeed.active(true);webFeed.inset(bottomInset+dp(56));
                if(webFeed.view.getParent()!=content){if(outgoingPage==null)content.removeAllViews();content.addView(webFeed.view,new FrameLayout.LayoutParams(-1,-1));}
                return;
            }
            if(xPlatform){
                if(xFeed==null)xFeed=new XProfilePanel(a,raw->open.accept(VideoOpenRequest.open(raw)));
                xFeed.resume();xFeed.inset(bottomInset+dp(56));
                if(xFeed.view.getParent()!=content){if(outgoingPage==null)content.removeAllViews();content.addView(xFeed.view,new FrameLayout.LayoutParams(-1,-1));}
                return;
            }
            if(feed!=null&&!feed.validScope()){content.removeView(feed.view);feed.close();feed=null;}
            if(feed==null)feed=FeedPanel.embed(a,raw->open.accept(VideoOpenRequest.open(raw)));else feed.resume();feed.inset(bottomInset+dp(56));
            if(feed.view.getParent()!=content){if(outgoingPage==null)content.removeAllViews();content.addView(feed.view,new FrameLayout.LayoutParams(-1,-1));}
        }else{
            if(page==HISTORY){
                if(xPlatform&&xHistory==null)xHistory=new LibraryPanel(a,open,true);
                if(!xPlatform&&history==null)history=new LibraryPanel(a,open,false);
                LibraryPanel current=library();if(current.view.getParent()!=content){if(outgoingPage==null)content.removeAllViews();content.addView(current.view,new FrameLayout.LayoutParams(-1,-1));}current.inset(bottomInset+dp(56));current.active(true);
            }
            else {settings.refresh();if(settings.view.getParent()!=content){if(outgoingPage==null)content.removeAllViews();content.addView(settings.view,new FrameLayout.LayoutParams(-1,-1));}}
        }
    }
 
    private void detach(){View child=content.getChildAt(0);if(child!=null)NativeMotion.reset(child);if(following!=null)following.suspend();if(feed!=null)feed.suspend();if(xFeed!=null)xFeed.suspend();if(webFeed!=null)webFeed.active(false);if(library()!=null)library().active(false);content.removeAllViews();}
    void close(){cancelPageSwipe();finishSlide();if(highlightMotion!=null)highlightMotion.cancel();active(false);if(following!=null){following.close();following=null;}if(feed!=null){feed.close();feed=null;}if(xFeed!=null){xFeed.close();xFeed=null;}if(webFeed!=null){webFeed.close();webFeed=null;}if(history!=null){history.close();history=null;}if(xHistory!=null){xHistory.close();xHistory=null;}content.removeAllViews();}
    private void rememberNavigation(){TtsChoices.prefs(a).edit().putBoolean("browseX",xPlatform).putBoolean("browseWeb",webPlatform).putInt("browsePageV2",page).apply();}
    private void choosePlatform(){
        boolean explore=page==EXPLORE;
        String[] platforms=explore?new String[]{"Bilibili","X · video","Web · RSS / HTML"}:new String[]{"Bilibili","X · video"};
        new AlertDialog.Builder(a).setTitle("Nền tảng").setSingleChoiceItems(platforms,explore&&webPlatform?2:xPlatform?1:0,(dialog,index)->{
            dialog.dismiss();boolean nextWeb=explore&&index==2,nextX=index==1;
            if(explore&&nextWeb==webPlatform&&(nextWeb||nextX==xPlatform)||!explore&&nextX==xPlatform)return;
            cancelPageSwipe();finishSlide();detach();
            if(explore)webPlatform=nextWeb;if(!nextWeb)xPlatform=nextX;
            rememberNavigation();style();if(active)attach();
        }).setNegativeButton("Đóng",null).show();
    }
    private void linkDialog(){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(20),dp(4),dp(20),0);
        EditText input=new EditText(a);input.setTextSize(15);input.setHint("Link Bilibili / X / web HTTPS");input.setSingleLine(false);input.setMaxLines(4);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);box.addView(input);
        Button paste=button("Dán từ clipboard",()->{try{ClipboardManager c=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);if(c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0)input.setText(c.getPrimaryClip().getItemAt(0).coerceToText(a));}catch(Exception ignored){}});box.addView(paste);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Mở video từ link").setView(box).setNegativeButton("Hủy",null).setPositiveButton("Mở",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String raw=input.getText().toString();try{MediaOpenCoordinator.validate(raw);}catch(Exception e){input.setError(e.getMessage());return;}dialog.dismiss();open.accept(VideoOpenRequest.open(raw));});
    }
}

