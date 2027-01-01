package io.nmd29.wvttsbridge.shell;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.R;
import io.nmd29.wvttsbridge.player_ui.AppearancePreview;
import io.nmd29.wvttsbridge.player_ui.VideoLayout;
import io.nmd29.wvttsbridge.catalog.VideoRows;
import io.nmd29.wvttsbridge.catalog.BiliFeed;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,application=Application.class)
public class AppearanceControlsTest {
    private Activity activity(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        a.setTheme(R.style.BiliMaterialLight);
        return a;
    }
    private static MaterialButton button(View sample){
        if(sample instanceof MaterialButton)return (MaterialButton)sample;
        if(sample instanceof ViewGroup){
            ViewGroup group=(ViewGroup)sample;
            for(int i=0;i<group.getChildCount();i++){
                MaterialButton found=button(group.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }
    @Test public void iconOnlyControlsRetainValueAndDrawable()throws Exception{
        Activity a=activity();
        String[] ids={"playback_speed","video_quality","pinyin"};
        String[] values={"1.5×","1080p","Py"};
        for(int i=0;i<ids.length;i++){
            String original=UiAppearance.textMode(a,ids[i]);
            for(String mode:new String[]{"text","icon","both"}){
                JSONObject draft=new JSONObject(AppearanceProfile.DEFAULT);
                draft.getJSONObject("text").put(ids[i],mode);
                Context preview=UiAppearance.previewContext(a,new AppearanceProfile(draft.toString()),1);
                MaterialButton control=button(AppearancePreview.sample(preview,"button:"+ids[i]));
                assertNotNull(control);
                control.measure(View.MeasureSpec.makeMeasureSpec(240,View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(64,View.MeasureSpec.EXACTLY));
                control.layout(0,0,control.getMeasuredWidth(),control.getMeasuredHeight());
                assertEquals(mode.equals("icon")?"":values[i],control.getText().toString());
                assertTrue(control.getContentDescription().toString().contains(values[i]));
                if(mode.equals("text"))assertNull(control.getIcon());
                else{
                    assertNotNull(control.getIcon());
                    assertTrue(control.getIcon().getBounds().width()>0);
                    assertNotNull(control.getCompoundDrawablesRelative()[0]);
                }
                assertTrue(control.getMeasuredWidth()>0);
                assertEquals(original,UiAppearance.textMode(a,ids[i]));
            }
        }
    }
    @Test public void lightDarkAndLegacySurfaceStayReadable()throws Exception{
        Activity a=activity();
        int live=UiStyle.theme(a);
        JSONObject draft=new JSONObject(AppearanceProfile.DEFAULT);
        draft.put("lightPalette",new JSONObject().put("surface","#28262F").put("text","#24232A"));
        AppearanceProfile profile=new AppearanceProfile(draft.toString());
        Context light=UiAppearance.previewContext(a,profile,1);
        Context dark=UiAppearance.previewContext(a,AppearanceProfile.defaults(),2);
        assertFalse(UiStyle.dark(light));assertTrue(UiStyle.dark(dark));
        assertTrue(Color.luminance(UiStyle.surface(light))>.45f);
        assertTrue(Color.luminance(UiStyle.surface(dark))<.45f);
        assertTrue(ColorUtils.calculateContrast(UiStyle.text(light),UiStyle.surface(light))>=4.5);
        assertTrue(ColorUtils.calculateContrast(UiStyle.text(dark),UiStyle.surface(dark))>=4.5);
        assertEquals(live,UiStyle.theme(a));
        // The candidate is never rewritten by presentation fallback.
        assertEquals("#28262F",profile.paletteFor(false,false).getString("surface"));
    }
    private static TextView findTitle(View root,String title){
        if(root instanceof TextView&&title.contentEquals(((TextView)root).getText()))return (TextView)root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            TextView found=findTitle(((ViewGroup)root).getChildAt(i),title);if(found!=null)return found;
        }
        return null;
    }
    private static void measureCard(View row){measureCard(row,720);}
    private static void measureCard(View row,int width){
        row.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
    }
    @Test public void portraitCardsResizeWithoutChangingLayoutAndRestoreRecycledMetadata(){
        Activity a=activity();
        Bitmap portrait=Bitmap.createBitmap(108,192,Bitmap.Config.ARGB_8888);
        Bitmap landscape=Bitmap.createBitmap(192,108,Bitmap.Config.ARGB_8888);
        for(VideoLayout mode:VideoLayout.values()){
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,null,null){
                public int size(){return 1;}public Object entry(int i){return new BiliFeed.Item("INVALID","Test title","","","1:00");}
                public long stableId(int i){return i;}public String title(int i){return "Test title";}
                public String detail(int i){return "24,5K lượt xem · 2 ngày trước";}
                public void cover(int i,ImageView image){image.setImageBitmap(portrait);}
            };
            ViewGroup row=(ViewGroup)rows.getView(0,null,new LinearLayout(a));
            ViewGroup card=(ViewGroup)row.getChildAt(0),cover=(ViewGroup)card.getChildAt(0);
            ImageView image=(ImageView)cover.getChildAt(0);
            measureCard(row);
            int width=cover.getMeasuredWidth();
            assertTrue(width>0);assertEquals(VideoLayout.thumbnailHeight(width,108,192),cover.getMeasuredHeight());
            assertEquals(cover.getMeasuredHeight(),image.getMeasuredHeight());
            assertEquals(ImageView.ScaleType.FIT_CENTER,image.getScaleType());
            TextView title=findTitle(card,"Test title");assertNotNull(title);
            ViewGroup metadata=(ViewGroup)title.getParent().getParent();
            assertSame(mode==VideoLayout.LIST?card:cover,metadata.getParent());
            ViewGroup status=(ViewGroup)(mode==VideoLayout.LIST?cover.getChildAt(1):metadata.getChildAt(0));
            TextView duration=findTitle(status,"1:00");assertNotNull(duration);
            if(mode!=VideoLayout.LIST){
                assertTrue(metadata.getTop()>=0);assertTrue(metadata.getBottom()<cover.getHeight());
                assertTrue(status.getBottom()<=metadata.getChildAt(1).getTop());
                assertSame(metadata,status.getParent());
                View badge=status.getChildAt(0);
                ((io.nmd29.wvttsbridge.player_ui.SubtitleBadge)badge).preview(true,63,74);
                measureCard(row,320);
                assertTrue(status.getBottom()<=metadata.getChildAt(1).getTop());
                assertFalse(android.graphics.Rect.intersects(new android.graphics.Rect(badge.getLeft(),badge.getTop(),badge.getRight(),badge.getBottom()),
                    new android.graphics.Rect(duration.getLeft(),duration.getTop(),duration.getRight(),duration.getBottom())));
                measureCard(row);
            }else assertSame(cover,status.getParent());
            image.setImageBitmap(landscape);measureCard(row);
            assertEquals(width,cover.getMeasuredWidth());
            assertEquals(VideoLayout.thumbnailHeight(width,192,108),cover.getMeasuredHeight());
            assertSame(card,metadata.getParent());assertSame(cover,status.getParent());
            image.setImageDrawable(null);measureCard(row);
            assertEquals(VideoLayout.thumbnailHeight(width,0,0),cover.getMeasuredHeight());assertSame(card,metadata.getParent());
            assertSame(row,rows.getView(0,row,new LinearLayout(a)));measureCard(row);
            assertSame(mode==VideoLayout.LIST?card:cover,metadata.getParent());
            assertSame(mode==VideoLayout.LIST?cover:metadata,status.getParent());
        }
    }

    private static View described(View view,String description){
        if(description.contentEquals(view.getContentDescription()==null?"":view.getContentDescription()))return view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View found=described(group.getChildAt(i),description);if(found!=null)return found;}}
        return null;
    }
    @Test public void videoOverflowAtMetadataEndAndDoesNotOpenPlayback(){
        Activity a=activity();
        for(VideoLayout mode:VideoLayout.values()){
            final int[] count={2},opened={0};
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,i->opened[0]++,null){
                public int size(){return count[0];}
                public Object entry(int i){return new BiliFeed.Item(i==0?"BV1AbCdEfGhJ":"BV1AbCdEfGhK","Test video","Author","","1:00","123","",24500);}
                public long stableId(int i){return i;}
                public String title(int i){return "Test video";}
                public String detail(int i){return "Author · 24,5K lượt xem · 2 ngày trước";}
                public void cover(int i,ImageView image){}
            };
            LinearLayout parent=new LinearLayout(a);
            ViewGroup row=(ViewGroup)rows.getView(0,null,parent);measureCard(row);
            View more=described(row.getChildAt(0),"Tùy chọn video");assertNotNull(more);assertEquals(View.VISIBLE,more.getVisibility());
            ViewGroup line=(ViewGroup)more.getParent();assertSame(more,line.getChildAt(line.getChildCount()-1));
            more.performClick();assertEquals(0,opened[0]);
            android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();assertNotNull(menu);assertTrue(menu.isShowing());menu.dismiss();
            if(mode==VideoLayout.GRID){
                View second=described(row.getChildAt(1),"Tùy chọn video");assertNotNull(second);
                count[0]=1;assertSame(row,rows.getView(0,row,parent));assertEquals(View.GONE,second.getVisibility());assertFalse(second.hasOnClickListeners());
            }
        }
    }

    @Test public void authorOnlyTranslationSharesOriginalToggleAndPreservesViews(){
        Activity a=activity();
        for(VideoLayout mode:VideoLayout.values()){
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,null,null){
                public int size(){return 1;}
                public Object entry(int i){return new BiliFeed.Item("INVALID","English title","中文作者","","1:00","","",24500);}
                public long stableId(int i){return i;}
                public String title(int i){return shownTitle("key","English title",null);}
                public String detail(int i){return shownMetadata("key","中文作者 · 24,5K lượt xem · 2 ngày trước","中文作者","Tác giả");}
                protected void bindToggle(int i,TextView link){titleAction(link,"key","English title",null,"中文作者","Tác giả",true,false,null);}
                public void cover(int i,ImageView image){}
            };
            LinearLayout parent=new LinearLayout(a);
            View row=rows.getView(0,null,parent);
            assertNotNull(findTitle(row,"Tác giả · \ufffc 24,5K · 2 ngày trước"));
            View toggle=described(row,"Xem bản gốc");assertNotNull(toggle);toggle.performClick();
            assertSame(row,rows.getView(0,row,parent));
            assertNotNull(findTitle(row,"中文作者 · \ufffc 24,5K · 2 ngày trước"));
            toggle=described(row,"Xem bản dịch");assertNotNull(toggle);toggle.performClick();
            assertSame(row,rows.getView(0,row,parent));assertNotNull(findTitle(row,"Tác giả · \ufffc 24,5K · 2 ngày trước"));
            assertNotNull(findTitle(row,"English title"));
        }
    }

    @Test public void viewCountGlyphKeepsAccessibilityAndClearsWhenCardRecycled(){
        Activity a=activity();
        for(VideoLayout mode:VideoLayout.values()){
            final long[] views={24500};
            final String[] author={"Creator"};
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,null,null){
                public int size(){return 1;}
                public Object entry(int i){return new BiliFeed.Item("INVALID","Test title",author[0],"","1:00","","",views[0]);}
                public long stableId(int i){return i;}
                public String title(int i){return "Test title";}
                public String detail(int i){return (author[0].isEmpty()?"":author[0]+" · ")+(views[0]>=0?"24,5K lượt xem · 2 ngày trước":"2 ngày trước");}
                public void cover(int i,ImageView image){}
            };
            LinearLayout parent=new LinearLayout(a);
            View row=rows.getView(0,null,parent);
            TextView meta=findTitle(row,"Creator · \ufffc 24,5K · 2 ngày trước");
            assertNotNull(meta);
            assertEquals("Creator · 24,5K lượt xem · 2 ngày trước",meta.getContentDescription().toString());
            assertTrue(meta.getText() instanceof android.text.Spanned);
            assertEquals(1,((android.text.Spanned)meta.getText()).getSpans(0,meta.length(),android.text.style.ImageSpan.class).length);
            android.text.Spanned rendered=(android.text.Spanned)meta.getText();
            assertEquals("Creator · ".length(),rendered.getSpanStart(rendered.getSpans(0,meta.length(),android.text.style.ImageSpan.class)[0]));
            author[0]="";
            assertSame(row,rows.getView(0,row,parent));
            assertSame(meta,findTitle(row,"\ufffc 24,5K · 2 ngày trước"));
            assertEquals("24,5K lượt xem · 2 ngày trước",meta.getContentDescription().toString());
            author[0]="Creator";
            views[0]=-1;
            assertSame(row,rows.getView(0,row,parent));
            assertSame(meta,findTitle(row,"Creator · 2 ngày trước"));
            assertNull(meta.getContentDescription());
        }
    }

}
