package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.CoverLoader;
import io.nmd29.wvttsbridge.history_storage.FeedCache;
import io.nmd29.wvttsbridge.history_storage.HistoryAccess;
import io.nmd29.wvttsbridge.history_storage.StoreHistoryAccess;
import io.nmd29.wvttsbridge.shell.TextActions;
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
    private int revision;private AutoCloseable badgeEvents;
    private String shownScope="";private boolean x;private HistoryAccess history;
    private int dp(int n){return UiStyle.dp(host,n);}
    public RecentShelf(Activity a,Consumer<VideoOpenRequest> open,IntConsumer library){
        host=a;this.open=open;
        Context c=UiStyle.material(a);
        view=new LinearLayout(c);view.setOrientation(LinearLayout.VERTICAL);
        LinearLayout actions=new LinearLayout(c);
        String[] labels={"Đã xem","Đã thích","Đã lưu"};
        for(int i=0;i<labels.length;i++){
            int tab=i;
            MaterialButton b=new MaterialButton(c,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(labels[i]);b.setIconResource(new int[]{R.drawable.browse_history,R.drawable.glyph_heart,R.drawable.glyph_bookmark}[i]);b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);b.setIconTint(android.content.res.ColorStateList.valueOf(UiStyle.accent(c)));b.setIconPadding(dp(4));b.setAllCaps(false);b.setTextSize(13);b.setMinWidth(0);b.setInsetTop(0);b.setInsetBottom(0);b.setMinHeight(dp(64));
            b.setPadding(dp(3),0,dp(3),0);b.setOnClickListener(v->library.accept(tab));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.leftMargin=dp(6);
            actions.addView(b,lp);
        }
        view.addView(actions);
        heading=new TextView(c);heading.setText("Xem tiếp  ›");heading.setTextSize(21);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(0,dp(20),0,dp(12));
        heading.setOnClickListener(v->library.accept(0));heading.setVisibility(View.GONE);view.addView(heading);
        strip=new RecyclerView(c);strip.setLayoutManager(new LinearLayoutManager(c,RecyclerView.HORIZONTAL,false));
        strip.setAdapter(rows);strip.setItemAnimator(null);strip.setNestedScrollingEnabled(false);
        strip.setVisibility(View.GONE);view.addView(strip,new LinearLayout.LayoutParams(-1,-2));
    }
    public void hide(){io.nmd29.wvttsbridge.shell.AppEvents.forget(badgeEvents);badgeEvents=null;revision++;shownScope="";heading.setVisibility(View.GONE);strip.setVisibility(View.GONE);rows.submitList(Collections.emptyList());}
    public void show(boolean x){
        hide();this.x=x;int token=revision;HistoryAccess access=new StoreHistoryAccess(host,x);history=access;
        access.read(null,(scope,list)->{
            List<WatchEntry> top=new ArrayList<>(list.subList(0,Math.min(10,list.size())));
            host.runOnUiThread(()->{if(token!=revision||host.isDestroyed()||top.isEmpty()||!scope.equals(access.scope(false)))return;shownScope=scope;rows.submitList(top);heading.setVisibility(View.VISIBLE);strip.setVisibility(View.VISIBLE);
                badgeEvents=io.nmd29.wvttsbridge.shell.AppEvents.observe(change->{if(change==io.nmd29.wvttsbridge.shell.AppEvents.Change.SUBTITLE_CACHE&&token==revision&&scope.equals(access.scope(false)))for(int i=0;i<strip.getChildCount();i++){RecyclerView.ViewHolder holder=strip.getChildViewHolder(strip.getChildAt(i));int pos=holder.getBindingAdapterPosition();if(holder instanceof Tile&&pos>=0&&pos<rows.getItemCount())((Tile)holder).status.badge.bind(rows.getCurrentList().get(pos),-1);}});});
        },error->BridgeLog.add("Lịch sử gần đây · "+error.getClass().getSimpleName()));
    }
    private final class Tile extends RecyclerView.ViewHolder{
        final ImageView image; final ThumbnailStatus status;
        final TextView title;
        final ProgressBar progress;
        Tile(LinearLayout card){
            super(card);card.setOrientation(LinearLayout.VERTICAL);
            card.setLayoutParams(new RecyclerView.LayoutParams(dp(168),-2));
            card.setPadding(0,dp(8),dp(10),dp(6));
            image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);UiStyle.thumb(image);
            FrameLayout cover=new FrameLayout(host);cover.addView(image,new FrameLayout.LayoutParams(-1,-1));
            status=new ThumbnailStatus(host);cover.addView(status,new FrameLayout.LayoutParams(-1,-1));card.addView(cover,new LinearLayout.LayoutParams(-1,dp(89)));

            progress=new com.google.android.material.progressindicator.LinearProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));
            card.addView(progress,new LinearLayout.LayoutParams(-1,dp(5)));
            title=new TextView(host);title.setTextSize(14);title.setLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(title);
        }
    }
    private final class Rows extends androidx.recyclerview.widget.ListAdapter<WatchEntry,Tile>{
        Rows(){super(new DiffUtil.ItemCallback<WatchEntry>(){
            public boolean areItemsTheSame(WatchEntry a,WatchEntry b){return a.url.equals(b.url);}
            public boolean areContentsTheSame(WatchEntry a,WatchEntry b){return a.position==b.position&&a.duration==b.duration&&a.title.equals(b.title)&&a.cover.equals(b.cover);}
        });}
        public Tile onCreateViewHolder(ViewGroup parent,int type){return new Tile(new LinearLayout(host));}
        public void onBindViewHolder(Tile tile,int index){
            WatchEntry e=getItem(index);tile.title.setText(e.title);TextActions.bind(host,tile.title);
            View.OnClickListener play=v->{
                if(history==null||!shownScope.equals(history.scope(false))){show(x);return;}
                open.accept(VideoOpenRequest.resume(e.url,e.position));
            };
            tile.itemView.setOnClickListener(play);tile.title.setOnClickListener(play);
            tile.status.badge.bind(e,-1);tile.status.bindDuration(ThumbnailStatus.durationLabel(e),true);tile.progress.setProgress(e.duration>0?Math.max(0,Math.min(100,(int)(100*e.position/e.duration))):0);
            CoverLoader.bind(tile.image,e.cover,FeedCache.epoch());
        }
    }
}
