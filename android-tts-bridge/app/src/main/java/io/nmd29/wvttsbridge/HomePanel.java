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
    final TextView translator,engine,voice,syncMode,account,mpvRuntime;
    final SeekBar ttsVolume,videoVolume;final TextView ttsLabel,videoLabel;
    private final SharedPreferences prefs;
    private final int accent;
    private LinearLayout sectionBody;
    private final Switch autoPip,backgroundAudio,deepDiagnostics;
    HomePanel(Activity a,Runnable preview,Runnable translateTest){
        this.a=a;prefs=TtsChoices.prefs(a);
        android.util.TypedValue v=new android.util.TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.colorAccent,v,true);accent=v.data;
        view=new ScrollView(a);view.setFillViewport(true);
        body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(18),dp(16),dp(18));view.addView(body);
        section("Tài khoản");
        account=row("Tài khoản Bilibili",()->a.startActivity(new android.content.Intent(a,BiliAccountActivity.class)));
        row("Lịch sử xem",()->HistoryOptions.show(a)).setText("Quản lý");
        section("Dịch");
        translator=row("Bộ dịch",()->TtsChoices.translation(a,this::refresh));
        row("Context và phong cách",()->TranslationOptions.style(a,this::refresh)).setText("Cài đặt");
        row("Thử dịch",translateTest).setText("Kiểm tra");translationFeedback=feedback();
        section("Giọng đọc");
        engine=row("Bộ máy TTS",()->TtsChoices.engines(a,this::refresh));
        voice=row("Giọng đọc",()->TtsChoices.voices(a,this::refresh));
        row("Model Piper",()->TtsChoices.piperModels(a)).setText("PiperHub / NghiTTS");
        row("Cài đặt TTS",()->{if(PiperModels.ENGINE.equals(prefs.getString("ttsEngine","")))TtsChoices.piperModels(a);else TtsChoices.androidSettings(a);}).setText("Quản lý");
        row("Xử lý văn bản TTS",()->SpeechTextOptions.show(a,this::refresh)).setText("Nhạc · lọc · thay thế");
        row("Thử TTS",preview).setText("Nghe thử");ttsFeedback=feedback();
        section("Nhận dạng và đồng bộ");
        row("Model ASR",()->a.startActivity(new android.content.Intent(a,AsrModelsActivity.class))).setText("Quản lý");
        syncMode=row("Đồng bộ giọng đọc",()->SyncOptions.show(a,this::refresh));
        divider();
        section("Phát nền");
        autoPip=toggle("Tự mở cửa sổ nổi khi rời ứng dụng",BackgroundPolicy.AUTO_PIP);
        backgroundAudio=toggle("Tiếp tục nghe khi tắt màn hình",BackgroundPolicy.AUDIO);
        section("Âm lượng");
        videoLabel=new TextView(a);videoLabel.setTextSize(15);sectionBody.addView(videoLabel);
        videoVolume=slider("originalVolume",videoLabel,"Âm lượng video");
        ttsLabel=new TextView(a);ttsLabel.setTextSize(15);sectionBody.addView(ttsLabel);
        ttsVolume=slider("voiceVolume",ttsLabel,"Âm lượng giọng đọc");
        divider();
        section("Dữ liệu và chẩn đoán");
        mpvRuntime=row("Quản lý runtime",()->a.startActivity(new android.content.Intent(a,RuntimeManagerActivity.class)));
        row("Bộ nhớ cache",()->CacheOptions.show(a)).setText("Quản lý");
        row("Nhật ký",()->TtsChoices.log(a)).setText("Xem");
        deepDiagnostics=new Switch(a);deepDiagnostics.setText("Chẩn đoán sâu · từ video tiếp theo");deepDiagnostics.setMinHeight(dp(48));deepDiagnostics.setChecked(prefs.getBoolean(SessionTrace.PREF,false));deepDiagnostics.setOnCheckedChangeListener((button,on)->prefs.edit().putBoolean(SessionTrace.PREF,on).apply());sectionBody.addView(deepDiagnostics);
        refresh();
    }
    private int dp(int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private Switch toggle(String label,String key){Switch b=new Switch(a);b.setText(label);b.setMinHeight(dp(48));b.setChecked(prefs.getBoolean(key,true));b.setOnCheckedChangeListener((v,c)->prefs.edit().putBoolean(key,c).apply());sectionBody.addView(b);return b;}
    private void section(String name){
        LinearLayout heading=new LinearLayout(a);heading.setGravity(Gravity.CENTER_VERTICAL);heading.setPadding(0,dp(12),0,dp(4));heading.setMinimumHeight(dp(40));heading.setBackground(UiStyle.ripple(a,0x00000000,8));
        TextView t=new TextView(a);t.setText(name);t.setTextSize(13);t.setTextColor(accent);t.setTypeface(null,Typeface.BOLD);heading.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=new TextView(a);arrow.setText("⌄");arrow.setTextSize(18);arrow.setTextColor(accent);heading.addView(arrow,new LinearLayout.LayoutParams(dp(24),-2));body.addView(heading);
        LinearLayout group=new LinearLayout(a);group.setOrientation(LinearLayout.VERTICAL);body.addView(group);sectionBody=group;
        heading.setContentDescription(name+" · Thu gọn");heading.setFocusable(true);heading.setOnClickListener(v->{
            boolean expand=group.getVisibility()!=View.VISIBLE;
            if(NativeMotion.enabled())android.transition.TransitionManager.beginDelayedTransition(body,new android.transition.AutoTransition().setDuration(180));
            group.setVisibility(expand?View.VISIBLE:View.GONE);arrow.animate().rotation(expand?0:180).setDuration(180).start();heading.setContentDescription(name+(expand?" · Thu gọn":" · Mở rộng"));
        });
    }
    private void divider(){View v=new View(a);v.setBackgroundColor(0x33777777);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(5);p.bottomMargin=dp(5);sectionBody.addView(v,p);}
    private TextView row(String label,Runnable call){
        LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(52));r.setPadding(0,dp(5),0,dp(5));
        TextView l=new TextView(a);l.setText(label);l.setTextSize(16);r.addView(l,new LinearLayout.LayoutParams(0,-2,1));
        TextView value=new TextView(a);value.setTextSize(14);value.setMaxLines(2);value.setGravity(Gravity.END);r.addView(value,new LinearLayout.LayoutParams(0,-2,1));
        TextView chevron=new TextView(a);chevron.setText("  ›");chevron.setTextSize(23);r.addView(chevron);
        android.util.TypedValue attr=new android.util.TypedValue();if(a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,attr,true))r.setBackgroundResource(attr.resourceId);
        r.setOnClickListener(x->call.run());r.setFocusable(true);sectionBody.addView(r);divider();return value;
    }
    private SeekBar slider(String key,TextView label,String name){
        SeekBar b=new SeekBar(a);b.setMax(100);b.setProgress(prefs.getInt(key,100));sectionBody.addView(b);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int progress,boolean user){label.setText(name+" · "+progress+"%");if(user)prefs.edit().putInt(key,progress).apply();}});
        return b;
    }
    private TextView feedback(){TextView t=new TextView(a);t.setTextSize(13);t.setPadding(0,0,0,dp(8));t.setVisibility(View.GONE);sectionBody.addView(t);return t;}
    private void message(TextView target,String text){target.setText(text);target.setVisibility(text==null||text.isEmpty()?View.GONE:View.VISIBLE);}
    void translationMessage(String text){message(translationFeedback,text);}
    void message(String text){message(ttsFeedback,text);}
    void refresh(){deepDiagnostics.setChecked(prefs.getBoolean(SessionTrace.PREF,false));mpvRuntime.setText(MpvRuntime.available(a)?"Đã cài":"Chưa cài");autoPip.setChecked(prefs.getBoolean(BackgroundPolicy.AUTO_PIP,true));backgroundAudio.setChecked(prefs.getBoolean(BackgroundPolicy.AUDIO,true));account.setText(BiliAccountStore.label(a));try{Settings cfg=Settings.load(a.getFilesDir());translator.setText(cfg.translationLabel()+("stv".equals(cfg.provider)&&cfg.translate&&cfg.stvDoh?" · DNS Cloudflare":""));}catch(Exception e){translator.setText("Lỗi cài đặt");}
        syncMode.setText(SyncOptions.label(prefs));engine.setText(TtsChoices.engineLabel(a));voice.setText(TtsChoices.voiceLabel(a));
        int origin=prefs.getInt("originalVolume",100),dub=prefs.getInt("voiceVolume",100);
        videoVolume.setProgress(origin);videoLabel.setText("Âm lượng video · "+origin+"%");
        ttsVolume.setProgress(dub);ttsLabel.setText("Âm lượng giọng đọc · "+dub+"%");
    }
}
