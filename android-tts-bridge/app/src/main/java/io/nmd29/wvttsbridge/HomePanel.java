package io.nmd29.wvttsbridge;
import android.app.Activity;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import android.content.SharedPreferences;

/** Lightweight reusable platform-widget home content. */
final class HomePanel {
    final Activity a; final ScrollView view; final LinearLayout body;
    final TextView translationFeedback,ttsFeedback;
    final TextView translator,engine,voice,account,xAccount,mpvRuntime;
    final SeekBar ttsVolume,videoVolume;final TextView ttsLabel,videoLabel;
    private final SharedPreferences prefs;
    private final int accent;
    private final Switch autoPip,backgroundAudio,deepDiagnostics,adaptiveSlow,duckVideo,defaultCaptions;
    private final TextView defaultMode,defaultQuality,xQuality,decoder,miniStyle,mergeStyle,captionStyle;
    private static final String[] DECODERS={"Tự động","MediaCodec copy","Phần mềm (CPU)"};
    private static final String[] DECODER_VALUES={"auto-safe","mediacodec-copy","no"};
    private static final String[] MINI_STYLES={"Thanh ngang","Cửa sổ di động"};
    private static final String[] MERGE_STYLES={"Tự động","Nói chậm","Bình thường","Nói nhanh","Tùy chỉnh","Tắt"};
    private static final int[] QUALITY_VALUES={StreamQuality.AUTO,127,126,125,120,116,112,80,74,64,32,16,6};
    private static final String[] QUALITY_LABELS={"Tự động","8K","Dolby Vision","HDR","4K","1080p60","1080p+","1080p","720p60","720p","480p","360p","240p"};
    HomePanel(Activity a,Runnable preview,Runnable translateTest){
        this.a=a;prefs=TtsChoices.prefs(a);
        android.util.TypedValue v=new android.util.TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.colorAccent,v,true);accent=v.data;
        view=new ScrollView(a);view.setFillViewport(true);
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(18),dp(16),dp(18));view.addView(body);
        section("Nền tảng");
        account=row("Tài khoản Bilibili",()->a.startActivity(new android.content.Intent(a,BiliAccountActivity.class)));
        defaultQuality=row("Chất lượng Bilibili mặc định",this::chooseDefaultQuality);
        xAccount=row("Tài khoản X",()->XAccountOptions.show(a,this::refresh));
        xQuality=row("Chất lượng X mặc định",this::chooseXQuality);
        row("Lịch sử xem",()->HistoryOptions.show(a)).setText("Quản lý");
        section("Trình phát");
        defaultMode=row("Chế độ phát mặc định",this::chooseDefaultMode);
        decoder=row("Giải mã video",this::chooseDecoder);
        miniStyle=row("Kiểu trình thu nhỏ",this::chooseMiniStyle);
        section("Dịch");
        translator=row("Bộ dịch",()->TtsChoices.translation(a,this::refresh));
        row("Context và phong cách",()->TranslationOptions.style(a,this::refresh)).setText("Cài đặt");
        row("Thử dịch",translateTest).setText("Kiểm tra");translationFeedback=feedback();
        section("Giọng đọc");
        engine=row("Bộ máy TTS",()->TtsChoices.engines(a,this::refresh));
        voice=row("Giọng đọc",()->TtsChoices.voices(a,this::refresh));
        row("Model Piper",()->TtsChoices.piperModels(a)).setText("PiperHub / NghiTTS");
        row("Cài đặt TTS",()->{if(PiperModels.ENGINE.equals(prefs.getString("ttsEngine","")))TtsChoices.piperModels(a);else TtsChoices.androidSettings(a);}).setText("Quản lý");
        row("Xử lý văn bản",()->SpeechTextOptions.show(a,this::refresh)).setText("Nhạc · lọc · thay thế");
        row("Thử TTS",preview).setText("Nghe thử");ttsFeedback=feedback();
        section("Nhận dạng và đồng bộ");
        row("Model ASR",()->a.startActivity(new android.content.Intent(a,AsrModelsActivity.class))).setText("Quản lý");
        mergeStyle=row("Gộp câu TTS",this::chooseMerge);
        adaptiveSlow=toggle("Giảm tốc video khi TTS chậm","adaptiveSlow");
        row("Buffer thích ứng",()->new PlayerDialogs.Builder(a).setTitle("Buffer thích ứng").setMessage("Chuẩn bị câu trước 15–45 giây tùy mật độ lời thoại và tốc độ xử lý.").setPositiveButton("Đóng",null).show()).setText("Tự động · 15–45 giây");
        section("Phụ đề");
        defaultCaptions=toggle("Hiển thị phụ đề","nativeCaptions");
        captionStyle=row("Kích thước và vị trí",this::chooseCaptionStyle);
        section("Phát nền");
        autoPip=toggle("Tự mở cửa sổ nổi khi rời ứng dụng",BackgroundPolicy.AUTO_PIP);
        backgroundAudio=toggle("Tiếp tục nghe khi tắt màn hình",BackgroundPolicy.AUDIO);
        section("Âm lượng");
        videoLabel=new TextView(a);videoLabel.setTextSize(15);body.addView(videoLabel);
        videoVolume=slider("originalVolume",videoLabel,"Âm lượng video");
        ttsLabel=new TextView(a);ttsLabel.setTextSize(15);body.addView(ttsLabel);
        ttsVolume=slider("voiceVolume",ttsLabel,"Âm lượng giọng đọc");
        duckVideo=toggle("Giảm âm video khi TTS đọc","duckVideo",false);
        divider();
        section("Dữ liệu và chẩn đoán");
        mpvRuntime=row("Quản lý runtime",()->a.startActivity(new android.content.Intent(a,RuntimeManagerActivity.class)));
        row("Bộ nhớ cache",()->CacheOptions.show(a)).setText("Quản lý");
        row("Nhật ký",()->TtsChoices.log(a)).setText("Xem");
        deepDiagnostics=new Switch(a);deepDiagnostics.setText("Chẩn đoán sâu · từ video tiếp theo");deepDiagnostics.setMinHeight(dp(48));deepDiagnostics.setChecked(prefs.getBoolean(SessionTrace.PREF,false));deepDiagnostics.setOnCheckedChangeListener((button,on)->prefs.edit().putBoolean(SessionTrace.PREF,on).apply());body.addView(deepDiagnostics);
        refresh();
    }
    private int dp(int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private Switch toggle(String label,String key){return toggle(label,key,true);}
    private Switch toggle(String label,String key,boolean fallback){Switch b=new Switch(a);b.setText(label);b.setMinHeight(dp(48));b.setChecked(prefs.getBoolean(key,fallback));b.setOnCheckedChangeListener((v,c)->{if(c!=prefs.getBoolean(key,fallback))prefs.edit().putBoolean(key,c).apply();});body.addView(b);return b;}
    private void chooseDefaultMode(){
        new PlayerDialogs.Builder(a).setTitle("Chế độ phát mặc định · video sau").setSingleChoiceItems(new String[]{"Video + TTS","Âm thanh + TTS","Chỉ TTS"},MediaMode.read(prefs.getString("mediaMode","VIDEO")).ordinal(),(d,i)->{
            prefs.edit().putString("mediaMode",MediaMode.values()[i].name()).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseDefaultQuality(){
        int pref=prefs.getInt("videoQuality",StreamQuality.AUTO),checked=-1;
        for(int i=0;i<QUALITY_VALUES.length;i++)if(QUALITY_VALUES[i]==pref)checked=i;
        String[] entries=QUALITY_LABELS.clone();entries[0]="Tự động · tốt nhất theo tài khoản";
        new PlayerDialogs.Builder(a).setTitle("Yêu cầu chất lượng · video sau").setSingleChoiceItems(entries,checked,(d,i)->{
            prefs.edit().putInt("videoQuality",QUALITY_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseXQuality(){
        new PlayerDialogs.Builder(a).setTitle("Chất lượng X · video sau").setSingleChoiceItems(new String[]{"Tốt nhất có sẵn","Tiết kiệm dữ liệu · bản MP4 thấp nhất"},prefs.getBoolean("xLowQuality",false)?1:0,(d,i)->{
            prefs.edit().putBoolean("xLowQuality",i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private int decoderIndex(){return Math.max(0,java.util.Arrays.asList(DECODER_VALUES).indexOf(prefs.getString("videoHwdec","auto-safe")));}
    private void chooseDecoder(){
        new PlayerDialogs.Builder(a).setTitle("Giải mã video").setSingleChoiceItems(DECODERS,decoderIndex(),(d,i)->{
            prefs.edit().putString("videoHwdec",DECODER_VALUES[i]).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseMiniStyle(){
        new PlayerDialogs.Builder(a).setTitle("Kiểu trình thu nhỏ").setSingleChoiceItems(MINI_STYLES,prefs.getBoolean("floatingMini",false)?1:0,(d,i)->{
            prefs.edit().putBoolean("floatingMini",i==1).apply();d.dismiss();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private CueMergePolicy merge(){return new CueMergePolicy(prefs.getInt("cueMergeMode",0),prefs.getInt("cueMergeGap",400),prefs.getInt("cueMergeSpan",6));}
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
            prefs.edit().putInt("cueMergeMode",next.mode).putInt("cueMergeGap",next.gapMs).putInt("cueMergeSpan",next.maxSeconds).apply();refresh();
        }).setNegativeButton("Hủy",null).show();
    }
    private void chooseCaptionStyle(){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(20),dp(8),dp(20),0);
        preferenceSlider(box,"Cỡ phụ đề","captionSize",12,30,18);
        preferenceSlider(box,"Cách đáy video (%)","captionOffset",0,35,5);
        new PlayerDialogs.Builder(a).setTitle("Kiểu phụ đề").setView(box).setPositiveButton("Xong",(d,i)->refresh()).setOnDismissListener(d->refresh()).show();
    }
    private void preferenceSlider(LinearLayout box,String label,String key,int min,int max,int fallback){
        int value=Math.max(min,Math.min(max,prefs.getInt(key,fallback)));TextView title=new TextView(a);title.setText(label+" · "+value);box.addView(title);
        SeekBar slider=new SeekBar(a);slider.setMax(max-min);slider.setProgress(value-min);box.addView(slider);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user){int next=min+p;title.setText(label+" · "+next);prefs.edit().putInt(key,next).apply();}}});
    }
    private void section(String name){TextView t=new TextView(a);t.setText(name);t.setTextSize(13);t.setTextColor(accent);t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(16),0,dp(4));body.addView(t);}
    private void divider(){View v=new View(a);v.setBackgroundColor(0x33777777);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(5);p.bottomMargin=dp(5);body.addView(v,p);}
    private TextView row(String label,Runnable call){
        LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(52));r.setPadding(0,dp(5),0,dp(5));
        TextView l=new TextView(a);l.setText(label);l.setTextSize(16);r.addView(l,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=new TextView(a);value.setTextSize(14);value.setMaxLines(2);value.setGravity(Gravity.END);r.addView(value,new LinearLayout.LayoutParams(0,-2,1));
        TextView chevron=new TextView(a);chevron.setText("  ›");chevron.setTextSize(23);r.addView(chevron);
        android.util.TypedValue attr=new android.util.TypedValue();if(a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,attr,true))r.setBackgroundResource(attr.resourceId);
        r.setOnClickListener(x->call.run());r.setFocusable(true);body.addView(r);divider();return value;
    }
    private SeekBar slider(String key,TextView label,String name){
        SeekBar b=new SeekBar(a);b.setMax(100);b.setProgress(prefs.getInt(key,100));body.addView(b);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int progress,boolean user){label.setText(name+" · "+progress+"%");if(user)prefs.edit().putInt(key,progress).apply();}});
        return b;
    }
    private TextView feedback(){TextView t=new TextView(a);t.setTextSize(13);t.setPadding(0,0,0,dp(8));t.setVisibility(View.GONE);body.addView(t);return t;}
    private void message(TextView target,String text){target.setText(text);target.setVisibility(text==null||text.isEmpty()?View.GONE:View.VISIBLE);}
    void translationMessage(String text){message(translationFeedback,text);}
    void message(String text){message(ttsFeedback,text);}
    void refresh(){deepDiagnostics.setChecked(prefs.getBoolean(SessionTrace.PREF,false));mpvRuntime.setText(MpvRuntime.available(a)?"Đã cài":"Chưa cài");autoPip.setChecked(prefs.getBoolean(BackgroundPolicy.AUTO_PIP,true));backgroundAudio.setChecked(prefs.getBoolean(BackgroundPolicy.AUDIO,true));account.setText(BiliAccountStore.label(a));xAccount.setText(XAccountOptions.label(a));xQuality.setText(prefs.getBoolean("xLowQuality",false)?"Tiết kiệm dữ liệu":"Tốt nhất");try{Settings cfg=Settings.load(a.getFilesDir());translator.setText(cfg.translationLabel()+("stv".equals(cfg.provider)&&cfg.translate&&cfg.stvDoh?" · DNS Cloudflare":""));}catch(Exception e){translator.setText("Lỗi cài đặt");}
        engine.setText(TtsChoices.engineLabel(a));voice.setText(TtsChoices.voiceLabel(a));
        defaultMode.setText(MediaMode.read(prefs.getString("mediaMode","VIDEO")).label);
        int qn=prefs.getInt("videoQuality",StreamQuality.AUTO);defaultQuality.setText(qn==StreamQuality.AUTO?"Tự động":StreamQuality.label(qn,0));
        decoder.setText(DECODERS[decoderIndex()]);miniStyle.setText(MINI_STYLES[prefs.getBoolean("floatingMini",false)?1:0]);mergeStyle.setText(MERGE_STYLES[merge().mode]);
        adaptiveSlow.setChecked(prefs.getBoolean("adaptiveSlow",true));duckVideo.setChecked(prefs.getBoolean("duckVideo",false));defaultCaptions.setChecked(prefs.getBoolean("nativeCaptions",true));
        captionStyle.setText(prefs.getInt("captionSize",18)+" sp · "+prefs.getInt("captionOffset",5)+"%");
        int origin=prefs.getInt("originalVolume",100),dub=prefs.getInt("voiceVolume",100);
        videoVolume.setProgress(origin);videoLabel.setText("Âm lượng video · "+origin+"%");
        ttsVolume.setProgress(dub);ttsLabel.setText("Âm lượng giọng đọc · "+dub+"%");
    }
}
