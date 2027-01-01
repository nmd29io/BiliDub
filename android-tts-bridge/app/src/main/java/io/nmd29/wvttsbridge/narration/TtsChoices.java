package io.nmd29.wvttsbridge.narration;
import io.nmd29.wvttsbridge.settings.SettingsUi;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.runtime.PiperModels;
import io.nmd29.wvttsbridge.runtime.ModelManager;
import io.nmd29.wvttsbridge.runtime.PiperRuntime;
import io.nmd29.wvttsbridge.runtime.VietTinyModels;
import io.nmd29.wvttsbridge.runtime.DongLaoRuntime;
import io.nmd29.wvttsbridge.runtime.DongLaoVoiceData;
import io.nmd29.wvttsbridge.runtime.DongLaoVoicePack;
import io.nmd29.wvttsbridge.playback.PlaybackService;

import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.runtime.RuntimeManagerActivity;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.speech.tts.*;
import android.widget.*;
import java.util.*;

/** Android engines and voices are discovered from the installed service, never a hard-coded catalog. */
public final class TtsChoices {
    public static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("bridge",Context.MODE_PRIVATE);}
    public static String engineLabel(Context c){
        String pkg=new AndroidPreferenceStore(c).get(PreferenceStore.TTS_ENGINE);
        if(pkg.isEmpty())return "Hệ thống";
        if(DongLaoRuntime.ENGINE.equals(pkg))return DongLaoRuntime.ready(c)?"DongLaoTTS · offline":"DongLaoTTS · chưa sẵn sàng";
        if(VietTinyModels.ENGINE.equals(pkg))return VietTinyModels.ready(c)?"VietTiny · offline":"VietTiny · chưa sẵn sàng";
        if(PiperModels.ENGINE.equals(pkg))return PiperRuntime.available(c)?"Sherpa · Piper · offline":"Piper · chưa cài runtime";
        try{return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg,0)).toString();}
        catch(Exception e){return pkg;}
    }
    public static String voiceLabel(Context c){if(DongLaoRuntime.selected(c))return DongLaoRuntime.voiceLabel(c);if(VietTinyModels.ENGINE.equals(new AndroidPreferenceStore(c).get(PreferenceStore.TTS_ENGINE)))return VietTinyModels.voiceLabel(new AndroidPreferenceStore(c).get(PreferenceStore.TTS_VOICE));if(PiperModels.ENGINE.equals(new AndroidPreferenceStore(c).get(PreferenceStore.TTS_ENGINE)))try{return PiperModels.selected(c).label;}catch(Exception e){return "Nhập model";}String v=new AndroidPreferenceStore(c).get(PreferenceStore.TTS_VOICE);return v.isEmpty()?"Mặc định":v;}
    private static void engineChoices(Activity a,List<String> keys,List<String> labels){
        keys.add("");labels.add("Mặc định hệ thống");if(PiperRuntime.available(a)){keys.add(PiperModels.ENGINE);labels.add("Sherpa · Piper (runtime)");}
        if(DongLaoRuntime.ready(a)){keys.add(DongLaoRuntime.ENGINE);labels.add("DongLaoTTS · Q8_0 offline");}
        if(VietTinyModels.ready(a)){keys.add(VietTinyModels.ENGINE);labels.add("VietTiny · Offline (24 giọng)");}
        PackageManager pm=a.getPackageManager();
        List<ResolveInfo> services=pm.queryIntentServices(new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),0);
        for(ResolveInfo r:services){
            if(r.serviceInfo==null)continue;String pkg=r.serviceInfo.packageName;if(keys.contains(pkg))continue;
            keys.add(pkg);labels.add(r.loadLabel(pm).toString());
        }
    }
    private static void selectEngine(Context c,String key){
        AndroidPreferenceStore p=new AndroidPreferenceStore(c);
        if(key.equals(p.get(PreferenceStore.TTS_ENGINE)))return;
        if(DongLaoRuntime.ENGINE.equals(key)){DongLaoRuntime.select(c);return;}
        DongLaoRuntime.releaseMemory();
        if(VietTinyModels.ENGINE.equals(key)){VietTinyModels.select(c,VietTinyModels.DEFAULT_VOICE);return;}
        p.edit().put(PreferenceStore.TTS_ENGINE,key).remove(PreferenceStore.TTS_VOICE).apply();
        PiperRuntime.releaseMemory();
    }
    public static void engineControls(Activity a,android.widget.LinearLayout layout,Runnable changed){
        List<String> keys=new ArrayList<>(),labels=new ArrayList<>();engineChoices(a,keys,labels);
        List<SettingsUi.MenuCard> cards=new ArrayList<>();
        Runnable[] refresh=new Runnable[1];refresh[0]=()->{
            String current=new AndroidPreferenceStore(a).get(PreferenceStore.TTS_ENGINE);
            for(int i=0;i<keys.size();i++){final int k=i;String key=keys.get(i);
                cards.get(i).bind(labels.get(i),"","tts",true,key.equals(current),()->{
                    if(!key.equals(new AndroidPreferenceStore(a).get(PreferenceStore.TTS_ENGINE))){selectEngine(a,key);changed.run();refresh[0].run();}
                });
            }
        };
        for(int i=0;i<keys.size();i++)cards.add(SettingsUi.menuCard(layout,labels.get(i),"","tts",true,false,null));
        refresh[0].run();
        SettingsUi.menuCard(layout,"Runtime TTS","Sherpa · eSpeak · QuickJS","runtime",false,false,()->a.startActivity(RuntimeManagerActivity.piperIntent(a)));
    }
    public static void engines(Activity a,Runnable changed){
        engines(a,changed,()->piperModels(a),()->a.startActivity(RuntimeManagerActivity.piperIntent(a)));
    }
    public static void engines(Activity a,Runnable changed,Runnable piperAction,Runnable runtimeAction){
        List<String> keys=new ArrayList<>(),labels=new ArrayList<>();engineChoices(a,keys,labels);
        int selected=keys.indexOf(new AndroidPreferenceStore(a).get(PreferenceStore.TTS_ENGINE));
        UiDialogs.menu(a).setTitle("Bộ máy TTS").setSingleChoiceItems(labels.toArray(new String[0]),selected,(d,i)->{
            selectEngine(a,keys.get(i));
            changed.run();d.dismiss();
            if(PiperModels.ENGINE.equals(keys.get(i)))piperAction.run();else if(VietTinyModels.ENGINE.equals(keys.get(i)))vietTinyVoices(a,changed,null);else if(DongLaoRuntime.ENGINE.equals(keys.get(i)))dongLaoVoices(a,changed,null);else PiperRuntime.releaseMemory();
        }).setNeutralButton("Runtime và model",(d,i)->runtimeAction.run()).setNegativeButton("Hủy",null).show();
    }
    public static void installPiper(Activity a){
        UiDialogs.alert(a).setTitle("Cài Piper riêng").setMessage("Tải APK chính thức, xác nhận cài đặt Android, chọn model trong Piper rồi quay lại chọn bộ máy TTS. BiliDub không cần bản Full.").setPositiveButton("Mở trang tải",(d,i)->{try{a.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/piper-tts-apps/piper-app-android/releases/tag/latest")));}catch(Exception e){Toast.makeText(a,"Không mở được trang tải Piper",Toast.LENGTH_LONG).show();}}).setNegativeButton("Hủy",null).show();
    }
    public static void piperModels(Activity a){a.startActivity(ModelManager.intent(a,ModelManager.Page.TTS));}
    public static void vietTinyVoices(Activity a,Runnable changed,Runnable preview){
        if(!VietTinyModels.ready(a)){piperModels(a);return;}
        String[] voices=VietTinyModels.voices(),labels=VietTinyModels.labels();
        String current=VietTinyModels.voice(new AndroidPreferenceStore(a).get(PreferenceStore.TTS_VOICE));
        java.util.function.BiConsumer<Integer,Boolean> select=(k,listen)->{
            VietTinyModels.select(a,voices[k]);changed.run();if(listen&&preview!=null)preview.run();
        };
        UiDialogs.Menu picker=UiDialogs.menu(a).setTitle("Giọng VietTiny").searchable(true)
            .setSingleChoiceItems(labels,VietTinyModels.sid(current),(d,k)->{d.dismiss();select.accept(k,false);});
        if(preview!=null)picker.previewAction((d,k)->{d.dismiss();select.accept(k,true);});
        picker.setNegativeButton("Đóng",null).show();
    }
    public static void dongLaoVoices(Activity a,Runnable changed,Runnable preview){
        if(!DongLaoRuntime.ready(a)){piperModels(a);return;}
        final Map<String,DongLaoVoiceData.Voice> catalogue;
        try{catalogue=DongLaoVoicePack.catalogue(a);}catch(java.io.IOException e){Toast.makeText(a,"Không đọc được danh mục giọng",Toast.LENGTH_SHORT).show();return;}
        dongLaoVoiceList(a,changed,preview,catalogue,"");
    }
    private static void dongLaoVoiceList(Activity a,Runnable changed,Runnable preview,Map<String,DongLaoVoiceData.Voice> catalogue,String group){
        boolean installed=DongLaoVoicePack.installed(a);
        List<DongLaoVoiceData.Voice> voices=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        int selected=-1;String current=DongLaoRuntime.voice(a);
        for(DongLaoVoiceData.Voice v:catalogue.values()){
            if(!installed&&!DongLaoVoiceData.DEFAULT.equals(v.id)||!group.isEmpty()&&!group.equals(v.group()))continue;
            if(v.id.equals(current)&&DongLaoRuntime.selected(a))selected=voices.size();
            voices.add(v);labels.add(v.label());
        }
        java.util.function.BiConsumer<Integer,Boolean> select=(i,listen)->{
            if(!DongLaoRuntime.select(a,voices.get(i).id)){Toast.makeText(a,"Giọng chưa sẵn sàng",Toast.LENGTH_SHORT).show();return;}
            changed.run();if(listen&&preview!=null)preview.run();
        };
        UiDialogs.Menu picker=UiDialogs.menu(a).setTitle(installed?"Giọng DongLaoTTS · "+voices.size():"Giọng DongLaoTTS")
            .searchable(installed).setSingleChoiceItems(labels.toArray(new String[0]),selected,(d,i)->{d.dismiss();select.accept(i,false);});
        if(preview!=null)picker.previewAction((d,i)->{d.dismiss();select.accept(i,true);});
        if(installed)picker.setNeutralButton("Lọc giọng",(d,i)->{
            Map<String,Integer> groups=new LinkedHashMap<>();
            for(DongLaoVoiceData.Voice v:catalogue.values())groups.put(v.group(),groups.getOrDefault(v.group(),0)+1);
            List<String> keys=new ArrayList<>(),items=new ArrayList<>();keys.add("");items.add("Tất cả · "+catalogue.size());
            for(Map.Entry<String,Integer> e:groups.entrySet()){keys.add(e.getKey());items.add(e.getKey()+" · "+e.getValue());}
            UiDialogs.menu(a).setTitle("Lọc giọng DongLaoTTS").setSingleChoiceItems(items.toArray(new String[0]),keys.indexOf(group),(dialog,k)->{dialog.dismiss();dongLaoVoiceList(a,changed,preview,catalogue,keys.get(k));}).setNegativeButton("Đóng",null).show();
        });
        else picker.setNeutralButton("Tải 655 giọng",(d,i)->a.startActivity(ModelManager.intent(a,ModelManager.Page.TTS).putExtra("donglaoVoicePack",true)));
        picker.setNegativeButton("Đóng",null).show();
    }
    public static void voices(Activity a,Runnable changed){voices(a,changed,null);}
    public static void voices(Activity a,Runnable changed,Runnable preview){
        String pkg=new AndroidPreferenceStore(a).get(PreferenceStore.TTS_ENGINE);
        if(DongLaoRuntime.ENGINE.equals(pkg)){dongLaoVoices(a,changed,preview);return;}
        if(VietTinyModels.ENGINE.equals(pkg)){vietTinyVoices(a,changed,preview);return;}
        if(PiperModels.ENGINE.equals(pkg)){
            List<PiperModels.Model> models=PiperModels.list(a);if(models.isEmpty()){piperModels(a);return;}
            String[] labels=new String[models.size()];int selected=-1;String current=new AndroidPreferenceStore(a).get(PreferenceStore.TTS_VOICE);
            for(int k=0;k<labels.length;k++){labels[k]=models.get(k).label;if(models.get(k).id.equals(current))selected=k;}
            java.util.function.BiConsumer<Integer,Boolean> select=(k,listen)->{
                PiperModels.Model m=models.get(k);new AndroidPreferenceStore(a).edit().put(PreferenceStore.TTS_VOICE,m.id).put(PreferenceStore.PIPER_SPEAKER,0).apply();changed.run();
                if(m.info.speakers>1){String[] speakers=new String[Math.min(1000,m.info.speakers)];for(int i=0;i<speakers.length;i++)speakers[i]="Speaker "+i;
                    UiDialogs.menu(a).setTitle("Speaker").searchable(speakers.length>8).setSingleChoiceItems(speakers,0,(dialog,i)->{new AndroidPreferenceStore(a).edit().put(PreferenceStore.PIPER_SPEAKER,i).apply();dialog.dismiss();changed.run();if(listen&&preview!=null)preview.run();}).setNegativeButton("Đóng",null).show();
                }else if(listen&&preview!=null)preview.run();
            };
            UiDialogs.Menu picker=UiDialogs.menu(a).setTitle("Giọng Piper đã cài").searchable(true).setSingleChoiceItems(labels,selected,(d,k)->{d.dismiss();select.accept(k,false);});
            if(preview!=null)picker.previewAction((d,k)->{d.dismiss();select.accept(k,true);});
            picker.setNeutralButton("Quản lý model",(d,i)->piperModels(a)).setNegativeButton("Đóng",null).show();return;

        }
        Handler main=new Handler(Looper.getMainLooper());TextToSpeech[] probe={null};boolean[] done={false};
        AlertDialog wait=UiDialogs.alert(a).setMessage("Đang đọc danh sách giọng…").setNegativeButton("Hủy",null).create();
        Runnable release=()->{done[0]=true;if(probe[0]!=null){probe[0].shutdown();probe[0]=null;}};
        wait.setOnCancelListener(d->release.run());
        wait.setOnDismissListener(d->{if(!done[0])release.run();});
        if(!UiDialogs.show(a,wait)){release.run();return;}
        TextToSpeech.OnInitListener listener=status->main.post(()->{
            if(done[0])return;
            List<String> keys=new ArrayList<>(),labels=new ArrayList<>();keys.add("");labels.add("Mặc định theo ngôn ngữ");
            if(status==TextToSpeech.SUCCESS&&probe[0]!=null)try{
                Set<Voice> voices=probe[0].getVoices();
                if(voices!=null){
                    List<Voice> sorted=new ArrayList<>(voices);sorted.sort(Comparator.comparing(Voice::getName));
                    for(Voice v:sorted){String lang=v.getLocale().getLanguage();if(!"vi".equals(lang)&&!"vie".equals(lang)&&!"zh".equals(lang)&&!"zho".equals(lang)&&!"cmn".equals(lang)&&!Arrays.asList("en","ja","ko","yue").contains(lang))continue;
                        keys.add(v.getName());labels.add(v.getName()+(v.isNetworkConnectionRequired()?" · Mạng":" · Offline"));}
                }
            }catch(RuntimeException ignored){}
            release.run();wait.dismiss();
            if(a.isFinishing()||a.isDestroyed())return;
            int at=keys.indexOf(new AndroidPreferenceStore(a).get(PreferenceStore.TTS_VOICE));
            if(keys.size()==1)UiDialogs.alert(a).setTitle("Giọng đọc").setMessage(status==TextToSpeech.SUCCESS?"Engine không công bố giọng Việt/Trung riêng. Chọn model trong ứng dụng TTS.":"Không đọc được danh sách giọng. Kiểm tra engine.").setPositiveButton("Dùng mặc định",(d,i)->{new AndroidPreferenceStore(a).edit().remove(PreferenceStore.TTS_VOICE).apply();changed.run();}).setNegativeButton("Hủy",null).show();
            else {
                java.util.function.BiConsumer<Integer,Boolean> select=(i,listen)->{new AndroidPreferenceStore(a).edit().put(PreferenceStore.TTS_VOICE,keys.get(i)).apply();changed.run();if(listen&&preview!=null)preview.run();};
                UiDialogs.Menu picker=UiDialogs.menu(a).setTitle("Giọng đọc").searchable(true).setSingleChoiceItems(labels.toArray(new String[0]),at,(d,i)->{d.dismiss();select.accept(i,false);});
                if(preview!=null)picker.previewAction((d,i)->{d.dismiss();select.accept(i,true);});
                picker.setNegativeButton("Hủy",null).show();
            }

        });
        try{probe[0]=pkg.isEmpty()?new TextToSpeech(a.getApplicationContext(),listener):new TextToSpeech(a.getApplicationContext(),listener,pkg);}
        catch(RuntimeException e){release.run();wait.dismiss();Toast.makeText(a,"Không mở được engine",Toast.LENGTH_SHORT).show();}
        main.postDelayed(()->{if(!done[0]){release.run();wait.dismiss();if(!a.isDestroyed())Toast.makeText(a,"Engine chưa sẵn sàng",Toast.LENGTH_SHORT).show();}},10000);
    }
    public static boolean translationEnabled(Context c){try{return Settings.load(c.getFilesDir()).translate;}catch(Exception e){return false;}}
    public static void toggleTranslation(Activity a,Runnable changed){
        try{Settings.setTranslateEnabled(a.getFilesDir(),!translationEnabled(a));PlaybackService.refreshSettings(a);changed.run();}catch(Exception e){Toast.makeText(a,"Không lưu được bộ dịch",Toast.LENGTH_SHORT).show();}
    }
    public static void quickTranslation(Activity a,Runnable changed){
        try{
            Settings cfg=Settings.load(a.getFilesDir());android.widget.LinearLayout body=SettingsUi.column(a);SettingsUi.contentPadding(body,0);
            android.widget.ScrollView scroll=new android.widget.ScrollView(a);scroll.addView(body);
            com.google.android.material.bottomsheet.BottomSheetDialog dialog=UiDialogs.sheet(a,"Dịch",scroll,null);
            SettingsUi.menuCard(body,"Bộ dịch / model",cfg.translationLabel(),"translate",false,false,()->{dialog.dismiss();translation(a,changed);});
            SettingsUi.menuCard(body,"Quản lý model","Runtime và model","runtime",false,false,()->{dialog.dismiss();a.startActivity(ModelManager.intent(a,ModelManager.Page.TRANSLATION));});
            if(!cfg.isOffline())SettingsUi.menuCard(body,"DNS","DNS bộ dịch online","",false,false,()->{dialog.dismiss();stvDns(a,changed);});
            int target=Arrays.asList(Settings.TARGETS).indexOf(cfg.targetLanguage());
            SettingsUi.menuCard(body,"Ngôn ngữ đích",target<0?"Tiếng Việt":Settings.TARGET_LABELS[target],"",false,false,cfg.isApi()?()->{
                dialog.dismiss();UiDialogs.menu(a).setTitle("Ngôn ngữ dịch").setSingleChoiceItems(Settings.TARGET_LABELS,Arrays.asList(Settings.TARGETS).indexOf(cfg.target),(d,k)->{try{Settings.setTarget(a.getFilesDir(),Settings.TARGETS[k]);PlaybackService.refreshSettings(a);changed.run();d.dismiss();}catch(Exception e){Toast.makeText(a,"Không lưu được ngôn ngữ",Toast.LENGTH_SHORT).show();}}).show();
            }:null);
            UiDialogs.show(a,dialog);
        }catch(Exception e){for(String line:io.nmd29.wvttsbridge.infrastructure.CrashLog.describe(e).split("\n"))BridgeLog.add("UI · "+line);Toast.makeText(a,"Lỗi cài đặt",Toast.LENGTH_SHORT).show();}
    }
    public static void translation(Activity a,Runnable changed){translation(a,changed,()->a.startActivity(ModelManager.intent(a,ModelManager.Page.TRANSLATION)));}
    public static void translation(Activity a,Runnable changed,Runnable manageModels){
        try{Settings c=Settings.load(a.getFilesDir());
            List<io.nmd29.wvttsbridge.runtime.ModelEntry> models=io.nmd29.wvttsbridge.runtime.TranslationModels.selectable(a);
            List<String> names=new ArrayList<>(Arrays.asList(c.translators()));int selected=c.selection();
            for(io.nmd29.wvttsbridge.runtime.ModelEntry m:models){if(c.translate&&m.id.equals(c.offlineModel))selected=names.size();names.add(m.title+" · Offline");}
            UiDialogs.menu(a).setTitle("Bộ dịch phụ đề").setSingleChoiceItems(names.toArray(new String[0]),selected,(d,i)->{
            if(i==Settings.INDEX||i==Settings.CUSTOM){d.dismiss();TranslationOptions.api(a,i==Settings.INDEX,changed);return;}
            try{if(i>=c.translators().length){
                String id=models.get(i-c.translators().length).id;
                if(io.nmd29.wvttsbridge.runtime.TranslationModels.selectable(a).stream().noneMatch(m->m.id.equals(id)))throw new IllegalStateException("Model chưa sẵn sàng");
                Settings.selectOffline(a.getFilesDir(),id);
            }else Settings.select(a.getFilesDir(),i);PlaybackService.refreshSettings(a);changed.run();d.dismiss();}
            catch(Exception e){Toast.makeText(a,"Không lưu được bộ dịch",Toast.LENGTH_SHORT).show();}
        }).setNeutralButton(c.isOffline()?"Model":"DNS", (d,i)->{if(c.isOffline())manageModels.run();else stvDns(a,changed);}).setNegativeButton("Đóng",null).show();}catch(Exception e){for(String line:io.nmd29.wvttsbridge.infrastructure.CrashLog.describe(e).split("\n"))BridgeLog.add("UI · "+line);Toast.makeText(a,"Lỗi cài đặt",Toast.LENGTH_SHORT).show();}
    }
    static void stvDns(Activity a,Runnable changed){
        try{
            Settings c=Settings.load(a.getFilesDir());
            boolean api=c.isApi();UiDialogs.menu(a).setTitle(api?"DNS API dịch":"DNS Sáng Tác Việt")
                .setSingleChoiceItems(new String[]{"DNS hệ thống","Cloudflare DNS qua HTTPS"},(api?c.apiDoh:c.stvDoh)?1:0,(d,i)->{
                    try{if(api)Settings.setApiDoh(a.getFilesDir(),i==1);else Settings.setStvDoh(a.getFilesDir(),i==1);PlaybackService.refreshSettings(a);changed.run();d.dismiss();Toast.makeText(a,i==1?"Đã bật Cloudflare DNS cho bộ dịch":"Đã dùng DNS hệ thống",Toast.LENGTH_SHORT).show();}
                    catch(Exception e){Toast.makeText(a,"Lỗi lưu DNS",Toast.LENGTH_SHORT).show();}
                }).setNegativeButton("Hủy",null).show();
        }catch(Exception e){Toast.makeText(a,"Lỗi cài đặt DNS",Toast.LENGTH_SHORT).show();}
    }
    public static void androidSettings(Activity a){try{a.startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(Exception e){a.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}}
    public static void log(Activity a){
        BridgeLog.captureMemory();
        TextView t=UiStyle.textView(a);t.setText(BridgeLog.snapshot());t.setTextIsSelectable(true);t.setTextSize(12);
        ScrollView s=new ScrollView(a);s.setPadding(16,12,16,0);s.addView(t);
        LinearLayout root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);
        EditText search=UiStyle.input(a);search.setSingleLine(true);search.setHint("Lọc nhật ký");UiStyle.field(search);root.addView(UiStyle.clearableSearch(search));
        com.google.android.material.materialswitch.MaterialSwitch errors=UiStyle.switchControl(a);errors.setText("Chỉ lỗi");root.addView(errors);
        root.addView(s,new LinearLayout.LayoutParams(-1,0,1));
        java.util.function.Supplier<String> filtered=()->{
            String all=BridgeLog.snapshot(),q=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            if(q.isEmpty()&&!errors.isChecked())return all;
            StringBuilder out=new StringBuilder();for(String line:all.split("\n")){String lower=line.toLowerCase(java.util.Locale.ROOT);if((q.isEmpty()||lower.contains(q))&&(!errors.isChecked()||lower.contains("lỗi")||lower.contains("error")||lower.contains("exception")||lower.matches(".*http [45][0-9][0-9].*")))out.append(line).append('\n');}return out.toString();
        };
        Button share=UiStyle.action(a);share.setText("Chia sẻ nhật ký đang hiển thị");root.addView(share);share.setOnClickListener(v->{Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,filtered.get());a.startActivity(Intent.createChooser(send,"Chia sẻ nhật ký"));});
        AlertDialog dialog=UiDialogs.form(a).setTitle("Nhật ký BiliDub · lưu trên thiết bị").setView(root).setPositiveButton("Sao chép",(d,i)->{
            ((android.content.ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("BiliDub",filtered.get()));
        }).setNeutralButton("Xóa",(d,i)->BridgeLog.clear()).setNegativeButton("Đóng",null).show();
        if(!dialog.isShowing())return;
        Handler ui=new Handler(Looper.getMainLooper());
        Runnable refresh=new Runnable(){public void run(){
            if(!dialog.isShowing())return;
            String next=filtered.get();
            if(!t.hasSelection()&&!next.contentEquals(t.getText())){
                boolean follow=!s.canScrollVertically(1);int oldY=s.getScrollY();
                t.setText(next);
                s.post(()->{if(dialog.isShowing()){if(follow)s.scrollTo(0,t.getHeight());else s.scrollTo(0,oldY);}});
            }
            ui.postDelayed(this,500);
        }};
        s.post(()->{if(dialog.isShowing())s.scrollTo(0,t.getHeight());});
        dialog.setOnDismissListener(d->ui.removeCallbacks(refresh));ui.postDelayed(refresh,500);
    }
}

