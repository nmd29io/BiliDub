package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.subtitle_asr.AsrModelOptions;
import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.shell.MainActivity;
import io.nmd29.wvttsbridge.playback.PlayerSessionAccess;
import io.nmd29.wvttsbridge.playback.ServicePlayerSessionAccess;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.R;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Single runtime screen. One operation at a time, shared lifecycle and status. */
public final class RuntimeManagerActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(UiStyle.themed(base));}

    private final EnumMap<RuntimeModule,Card> cards=new EnumMap<>(RuntimeModule.class);
    private final PlayerSessionAccess<android.view.Surface> sessions=new ServicePlayerSessionAccess();
    private PiperCatalog.Job task;
    private PiperModelOptions piperOptions;
    private AsrModelOptions asrOptions;
    private Button cancel,continueButton;
    private LinearLayout pageBody,filterBody,listBody;
    private com.google.android.material.tabs.TabLayout tabs;
    private ModelManager.Page page=ModelManager.Page.RUNTIME;
    private String search="";
    private boolean installedOnly;
    private boolean restoring;
    private ProgressBar progress;
    private TextView status;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(LinearLayout parent,String value,int size){
        TextView t=UiStyle.textView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,dp(4),0,dp(4));parent.addView(t);return t;
    }
    private Button button(LinearLayout parent,String name,Runnable action,boolean row){
        Button b=UiStyle.action(this);b.setText(name);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());
        parent.addView(b,row?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void divider(LinearLayout root){View line=new View(this);line.setBackgroundColor(0x33777777);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(0,dp(12),0,dp(12));root.addView(line,p);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);UiStyle.window(this);
        page=ModelManager.page(state==null?getIntent().getStringExtra("modelPage"):state.getString("page"));
        if("PIPER".equals(getIntent().getStringExtra("module"))&&state==null)page=ModelManager.Page.RUNTIME;
        if(state!=null){search=state.getString("search","");installedOnly=state.getBoolean("installedOnly");}
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(UiStyle.bg(this));LinearLayout root=SettingsUi.column(this);scroll.addView(root);SettingsUi.screen(this,scroll,"Runtime và model");
        tabs=new com.google.android.material.tabs.TabLayout(UiStyle.material(this));UiStyle.tintWidget(tabs);
        tabs.setTabMode(com.google.android.material.tabs.TabLayout.MODE_FIXED);
        for(String name:new String[]{"TTS","Dịch","ASR","Runtime"})tabs.addTab(tabs.newTab().setText(name));
        root.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
        status=label(root,"",14);status.setVisibility(View.GONE);
        progress=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(this));UiStyle.tintWidget(progress);progress.setMax(100);root.addView(progress);
        cancel=button(root,"Hủy tác vụ",()->{if(task!=null){task.cancel();cancel.setEnabled(false);status.setText("Đang hủy…");}},false);
        pageBody=SettingsUi.column(this);root.addView(pageBody);
        continueButton=button(root,"Mở video",this::continueVideo,false);
        tabs.selectTab(tabs.getTabAt(page.ordinal()));
        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener(){
            public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab){
                if(restoring)return;
                if(task!=null||modelBusy()){restoring=true;tabs.selectTab(tabs.getTabAt(page.ordinal()));restoring=false;return;}
                page=ModelManager.Page.values()[tab.getPosition()];search="";renderPage();refresh();
            }
            public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab){}
            public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab){}
        });
        piperOptions=new PiperModelOptions(this,this::renderPage,this::modelNote,state);
        asrOptions=new AsrModelOptions(this,n->{modelNote(n);renderPage();});
        renderPage();refresh();UiStyle.retainPalette(getWindow().getDecorView());
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("page",page.name());state.putString("search",search);state.putBoolean("installedOnly",installedOnly);if(piperOptions!=null)piperOptions.save(state);
    }
    public static Intent piperIntent(Context c){return ModelManager.intent(c,ModelManager.Page.RUNTIME).putExtra("module","PIPER");}
    @Override protected void onResume(){super.onResume();refreshTheme();if(piperOptions!=null)piperOptions.resume();if(pageBody!=null&&task==null)renderPage();refresh();}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);refreshTheme();}
    private void refreshTheme(){UiStyle.window(this);UiStyle.refreshPalette(getWindow().getDecorView());}
    @Override protected void onPause(){if(piperOptions!=null)piperOptions.pause();super.onPause();}
    private void modelNote(String note){if(!isDestroyed()&&!isFinishing()&&status!=null){status.setText(note);status.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);}}
    private boolean modelBusy(){return (piperOptions!=null&&piperOptions.busy())||(asrOptions!=null&&asrOptions.busy());}
    private void whenIdle(Runnable action){if(task==null&&!modelBusy())action.run();}
    private void renderPage(){
        pageBody.removeAllViews();cards.clear();filterBody=null;listBody=null;
        if(page==ModelManager.Page.RUNTIME){
            for(RuntimeModule module:RuntimeModule.values()){
                LinearLayout card=SettingsUi.card(pageBody);cards.put(module,new Card(card,module));
            }
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"ONNX Runtime chung",SharedOrtPack.installed(this)?(io.nmd29.wvttsbridge.SherpaLoader.isLoaded()?"Đang dùng · TTS / ASR / VAD / Dịch":TranslationRuntime.ready(this)?"Đã cài · TTS / ASR / VAD / Dịch":"Đã cài · Chưa sẵn sàng"):SharedOrtPack.supported(this)?"Nhập ZIP runtime riêng":"Chưa có gói runtime được xác minh","runtime",this::sharedOptions);
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"QuickJS VietTiny",VietTinyRuntimePack.ready(this)?"Đã cài · G2P chính thức":VietTinyRuntimePack.supported(this)?"Nhập ZIP QuickJS riêng":"Chưa có runtime được xác minh","runtime",this::quickJsOptions);
            return;
        }
        if(page==ModelManager.Page.TRANSLATION){
            String name;try{name=Settings.load(getFilesDir()).translationLabel();}catch(Exception e){name="Không đọc được cấu hình";}
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Bộ dịch hiện tại",name,"translate",()->TtsChoices.translation(this,this::renderPage,()->{}));
            for(ModelEntry model:TranslationModels.entries(this)){
                ModelCard.add(pageBody,model,"translate",()->translationOptions(model));
            }
            if(!SharedOrtPack.supported(this))label(pageBody,"Bản APK này chưa có manifest runtime chung đã xác minh. Model có thể tải riêng nhưng chưa chạy được.",14);
            else if(!SharedOrtPack.installed(this))SettingsUi.symbolRow(SettingsUi.card(pageBody),"Cài runtime chung","Sherpa + ONNX Runtime + dịch","runtime",this::importShared);
            else if(!SharedOrtPack.cppAvailable(this))label(pageBody,"Cần runtime MPV đã cài để dùng chung thư viện C++ hiện có.",14);
            else if(!TranslationRuntime.ready(this))label(pageBody,"Buộc dừng rồi mở lại app để dùng runtime chung.",14);
            else label(pageBody,"Model đã cài và tương thích sẽ xuất hiện trong Bộ dịch phụ đề.",14);
            return;
        }
        if(page==ModelManager.Page.TTS){
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Bộ máy TTS",TtsChoices.engineLabel(this)+" · "+TtsChoices.voiceLabel(this),"tts",()->TtsChoices.engines(this,this::renderPage,()->{},()->tabs.selectTab(tabs.getTabAt(ModelManager.Page.RUNTIME.ordinal()))));
            LinearLayout sources=SettingsUi.card(pageBody);
            SettingsUi.symbolRow(sources,"PiperHub","Kho giọng","tts",()->whenIdle(()->piperOptions.catalog(PiperCatalog.HUB)));
            SettingsUi.symbolRow(sources,"NghiTTS","Kho giọng","tts",()->whenIdle(()->piperOptions.catalog(PiperCatalog.NGHI)));
            SettingsUi.symbolRow(sources,"Nhập model","ONNX + JSON","runtime",()->whenIdle(piperOptions::showImport));
            SettingsUi.symbolRow(sources,"Mẫu nghe thử đã tải","","tts",()->whenIdle(piperOptions::showSamples));
        }else{
            LinearLayout source=SettingsUi.card(pageBody);
            SettingsUi.symbolRow(source,"Nguồn ASR",AsrConfig.read(this).summary(this),"asr",()->whenIdle(asrOptions::configure));
            SettingsUi.symbolRow(source,"Ngôn ngữ",AsrConfig.read(this).languageLabel(),"asr",()->whenIdle(asrOptions::chooseLanguage));
            com.google.android.material.materialswitch.MaterialSwitch vad=UiStyle.switchControl(this);
            SettingsUi.decorateSwitch(vad);vad.setText("Silero VAD · phát hiện tiếng nói");vad.setChecked(AsrConfig.read(this).vad);source.addView(vad);
            vad.setOnCheckedChangeListener((v,on)->{if(task!=null||modelBusy()){v.setOnCheckedChangeListener(null);v.setChecked(AsrConfig.read(this).vad);renderPage();return;}asrOptions.setVad(on);});
        }
        filterBody=SettingsUi.column(this);pageBody.addView(filterBody);
        EditText query=UiStyle.input(this);query.setSingleLine(true);query.setHint("Tìm model");query.setText(search);
        UiStyle.field(query);filterBody.addView(UiStyle.clearableSearch(query),new LinearLayout.LayoutParams(-1,-2));
        com.google.android.material.checkbox.MaterialCheckBox installed=UiStyle.checkControl(this);installed.setText("Chỉ model đã cài");installed.setChecked(installedOnly);filterBody.addView(installed);
        listBody=SettingsUi.column(this);pageBody.addView(listBody);
        // Snapshot once per page/resume; filtering never rescans files or contacts a catalogue.
        final List<ModelEntry> entries;
        try{entries=ModelManager.entries(this,page);}
        catch(Exception e){label(listBody,"Không đọc được danh mục model.",14);return;}
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){search=s.toString();renderEntries(entries);}
            public void afterTextChanged(android.text.Editable e){}
        });
        installed.setOnCheckedChangeListener((v,on)->{installedOnly=on;renderEntries(entries);});
        renderEntries(entries);
    }
    private void importShared(){
        if(!SharedOrtPack.supported(this)){Toast.makeText(this,"APK chưa có manifest runtime chung",Toast.LENGTH_LONG).show();return;}
        if(!safeMutation())return;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE),93);}catch(android.content.ActivityNotFoundException|SecurityException e){Toast.makeText(this,"Không mở được trình chọn tệp",Toast.LENGTH_SHORT).show();}
    }
    private void sharedOptions(){
        if(!SharedOrtPack.installed(this)){importShared();return;}
        UiDialogs.menu(this).setTitle("ONNX Runtime chung").setItems(new String[]{"Kiểm tra SHA-256","Xóa runtime chung"},(d,i)->{
            if(i==0)modelWork("Kiểm tra runtime",j->SharedOrtPack.verify(this));
            else UiDialogs.alert(this).setTitle("Xóa runtime chung?").setMessage("Giữ nguyên model và dữ liệu. TTS, ASR, VAD và dịch offline cần runtime này. Khởi động lại app sau khi xóa.").setPositiveButton("Xóa",(x,y)->modelWork("Xóa runtime",j->{if(Settings.load(getFilesDir()).isOffline())throw new IOException("Chọn bộ dịch online trước khi xóa runtime");SharedOrtPack.remove(this);})).setNegativeButton("Hủy",null).show();
        }).show();
    }
    private void importQuickJs(){
        if(!VietTinyRuntimePack.supported(this)){Toast.makeText(this,"APK chưa có manifest QuickJS VietTiny",Toast.LENGTH_LONG).show();return;}
        if(!safeMutation())return;
        UiDialogs.alert(this).setTitle("Nhập runtime QuickJS").setMessage("Chọn BiliDub-viettiny-quickjs-arm64.zip từ cùng bản build. Không cần cài lại ONNX Runtime chung.")
            .setPositiveButton("Chọn ZIP",(d,i)->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE),94);}catch(ActivityNotFoundException|SecurityException e){Toast.makeText(this,"Không mở được trình chọn tệp",Toast.LENGTH_SHORT).show();}})
            .setNegativeButton("Hủy",null).show();
    }
    private void quickJsOptions(){
        if(!VietTinyRuntimePack.directory(this).exists()){importQuickJs();return;}
        UiDialogs.menu(this).setTitle("QuickJS VietTiny").setItems(new String[]{"Kiểm tra SHA-256","Xóa runtime QuickJS"},(d,i)->{
            if(i==0)modelWork("Kiểm tra QuickJS",j->VietTinyRuntimePack.verify(this));
            else UiDialogs.alert(this).setTitle("Xóa runtime QuickJS?").setMessage("Chọn bộ máy TTS khác, khởi động lại app nếu đã nạp QuickJS. Giữ nguyên model, runtime chung và dữ liệu.")
                .setPositiveButton("Xóa",(x,y)->modelWork("Xóa QuickJS",j->VietTinyRuntimePack.remove(this))).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Đóng",null).show();
    }
    private void vietTinyOptions(ModelEntry model){
        if(task!=null)return;
        if(!model.installed){
            if(VietTinyModels.directory(this).exists()){
                UiDialogs.alert(this).setTitle("Gói VietTiny chưa hoàn chỉnh").setMessage("Chọn bộ máy TTS khác nếu đang dùng VietTiny. Xóa riêng gói lỗi rồi tải lại.")
                    .setPositiveButton("Xóa gói lỗi",(x,y)->modelWork("Xóa VietTiny",j->VietTinyModels.remove(this))).setNegativeButton("Hủy",null).show();return;
            }
            UiDialogs.alert(this).setTitle("Tải "+model.title+"?").setMessage("Khoảng 7,8 MB gồm model, từ điển và letters.onnx của VietTiny. 24 giọng, offline, Apache 2.0. Cần QuickJS và ONNX Runtime chung; không cần eSpeak.")
                .setPositiveButton("Tải",(d,i)->modelWork("Tải VietTiny",j->VietTinyModels.download(this,j,(n,t)->runOnUiThread(()->{
                    if(task==j&&!isDestroyed()&&!j.canceled){progress.setIndeterminate(false);progress.setProgress((int)Math.min(100,100*n/Math.max(1,t)));}
                })))).setNegativeButton("Hủy",null).show();return;
        }
        List<String> options=new ArrayList<>();
        if(VietTinyModels.ready(this))options.add("Dùng model / Chọn giọng");
        else{
            if(!io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime.installed(this))options.add("Cài runtime chung");
            if(!VietTinyRuntimePack.ready(this))options.add("Cài runtime QuickJS");
        }
        options.add("Kiểm tra SHA-256");options.add("Xóa model");
        UiDialogs.menu(this).setTitle(model.title).setItems(options.toArray(new String[0]),(d,i)->{
            switch(options.get(i)){
                case "Dùng model / Chọn giọng":TtsChoices.vietTinyVoices(this,this::renderPage,null);break;
                case "Cài runtime chung":tabs.selectTab(tabs.getTabAt(ModelManager.Page.RUNTIME.ordinal()));break;
                case "Cài runtime QuickJS":quickJsOptions();break;
                case "Kiểm tra SHA-256":modelWork("Kiểm tra VietTiny",j->VietTinyModels.verify(this));break;
                default:UiDialogs.alert(this).setTitle("Xóa VietTiny?").setMessage("Chọn bộ máy TTS khác trước khi xóa. Giữ các model TTS khác, dữ liệu và cache.")
                    .setPositiveButton("Xóa",(x,y)->modelWork("Xóa VietTiny",j->VietTinyModels.remove(this))).setNegativeButton("Hủy",null).show();
            }
        }).setNegativeButton("Đóng",null).show();
    }
    private void translationOptions(ModelEntry model){
        if(task!=null)return;
        if(!model.installed){
            UiDialogs.alert(this).setTitle("Tải "+model.title+"?").setMessage("Khoảng 40 MB, tải riêng từ Hugging Face. Trung → Việt · CC BY-SA 4.0. Kiểm tra SHA-256 trước khi cài.").setPositiveButton("Tải",(d,i)->modelWork("Tải Hachimi2",j->TranslationModels.download(this,model.id,j,(n,t)->runOnUiThread(()->{
                if(task==j&&!isDestroyed()){progress.setIndeterminate(false);progress.setProgress((int)Math.min(100,100*n/Math.max(1,t)));}
            })))).setNegativeButton("Hủy",null).show();return;
        }
        List<String> options=new ArrayList<>();
        if(TranslationModels.ready(this,model.id)){options.add("Dùng cho phụ đề");options.add("Thử dịch");}
        options.add("Xóa model");
        UiDialogs.menu(this).setTitle(model.title).setItems(options.toArray(new String[0]),(d,i)->{
            if("Dùng cho phụ đề".equals(options.get(i))){
                try{if(!TranslationModels.ready(this,model.id))throw new IOException("Runtime chưa sẵn sàng");Settings.selectOffline(getFilesDir(),model.id);io.nmd29.wvttsbridge.playback.PlaybackService.refreshSettings(this);renderPage();}
                catch(Exception e){Toast.makeText(this,"Không chọn được model",Toast.LENGTH_SHORT).show();}
            }else if("Thử dịch".equals(options.get(i))){
                EditText input=UiStyle.input(this);input.setText("你好，谢谢你。");
                UiDialogs.alert(this).setTitle("Thử Hachimi2").setView(input).setPositiveButton("Dịch",(x,y)->{
                    String text=input.getText().toString().trim();
                    modelWork("Thử dịch",j->{String out=TranslationModels.translate(this,model.id,text,()->!j.canceled);runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())UiDialogs.alert(this).setTitle("Kết quả · "+model.title).setMessage(out).setPositiveButton("Đóng",null).show();});});
                }).setNegativeButton("Hủy",null).show();
            }else UiDialogs.alert(this).setTitle("Xóa model?").setMessage("Giữ nguyên cache bản dịch. Chọn bộ dịch online khác trước khi xóa model đang chọn.").setPositiveButton("Xóa",(x,y)->modelWork("Xóa Hachimi2",j->TranslationModels.remove(this,model.id))).setNegativeButton("Hủy",null).show();
        }).show();
    }
    private void modelWork(String title,Work work){
        if(!safeMutation()||!RuntimeAccess.beginMutation(sessions.currentMedia()!=null))return;
        PiperCatalog.Job j=new PiperCatalog.Job();task=j;status.setVisibility(View.VISIBLE);status.setText(title+"…");refresh();progress.setIndeterminate(true);
        new Thread(()->{
            String result;
            try{j.check();work.run(j);result="Hoàn tất";}catch(Exception|LinkageError e){result=j.canceled?"Đã hủy":"Lỗi: "+String.valueOf(e.getMessage()).replaceAll("https?://\\S+","[URL]");}
            finally{RuntimeAccess.endMutation();}
            final String note=result;runOnUiThread(()->{if(isDestroyed()||isFinishing()||task!=j)return;task=null;status.setText(title+" · "+note);renderPage();refresh();});
        },"model-operation").start();
    }
    private void renderEntries(List<ModelEntry> entries){
        if(listBody==null)return;listBody.removeAllViews();
        int count=0;for(ModelEntry item:entries)if(item.matches(search,installedOnly)){
            count++;boolean tts=page==ModelManager.Page.TTS;
            ModelCard.add(listBody,item,tts?"tts":"asr",()->{if(task!=null||modelBusy())return;if(tts){if(VietTinyModels.ID.equals(item.id))vietTinyOptions(item);else piperOptions.open(item.id);}else asrOptions.open(item.id);});
        }
        if(count==0)label(listBody,"Không có model phù hợp.",14);
    }
    private final class Card {
        final RuntimeModule module;
        final TextView heading,state;
        final Button primary,more;
        Card(LinearLayout root,RuntimeModule module){
            this.module=module;heading=label(root,module.title+" · "+module.version,18);state=label(root,"",14);
            LinearLayout actions=new LinearLayout(RuntimeManagerActivity.this);root.addView(actions);
            primary=button(actions,"",()->primaryAction(this),true);
            more=button(actions,"Tùy chọn ⋮",()->options(this),true);
        }
        void refresh(){
            boolean installed=module.installed(RuntimeManagerActivity.this),bundled=module.bundled(RuntimeManagerActivity.this),supported=MpvRuntime.supported();
            state.setText(!supported?"Không hỗ trợ ARM64":bundled?"Đã tích hợp":module.damaged()?"Runtime lỗi · cần sửa":installed&&module==RuntimeModule.MPV&&MpvRuntime.restartRequired()?"Đã cài · buộc dừng app rồi mở lại":installed?String.format(Locale.US,"Đã cài · %.1f MiB",module.bytes(RuntimeManagerActivity.this)/1048576d):"Chưa cài");
            primary.setText(bundled?"Đã tích hợp":module.damaged()?"Sửa runtime":installed?"Kiểm tra":"Tải · "+module.downloadSize);
            primary.setEnabled(task==null&&supported&&!bundled);more.setEnabled(task==null&&supported&&!bundled);
        }
    }
    private void refresh(){
        if(cancel==null)return;
        for(Card c:cards.values())c.refresh();
        boolean busy=task!=null;
        cancel.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setEnabled(busy);progress.setVisibility(busy?View.VISIBLE:View.GONE);
        continueButton.setVisibility(MpvRuntime.available(this)&&getIntent().getStringExtra("raw")!=null?View.VISIBLE:View.GONE);continueButton.setEnabled(!busy&&MpvRuntime.usable(this));
    }
    private void primaryAction(Card c){
        if(c.module.damaged()||!c.module.installed(this)){
            if(!safeMutation())return;
            UiDialogs.alert(this).setTitle("Tải "+c.module.title+"?").setMessage("Dung lượng tải "+c.module.downloadSize+". Xác minh SHA-256 trước khi cài.").setPositiveButton("Tải",(d,i)->download(c)).setNegativeButton("Hủy",null).show();
        }else run(c,"Đang kiểm tra…",j->c.module.verify(this),"Runtime hợp lệ",true,false);
    }
    private boolean safeMutation(){
        if(task!=null||modelBusy())return false;
        if(sessions.currentMedia()!=null||RuntimeAccess.busy()){status.setText("Đóng video hoặc đợi tác vụ hiện tại trước khi thay đổi runtime.");status.setVisibility(View.VISIBLE);Toast.makeText(this,status.getText(),Toast.LENGTH_SHORT).show();return false;}return true;
    }
    private void options(Card c){
        ArrayList<String> choices=new ArrayList<>();choices.add("Nhập gói ZIP");if(c.module.directory(this).exists())choices.add("Xóa runtime");
        UiDialogs.menu(this).setTitle(c.module.title).setItems(choices.toArray(new String[0]),(d,i)->{
            if(!safeMutation())return;
            if(i==0){try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),20+c.module.ordinal());}catch(Exception e){status.setText("Không mở được trình chọn tệp");status.setVisibility(View.VISIBLE);}}
            else UiDialogs.alert(this).setTitle("Xóa "+c.module.title+"?").setMessage("Giữ nguyên model, lịch sử và cache. Cần cài lại runtime để sử dụng.").setPositiveButton("Xóa",(x,y)->{if(safeMutation())run(c,"Đang xóa…",j->c.module.remove(this),"Đã xóa runtime",false,false);}).setNegativeButton("Hủy",null).show();
        }).show();
    }
    private void download(Card c){
        if(!safeMutation())return;
        run(c,"Đang tải…",j->c.module.download(this,j,(n,t)->runOnUiThread(()->{
            if(task!=j||isDestroyed()||j.canceled)return;progress.setIndeterminate(false);progress.setProgress((int)(100*n/Math.max(1,t)));status.setText(String.format(Locale.US,"%s · %.1f / %.1f MiB",c.module.title,n/1048576d,t/1048576d));
        })),"Đã sẵn sàng",false,true);
    }
    public interface Work {void run(PiperCatalog.Job j)throws Exception;}
    private void run(Card c,String message,Work work,String success,boolean verification,boolean resumeVideo){
        if(task!=null)return;boolean mutation=!verification;if(mutation&&!RuntimeAccess.beginMutation(sessions.currentMedia()!=null)){status.setText("Runtime đang được sử dụng");status.setVisibility(View.VISIBLE);return;}PiperCatalog.Job j=new PiperCatalog.Job();task=j;status.setText(c.module.title+" · "+message);status.setVisibility(View.VISIBLE);refresh();progress.setIndeterminate(true);
        new Thread(()->{
            String result;boolean ok=false;
            try{j.check();work.run(j);ok=true;result=success;}catch(Exception|LinkageError e){result=j.canceled?"Đã hủy":"Lỗi: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage().replaceAll("https?://\\S+","[URL]"));}
            if(ok)c.module.setDamaged(false);else if(verification&&!j.canceled)c.module.setDamaged(true);
            if(mutation)RuntimeAccess.endMutation();
            if(ok&&mutation&&c.module==RuntimeModule.PIPER&&PiperRuntime.available(this))PiperRuntime.migrateInstalled(this);
            final boolean done=ok;final String note=result;
            runOnUiThread(()->{if(isDestroyed()||isFinishing()||task!=j)return;
                task=null;
                status.setText(c.module.title+" · "+note);Toast.makeText(this,status.getText(),Toast.LENGTH_SHORT).show();refresh();
                if(done&&resumeVideo&&c.module==RuntimeModule.MPV)continueVideo();
            });
        },"runtime-"+c.module.name().toLowerCase(Locale.ROOT)).start();
    }
    private void continueVideo(){
        String raw=getIntent().getStringExtra("raw");if(raw!=null&&task==null&&MpvRuntime.usable(this)){Intent next=new Intent(this,MainActivity.class).putExtra("raw",raw);double at=getIntent().getDoubleExtra("resumeAt",-1);if(at>=0)next.putExtra("resumeAt",at);startActivity(next);overridePendingTransition(0,0);finish();}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(piperOptions!=null&&piperOptions.result(code,result,data))return;
        if(code==93){if(result==RESULT_OK&&data!=null&&data.getData()!=null)modelWork("Nhập runtime chung",j->{try(InputStream in=getContentResolver().openInputStream(data.getData())){if(in==null)throw new IOException("Không đọc được ZIP");SharedOrtPack.install(this,in,j);}});return;}
        if(code==94){if(result==RESULT_OK&&data!=null&&data.getData()!=null)modelWork("Nhập QuickJS",j->{try(InputStream in=getContentResolver().openInputStream(data.getData())){if(in==null)throw new IOException("Không đọc được ZIP");VietTinyRuntimePack.install(this,in,j);}});return;}
        int index=code-20;
        if(index<0||index>=RuntimeModule.values().length||result!=RESULT_OK||data==null||data.getData()==null||!safeMutation())return;
        Card c=cards.get(RuntimeModule.values()[index]);Uri uri=data.getData();
        run(c,"Đang xác minh…",j->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Không đọc được ZIP");c.module.install(this,in,j);}},"Đã sẵn sàng",false,true);
    }
    @Override public void onBackPressed(){if(task!=null||modelBusy()){Toast.makeText(this,"Hủy tác vụ trước khi quay lại",Toast.LENGTH_SHORT).show();return;}super.onBackPressed();}
    @Override protected void onDestroy(){if(task!=null)task.cancel();if(piperOptions!=null)piperOptions.destroy();if(asrOptions!=null)asrOptions.destroy();super.onDestroy();}
}
