package io.nmd29.wvttsbridge.infrastructure;

import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import io.nmd29.wvttsbridge.subtitle_asr.AsrModelsActivity;
import io.nmd29.wvttsbridge.catalog.BiliAccountActivity;
import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.history_storage.CacheOptions;
import io.nmd29.wvttsbridge.narration.CueMergePolicy;
import io.nmd29.wvttsbridge.history_storage.HistoryOptions;
import io.nmd29.wvttsbridge.playback.MediaMode;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.player_ui.PlayerDialogs;
import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.runtime.RuntimeManagerActivity;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.narration.SpeechTextOptions;
import io.nmd29.wvttsbridge.playback.StreamQuality;
import io.nmd29.wvttsbridge.narration.TranslationOptions;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.catalog.XAccountOptions;
import io.nmd29.wvttsbridge.R;
import android.app.Activity;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.button.MaterialButton;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;


/** Lightweight reusable platform-widget home content. */
public final class HomePanel {
    public final Activity a; public final ScrollView view; public final LinearLayout body;
    final TextView translationFeedback,ttsFeedback;
    public final TextView translator,engine,voice,account,xAccount;
    private final TextView profile,asrSummary,translationSummary,voiceSummary;
    private final LinearLayout dashboard,menu,systemTts;
    private LinearLayout target,activePage,toolsBox;
    private View[] menuNodes,dashboardNodes,toolNodes;
    private final java.util.List<LinearLayout> categoryRows=new java.util.ArrayList<>(),optionRows=new java.util.ArrayList<>();
    private int extraInset;
    private final java.util.Map<String,View[]> settingsNodes=new java.util.LinkedHashMap<>();
    private final java.util.Map<String,ViewGroup> settingsParents=new java.util.LinkedHashMap<>();
    private View rowView(TextView value){return (View)value.getParent();}
    private void register(String surface,ViewGroup parent,View... nodes){settingsNodes.put(surface,nodes);settingsParents.put(surface,parent);}
    private int menuScroll;
    final Slider ttsVolume,videoVolume;final TextView ttsLabel,videoLabel;
    private final PreferenceStore prefs;
    private final int accent;
    private final MaterialSwitch autoPip,backgroundAudio,deepDiagnostics,adaptiveSlow,duckVideo,defaultCaptions;
    private final TextView defaultMode,defaultQuality,xQuality,decoder,miniStyle,mergeStyle,captionStyle;
    private static final String[] DECODERS={"Tự động","MediaCodec copy","Phần mềm (CPU)"};
    private static final String[] DECODER_VALUES={"auto-safe","mediacodec-copy","no"};
    private static final String[] MINI_STYLES={"Thanh ngang","Cửa sổ di động"};
    private static final String[] MERGE_STYLES={"Tự động","Nói chậm","Bình thường","Nói nhanh","Tùy chỉnh","Tắt"};
    private static final int[] QUALITY_VALUES={StreamQuality.AUTO,127,126,125,120,116,112,80,74,64,32,16,6};
    private static final String[] QUALITY_LABELS={"Tự động","8K","Dolby Vision","HDR","4K","1080p60","1080p+","1080p","720p60","720p","480p","360p","240p"};
    public HomePanel(Activity a,Runnable preview,Runnable translateTest,Runnable studio){
        this.a=a;prefs=new AndroidPreferenceStore(a);
        accent=UiStyle.accent(a);
        view=new ScrollView(a);view.setFillViewport(true);
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(18),dp(16),dp(18));view.addView(body);
        dashboard=column();body.addView(dashboard);
        menu=column();body.addView(menu);menu.setVisibility(View.GONE);target=menu;
        TextView backToProfile=new TextView(a);backToProfile.setText("‹  Cài đặt");backToProfile.setTextSize(24);
        backToProfile.setMinHeight(dp(48));backToProfile.setGravity(Gravity.CENTER_VERTICAL);
        backToProfile.setContentDescription("Quay lại trang cá nhân");clickable(backToProfile,this::back);menu.addView(backToProfile);
        profile=new TextView(a);profile.setTextSize(22);profile.setTypeface(null,Typeface.BOLD);
        profile.setTextColor(accent);profile.setPadding(dp(16),dp(18),dp(16),dp(18));
        profile.setBackground(UiStyle.ripple(a,UiStyle.surface(a),20));dashboard.addView(profile);
        MaterialButton settings=new MaterialButton(UiStyle.material(a));
        settings.setText("Cài đặt");settings.setAllCaps(false);settings.setOnClickListener(v->showSettings());
        dashboard.addView(settings,new LinearLayout.LayoutParams(-1,dp(58)));
        profile.setOnClickListener(x->a.startActivity(new android.content.Intent(a,BiliAccountActivity.class)));
        group("Tài khoản và nền tảng","Bilibili · X");
        section("Bilibili");
        account=row("Tài khoản Bilibili",()->a.startActivity(new android.content.Intent(a,BiliAccountActivity.class)));
        defaultQuality=row("Chất lượng Bilibili mặc định",this::chooseDefaultQuality);register("settings.bilibili",target,rowView(account),rowView(defaultQuality));
        section("X");
        xAccount=row("Tài khoản X",()->XAccountOptions.show(a,this::refresh));
        xQuality=row("Chất lượng X mặc định",this::chooseXQuality);register("settings.x",target,rowView(xAccount),rowView(xQuality));

