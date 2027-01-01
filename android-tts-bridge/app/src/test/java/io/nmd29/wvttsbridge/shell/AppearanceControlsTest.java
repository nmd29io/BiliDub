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
    private static void measureCard(View row){
        row.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        row.layout(0,0,row.getMeasuredWidth(),row.getMeasuredHeight());
    }
    @Test public void portraitCardsResizeWithoutChangingLayoutAndRestoreRecycledMetadata(){
        Activity a=activity();
        Bitmap portrait=Bitmap.createBitmap(108,192,Bitmap.Config.ARGB_8888);
        Bitmap landscape=Bitmap.createBitmap(192,108,Bitmap.Config.ARGB_8888);
        for(VideoLayout mode:VideoLayout.values()){
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,null,null){
                public int size(){return 1;}public Object entry(int i){return null;}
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
            if(mode!=VideoLayout.LIST){assertTrue(metadata.getTop()>=0);assertTrue(metadata.getBottom()<cover.getHeight());}
            image.setImageBitmap(landscape);measureCard(row);
            assertEquals(width,cover.getMeasuredWidth());
            assertEquals(VideoLayout.thumbnailHeight(width,192,108),cover.getMeasuredHeight());
            assertSame(card,metadata.getParent());
            image.setImageDrawable(null);measureCard(row);
            assertEquals(VideoLayout.thumbnailHeight(width,0,0),cover.getMeasuredHeight());assertSame(card,metadata.getParent());
            assertSame(row,rows.getView(0,row,new LinearLayout(a)));measureCard(row);
            assertSame(mode==VideoLayout.LIST?card:cover,metadata.getParent());
        }
    }

    @Test public void viewCountGlyphKeepsAccessibilityAndClearsWhenCardRecycled(){
        Activity a=activity();
        for(VideoLayout mode:VideoLayout.values()){
            final long[] views={24500};
            VideoRows rows=new VideoRows(a,mode,144,81,3,15,false,null,null){
                public int size(){return 1;}
                public Object entry(int i){return new BiliFeed.Item("INVALID","Test title","","","1:00","","",views[0]);}
                public long stableId(int i){return i;}
                public String title(int i){return "Test title";}
                public String detail(int i){return views[0]>=0?"24,5K lượt xem · 2 ngày trước":"2 ngày trước";}
                public void cover(int i,ImageView image){}
            };
            LinearLayout parent=new LinearLayout(a);
            View row=rows.getView(0,null,parent);
            TextView meta=findTitle(row,"\ufffc 24,5K · 2 ngày trước");
            assertNotNull(meta);
            assertEquals("24,5K lượt xem · 2 ngày trước",meta.getContentDescription().toString());
            assertTrue(meta.getText() instanceof android.text.Spanned);
            assertEquals(1,((android.text.Spanned)meta.getText()).getSpans(0,meta.length(),android.text.style.ImageSpan.class).length);
            views[0]=-1;
            assertSame(row,rows.getView(0,row,parent));
            assertSame(meta,findTitle(row,"2 ngày trước"));
            assertNull(meta.getContentDescription());
        }
    }

}
