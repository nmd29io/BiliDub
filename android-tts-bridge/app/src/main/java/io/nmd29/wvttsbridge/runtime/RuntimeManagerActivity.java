package io.nmd29.wvttsbridge.runtime;

import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.subtitle_asr.AsrModelsActivity;
import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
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
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,dp(4),0,dp(4));parent.addView(t);return t;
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
        SettingsUi.symbolRow(SettingsUi.card(root),"Model trong RAM","Nạp / giải phóng","runtime",()->{if(task==null)ModelMemory.show(this);});
        tabs=new com.google.android.material.tabs.TabLayout(UiStyle.material(this));
        tabs.setTabMode(com.google.android.material.tabs.TabLayout.MODE_FIXED);
        for(String name:new String[]{"TTS","Dịch","ASR","Runtime"})tabs.addTab(tabs.newTab().setText(name));
        root.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
        status=label(root,"",14);status.setVisibility(View.GONE);
        progress=new com.google.android.material.progressindicator.LinearProgressIndicator(UiStyle.material(this));progress.setMax(100);root.addView(progress);
        cancel=button(root,"Hủy tác vụ",()->{if(task!=null){task.cancel();cancel.setEnabled(false);status.setText("Đang hủy…");}},false);
        pageBody=SettingsUi.column(this);root.addView(pageBody);
        continueButton=button(root,"Mở video",this::continueVideo,false);
        tabs.selectTab(tabs.getTabAt(page.ordinal()));
        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener(){
            public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab){
                if(restoring)return;
                if(task!=null){restoring=true;tabs.selectTab(tabs.getTabAt(page.ordinal()));restoring=false;return;}
                page=ModelManager.Page.values()[tab.getPosition()];search="";renderPage();refresh();
            }
            public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab){}
            public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab){}
        });
        renderPage();refresh();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("page",page.name());state.putString("search",search);state.putBoolean("installedOnly",installedOnly);
    }
    public static Intent piperIntent(Context c){return ModelManager.intent(c,ModelManager.Page.RUNTIME).putExtra("module","PIPER");}
    @Override protected void onResume(){super.onResume();if(pageBody!=null&&task==null)renderPage();refresh();}
    private void openDetails(Class<?> destination,String id){
        if(task!=null)return;
        Intent intent=new Intent(this,destination);if(id!=null)intent.putExtra("modelId",id);startActivity(intent);
    }
    private void renderPage(){
        pageBody.removeAllViews();cards.clear();filterBody=null;listBody=null;
        if(page==ModelManager.Page.RUNTIME){
            for(RuntimeModule module:RuntimeModule.values()){
                LinearLayout card=SettingsUi.card(pageBody);cards.put(module,new Card(card,module));
            }
            ModelCard.add(pageBody,new ModelEntry("sherpa","Sherpa-ONNX","TTS / ASR / VAD · "+AsrRuntime.VERSION,AsrRuntime.SIZE,AsrRuntime.installed(this),false),"runtime",()->openDetails(AsrModelsActivity.class,"sherpa"));
            return;
        }
        if(page==ModelManager.Page.TRANSLATION){
            String name;try{name=Settings.load(getFilesDir()).translationLabel();}catch(Exception e){name="Không đọc được cấu hình";}
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Bộ dịch hiện tại",name,"translate",()->TtsChoices.translation(this,this::renderPage));
            label(pageBody,"Thử nghiệm dịch offline · chưa dùng cho phụ đề và lồng tiếng.",14);
            renderTranslationModel();
            return;
        }
        if(page==ModelManager.Page.TTS){
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Bộ máy TTS",TtsChoices.engineLabel(this)+" · "+TtsChoices.voiceLabel(this),"tts",()->TtsChoices.engines(this,this::renderPage,()->{},()->tabs.selectTab(tabs.getTabAt(ModelManager.Page.RUNTIME.ordinal()))));
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Kho giọng / nhập model","PiperHub · NghiTTS · ONNX + JSON","runtime",()->openDetails(PiperModelsActivity.class,null));
        }else{
            SettingsUi.symbolRow(SettingsUi.card(pageBody),"Nguồn và ngôn ngữ",AsrConfig.read(this).summary(this),"asr",()->openDetails(AsrModelsActivity.class,null));
        }
        filterBody=SettingsUi.column(this);pageBody.addView(filterBody);
        EditText query=new com.google.android.material.textfield.TextInputEditText(UiStyle.material(this));query.setSingleLine(true);query.setHint("Tìm model");query.setText(search);
        filterBody.addView(query,new LinearLayout.LayoutParams(-1,-2));
        com.google.android.material.checkbox.MaterialCheckBox installed=new com.google.android.material.checkbox.MaterialCheckBox(UiStyle.material(this));installed.setText("Chỉ model đã cài");installed.setChecked(installedOnly);filterBody.addView(installed);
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
    private void renderTranslationModel(){
        LinearLayout section=SettingsUi.column(this);pageBody.addView(section);
        TextView state=label(section,MlKitModels.busy()?"ML Kit đang có tác vụ…":"Đang kiểm tra model ML Kit…",14);
        if(MlKitModels.busy()){
            section.postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&section.getParent()==pageBody){pageBody.removeView(section);renderTranslationModel();}},1000);
            return;
        }
        ModelManager.translationModel(item->runOnUiThread(()->{
            if(isDestroyed()||isFinishing()||section.getParent()!=pageBody)return;
            section.removeAllViews();
            ModelCard.add(section,item,"translate",()->mlKitActions(item));
        }),error->runOnUiThread(()->{
            if(!isDestroyed()&&!isFinishing()&&section.getParent()==pageBody)state.setText(error);
        }));
    }
    private void mlKitActions(ModelEntry model){
        if(MlKitModels.busy()){Toast.makeText(this,"ML Kit đang có tác vụ",Toast.LENGTH_SHORT).show();return;}
        String[] choices=model.installed?new String[]{"Thử dịch","Xóa model"}:new String[]{"Tải model qua Wi-Fi","Xóa model tải dở"};
        UiDialogs.menu(this).setTitle(model.title).setItems(choices,(d,i)->{
            java.lang.ref.WeakReference<RuntimeManagerActivity> owner=new java.lang.ref.WeakReference<>(this);
            java.util.function.Consumer<String> result=message->{
                RuntimeManagerActivity activity=owner.get();if(activity==null)return;
                activity.runOnUiThread(()->{if(activity.isDestroyed()||activity.isFinishing())return;
                    Toast.makeText(activity,message,Toast.LENGTH_LONG).show();if(activity.page==ModelManager.Page.TRANSLATION)activity.renderPage();
                });
            };
            if(i==0&&!model.installed){
                UiDialogs.alert(this).setTitle("Tải model Trung và Việt?").setMessage("ML Kit sẽ tải gói ngôn ngữ qua Wi-Fi. Không thay đổi bộ dịch chính.").setPositiveButton("Tải",(x,y)->{MlKitModels.download(result);renderPage();}).setNegativeButton("Hủy",null).show();
            }else if(i==0){
                EditText input=new com.google.android.material.textfield.TextInputEditText(UiStyle.material(this));input.setText("你好，谢谢你。");
                UiDialogs.alert(this).setTitle("Thử dịch với Google Translate").setView(input).setPositiveButton("Dịch",(x,y)->{
                    MlKitModels.test(input.getText().toString(),answer->runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        UiDialogs.alert(this).setTitle("Kết quả dịch thử").setMessage(answer).setPositiveButton("Đóng",null).show();
                    }));
                }).setNegativeButton("Hủy",null).show();
            }else UiDialogs.alert(this).setTitle("Xóa model ML Kit?").setMessage("Không ảnh hưởng MPV, Sherpa hay dữ liệu dịch hiện có.").setPositiveButton("Xóa",(x,y)->{MlKitModels.delete(result);renderPage();}).setNegativeButton("Hủy",null).show();
        }).setNegativeButton("Đóng",null).show();
    }
    private void renderEntries(List<ModelEntry> entries){
        if(listBody==null)return;listBody.removeAllViews();
        int count=0;for(ModelEntry item:entries)if(item.matches(search,installedOnly)){
            count++;Class<?> target=page==ModelManager.Page.TTS?PiperModelsActivity.class:AsrModelsActivity.class;
            ModelCard.add(listBody,item,page==ModelManager.Page.TTS?"tts":"asr",()->openDetails(target,item.id));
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
        if(task!=null)return false;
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
        super.onActivityResult(code,result,data);int index=code-20;
        if(index<0||index>=RuntimeModule.values().length||result!=RESULT_OK||data==null||data.getData()==null||!safeMutation())return;
        Card c=cards.get(RuntimeModule.values()[index]);Uri uri=data.getData();
        run(c,"Đang xác minh…",j->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Không đọc được ZIP");c.module.install(this,in,j);}},"Đã sẵn sàng",false,true);
    }
    @Override public void onBackPressed(){if(task!=null){Toast.makeText(this,"Hủy tác vụ trước khi quay lại",Toast.LENGTH_SHORT).show();return;}super.onBackPressed();}
    @Override protected void onDestroy(){if(task!=null)task.cancel();super.onDestroy();}
}