        group("Trình phát","Chế độ, thu nhỏ, phát nền, âm lượng");
        defaultMode=row("Chế độ phát mặc định",this::chooseDefaultMode);
        decoder=row("Giải mã video",this::chooseDecoder);
        miniStyle=row("Kiểu trình thu nhỏ",this::chooseMiniStyle);register("settings.player",target,rowView(defaultMode),rowView(decoder),rowView(miniStyle));
        section("Phát nền");
        autoPip=toggle("Tự mở cửa sổ nổi khi rời ứng dụng",PreferenceStore.AUTO_PIP);
        backgroundAudio=toggle("Tiếp tục nghe khi tắt màn hình",PreferenceStore.BACKGROUND_AUDIO);register("settings.background",target,autoPip,backgroundAudio);
        section("Âm lượng mặc định");
        LinearLayout playerPage=target,videoBlock=column(),ttsBlock=column();playerPage.addView(videoBlock);playerPage.addView(ttsBlock);
        target=videoBlock;videoLabel=new TextView(a);videoLabel.setTextSize(15);target.addView(videoLabel);
        videoVolume=slider(PreferenceStore.ORIGINAL_VOLUME,videoLabel,"Âm lượng video");
        target=ttsBlock;ttsLabel=new TextView(a);ttsLabel.setTextSize(15);target.addView(ttsLabel);
        ttsVolume=slider(PreferenceStore.VOICE_VOLUME,ttsLabel,"Âm lượng giọng đọc");target=playerPage;
        duckVideo=toggle("Giảm âm video khi TTS đọc",PreferenceStore.DUCK_VIDEO);register("settings.volume",target,videoBlock,ttsBlock,duckVideo);

        translationSummary=group("Dịch thuật","Bộ dịch, model, phong cách");
        translator=row("Bộ dịch",()->TtsChoices.translation(a,this::refresh));
        TextView translationStyle=row("Ngữ cảnh và phong cách dịch",()->TranslationOptions.style(a,this::refresh));translationStyle.setText("Cài đặt");
        LinearLayout translationPage=target,translationTestBlock=column();translationPage.addView(translationTestBlock);target=translationTestBlock;
        row("Thử dịch",translateTest).setText("Kiểm tra");translationFeedback=feedback();target=translationPage;
        register("settings.translation",target,rowView(translator),rowView(translationStyle),translationTestBlock);

