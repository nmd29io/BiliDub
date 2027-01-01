package io.nmd29.wvttsbridge.infrastructure;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import io.nmd29.wvttsbridge.runtime.ModelManager;
import io.nmd29.wvttsbridge.catalog.BiliAccountActivity;
import io.nmd29.wvttsbridge.catalog.BiliAccountStore;
import io.nmd29.wvttsbridge.history_storage.CacheOptions;
import io.nmd29.wvttsbridge.narration.CueMergePolicy;
import io.nmd29.wvttsbridge.history_storage.HistoryOptions;
import io.nmd29.wvttsbridge.runtime.ModelMemory;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.VietTinyModels;

import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.player_ui.PlayerIconButton;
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
    public final Activity a; public final ScrollView view; public final LinearLayout body,root;
    final TextView translationFeedback,ttsFeedback;
    private EditText previewText;private PlayerIconButton previewIcon;
    public final TextView translator,engine,voice,account,xAccount;
    private final TextView asrSummary,translationSummary,voiceSummary;
    private final PersonalPanel personal;private final LinearLayout toolbar;private final EditText settingsSearch;
    private final java.util.List<LinearLayout> categories=new java.util.ArrayList<>();
    private final java.util.Map<LinearLayout,LinearLayout> pages=new java.util.HashMap<>();
    private final java.util.Map<LinearLayout,String> pageTitles=new java.util.HashMap<>();
    private int personalScroll;
    private final java.util.List<LinearLayout> categoryGroups=new java.util.ArrayList<>();
    private final java.util.Map<LinearLayout,TextView> groupHeadings=new java.util.HashMap<>();
    private TextView noResults;
    private final LinearLayout dashboard,menu,systemTts;
    private LinearLayout target,activePage,categoryGroup;
    private int menuScroll;private boolean xPlatform,webPlatform;private Runnable navigationChanged=()->{};
    final Slider ttsVolume,videoVolume;final TextView ttsLabel,videoLabel;
    private final PreferenceStore prefs;
    private final int accent;
    private final MaterialSwitch autoPip,backgroundAudio,deepDiagnostics,adaptiveSlow,duckVideo,defaultCaptions,saveHistory;
    private final TextView defaultQuality,xQuality,decoder,miniStyle,mergeStyle,captionStyle;
    private final FrameLayout miniPreview;private final TextView miniSample;
    private static final String[] DECODERS={"Tự động","MediaCodec copy","Phần mềm (CPU)"};
    private static final String[] DECODER_VALUES={"auto-safe","mediacodec-copy","no"};
    private static final String[] MINI_STYLES={"Thanh ngang","Cửa sổ di động"};
    private static final String[] MERGE_STYLES={"Tự động","Nói chậm","Bình thường","Nói nhanh","Tùy chỉnh","Tắt"};
    private static final int[] QUALITY_VALUES={StreamQuality.AUTO,127,126,125,120,116,112,80,74,64,32,16,6};
    private static final String[] QUALITY_LABELS={"Tự động","8K","Dolby Vision","HDR","4K","1080p60","1080p+","1080p","720p60","720p","480p","360p","240p"};
    public HomePanel(Activity a,Runnable preview,Runnable translateTest,java.util.function.Consumer<String> samplePreview){
        this.a=a;prefs=new AndroidPreferenceStore(a);
        accent=UiStyle.accent(a);
        root=SettingsUi.column(a);UiStyle.retainPalette(root);toolbar=SettingsUi.toolbar(a,"Cài đặt",this::back);toolbar.setVisibility(View.GONE);root.addView(toolbar);
        view=new ScrollView(a);view.setFillViewport(true);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        body=SettingsUi.column(a);SettingsUi.contentPadding(body,0);view.addView(body);
        personal=new PersonalPanel(a);dashboard=personal.view;body.addView(dashboard);
        menu=column();body.addView(menu);menu.setVisibility(View.GONE);target=menu;
        settingsSearch=UiStyle.input(a);settingsSearch.setSingleLine(true);settingsSearch.setHint("Tìm kiếm cài đặt");UiStyle.field(settingsSearch);settingsSearch.setTextSize(15);menu.addView(UiStyle.clearableSearch(settingsSearch));
        settingsSearch.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int count){filterSettings(s.toString());}
            public void afterTextChanged(android.text.Editable e){}
        });
        groupHeading("Tài khoản và phát video");
        group("Tài khoản và nền tảng","Bilibili · X");
        section("Bilibili");
        account=row("Tài khoản Bilibili",()->a.startActivity(new android.content.Intent(a,BiliAccountActivity.class)));
        section("X");
        xAccount=row("Tài khoản X",()->XAccountOptions.settings(a,this::refresh));

        group("Trình phát","Chất lượng, giải mã, thu nhỏ, phát nền");
        section("Chất lượng mặc định");
        defaultQuality=row("Bilibili",this::chooseDefaultQuality);
        xQuality=row("X",this::chooseXQuality);
        section("Video và thu nhỏ");
        decoder=row("Giải mã video",this::chooseDecoder);
        miniStyle=row("Kiểu trình thu nhỏ",this::chooseMiniStyle);
        miniPreview=new FrameLayout(a);miniPreview.setBackground(UiStyle.rounded(a,UiStyle.bg(a),12));target.addView(miniPreview,new LinearLayout.LayoutParams(-1,dp(100)));
        miniSample=SettingsUi.label(a,"▶  Video",13,false);miniSample.setGravity(Gravity.CENTER);miniSample.setBackground(UiStyle.rounded(a,UiStyle.surface(a),10));miniPreview.addView(miniSample,new FrameLayout.LayoutParams(-1,dp(36),Gravity.BOTTOM));
        section("Phát nền");
        autoPip=toggle("Tự mở cửa sổ nổi khi rời ứng dụng",PreferenceStore.AUTO_PIP);
        backgroundAudio=toggle("Tiếp tục nghe khi tắt màn hình",PreferenceStore.BACKGROUND_AUDIO);
        groupHeading("Lồng tiếng và phụ đề");

        translationSummary=group("Dịch thuật","Bộ dịch, model, phong cách");
        translator=row("Bộ dịch",()->TtsChoices.translation(a,this::refresh));
        row("Quản lý model dịch",()->a.startActivity(ModelManager.intent(a,ModelManager.Page.TRANSLATION))).setText("Mở");
        row("Ngữ cảnh và phong cách dịch",()->TranslationOptions.style(a,this::refresh)).setText("Cài đặt");
        row("Thử dịch",translateTest).setText("Kiểm tra");translationFeedback=feedback();

        voiceSummary=group("Giọng đọc và đồng bộ","Bộ máy TTS, giọng đọc, đồng bộ");
        section("Giọng đang sử dụng");
        engine=row("Bộ máy TTS",()->TtsChoices.engines(a,this::refresh));
        voice=row("Giọng đọc",()->TtsChoices.voices(a,this::refresh,preview));
        LinearLayout voicePage=target;systemTts=column();target.addView(systemTts);target=systemTts;
        row("Cài đặt TTS Android",()->TtsChoices.androidSettings(a)).setText("Mở");
        target=voicePage;
        row("Xử lý văn bản",()->SpeechTextOptions.show(a,this::refresh)).setText("Nhạc · lọc · thay thế");
        SettingsUi.symbolRow(target,"Từ điển phát âm TTS","NghiTTS · tùy chỉnh cách đọc","dictionary",()->SpeechTextOptions.dictionary(a,samplePreview));
        addTtsPreview(samplePreview);ttsFeedback=feedback();
        section("Âm lượng mặc định");
        videoLabel=UiStyle.textView(a);videoLabel.setTextSize(15);target.addView(videoLabel);
        videoVolume=slider(PreferenceStore.ORIGINAL_VOLUME,videoLabel,"Âm lượng video");
        ttsLabel=UiStyle.textView(a);ttsLabel.setTextSize(15);target.addView(ttsLabel);
        ttsVolume=slider(PreferenceStore.VOICE_VOLUME,ttsLabel,"Âm lượng giọng đọc");
        duckVideo=toggle("Giảm âm video khi TTS đọc",PreferenceStore.DUCK_VIDEO);

        section("Đồng bộ");
        mergeStyle=row("Gộp câu TTS",this::chooseMerge);
        adaptiveSlow=toggle("Giảm tốc video khi TTS chậm",PreferenceStore.ADAPTIVE_SLOW);

        asrSummary=category("Nhận dạng âm thanh (ASR)","",()->a.startActivity(ModelManager.intent(a,ModelManager.Page.ASR)));

        group("Phụ đề","Hiển thị, kích thước, vị trí");
        defaultCaptions=toggle("Hiển thị phụ đề",PreferenceStore.CAPTIONS);
        captionStyle=row("Kích thước và vị trí",this::chooseCaptionStyle);

        groupHeading("Ứng dụng");
        group("Dữ liệu và bộ nhớ","Lịch sử, cache");
        saveHistory=HistoryOptions.addTo(target);
        row("Quản lý bộ nhớ",()->CacheOptions.show(a)).setText("Quản lý");
        category("Runtime và model","MPV · Sherpa · eSpeak",()->a.startActivity(new android.content.Intent(a,RuntimeManagerActivity.class)));

        group("Giao diện","Chủ đề · bảng màu · icon · chuyển động",false);
        io.nmd29.wvttsbridge.shell.UiAppearance.populate(a,target);
        group("Chẩn đoán","Nhật ký, kiểm tra lỗi");
        row("Nhật ký",()->TtsChoices.log(a)).setText("Xem");
        deepDiagnostics=toggle("Chẩn đoán sâu · từ video tiếp theo",PreferenceStore.DEEP_DIAGNOSTICS);
        category("Thông tin ứng dụng","BiliDub · phiên bản và giấy phép",()->{
            String version="";
            try{version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception ignored){}
            UiDialogs.alert(a).setTitle("BiliDub "+version).setMessage("MPV · Sherpa-ONNX · eSpeak NG · PiperHub")
                .setPositiveButton("Mã nguồn và giấy phép",(d,i)->{try{a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/nmd29io/BiliDub")));}catch(android.content.ActivityNotFoundException missing){Toast.makeText(a,"Không tìm thấy trình duyệt",Toast.LENGTH_SHORT).show();}})
                .setNegativeButton("Đóng",null).show();
        });
        noResults=SettingsUi.label(a,"Không tìm thấy cài đặt",15,true);noResults.setPadding(dp(8),dp(12),dp(8),0);noResults.setVisibility(View.GONE);menu.addView(noResults);
        refresh();
    }
    public void contentInset(int extraBottom){SettingsUi.contentPadding(body,extraBottom);}
    public void addShelf(View shelf){personal.setLibrary(shelf);}
    public void platform(boolean x,boolean web){xPlatform=x;webPlatform=web;personal.platform(x,web);}
    public void onNavigationChanged(Runnable r){navigationChanged=r;}
    public boolean settingsOpen(){return dashboard.getVisibility()!=View.VISIBLE;}
    public void showSettings(){
        if(settingsOpen())return;
        personalScroll=view.getScrollY();UiStyle.transition(body);dashboard.setVisibility(View.GONE);menu.setVisibility(View.VISIBLE);toolbar.setVisibility(View.VISIBLE);SettingsUi.title(toolbar,"Cài đặt");
        settingsSearch.setText("");root.setFocusableInTouchMode(true);root.requestFocus();view.scrollTo(0,0);navigationChanged.run();
    }
    public String settingsRoute(){return settingsOpen()?(activePage==null?"":pageTitles.get(activePage)):null;}
    public void restoreSettingsRoute(String route){
        if(route==null)return;showSettings();
        for(java.util.Map.Entry<LinearLayout,String> entry:pageTitles.entrySet())if(route.equals(entry.getValue())){open(entry.getKey());return;}
    }
    private LinearLayout column(){return SettingsUi.column(a);}
    private void groupHeading(String name){TextView title=SettingsUi.section(menu,name);categoryGroup=SettingsUi.card(menu);categoryGroups.add(categoryGroup);groupHeadings.put(categoryGroup,title);}
    private int categoryIcon(String label){
        if(label.startsWith("Tài khoản"))return PlayerIconButton.USER_CHECK;
        if(label.startsWith("Trình"))return PlayerIconButton.PLAY;
        if(label.startsWith("Giọng"))return PlayerIconButton.HEADPHONES;
        if(label.startsWith("Dịch"))return PlayerIconButton.TRANSLATE;
        if(label.startsWith("Nhận"))return PlayerIconButton.MIC;
        if(label.startsWith("Phụ"))return PlayerIconButton.CAPTIONS;
        if(label.startsWith("Dữ liệu"))return PlayerIconButton.BOOKMARK;
        if(label.startsWith("Runtime"))return PlayerIconButton.LAYOUT;
        if(label.startsWith("Giao"))return PlayerIconButton.SETTINGS;
        return PlayerIconButton.TRANSCRIPT;
    }
    private TextView category(String label,String description,Runnable action){
        String symbol=label.startsWith("Dữ liệu")?"storage":label.startsWith("Runtime")?"runtime":label.startsWith("Giao")?"appearance":label.startsWith("Chẩn")?"diagnostics":label.startsWith("Thông tin")?"about":label.startsWith("Giọng")?"tts":null;
        LinearLayout row=symbol==null?SettingsUi.actionRow(categoryGroup,label,description,categoryIcon(label),action):SettingsUi.symbolRow(categoryGroup,label,description,symbol,action);categories.add(row);return SettingsUi.value(row);
    }
    private TextView group(String name,String description){return group(name,description,true);}
    private TextView group(String name,String description,boolean card){
        LinearLayout page=column();page.setVisibility(View.GONE);body.addView(page);pageTitles.put(page,name);
        TextView summary=category(name,description,()->open(page));LinearLayout row=(LinearLayout)summary.getParent().getParent();pages.put(row,page);
        target=card?SettingsUi.card(page):page;return summary;
    }
    private static String normalize(String s){return java.text.Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d');}
    private static String searchable(View v){
        if(v instanceof TextView)return ((TextView)v).getText().toString();
        StringBuilder text=new StringBuilder();if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)text.append(' ').append(searchable(g.getChildAt(i)));}return text.toString();
    }
    private void filterSettings(String query){
        String q=normalize(query).trim();boolean any=false;
        for(LinearLayout row:categories){String values=searchable(row)+(pages.containsKey(row)?" "+searchable(pages.get(row)):"");boolean show=q.isEmpty()||normalize(values).contains(q);row.setVisibility(show?View.VISIBLE:View.GONE);any|=show;}
        for(LinearLayout group:categoryGroups){boolean visible=false;for(int i=0;i<group.getChildCount();i++)visible|=group.getChildAt(i).getVisibility()==View.VISIBLE;((View)group.getParent()).setVisibility(visible?View.VISIBLE:View.GONE);groupHeadings.get(group).setVisibility(visible?View.VISIBLE:View.GONE);}
        if(noResults!=null)noResults.setVisibility(any?View.GONE:View.VISIBLE);
    }
    private void open(LinearLayout page){
        if(activePage!=null)return;UiStyle.transition(body);menuScroll=view.getScrollY();activePage=page;menu.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);SettingsUi.title(toolbar,pageTitles.get(page));
        ((android.view.inputmethod.InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(settingsSearch.getWindowToken(),0);settingsSearch.clearFocus();
        refresh();view.scrollTo(0,0);view.post(()->{if(activePage==page)view.scrollTo(0,0);});
    }
    public boolean back(){
        if(settingsOpen()){
            root.requestFocus();
            ((android.view.inputmethod.InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
        }
        if(activePage==null){
            if(menu.getVisibility()!=View.VISIBLE)return false;
            UiStyle.transition(body);menu.setVisibility(View.GONE);toolbar.setVisibility(View.GONE);dashboard.setVisibility(View.VISIBLE);view.post(()->{if(!settingsOpen())view.scrollTo(0,personalScroll);});navigationChanged.run();return true;
        }
        UiStyle.transition(body);activePage.setVisibility(View.GONE);activePage=null;menu.setVisibility(View.VISIBLE);SettingsUi.title(toolbar,"Cài đặt");
        refresh();view.post(()->{if(activePage==null)view.scrollTo(0,menuScroll);});return true;
    }
    private int dp(int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private MaterialSwitch toggle(String label,PreferenceStore.Key<Boolean> key){MaterialSwitch b=UiStyle.switchControl(a);b.setText(label);SettingsUi.decorateSwitch(b);b.setChecked(prefs.get(key));b.setOnCheckedChangeListener((v,c)->{if(c!=prefs.get(key))prefs.edit().put(key,c).apply();});target.addView(b);return b;}
    private void chooseDefaultQuality(){
        int pref=prefs.get(PreferenceStore.VIDEO_QUALITY),checked=-1;
        for(int i=0;i<QUALITY_VALUES.length;i++)if(QUALITY_VALUES[i]==pref)checked=i;
        String[] entries=QUALITY_LABELS.clone();entries[0]="Tự động · tốt nhất theo tài khoản";
        UiDialogs.menu(a).setTitle("Yêu cầu chất lượng · video sau").setSingleChoiceItems(entries,checked,(d,i)->{
            prefs.edit().put(PreferenceStore.VIDEO_QUALITY,QUALITY_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseXQuality(){
        UiDialogs.menu(a).setTitle("Chất lượng X · video sau").setSingleChoiceItems(new String[]{"Tốt nhất có sẵn","Tiết kiệm dữ liệu · bản MP4 thấp nhất"},prefs.get(PreferenceStore.X_LOW_QUALITY)?1:0,(d,i)->{
            prefs.edit().put(PreferenceStore.X_LOW_QUALITY,i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private int decoderIndex(){return Math.max(0,java.util.Arrays.asList(DECODER_VALUES).indexOf(prefs.get(PreferenceStore.DECODER)));}
    private void chooseDecoder(){
        UiDialogs.menu(a).setTitle("Giải mã video").setSingleChoiceItems(DECODERS,decoderIndex(),(d,i)->{
            prefs.edit().put(PreferenceStore.DECODER,DECODER_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseMiniStyle(){
        UiDialogs.menu(a).setTitle("Kiểu trình thu nhỏ").setSingleChoiceItems(MINI_STYLES,prefs.get(PreferenceStore.FLOATING_MINI)?1:0,(d,i)->{
            prefs.edit().put(PreferenceStore.FLOATING_MINI,i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private CueMergePolicy merge(){return new CueMergePolicy(prefs.get(PreferenceStore.MERGE_MODE),prefs.get(PreferenceStore.MERGE_GAP),prefs.get(PreferenceStore.MERGE_SPAN));}
    private void chooseMerge(){
        CueMergePolicy current=merge();
        UiDialogs.menu(a).setTitle("Gộp câu TTS").setSingleChoiceItems(MERGE_STYLES,current.mode,(d,i)->{
            d.dismiss();if(i==CueMergePolicy.CUSTOM){chooseMergeCustom(current);return;}
            saveMerge(new CueMergePolicy(i,current.gapMs,current.maxSeconds));
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseMergeCustom(CueMergePolicy current){
        LinearLayout box=SettingsUi.column(a);SettingsUi.contentPadding(box,0);
        TextView gapLabel=SettingsUi.label(a,"",15,false),spanLabel=SettingsUi.label(a,"",15,false);
        Slider gap=UiStyle.slider(a,0,14,current.gapMs/100-1),span=UiStyle.slider(a,0,10,current.maxSeconds-2);
        box.addView(gapLabel);box.addView(gap);box.addView(spanLabel);box.addView(span);
        Runnable update=()->{gapLabel.setText("Khoảng cách tối đa · "+((Math.round(gap.getValue())+1)/10f)+"s");spanLabel.setText("Độ dài tối đa · "+(Math.round(span.getValue())+2)+"s");};
        gap.addOnChangeListener((b,p,user)->update.run());span.addOnChangeListener((b,p,user)->update.run());update.run();
        ScrollView content=new ScrollView(a);content.addView(box);
        MaterialButton apply=UiStyle.primaryAction(a);apply.setText("Áp dụng");box.addView(apply);
        com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(a,"Gộp câu TTS · Tùy chỉnh",content,"Hủy",320);
        apply.setOnClickListener(v->{saveMerge(new CueMergePolicy(CueMergePolicy.CUSTOM,(Math.round(gap.getValue())+1)*100,Math.round(span.getValue())+2));dialog.dismiss();});
        UiDialogs.show(a,dialog);
    }
    private void saveMerge(CueMergePolicy next){
        prefs.edit().put(PreferenceStore.MERGE_MODE,next.mode).put(PreferenceStore.MERGE_GAP,next.gapMs).put(PreferenceStore.MERGE_SPAN,next.maxSeconds).apply();refresh();
    }
    private void chooseCaptionStyle(){
        LinearLayout box=SettingsUi.column(a);box.setPadding(dp(20),dp(8),dp(20),0);
        FrameLayout preview=new FrameLayout(a);preview.setBackground(UiStyle.rounded(a,0xff24272a,12));box.addView(preview,new LinearLayout.LayoutParams(-1,dp(156)));
        TextView subtitle=UiStyle.textView(a);subtitle.setText("Đây là phụ đề mẫu");subtitle.setTextColor(android.graphics.Color.WHITE);subtitle.setGravity(Gravity.CENTER);subtitle.setBackgroundColor(0x99000000);
        preview.addView(subtitle,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        Runnable update=()->{subtitle.setTextSize(prefs.get(PreferenceStore.CAPTION_SIZE));FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)subtitle.getLayoutParams();lp.bottomMargin=(int)(dp(156)*prefs.get(PreferenceStore.CAPTION_OFFSET)/100f);subtitle.setLayoutParams(lp);};
        SettingsUi.section(box,"Kích thước và vị trí");update.run();
        preferenceSlider(box,"Cỡ phụ đề",PreferenceStore.CAPTION_SIZE,12,30,update);
        preferenceSlider(box,"Cách đáy video (%)",PreferenceStore.CAPTION_OFFSET,0,35,update);
        UiDialogs.form(a).setTitle("Kiểu phụ đề").setView(box).setPositiveButton("Xong",(d,i)->refresh()).setOnDismissListener(d->refresh()).show();
    }
    private void preferenceSlider(LinearLayout box,String label,PreferenceStore.Key<Integer> key,int min,int max,Runnable update){
        int value=Math.max(min,Math.min(max,prefs.get(key)));TextView title=SettingsUi.label(a,label+" · "+value,15,false);box.addView(title);
        com.google.android.material.slider.Slider slider=UiStyle.slider(a,min,max,value);box.addView(slider);
        slider.addOnChangeListener((b,p,user)->{if(user){int next=Math.round(p);title.setText(label+" · "+next);prefs.edit().put(key,next).apply();update.run();}});
    }
    private void section(String name){
        // Start a separate native card per functional section.
        LinearLayout page=target.getParent() instanceof com.google.android.material.card.MaterialCardView?(LinearLayout)target.getParent().getParent():null;
        if(page!=null&&pageTitles.containsKey(page)){if(target.getChildCount()==0)page.removeView((View)target.getParent());SettingsUi.section(page,name);target=SettingsUi.card(page);}
        else SettingsUi.section(target,name);
    }
    private TextView row(String label,Runnable call){
        return SettingsUi.value(SettingsUi.actionRow(target,label,"",0,call));
    }
    private Slider slider(PreferenceStore.Key<Integer> key,TextView label,String name){
        Slider b=new Slider(UiStyle.material(a));UiStyle.tintWidget(b);b.setContentDescription(name);
        b.setValueTo(100);b.setStepSize(1);b.setValue(Math.max(0,Math.min(100,prefs.get(key))));
        b.setLabelFormatter(value->Math.round(value)+"%");target.addView(b);
        b.addOnChangeListener((bar,value,user)->{
            int progress=Math.round(value);label.setText(name+" · "+progress+"%");
            if(user)prefs.edit().put(key,progress).apply();
        });
        return b;
    }
    private static final String[] PREVIEW_LABELS={"Tiếng Việt","Tiếng Anh","Ký tự đặc biệt","Văn bản hỗn hợp"};
    private static final String[] PREVIEW_SAMPLES={
        "Xin chào, đây là bản thử giọng đọc tiếng Việt.",
        "Hello! How are you today? This is an AI voice test.",
        "@ # $ % & * ( ) — 3.14, 100%, 12:30.",
        "BiliDub, AI, MPV, 1080p, 2×."
    };
    private void addTtsPreview(java.util.function.Consumer<String> play){
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        PlayerIconButton samples=new PlayerIconButton(a,PlayerIconButton.LAYOUT,"Chọn mẫu thử TTS");
        samples.setTextColor(UiStyle.accent(a));row.addView(samples,new LinearLayout.LayoutParams(dp(48),dp(48)));
        previewText=UiStyle.input(a);previewText.setText(PREVIEW_SAMPLES[0]);previewText.setHint("Văn bản thử TTS");previewText.setContentDescription("Văn bản thử TTS");
        UiStyle.field(previewText);previewText.setBackground(UiStyle.rounded(a,UiStyle.bg(a),12));
        previewText.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        previewText.setMaxLines(2);previewText.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        row.addView(previewText,new LinearLayout.LayoutParams(0,-2,1));
        previewIcon=new PlayerIconButton(a,PlayerIconButton.VOLUME,"Nghe thử TTS");previewIcon.appearanceId("tts");previewIcon.setTextColor(UiStyle.accent(a));
        row.addView(previewIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));target.addView(row);
        samples.setOnClickListener(v->UiDialogs.menu(a).setTitle("Mẫu thử TTS").setItems(PREVIEW_LABELS,(d,i)->{
            previewText.setText(PREVIEW_SAMPLES[i]);previewText.setSelection(previewText.length());previewText.clearFocus();
        }).setNegativeButton("Hủy",null).show());
        previewIcon.setOnClickListener(v->play.accept(previewText()));
    }
    public String previewText(){return previewText.getText().toString();}
    public void previewState(boolean active,boolean synthesizing){
        previewIcon.busy(synthesizing);
        previewIcon.setBackground(UiStyle.ripple(a,active?UiStyle.bg(a):android.graphics.Color.TRANSPARENT,24));
        String label=active?"Dừng thử TTS":"Nghe thử TTS";previewIcon.setContentDescription(label);previewIcon.setTooltipText(label);
    }
    private TextView feedback(){TextView t=UiStyle.textView(a);t.setTextSize(13);t.setPadding(0,0,0,dp(8));t.setVisibility(View.GONE);target.addView(t);return t;}
    private void message(TextView target,String text){target.setText(text);target.setVisibility(text==null||text.isEmpty()?View.GONE:View.VISIBLE);}
    public void translationMessage(String text){message(translationFeedback,text);}
    public void message(String text){message(ttsFeedback,text);}
    public void refresh(){HistoryOptions.refresh(saveHistory);deepDiagnostics.setChecked(prefs.get(PreferenceStore.DEEP_DIAGNOSTICS));autoPip.setChecked(prefs.get(PreferenceStore.AUTO_PIP));backgroundAudio.setChecked(prefs.get(PreferenceStore.BACKGROUND_AUDIO));account.setText(BiliAccountStore.label(a));xAccount.setText(XAccountOptions.label(a));personal.refresh();xQuality.setText(prefs.get(PreferenceStore.X_LOW_QUALITY)?"Tiết kiệm dữ liệu":"Tốt nhất");try{Settings cfg=Settings.load(a.getFilesDir());translator.setText(cfg.translationLabel()+(cfg.translate&&!cfg.isOffline()&&(cfg.isApi()?cfg.apiDoh:cfg.stvDoh)?" · DNS Cloudflare":""));}catch(Exception e){translator.setText("Lỗi cài đặt");}
        engine.setText(TtsChoices.engineLabel(a));voice.setText(TtsChoices.voiceLabel(a));
        systemTts.setVisibility(PiperModels.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))||VietTinyModels.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))||io.nmd29.wvttsbridge.runtime.DongLaoRuntime.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))?View.GONE:View.VISIBLE);
        translationSummary.setText(translator.getText());voiceSummary.setText(engine.getText()+" · "+voice.getText());
        asrSummary.setText(AsrConfig.read(a).summary(a));
        int qn=prefs.get(PreferenceStore.VIDEO_QUALITY);defaultQuality.setText(qn==StreamQuality.AUTO?"Tự động":StreamQuality.label(qn,0));
        decoder.setText(DECODERS[decoderIndex()]);miniStyle.setText(MINI_STYLES[prefs.get(PreferenceStore.FLOATING_MINI)?1:0]);
        boolean floating=prefs.get(PreferenceStore.FLOATING_MINI);FrameLayout.LayoutParams sample=(FrameLayout.LayoutParams)miniSample.getLayoutParams();sample.width=floating?dp(144):-1;sample.height=floating?dp(76):dp(36);sample.gravity=Gravity.BOTTOM|(floating?Gravity.END:Gravity.CENTER_HORIZONTAL);sample.setMargins(dp(6),dp(6),dp(6),dp(6));miniSample.setLayoutParams(sample);mergeStyle.setText(MERGE_STYLES[merge().mode]);
        adaptiveSlow.setChecked(prefs.get(PreferenceStore.ADAPTIVE_SLOW));duckVideo.setChecked(prefs.get(PreferenceStore.DUCK_VIDEO));defaultCaptions.setChecked(prefs.get(PreferenceStore.CAPTIONS));
        captionStyle.setText(prefs.get(PreferenceStore.CAPTION_SIZE)+" sp · "+prefs.get(PreferenceStore.CAPTION_OFFSET)+"%");
        int origin=prefs.get(PreferenceStore.ORIGINAL_VOLUME),dub=prefs.get(PreferenceStore.VOICE_VOLUME);
        videoVolume.setValue(Math.max(0,Math.min(100,origin)));videoLabel.setText("Âm lượng video · "+origin+"%");
        ttsVolume.setValue(Math.max(0,Math.min(100,dub)));ttsLabel.setText("Âm lượng giọng đọc · "+dub+"%");
    }
}

