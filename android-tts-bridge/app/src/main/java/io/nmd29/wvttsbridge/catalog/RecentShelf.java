package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.history_storage.HistoryAccess;
import io.nmd29.wvttsbridge.history_storage.StoreHistoryAccess;
import io.nmd29.wvttsbridge.history_storage.TitleRepository;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.playback.VideoOpenRequest;
import io.nmd29.wvttsbridge.history_storage.WatchEntry;
import io.nmd29.wvttsbridge.R;

import android.app.Activity;
import android.content.Context;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import com.google.android.material.button.MaterialButton;
import java.util.*;
import java.util.function.*;

/** Account-scoped local previews, loaded only on a committed Personal page. */
public final class RecentShelf {
    public final LinearLayout view;
    private final RecyclerView strip;
    private final TextView heading;
    private final Activity host;
    private final Consumer<VideoOpenRequest> open;
    private final Rows rows=new Rows();
    private final VideoRows cards;
    private final Map<String,String> translated=new HashMap<>();
    private final Set<String> pending=new HashSet<>(),manualShown=new HashSet<>();
    private final Map<String,TitleRepository.Job> jobs=new HashMap<>();
    private String titleScope(){return x?"X.HISTORY":"BILIBILI.HISTORY";}
    private void requestTitle(WatchEntry e){
        if(history==null||!shownScope.equals(history.scope(false))||!pending.add(e.url))return;
        int token=revision;String profile=TitleRepository.profile(host);
        manualShown.add(e.url);
        final var work=TitleRepository.cardWork(Collections.singletonList(e),translated);
        if(work.isEmpty()){pending.remove(e.url);rows.notifyDataSetChanged();return;}
        TitleRepository.Job job=new TitleRepository.Job(true,titleScope());jobs.put(e.url,job);rows.notifyDataSetChanged();
        new Thread(()->job.run(host.getApplicationContext(),work,new TitleRepository.Result(){
            public void batch(Map<String,String> result){host.runOnUiThread(()->{if(token==revision&&profile.equals(TitleRepository.profile(host))&&shownScope.equals(history.scope(false))){translated.putAll(result);rows.notifyDataSetChanged();}});}
            public void done(String error){host.runOnUiThread(()->{if(token==revision){pending.remove(e.url);jobs.remove(e.url);rows.notifyDataSetChanged();}});}
        }),"recent-title").start();
    }
    private String authorTranslation(WatchEntry e){return manualShown.contains(e.url)?TitleRepository.authorTranslation(e,translated):null;}
    private int revision;private AutoCloseable badgeEvents;
    private String shownScope="";private boolean x;private HistoryAccess history;
    private int dp(int n){return UiStyle.dp(host,n);}
    public RecentShelf(Activity a,Consumer<VideoOpenRequest> open,IntConsumer library){
        host=a;this.open=open;
        cards=new VideoRows(a,io.nmd29.wvttsbridge.player_ui.VideoLayout.GRID,144,81,3,15,false,this::resume,null){
            @Override protected boolean optionsAllowed(int i){return history!=null&&shownScope.equals(history.scope(false))&&super.optionsAllowed(i);}
            @Override protected void extraOptions(int i,CardActions menu){
                WatchEntry e=rows.getCurrentList().get(i);String scope=shownScope;
                menu.add("Phát lại từ đầu",()->open.accept(VideoOpenRequest.restart(e.url)));
                menu.add("Xóa khỏi lịch sử",()->{if(history!=null&&scope.equals(shownScope)&&scope.equals(history.scope(false))){history.delete(scope,e);show(x);}});
            }
            public int size(){return rows.getItemCount();}
            public Object entry(int i){return rows.getCurrentList().get(i);}
            public long stableId(int i){return rows.getCurrentList().get(i).url.hashCode();}
            public String title(int i){WatchEntry e=rows.getCurrentList().get(i);return shownTitle(e.url,e.title,translated.get(e.url));}
            protected void bindToggle(int i,TextView link){WatchEntry e=rows.getCurrentList().get(i);titleAction(link,e.url,e.title,translated.get(e.url),e.author,authorTranslation(e),TitleRepository.cardNeeds(e),pending.contains(e.url),()->requestTitle(e));}
            public String detail(int i){WatchEntry e=rows.getCurrentList().get(i);return shownMetadata(e.url,e.cardMetadata(),e.author,authorTranslation(e));}
            public void cover(int i,ImageView image){CoverLoader.bind(image,rows.getCurrentList().get(i).cover,FeedCache.epoch());}
        };
        cards.registerDataSetObserver(new android.database.DataSetObserver(){@Override public void onChanged(){rows.notifyDataSetChanged();}});
        Context c=UiStyle.material(a);
        view=new LinearLayout(c);view.setOrientation(LinearLayout.VERTICAL);
        LinearLayout actions=new LinearLayout(c);
        String[] labels={"Đã xem","Đã thích","Đã lưu"};
        for(int i=0;i<labels.length;i++){
            int tab=i;
            MaterialButton b=UiStyle.action(c);
            b.setText(labels[i]);b.setIconResource(new int[]{R.drawable.browse_history,R.drawable.glyph_heart,R.drawable.glyph_bookmark}[i]);b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);b.setIconTint(android.content.res.ColorStateList.valueOf(UiStyle.accent(c)));b.setIconPadding(dp(4));UiStyle.tintWidget(b);b.setAllCaps(false);b.setTextSize(13);b.setMinWidth(0);b.setInsetTop(0);b.setInsetBottom(0);b.setMinHeight(dp(64));
            b.setPadding(dp(3),0,dp(3),0);b.setOnClickListener(v->library.accept(tab));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(6);
            actions.addView(b,lp);
        }
        view.addView(actions);
        heading=UiStyle.textView(c);heading.setText("Xem tiếp  ›");heading.setTextSize(21);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(0,dp(20),0,dp(12));
        heading.setOnClickListener(v->library.accept(0));heading.setVisibility(View.GONE);view.addView(heading);
        strip=new RecyclerView(c);strip.setLayoutManager(new LinearLayoutManager(c,RecyclerView.HORIZONTAL,false));
        strip.setAdapter(rows);strip.setItemAnimator(null);strip.setNestedScrollingEnabled(false);
        strip.setVisibility(View.GONE);view.addView(strip,new LinearLayout.LayoutParams(-1,-2));
    }
    public void hide(){for(TitleRepository.Job job:jobs.values())job.cancel();jobs.clear();pending.clear();manualShown.clear();translated.clear();io.nmd29.wvttsbridge.shell.AppEvents.forget(badgeEvents);badgeEvents=null;revision++;shownScope="";heading.setVisibility(View.GONE);strip.setVisibility(View.GONE);rows.submitList(Collections.emptyList());}
    public void show(boolean x){
        hide();this.x=x;int token=revision;HistoryAccess access=new StoreHistoryAccess(host,x);history=access;
        access.read(null,(scope,list)->{
            List<WatchEntry> top=new ArrayList<>(list.subList(0,Math.min(10,list.size())));
            host.runOnUiThread(()->{if(token!=revision||host.isDestroyed()||top.isEmpty()||!scope.equals(access.scope(false)))return;shownScope=scope;rows.submitList(top);heading.setVisibility(View.VISIBLE);strip.setVisibility(View.VISIBLE);
                badgeEvents=io.nmd29.wvttsbridge.shell.AppEvents.observe(change->{if(change==io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE&&token==revision&&scope.equals(access.scope(false)))for(int i=0;i<strip.getChildCount();i++){RecyclerView.ViewHolder holder=strip.getChildViewHolder(strip.getChildAt(i));int pos=holder.getBindingAdapterPosition();if(holder instanceof Tile&&pos>=0&&pos<rows.getItemCount())cards.refreshCompactBadge(((Tile)holder).box.getChildAt(0),pos);}});});
        },error->BridgeLog.add("Lịch sử gần đây · "+error.getClass().getSimpleName()));
    }
    private void resume(int index){
        if(history==null||!shownScope.equals(history.scope(false))){show(x);return;}
        if(index<0||index>=rows.getItemCount())return;
        WatchEntry e=rows.getCurrentList().get(index);open.accept(VideoOpenRequest.resume(e.url,e.position));
    }
    private final class Tile extends RecyclerView.ViewHolder{
        final FrameLayout box;
        Tile(FrameLayout card){
            super(card);box=card;card.setLayoutParams(new RecyclerView.LayoutParams(dp(168),-2));card.setPadding(0,dp(8),dp(10),dp(6));
        }
    }
    private final class Rows extends androidx.recyclerview.widget.ListAdapter<WatchEntry,Tile>{
        Rows(){super(new DiffUtil.ItemCallback<WatchEntry>(){
            public boolean areItemsTheSame(WatchEntry a,WatchEntry b){return a.url.equals(b.url);}
            public boolean areContentsTheSame(WatchEntry a,WatchEntry b){return a.position==b.position&&a.duration==b.duration&&a.title.equals(b.title)&&a.cover.equals(b.cover)&&a.author.equals(b.author)&&a.views==b.views&&a.published==b.published&&a.cid.equals(b.cid)&&a.aid.equals(b.aid);}
        });}
        public Tile onCreateViewHolder(ViewGroup parent,int type){return new Tile(new FrameLayout(host));}
        public void onBindViewHolder(Tile tile,int index){
            View old=tile.box.getChildAt(0),next=cards.compactCard(old,index);
            if(old!=next){tile.box.removeAllViews();tile.box.addView(next,new FrameLayout.LayoutParams(-1,-2));}
        }
    }
}