        voiceSummary=group("Giọng đọc","Bộ máy TTS, giọng đọc, đồng bộ");
        engine=row("Bộ máy TTS",()->TtsChoices.engines(a,this::refresh));
        voice=row("Giọng đọc",()->TtsChoices.voices(a,this::refresh));
        LinearLayout voicePage=target;systemTts=column();target.addView(systemTts);target=systemTts;
        row("Cài đặt TTS Android",()->TtsChoices.androidSettings(a)).setText("Mở");
        target=voicePage;
        TextView speechRules=row("Xử lý văn bản",()->SpeechTextOptions.show(a,this::refresh));speechRules.setText("Nhạc · lọc · thay thế");
        LinearLayout previewBlock=column();voicePage.addView(previewBlock);target=previewBlock;
        row("Thử TTS",preview).setText("Nghe thử");ttsFeedback=feedback();target=voicePage;
        register("settings.voice",target,rowView(engine),rowView(voice),systemTts,rowView(speechRules),previewBlock);
        section("Đồng bộ");
        mergeStyle=row("Gộp câu TTS",this::chooseMerge);
        adaptiveSlow=toggle("Giảm tốc video khi TTS chậm",PreferenceStore.ADAPTIVE_SLOW);register("settings.sync",target,rowView(mergeStyle),adaptiveSlow);

        asrSummary=category("Nhận dạng âm thanh (ASR)","",()->a.startActivity(new android.content.Intent(a,AsrModelsActivity.class)));

        group("Phụ đề","Hiển thị, kích thước, vị trí");
        defaultCaptions=toggle("Hiển thị phụ đề",PreferenceStore.CAPTIONS);
        captionStyle=row("Kích thước và vị trí",this::chooseCaptionStyle);register("settings.captions",target,defaultCaptions,rowView(captionStyle));

        group("Dữ liệu và bộ nhớ","Lịch sử, runtime, model, cache");
        TextView historyRow=row("Lịch sử xem",()->HistoryOptions.show(a));historyRow.setText("Quản lý");
        TextView runtimeRow=row("Quản lý runtime và model",()->a.startActivity(new android.content.Intent(a,RuntimeManagerActivity.class)));runtimeRow.setText("MPV · Sherpa · eSpeak");
        TextView cacheRow=row("Quản lý bộ nhớ",()->CacheOptions.show(a));cacheRow.setText("Quản lý");
        TextView ramRow=row("Model trong RAM",()->ModelMemory.show(a));ramRow.setText("Nạp / giải phóng");
        register("settings.storage",target,rowView(historyRow),rowView(runtimeRow),rowView(cacheRow),rowView(ramRow));

