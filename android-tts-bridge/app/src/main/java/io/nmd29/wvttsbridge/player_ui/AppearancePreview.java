package io.nmd29.wvttsbridge.player_ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.shell.UiAppearance;
import io.nmd29.wvttsbridge.shell.UiStyle;

/** Local-only presentation sampler. Uses the same glyph, badge, text-button,
 * tab, settings and Material dialog components as the app. No catalogue,
 * player session, media surface, cache lookup or network action is created. */
public final class AppearancePreview extends LinearLayout {
    private final Activity owner;
    private int page,state,nav=0,content=2;
    private LinearLayout sample;
    private TextView stateSummary;
    private static final String[] PAGES={"Player","Trang chủ","Cài đặt","Menu"};
    private static final String[] STATES={"Bật","Tắt","Đang tải","Tiến trình ASR"};
    public AppearancePreview(Activity a){
        super(a);owner=a;setOrientation(VERTICAL);setTag("appearance-preview");refresh();
    }
    private int dp(int n){return UiStyle.dp(owner,n);}
    public void refresh(){
        removeAllViews();setBackgroundColor(UiStyle.bg(owner));
        TabLayout tabs=new TabLayout(UiStyle.material(owner));tabs.setTabMode(TabLayout.MODE_FIXED);
        tabs.setTabGravity(TabLayout.GRAVITY_FILL);tabs.setTabRippleColor(ColorStateList.valueOf(Color.TRANSPARENT));
        tabs.setSelectedTabIndicatorColor(UiStyle.accent(owner));
        tabs.setTabTextColors(UiStyle.secondary(owner),UiStyle.accent(owner));
        for(String title:PAGES)tabs.addTab(tabs.newTab().setText(title));
        addView(tabs,new LayoutParams(-1,dp(48)));TabLayout.Tab selected=tabs.getTabAt(page);if(selected!=null)selected.select();
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){page=tab.getPosition();render();}
            public void onTabUnselected(TabLayout.Tab tab){}
            public void onTabReselected(TabLayout.Tab tab){}
        });
        LinearLayout stateBox=SettingsUi.card(this);
        stateSummary=SettingsUi.value(SettingsUi.symbolRow(stateBox,"Trạng thái mẫu",STATES[state],"settings",()->{
            UiDialogs.menu(owner).setTitle("Trạng thái xem trước").setSingleChoiceItems(STATES,state,(d,i)->{d.dismiss();state=i;stateSummary.setText(STATES[state]);render();}).setNegativeButton("Đóng",null).show();
        }));
        sample=SettingsUi.column(owner);addView(sample,new LayoutParams(-1,-2));render();
    }
    private void render(){
        if(sample==null)return;
        UiStyle.transition(sample);sample.removeAllViews();
        if(page==0)player();else if(page==1)home();else if(page==2)settings();else dialogs();
        swatches();
    }
    private TextView label(LinearLayout parent,String text,int sp,boolean secondary){
        TextView t=SettingsUi.label(owner,text,sp,secondary);parent.addView(t,new LayoutParams(-1,-2));return t;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout line=new LinearLayout(owner);line.setGravity(Gravity.CENTER_VERTICAL);parent.addView(line,new LayoutParams(-1,-2));return line;
    }
    private PlayerIconButton icon(LinearLayout parent,int glyph,String id,String label,int color,boolean weighted){
        PlayerIconButton v=new PlayerIconButton(owner,glyph,label);if(id!=null)v.appearanceId(id);
        v.setTextColor(color);v.setMinimumWidth(0);v.setMinWidth(0);v.setPadding(0,0,0,0);
        v.setClickable(false);v.setFocusable(false);
        parent.addView(v,new LayoutParams(weighted?0:dp(44),dp(48),weighted?1:0));return v;
    }
    private void state(PlayerIconButton button,boolean progress){
        button.crossed(state==1);button.busy(state==2);if(progress)button.progress(state==3?63:-1);
    }
    private AppearanceTextButton value(LinearLayout row,String id,String value,int color){
        AppearanceTextButton v=new AppearanceTextButton(owner,id);v.setText(value);v.setTextColor(color);v.setContentDescription(value);
        v.setPadding(dp(3),0,dp(3),0);v.setClickable(false);v.setFocusable(false);
        if(id.equals("pinyin")&&state==1)v.setPaintFlags(v.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
        row.addView(v,new LayoutParams(-2,dp(44)));return v;
    }
    private void player(){
        LinearLayout video=SettingsUi.column(owner);video.setPadding(dp(6),dp(4),dp(6),dp(4));
        video.setBackground(UiStyle.rounded(owner,0xff18181b,UiAppearance.cornerDp(owner)));sample.addView(video,new LayoutParams(-1,-2));
        LinearLayout tools=row(video);
        icon(tools,PlayerIconButton.DOWN,null,"Thu nhỏ",Color.WHITE,false);
        View space=new View(owner);tools.addView(space,new LayoutParams(0,1,1));
        icon(tools,PlayerIconButton.HEADPHONES,null,"Nghe nền",Color.WHITE,false);
        icon(tools,PlayerIconButton.SETTINGS,null,"Cài đặt player",Color.WHITE,false);
        FrameLayout picture=new FrameLayout(owner);video.addView(picture,new LayoutParams(-1,dp(96)));
        PlayerIconButton play=new PlayerIconButton(owner,PlayerIconButton.PLAY,"Video minh họa");play.setTextColor(Color.WHITE);play.setClickable(false);play.setFocusable(false);
        picture.addView(play,new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.CENTER));
        TextView caption=SettingsUi.label(owner,"Chào mừng bạn đến với BiliDub.",UiAppearance.textSp(owner),false);
        caption.setTextColor(Color.WHITE);caption.setGravity(Gravity.CENTER);caption.setBackground(UiStyle.rounded(owner,0xcc000000,4));
        caption.setPadding(dp(4),dp(2),dp(4),dp(2));video.addView(caption,new LayoutParams(-1,-2));
        LinearLayout timing=row(video);TextView elapsed=new TextView(owner);elapsed.setText("12:30");elapsed.setTextColor(Color.WHITE);elapsed.setTextSize(11);timing.addView(elapsed);
        com.google.android.material.progressindicator.LinearProgressIndicator seek=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(owner));seek.setMax(100);seek.setProgressCompat(42,false);seek.setIndicatorColor(UiStyle.accent(owner));seek.setTrackColor(0xff62676d);
        LayoutParams seekParams=new LayoutParams(0,dp(4),1);seekParams.setMargins(dp(8),0,dp(8),0);timing.addView(seek,seekParams);
        TextView duration=new TextView(owner);duration.setText("29:48");duration.setTextColor(Color.WHITE);duration.setTextSize(11);timing.addView(duration);
        LinearLayout transport=row(video);
        icon(transport,PlayerIconButton.PLAY,null,"Phát",Color.WHITE,true);
        value(transport,"playback_speed","1.5×",Color.WHITE);
        icon(transport,PlayerIconButton.VOLUME,null,"Âm lượng video",Color.WHITE,true);
        value(transport,"video_quality","1080p",Color.WHITE);
        icon(transport,PlayerIconButton.EXPAND,null,"Toàn màn hình",Color.WHITE,true);
        LinearLayout actions=row(video);
        state(icon(actions,PlayerIconButton.CAPTIONS,null,"CC",Color.WHITE,true),false);
        state(icon(actions,PlayerIconButton.MIC,null,"ASR",Color.WHITE,true),true);
        state(icon(actions,PlayerIconButton.TRANSLATE,null,"Dịch",Color.WHITE,true),false);
        state(icon(actions,PlayerIconButton.VOLUME,"tts","TTS",Color.WHITE,true),false);
        label(sample,"Một video mẫu trên BiliDub",16,false);
        label(sample,"12,4K lượt xem · 2 giờ trước",12,true);
        LinearLayout social=row(sample);int tint=UiStyle.accent(owner);
        icon(social,PlayerIconButton.THUMB_UP,null,"Thích",tint,true);
        icon(social,PlayerIconButton.BOOKMARK,null,"Lưu",tint,true);
        icon(social,PlayerIconButton.SHARE,null,"Chia sẻ",tint,true);
        state(icon(social,PlayerIconButton.TRANSLATE,null,"Dịch tiêu đề",tint,true),false);
        LinearLayout transcript=SettingsUi.column(owner);LinearLayout line=row(transcript);
        label(line,"12:30",12,true).setLayoutParams(new LayoutParams(0,-2,1));
        value(line,"pinyin","Py",tint);state(icon(line,PlayerIconButton.TRANSLATE,null,"Dịch câu",tint,false),false);
        label(transcript,"Bạn có thể thay đổi giao diện theo ý mình.",UiAppearance.textSp(owner),false);
        label(transcript,"您可以自定义界面。",12,true);
        View[] pages={samplePage("Thông tin video · ví dụ"),samplePage("Bình luận mẫu"),transcript,samplePage("Tập 1 · Video mẫu")};
        int selectedContent=content;PlayerContentTabs tabs=new PlayerContentTabs(owner,pages,new String[]{"Thông tin","Bình luận","Chép lời","Series"},()->{},i->content=i);
        sample.addView(tabs,new LayoutParams(-1,dp(152)));tabs.selectPage(selectedContent);
    }
    private View samplePage(String title){LinearLayout box=SettingsUi.column(owner);label(box,title,UiAppearance.textSp(owner),false);return box;}
    private void home(){
        LinearLayout header=row(sample);TextView title=SettingsUi.label(owner,"BiliDub",20,false);
        header.addView(title,new LayoutParams(0,-2,1));icon(header,PlayerIconButton.SEARCH,null,"Tìm kiếm",UiStyle.text(owner),false);
        icon(header,PlayerIconButton.SETTINGS,null,"Cài đặt",UiStyle.text(owner),false);
        for(int i=0;i<2;i++){
            LinearLayout line=row(sample);line.setPadding(0,dp(5),0,dp(5));
            FrameLayout cover=new FrameLayout(owner);cover.setBackground(UiStyle.rounded(owner,UiStyle.surface(owner),UiAppearance.cornerDp(owner)));
            line.addView(cover,new LayoutParams(dp(118),dp(82)));
            PlayerIconButton play=new PlayerIconButton(owner,PlayerIconButton.PLAY,"Ảnh video mẫu");play.setTextColor(UiStyle.accent(owner));play.setClickable(false);play.setFocusable(false);
            cover.addView(play,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER));
            SubtitleBadge badge=new SubtitleBadge(owner);badge.preview(i==1,63,74);
            cover.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START));
            TextView length=new TextView(owner);length.setText(i==0?"29:48":"12:35");length.setTextSize(10);length.setTextColor(Color.WHITE);length.setBackground(UiStyle.rounded(owner,0xcc121416,4));
            cover.addView(length,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
            LinearLayout info=SettingsUi.column(owner);info.setPadding(dp(10),0,0,0);line.addView(info,new LayoutParams(0,-2,1));
            label(info,i==0?"Video mẫu · Bilibili":"Video mẫu · X",UiAppearance.textSp(owner),false);label(info,"Kênh video · 12K lượt xem",12,true);
        }
        LinearLayout mini=SettingsUi.card(sample);LinearLayout bar=row(mini);
        icon(bar,PlayerIconButton.PLAY,null,"Mini-player",UiStyle.accent(owner),false);
        TextView t=SettingsUi.label(owner,"Đang phát video",UiAppearance.textSp(owner),false);bar.addView(t,new LayoutParams(0,-2,1));
        icon(bar,PlayerIconButton.PAUSE,null,"Tạm dừng",UiStyle.text(owner),false);icon(bar,PlayerIconButton.CLOSE,null,"Đóng",UiStyle.text(owner),false);
        BottomNavigationView navigation=new BottomNavigationView(UiStyle.material(owner));navigation.setBackgroundColor(UiStyle.surface(owner));
        navigation.setLabelVisibilityMode(com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED);
        navigation.setItemHorizontalTranslationEnabled(false);navigation.setItemIconSize(dp(UiAppearance.iconDp(owner)));
        ColorStateList tint=new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{UiStyle.accent(owner),UiStyle.secondary(owner)});
        navigation.setItemTextColor(tint);navigation.setItemIconTintList(tint);
        String[] names={"Khám phá","Theo dõi","Thư viện","Cá nhân"};
        for(int i=0;i<names.length;i++)if(i!=2)navigation.getMenu().add(0,i+1,i,names[i]).setIcon(UiAppearance.navigationIcon(owner,i));
        navigation.setSelectedItemId(nav+1);navigation.setOnItemSelectedListener(item->{nav=item.getItemId()-1;return true;});
        sample.addView(navigation,new LayoutParams(-1,dp(UiStyle.COMPACT_NAV)));
    }
    private void demoRow(LinearLayout card,String title,String desc,String symbol){
        View v=SettingsUi.symbolRow(card,title,desc,symbol,()->{});v.setClickable(false);v.setFocusable(false);
    }
    private void settings(){
        label(sample,"Lồng tiếng và phụ đề",13,true);
        LinearLayout card=SettingsUi.card(sample);demoRow(card,"Dịch thuật","Sáng Tác Việt","translate");
        demoRow(card,"Giọng đọc và đồng bộ","Doanhdoanh · offline","tts");demoRow(card,"Nhận dạng âm thanh","SenseVoice INT8","asr");demoRow(card,"Phụ đề","Kích thước và vị trí","captions");
        label(sample,"Ứng dụng",13,true);
        LinearLayout app=SettingsUi.card(sample);demoRow(app,"Dữ liệu và bộ nhớ","","storage");demoRow(app,"Runtime và model","","runtime");demoRow(app,"Giao diện","","appearance");demoRow(app,"Chẩn đoán","","diagnostics");demoRow(app,"Thông tin ứng dụng","","about");
    }
    private void dialogs(){
        LinearLayout card=SettingsUi.card(sample);
        MaterialSwitch example=new MaterialSwitch(UiStyle.material(owner));example.setText("Hiển thị phụ đề");SettingsUi.decorateSwitch(example);example.setChecked(state!=1);int accent=UiStyle.accent(owner);example.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{UiAppearance.onPrimary(owner),UiStyle.inactive(owner)}));example.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,UiStyle.surface(owner)}));card.addView(example);
        label(card,"Âm lượng mẫu",UiAppearance.textSp(owner),false);
        com.google.android.material.slider.Slider slider=UiStyle.slider(owner,0,100,65);slider.setThumbTintList(ColorStateList.valueOf(accent));slider.setTrackActiveTintList(ColorStateList.valueOf(accent));card.addView(slider,new LayoutParams(-1,-2));
        SettingsUi.menuCard(card,"Tự động","Ưu tiên CC","captions",true,true,null);
        SettingsUi.menuCard(card,"Nhận dạng ASR","","asr",true,false,null);
        SettingsUi.symbolRow(card,"Tốc độ phát","Lựa chọn dạng lưới","playback_speed",()->UiDialogs.menu(owner).setTitle("Tốc độ phát · xem trước").columns(4)
            .setSingleChoiceItems(new String[]{"0.5×","0.75×","1× · Bình thường","1.25×","1.5×","1.75×","2×"},2,(d,i)->{}).show());
        SettingsUi.symbolRow(card,"Mở menu thử","Material BottomSheetDialog","icon_pack",()->UiDialogs.menu(owner).setTitle("Chọn bộ icon · xem trước")
            .setSingleChoiceItems(new String[]{"BiliDub Original","Material Symbols Rounded","Material Symbols Outlined","Material Symbols Sharp","Lucide"},0,(d,i)->d.dismiss()).setNegativeButton("Đóng",null).show());
        SettingsUi.symbolRow(card,"Mở hộp thoại thử","Material AlertDialog","about",()->UiDialogs.alert(owner).setTitle("Hộp thoại mẫu")
            .setMessage("Màu và typography hiện tại. Không thay đổi cài đặt hoặc dữ liệu.").setPositiveButton("Đóng",null).show());
    }
    private void swatches(){
        LinearLayout palette=row(sample);int[] colors={UiStyle.accent(owner),UiStyle.surface(owner),UiStyle.bg(owner),UiStyle.inactive(owner)};
        String[] names={"Chính","Bề mặt","Nền","Tắt"};
        for(int i=0;i<colors.length;i++){
            LinearLayout item=SettingsUi.column(owner);View swatch=new View(owner);swatch.setBackground(UiStyle.rounded(owner,colors[i],8));swatch.setContentDescription(names[i]);
            item.addView(swatch,new LayoutParams(-1,dp(24)));TextView caption=label(item,names[i],11,true);caption.setGravity(Gravity.CENTER);
            LayoutParams lp=new LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(4),dp(3),0);palette.addView(item,lp);
        }
    }
}
