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

/** The same three native pages are used by the launcher and by the mini-player. */
final class BrowsePanel {
    static final int EXPLORE=0,HISTORY=1,SETTINGS=2;
    final LinearLayout view;
    private final FrameLayout content;
    private final Activity a;
    private final HomePanel settings;
    private final Consumer<VideoOpenRequest> open;
    private final TextView title; private final LinearLayout header; private final Button searchIcon;
    private final Button[] nav=new Button[3];
    private final View highlight; private final FrameLayout navFrame;
    private android.animation.ObjectAnimator highlightMotion;
    int navHeight(){return navFrame.getHeight()>0?navFrame.getHeight()+dp(1):dp(65);}
    private final String[] labels={"Khám phá","Lịch sử","Cài đặt"};
    private int page=EXPLORE;
    private int bottomInset;
    void inset(int px){bottomInset=px;if(feed!=null)feed.inset(px);if(history!=null)history.inset(px);settings.body.setPadding(dp(16),dp(18),dp(16),dp(18)+px);}
    private boolean active;
    private FeedPanel feed;
    private HistoryPanel history;
    BrowsePanel(Activity a,HomePanel settings,Consumer<VideoOpenRequest> open){
        this.a=a;this.settings=settings;this.open=open;
        view=new LinearLayout(a);view.setOrientation(1);
        view.setBackgroundColor(UiStyle.bg(a));
        header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),dp(4),dp(8),dp(4));
        title=new TextView(a);title.setTextSize(23);title.setTypeface(null,Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));title.setGravity(Gravity.CENTER_VERTICAL);
        searchIcon=icon(PlayerIconButton.SEARCH,"Tìm kiếm",()->{if(page!=EXPLORE)select(EXPLORE);if(feed!=null)feed.openSearch();});header.addView(searchIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));Button link=icon(PlayerIconButton.LINK,"Mở link",this::linkDialog);header.addView(link,new LinearLayout.LayoutParams(dp(48),dp(48)));view.addView(header);
        content=new FrameLayout(a);view.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        View line=new View(a);line.setBackgroundColor(0x22777777);view.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        navFrame=new FrameLayout(a);highlight=new View(a);highlight.setBackground(UiStyle.rounded(a,UiStyle.surface(a),12));
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(0,dp(56),Gravity.TOP|Gravity.LEFT);hp.topMargin=dp(4);navFrame.addView(highlight,hp);
        LinearLayout bar=new LinearLayout(a);bar.setPadding(dp(8),dp(4),dp(8),dp(4));
        for(int i=0;i<nav.length;i++){final int target=i;Button b=button(labels[i],()->select(target));b.setGravity(Gravity.CENTER);b.setPadding(0,dp(4),0,dp(4));b.setCompoundDrawablePadding(dp(2));b.setSingleLine(true);nav[i]=b;bar.addView(b,new LinearLayout.LayoutParams(0,dp(56),1));}
        navFrame.addView(bar,new FrameLayout.LayoutParams(-1,-2));view.addView(navFrame,new LinearLayout.LayoutParams(-1,dp(64)));bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)moveHighlight(false);});style();
    }
    private Button icon(int glyph,String label,Runnable action){Button b=new PlayerIconButton(a,glyph,label);b.setBackground(UiStyle.ripple(a,Color.TRANSPARENT,12));b.setOnClickListener(v->action.run());return b;}
    private int theme(int attr,int fallback){android.util.TypedValue t=new android.util.TypedValue();return a.getTheme().resolveAttribute(attr,t,true)?t.data:fallback;}
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private Button button(String text,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(text);b.setTextSize(14);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);b.setOnClickListener(v->action.run());return b;}
    private void style(){
        header.setVisibility(View.VISIBLE);searchIcon.setVisibility(page==EXPLORE?View.VISIBLE:View.GONE);
        title.setText(page==EXPLORE?"BiliDub":labels[page]);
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
    void select(int target){if(target<EXPLORE||target>SETTINGS||target==page)return;int direction=Integer.signum(target-page);detach();page=target;style();moveHighlight(true);if(active){attach();View child=content.getChildAt(0);if(child!=null)NativeMotion.enter(child,direction,150);}}
    boolean back(){if(page==EXPLORE)return feed!=null&&feed.back();select(EXPLORE);return true;}
    void active(boolean visible){
        if(active==visible)return;active=visible;
        if(visible){attach();}
        else {if(feed!=null)feed.suspend();if(history!=null)history.active(false);}
    }
    private void attach(){
        if(page==EXPLORE){
            if(feed!=null&&!feed.validScope()){content.removeView(feed.view);feed.close();feed=null;}
            if(feed==null)feed=FeedPanel.embed(a,raw->open.accept(VideoOpenRequest.open(raw)));else feed.resume();feed.inset(bottomInset);feed.headerChanges(visible->{if(page==EXPLORE)header.setVisibility(visible?View.VISIBLE:View.GONE);});
            if(feed.view.getParent()!=content){content.removeAllViews();content.addView(feed.view,new FrameLayout.LayoutParams(-1,-1));}
        }else{
            if(page==HISTORY){if(history==null)history=new HistoryPanel(a,open);if(history.view.getParent()!=content){content.removeAllViews();content.addView(history.view,new FrameLayout.LayoutParams(-1,-1));}history.inset(bottomInset);history.active(true);}
            else {settings.refresh();if(settings.view.getParent()!=content){content.removeAllViews();content.addView(settings.view,new FrameLayout.LayoutParams(-1,-1));}}
        }
    }
 
    private void detach(){View child=content.getChildAt(0);if(child!=null)NativeMotion.reset(child);if(feed!=null)feed.suspend();if(history!=null)history.active(false);content.removeAllViews();}
    void close(){if(highlightMotion!=null)highlightMotion.cancel();active(false);if(feed!=null){feed.close();feed=null;}if(history!=null){history.close();history=null;}content.removeAllViews();}
    private void linkDialog(){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(20),dp(4),dp(20),0);
        EditText input=new EditText(a);input.setTextSize(15);input.setHint("Link Bilibili / b23.tv");input.setSingleLine(false);input.setMaxLines(4);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);box.addView(input);
        Button paste=button("Dán từ clipboard",()->{try{ClipboardManager c=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);if(c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0)input.setText(c.getPrimaryClip().getItemAt(0).coerceToText(a));}catch(Exception ignored){}});box.addView(paste);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Mở video từ link").setView(box).setNegativeButton("Hủy",null).setPositiveButton("Mở",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String raw=input.getText().toString();try{BiliSource.shareUrl(raw);}catch(Exception e){input.setError(e.getMessage());return;}dialog.dismiss();open.accept(VideoOpenRequest.open(raw));});
    }
}