        TextView appearance=category("Giao diện",UiStyle.THEMES[UiStyle.theme(a)],()->chooseTheme());
        appearance.setTag("theme");
        category("UI Studio · JSON","Bố cục toàn ứng dụng · nhập, xuất, khôi phục",studio);
        group("Chẩn đoán","Nhật ký, kiểm tra lỗi");
        TextView logRow=row("Nhật ký",()->TtsChoices.log(a));logRow.setText("Xem");
        deepDiagnostics=toggle("Chẩn đoán sâu · từ video tiếp theo",PreferenceStore.DEEP_DIAGNOSTICS);register("settings.diagnostics",target,rowView(logRow),deepDiagnostics);
        category("Thông tin ứng dụng","BiliDub · phiên bản và giấy phép",()->{
            String version="";
            try{version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception ignored){}
            new PlayerDialogs.Builder(a).setTitle("BiliDub "+version).setMessage("MPV · Sherpa-ONNX · eSpeak NG · PiperHub")
                .setPositiveButton("Mã nguồn và giấy phép",(d,i)->{try{a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/nmd29io/BiliDub")));}catch(android.content.ActivityNotFoundException missing){Toast.makeText(a,"Không tìm thấy trình duyệt",Toast.LENGTH_SHORT).show();}})
                .setNegativeButton("Đóng",null).show();
        });
        menuNodes=new View[menu.getChildCount()-1];for(int i=0;i<menuNodes.length;i++)menuNodes[i]=menu.getChildAt(i+1);
        applyUiLayout();refresh();
    }
    public void applyInset(int bottom){extraInset=bottom;int pad=dp(UiStyle.uiNumber(a,"homePaddingDp"));body.setPadding(pad,dp(18),pad,dp(18)+extraInset);}
    public void applyUiLayout(){
        applyInset(extraInset);
        if(menuNodes!=null)UiStyle.orderViews(menu,"home.settings",menuNodes);
        if(dashboardNodes!=null)UiStyle.orderViews(dashboard,"home.dashboard",dashboardNodes);
        if(toolNodes!=null)UiStyle.orderViews(toolsBox,"home.tools",toolNodes);
        for(String surface:settingsNodes.keySet())UiStyle.orderViews(settingsParents.get(surface),surface,settingsNodes.get(surface));
        int radius=UiStyle.uiNumber(a,"homeCategoryRadiusDp"),min=dp(UiStyle.uiNumber(a,"homeCategoryMinDp"));
        for(LinearLayout row:categoryRows){row.setBackground(UiStyle.ripple(a,UiStyle.surface(a),radius));row.setMinimumHeight(min);}
        for(LinearLayout row:optionRows)row.setMinimumHeight(dp(UiStyle.uiNumber(a,"homeRowMinDp")));
        profile.setBackground(UiStyle.ripple(a,UiStyle.surface(a),radius+4));
        if(toolNodes!=null)for(View v:toolNodes)v.setBackground(UiStyle.ripple(a,UiStyle.surface(a),radius+2));
    }
    public void addShelf(View shelf){dashboard.addView(shelf);
        toolsBox=column();dashboard.addView(toolsBox);
        TextView heading=new TextView(a);heading.setText("Công cụ");heading.setTextSize(21);
        heading.setTypeface(null,Typeface.BOLD);heading.setPadding(0,dp(20),0,dp(6));toolsBox.addView(heading);
        shortcut("Giọng đọc và đồng bộ",voiceSummary);
        shortcut("Dịch thuật",translationSummary);
        shortcut("Nhận dạng âm thanh",asrSummary);
        dashboardNodes=new View[]{dashboard.getChildAt(0),dashboard.getChildAt(1),shelf,toolsBox};
        toolNodes=new View[]{toolsBox.getChildAt(1),toolsBox.getChildAt(2),toolsBox.getChildAt(3)};
        applyUiLayout();
    }
    private void shortcut(String label,TextView summary){
        TextView b=new TextView(a);b.setText(label+"   ›");b.setTextSize(16);
        b.setPadding(dp(16),dp(16),dp(16),dp(16));b.setBackground(UiStyle.ripple(a,UiStyle.surface(a),18));
        b.setOnClickListener(v->{showSettings();((View)summary.getParent().getParent()).performClick();});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);toolsBox.addView(b,lp);
    }
    public void showSettings(){
        if(dashboard.getVisibility()!=View.VISIBLE)return;
        UiStyle.transition(body);dashboard.setVisibility(View.GONE);menu.setVisibility(View.VISIBLE);view.scrollTo(0,0);
    }
    private void chooseTheme(){
        UiStyle.show(a,new com.google.android.material.dialog.MaterialAlertDialogBuilder(UiStyle.material(a)).setTitle("Giao diện").setSingleChoiceItems(UiStyle.THEMES,UiStyle.theme(a),(d,i)->{
            d.dismiss();if(i==UiStyle.theme(a))return;
            prefs.edit().put(PreferenceStore.THEME,i).apply();
            TextView summary=menu.findViewWithTag("theme");summary.setText(UiStyle.THEMES[i]);
            Toast.makeText(a,"Áp dụng khi mở lại ứng dụng",Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Hủy",null).create());
    }
    private LinearLayout column(){LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);return box;}
    private TextView category(String label,String description,Runnable action){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(66));row.setPadding(dp(12),dp(10),dp(12),dp(10));
        LinearLayout info=column();TextView name=new TextView(a);name.setText(label);name.setTextSize(17);info.addView(name);
        TextView summary=new TextView(a);summary.setText(description);summary.setTextSize(13);summary.setAlpha(.78f);summary.setPadding(0,dp(3),0,0);summary.setMaxLines(2);info.addView(summary);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));chevron(row);clickable(row,action);row.setBackground(UiStyle.ripple(a,UiStyle.surface(a),16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);menu.addView(row,lp);categoryRows.add(row);return summary;
    }
    private TextView group(String name,String description){
        LinearLayout page=column();page.setVisibility(View.GONE);body.addView(page);
        TextView back=new TextView(a);back.setText("‹  "+name);back.setTextSize(20);back.setTypeface(null,Typeface.BOLD);
        back.setGravity(Gravity.CENTER_VERTICAL);back.setMinHeight(dp(48));back.setContentDescription("Quay lại cài đặt · "+name);
        clickable(back,this::back);page.addView(back);
        target=page;return category(name,description,()->open(page));
    }
    private void open(LinearLayout page){
        if(activePage!=null)return;UiStyle.transition(body);menuScroll=view.getScrollY();activePage=page;menu.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);
        refresh();view.scrollTo(0,0);view.post(()->{if(activePage==page)view.scrollTo(0,0);});
    }
    public boolean back(){
        if(activePage==null){
            if(menu.getVisibility()!=View.VISIBLE)return false;
            UiStyle.transition(body);menu.setVisibility(View.GONE);dashboard.setVisibility(View.VISIBLE);view.scrollTo(0,0);return true;
        }
        UiStyle.transition(body);activePage.setVisibility(View.GONE);activePage=null;menu.setVisibility(View.VISIBLE);
        refresh();view.post(()->{if(activePage==null)view.scrollTo(0,menuScroll);});return true;
    }
    private int dp(int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private MaterialSwitch toggle(String label,PreferenceStore.Key<Boolean> key){MaterialSwitch b=new MaterialSwitch(UiStyle.material(a));b.setText(label);b.setMinHeight(dp(48));b.setChecked(prefs.get(key));b.setOnCheckedChangeListener((v,c)->{if(c!=prefs.get(key))prefs.edit().put(key,c).apply();});target.addView(b);return b;}
    private void chooseDefaultMode(){
        new PlayerDialogs.Builder(a).setTitle("Chế độ phát mặc định · video sau").setSingleChoiceItems(new String[]{"Video + TTS","Âm thanh + TTS","Chỉ TTS"},MediaMode.read(prefs.get(PreferenceStore.MEDIA_MODE)).ordinal(),(d,i)->{
            prefs.edit().put(PreferenceStore.MEDIA_MODE,MediaMode.values()[i].name()).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseDefaultQuality(){
        int pref=prefs.get(PreferenceStore.VIDEO_QUALITY),checked=-1;
        for(int i=0;i<QUALITY_VALUES.length;i++)if(QUALITY_VALUES[i]==pref)checked=i;
        String[] entries=QUALITY_LABELS.clone();entries[0]="Tự động · tốt nhất theo tài khoản";
        new PlayerDialogs.Builder(a).setTitle("Yêu cầu chất lượng · video sau").setSingleChoiceItems(entries,checked,(d,i)->{
            prefs.edit().put(PreferenceStore.VIDEO_QUALITY,QUALITY_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseXQuality(){
        new PlayerDialogs.Builder(a).setTitle("Chất lượng X · video sau").setSingleChoiceItems(new String[]{"Tốt nhất có sẵn","Tiết kiệm dữ liệu · bản MP4 thấp nhất"},prefs.get(PreferenceStore.X_LOW_QUALITY)?1:0,(d,i)->{
            prefs.edit().put(PreferenceStore.X_LOW_QUALITY,i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private int decoderIndex(){return Math.max(0,java.util.Arrays.asList(DECODER_VALUES).indexOf(prefs.get(PreferenceStore.DECODER)));}
    private void chooseDecoder(){
        new PlayerDialogs.Builder(a).setTitle("Giải mã video").setSingleChoiceItems(DECODERS,decoderIndex(),(d,i)->{
            prefs.edit().put(PreferenceStore.DECODER,DECODER_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseMiniStyle(){
        new PlayerDialogs.Builder(a).setTitle("Kiểu trình thu nhỏ").setSingleChoiceItems(MINI_STYLES,prefs.get(PreferenceStore.FLOATING_MINI)?1:0,(d,i)->{
            prefs.edit().put(PreferenceStore.FLOATING_MINI,i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private CueMergePolicy merge(){return new CueMergePolicy(prefs.get(PreferenceStore.MERGE_MODE),prefs.get(PreferenceStore.MERGE_GAP),prefs.get(PreferenceStore.MERGE_SPAN));}
    private void chooseMerge(){
        CueMergePolicy current=merge();
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(18),dp(8),dp(18),0);
        Spinner mode=new Spinner(a);mode.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,MERGE_STYLES));mode.setSelection(current.mode);box.addView(mode);
        LinearLayout custom=new LinearLayout(a);custom.setOrientation(1);box.addView(custom);
        TextView gapLabel=new TextView(a),spanLabel=new TextView(a);
        SeekBar gap=new SeekBar(a);gap.setMax(14);gap.setProgress(current.gapMs/100-1);
        SeekBar span=new SeekBar(a);span.setMax(10);span.setProgress(current.maxSeconds-2);
        custom.addView(gapLabel);custom.addView(gap);custom.addView(spanLabel);custom.addView(span);
        Runnable update=()->{gapLabel.setText("Khoảng cách tối đa · "+((gap.getProgress()+1)/10f)+"s");spanLabel.setText("Độ dài tối đa · "+(span.getProgress()+2)+"s");custom.setVisibility(mode.getSelectedItemPosition()==CueMergePolicy.CUSTOM?View.VISIBLE:View.GONE);};
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){update.run();}};
        gap.setOnSeekBarChangeListener(listener);span.setOnSeekBarChangeListener(listener);
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int i,long id){update.run();}});update.run();
        new PlayerDialogs.Builder(a).setTitle("Gộp câu TTS").setView(box).setPositiveButton("Áp dụng",(d,w)->{
            CueMergePolicy next=new CueMergePolicy(mode.getSelectedItemPosition(),(gap.getProgress()+1)*100,span.getProgress()+2);
            prefs.edit().put(PreferenceStore.MERGE_MODE,next.mode).put(PreferenceStore.MERGE_GAP,next.gapMs).put(PreferenceStore.MERGE_SPAN,next.maxSeconds).apply();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseCaptionStyle(){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),0);
        preferenceSlider(box,"Cỡ phụ đề",PreferenceStore.CAPTION_SIZE,12,30);
        preferenceSlider(box,"Cách đáy video (%)",PreferenceStore.CAPTION_OFFSET,0,35);
        new PlayerDialogs.Builder(a).setTitle("Kiểu phụ đề").setView(box).setPositiveButton("Xong",(d,i)->refresh()).setOnDismissListener(d->refresh()).show();
    }
    private void preferenceSlider(LinearLayout box,String label,PreferenceStore.Key<Integer> key,int min,int max){
        int value=Math.max(min,Math.min(max,prefs.get(key)));TextView title=new TextView(a);title.setText(label+" · "+value);box.addView(title);
        SeekBar slider=new SeekBar(a);slider.setMax(max-min);slider.setProgress(value-min);box.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user){int next=min+p;title.setText(label+" · "+next);prefs.edit().put(key,next).apply();}}});
    }
    private void section(String name){TextView t=new TextView(a);t.setText(name);t.setTextSize(13);t.setTextColor(accent);t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(16),0,dp(4));target.addView(t);}
    private void divider(LinearLayout parent){View v=new View(a);v.setBackgroundColor(0x33777777);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(5);p.bottomMargin=dp(5);parent.addView(v,p);}
    private void chevron(LinearLayout r){TextView v=new TextView(a);v.setText("  ›");v.setTextSize(23);r.addView(v);}
    private void clickable(View v,Runnable call){
        android.util.TypedValue attr=new android.util.TypedValue();
        if(a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,attr,true))v.setBackgroundResource(attr.resourceId);
        v.setOnClickListener(x->call.run());v.setFocusable(true);
    }
    private TextView row(String label,Runnable call){
        LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(52));r.setPadding(0,dp(5),0,dp(5));
        TextView l=new TextView(a);l.setText(label);l.setTextSize(16);r.addView(l,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=new TextView(a);value.setTextSize(14);value.setMaxLines(2);value.setGravity(Gravity.END);r.addView(value,new LinearLayout.LayoutParams(0,-2,1));
        chevron(r);clickable(r,call);target.addView(r);divider(target);optionRows.add(r);return value;
    }
    private Slider slider(PreferenceStore.Key<Integer> key,TextView label,String name){
        Slider b=new Slider(UiStyle.material(a));b.setContentDescription(name);
        b.setValueTo(100);b.setStepSize(1);b.setValue(Math.max(0,Math.min(100,prefs.get(key))));
        b.setLabelFormatter(value->Math.round(value)+"%");target.addView(b);
        b.addOnChangeListener((bar,value,user)->{
            int progress=Math.round(value);label.setText(name+" · "+progress+"%");
            if(user)prefs.edit().put(key,progress).apply();
        });
        return b;
    }
    private TextView feedback(){TextView t=new TextView(a);t.setTextSize(13);t.setPadding(0,0,0,dp(8));t.setVisibility(View.GONE);target.addView(t);return t;}
    private void message(TextView target,String text){target.setText(text);target.setVisibility(text==null||text.isEmpty()?View.GONE:View.VISIBLE);}
    public void translationMessage(String text){message(translationFeedback,text);}
    public void message(String text){message(ttsFeedback,text);}
    public void refresh(){deepDiagnostics.setChecked(prefs.get(PreferenceStore.DEEP_DIAGNOSTICS));autoPip.setChecked(prefs.get(PreferenceStore.AUTO_PIP));backgroundAudio.setChecked(prefs.get(PreferenceStore.BACKGROUND_AUDIO));account.setText(BiliAccountStore.label(a));profile.setText("Bilibili  ›\n" + account.getText());xAccount.setText(XAccountOptions.label(a));xQuality.setText(prefs.get(PreferenceStore.X_LOW_QUALITY)?"Tiết kiệm dữ liệu":"Tốt nhất");try{Settings cfg=Settings.load(a.getFilesDir());translator.setText(cfg.translationLabel()+("stv".equals(cfg.provider)&&cfg.translate&&cfg.stvDoh?" · DNS Cloudflare":""));}catch(Exception e){translator.setText("Lỗi cài đặt");}
        engine.setText(TtsChoices.engineLabel(a));voice.setText(TtsChoices.voiceLabel(a));
        systemTts.setVisibility(PiperModels.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))?View.GONE:View.VISIBLE);
        translationSummary.setText(translator.getText());voiceSummary.setText(engine.getText()+" · "+voice.getText());
        asrSummary.setText(AsrConfig.read(a).summary(a));
        defaultMode.setText(MediaMode.read(prefs.get(PreferenceStore.MEDIA_MODE)).label);
        int qn=prefs.get(PreferenceStore.VIDEO_QUALITY);defaultQuality.setText(qn==StreamQuality.AUTO?"Tự động":StreamQuality.label(qn,0));
        decoder.setText(DECODERS[decoderIndex()]);miniStyle.setText(MINI_STYLES[prefs.get(PreferenceStore.FLOATING_MINI)?1:0]);mergeStyle.setText(MERGE_STYLES[merge().mode]);
        adaptiveSlow.setChecked(prefs.get(PreferenceStore.ADAPTIVE_SLOW));duckVideo.setChecked(prefs.get(PreferenceStore.DUCK_VIDEO));defaultCaptions.setChecked(prefs.get(PreferenceStore.CAPTIONS));
        captionStyle.setText(prefs.get(PreferenceStore.CAPTION_SIZE)+" sp · "+prefs.get(PreferenceStore.CAPTION_OFFSET)+"%");
        int origin=prefs.get(PreferenceStore.ORIGINAL_VOLUME),dub=prefs.get(PreferenceStore.VOICE_VOLUME);
        videoVolume.setValue(Math.max(0,Math.min(100,origin)));videoLabel.setText("Âm lượng video · "+origin+"%");
        ttsVolume.setValue(Math.max(0,Math.min(100,dub)));ttsLabel.setText("Âm lượng giọng đọc · "+dub+"%");
    }
}

