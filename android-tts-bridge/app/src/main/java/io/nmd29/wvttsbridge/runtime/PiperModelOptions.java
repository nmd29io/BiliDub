package io.nmd29.wvttsbridge.runtime;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.SettingsUi;
import io.nmd29.wvttsbridge.narration.AudioOutput;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.history_storage.DiskCache;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.R;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.File;

final class PiperModelOptions {
    private final Activity host;
    private final Runnable refresh;
    private final java.util.function.Consumer<String> status;
    private com.google.android.material.bottomsheet.BottomSheetDialog toolsSheet;
    PiperModelOptions(Activity host,Runnable refresh,java.util.function.Consumer<String> status,Bundle state){
        this.host=host;this.refresh=refresh;this.status=status;
        if(state!=null){modelUri=state.getParcelable("model");configUri=state.getParcelable("config");}
    }
    void save(Bundle state){state.putParcelable("model",modelUri);state.putParcelable("config",configUri);}
    boolean busy(){return importing||downloadJob.busy();}
    private void note(String value){if(destroyed||host.isDestroyed()||host.isFinishing())return;status.accept(value);if(message!=null)message.setText(value);}
    private void render(){if(!destroyed&&!host.isDestroyed()&&!host.isFinishing())refresh.run();refreshButtons();}
    void open(String id){if(busy())return;for(PiperModels.Model model:PiperModels.list(host))if(model.id.equals(id)){modelActions(model);return;}note("Không tìm thấy model");}


    private static final int MODEL=70,CONFIG=71,LEXICONS=72;
    private Uri modelUri,configUri;
    private LinearLayout body;private Button modelButton,configButton,importButton,lexiconButton;
    private TextView message;private boolean importing,foreground,destroyed;
    private final PiperCatalog.JobSlot downloadJob=new PiperCatalog.JobSlot();
    private PiperCatalog.JobSlot catalogJob;private AlertDialog catalogDialog,downloadDialog;private AudioOutput preview;
    private final PiperCatalog.JobSlot sampleJob=new PiperCatalog.JobSlot();
    private final java.util.concurrent.ExecutorService sampleWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private android.media.MediaPlayer samplePlayer;private AlertDialog sampleDialog;private String sampleInfo;
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean nativeMode(){return PiperRuntime.available(host);}
    private void chooseModel(PiperModels.Model m){
        if(nativeMode()){PiperModels.select(host,m);render();return;}
        UiDialogs.alert(host).setTitle("Nhập "+m.label+" vào Piper")
            .setMessage("Trong Piper: Settings → Import Model from Files. Khi chọn ONNX và JSON, mở nguồn BiliDub · Model Piper, rồi thư mục "+m.label+". Sau khi nhập và chọn giọng, quay lại BiliDub chọn Piper trong Bộ máy TTS.")
            .setPositiveButton("Mở Piper",(d,i)->openPiper()).setNegativeButton("Đóng",null).show();
    }
    private void openPiper(){try{Intent i=host.getPackageManager().getLaunchIntentForPackage("dev.ihorshevchuk.piper");if(i!=null){host.startActivity(i);return;}}catch(Exception ignored){}TtsChoices.installPiper(host);}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private Button button(String title,Runnable fn){Button b=UiStyle.action(host);b.setAllCaps(false);b.setMinHeight(dp(48));b.setText(title);b.setOnClickListener(v->fn.run());return b;}
    private TextView text(String s,int size){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);return t;}
    void showImport(){
        if(busy()||toolsSheet!=null)return;
        ScrollView scroll=new ScrollView(host);body=SettingsUi.column(host);SettingsUi.contentPadding(body,0);scroll.addView(body);
        modelButton=button("Chọn model ONNX",()->pick(MODEL));configButton=button("Chọn config JSON",()->pick(CONFIG));importButton=button(nativeMode()?"Nhập và sử dụng":"Nhập model vào kho",this::install);
        body.addView(modelButton);body.addView(configButton);body.addView(importButton);
        lexiconButton=button(PiperRuntime.lexiconsInstalled(host)?"Từ điển bổ sung · đã cài":"Nhập từ điển Nga / Faroe / Pashto (.zip)",()->{if(!importing)pick(LEXICONS);});if(nativeMode())body.addView(lexiconButton);
        if(!nativeMode())body.addView(button("Mở Piper · nhập model",this::openPiper));
        message=text("",14);body.addView(message);refreshButtons();
        showTools("Nhập model Piper",scroll);
    }
    void showSamples(){
        if(busy()||toolsSheet!=null)return;
        ScrollView scroll=new ScrollView(host);body=SettingsUi.column(host);SettingsUi.contentPadding(body,0);scroll.addView(body);addCachedSamples();
        showTools("Mẫu nghe thử đã tải",scroll);
    }
    private void showTools(String title,ScrollView scroll){
        com.google.android.material.bottomsheet.BottomSheetDialog sheet=UiDialogs.sheet(host,title,scroll,"Đóng");
        toolsSheet=sheet;sheet.setOnDismissListener(d->{if(toolsSheet==sheet){toolsSheet=null;body=null;message=null;modelButton=null;configButton=null;importButton=null;lexiconButton=null;}});
        if(!UiDialogs.show(host,sheet)){toolsSheet=null;body=null;message=null;modelButton=null;configButton=null;importButton=null;lexiconButton=null;}
    }
    private void addCachedSamples(){
        LinearLayout section=new LinearLayout(host);section.setOrientation(LinearLayout.VERTICAL);body.addView(section);
        TextView count=text("Đang đọc mẫu…",14);section.addView(count);
        worker.execute(()->{List<PiperCatalog.Voice> rows=PiperCatalog.cachedSamples(host.getApplicationContext());host.runOnUiThread(()->{
            if(host.isDestroyed()||host.isFinishing()||section.getParent()!=body)return;
            count.setText(rows.isEmpty()?"Chưa có mẫu nhận diện được.":""+rows.size()+" mẫu · nghe offline");
            for(PiperCatalog.Voice voice:rows){
                LinearLayout row=new LinearLayout(host);row.setGravity(Gravity.CENTER_VERTICAL);
                TextView label=text(voice.name+" · "+voice.source,15);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                row.addView(button("Nghe",()->sampleActions(voice)));
                row.addView(button("Xóa",()->UiDialogs.alert(host).setMessage("Xóa mẫu "+voice.name+"?").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,i)->{DiskCache.get(host).deleteSample(voice.sample);if(body!=null&&section.getParent()==body){body.removeView(section);addCachedSamples();}render();}).show()));
                section.addView(row);
                section.addView(button("Cài giọng",()->installSampleVoice(voice)));
            }
        });});
    }
    private void installSampleVoice(PiperCatalog.Voice voice){
        if(importing||downloadJob.busy())return;
        for(PiperModels.Model m:PiperModels.list(host))if(PiperModels.hasSource(m,voice)){chooseModel(m);return;}
        UiDialogs.alert(host).setTitle("Cài "+voice.name+"?").setMessage("Tải model ONNX và JSON.").setPositiveButton("Cài",(d,i)->download(voice)).setNegativeButton("Hủy",null).show();
    }
    private void sampleActions(PiperCatalog.Voice voice){
        if(importing)return;String info=voice.detail+"\nMẫu đã tải.";
        AlertDialog d=UiDialogs.alert(host).setTitle(voice.name).setMessage(info).setNeutralButton("Nghe thử",null).setPositiveButton("Cài giọng",(x,i)->installSampleVoice(voice)).setNegativeButton("Đóng",null).create();
        d.setOnDismissListener(x->{if(sampleDialog==d)stopSample();});if(!UiDialogs.show(host,d))return;d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(x->{if(sampleDialog==d)stopSample();else playSample(d,voice,info);});playSample(d,voice,info);
    }
    private void modelActions(PiperModels.Model m){
        if(importing)return;
        if(!nativeMode()){
            UiDialogs.menu(host).setTitle(m.label).setItems(new String[]{"Nhập vào Piper","Đổi tên","Xóa bản tải trong BiliDub"},(d,i)->{
                if(i==0)chooseModel(m);
                else if(i==1){EditText name=UiStyle.input(host);name.setSingleLine(true);name.setText(m.label);UiDialogs.alert(host).setTitle("Đổi tên").setView(name).setPositiveButton("Lưu",(dd,j)->{try{PiperModels.rename(m,name.getText().toString());render();}catch(Exception e){note(e.getMessage());}}).setNegativeButton("Hủy",null).show();}
                else UiDialogs.alert(host).setTitle("Xóa model đã tải?").setMessage("Không xóa giọng đã nhập vào ứng dụng Piper riêng. Chỉ xóa bản lưu do BiliDub quản lý.").setPositiveButton("Xóa",(dd,j)->{PiperModels.delete(host,m);render();}).setNegativeButton("Hủy",null).show();
            }).setNegativeButton("Đóng",null).show();return;
        }
        ArrayList<String> items=new ArrayList<>(Arrays.asList("Dùng model","Nghe thử","Đổi tên"));
        if(m.info.speakers>1)items.add("Chọn speaker");items.add("Xóa model");
        UiDialogs.menu(host).setTitle(m.label).setItems(items.toArray(new String[0]),(d,i)->{
            switch(items.get(i)){
                case "Dùng model":PiperModels.select(host,m);render();break;
                case "Nghe thử":preview(m);break;
                case "Đổi tên":
                    EditText name=UiStyle.input(host);name.setSingleLine(true);name.setText(m.label);
                    UiDialogs.alert(host).setTitle("Đổi tên model").setView(name).setPositiveButton("Lưu",(dd,j)->{try{PiperModels.rename(m,name.getText().toString());render();}catch(Exception e){note(e.getMessage());}}).setNegativeButton("Hủy",null).show();break;
                case "Chọn speaker":
                    int count=Math.min(m.info.speakers,1000);String[] speakers=new String[count];for(int k=0;k<count;k++)speakers[k]="Speaker "+k;
                    UiDialogs.menu(host).setTitle("Speaker").setSingleChoiceItems(speakers,-1,(dialog,k)->{
                        PiperModels.select(host,m);TtsChoices.prefs(host).edit().putInt("piperSpeaker",k).apply();dialog.dismiss();render();
                    }).setNegativeButton("Hủy",null).show();break;
                default:
                    if(m.id.equals(TtsChoices.prefs(host).getString("ttsVoice",""))&&PiperModels.ENGINE.equals(TtsChoices.prefs(host).getString("ttsEngine",""))){note("Chọn giọng khác hoặc Android TTS trước khi xóa model đang dùng.");return;}
                    UiDialogs.alert(host).setTitle("Xóa "+m.label+"?").setMessage("Xóa model trong BiliDub. File nhập từ bộ nhớ vẫn còn.").setPositiveButton("Xóa",(dd,ii)->{PiperModels.delete(host,m);render();}).setNegativeButton("Hủy",null).show();
            }
        }).setNegativeButton("Đóng",null).show();
    }
    private void preview(PiperModels.Model model){
        if(importing)return;importing=true;refreshButtons();note("Đang thử "+model.label+"…");
        Context context=host.getApplicationContext();worker.execute(()->{
            try{long start=android.os.SystemClock.elapsedRealtime();int speaker=model.id.equals(TtsChoices.prefs(context).getString("ttsVoice",""))?TtsChoices.prefs(context).getInt("piperSpeaker",0):0;
                byte[] wav=PiperRuntime.get(context).synthesize(model,"Xin chào, đây là giọng đọc tiếng Việt. Hello, welcome to BiliDub!",speaker);long ms=android.os.SystemClock.elapsedRealtime()-start;
                host.runOnUiThread(()->{if(host.isDestroyed()||host.isFinishing())return;importing=false;refreshButtons();try{if(!foreground)return;if(preview!=null)preview.close();preview=new AudioOutput(host);preview.setVolume(TtsChoices.prefs(host).getInt("voiceVolume",100)/100f);preview.play(wav,30,1);note("TTS · "+ms+" ms");}catch(Exception e){note("Không phát được bản thử");}});
            }catch(Exception e){host.runOnUiThread(()->{if(!host.isDestroyed()){importing=false;refreshButtons();note("Lỗi thử TTS · "+e.getMessage());}});}
            finally{if(PiperModels.ENGINE.equals(TtsChoices.prefs(context).getString("ttsEngine","")))PiperRuntime.warmSelected(context);else PiperRuntime.get(context).unload();}
        });
    }
    void catalog(String src){
        if(importing||downloadJob.busy()||catalogDialog!=null)return;
        final PiperCatalog.JobSlot owned=new PiperCatalog.JobSlot();catalogJob=owned;
        LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(18),dp(8),dp(18),0);
        EditText query=UiStyle.input(host);query.setSingleLine(true);query.setHint("Tìm giọng, tác giả");box.addView(query);
        TextView status=text("Đang tải danh mục…",13);box.addView(status);
        ListView list=new ListView(host);box.addView(list,new LinearLayout.LayoutParams(-1,dp(340)));
        ArrayList<PiperCatalog.Voice> all=new ArrayList<>(),visible=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        Set<String> installedSources=new HashSet<>();for(PiperModels.Model m:PiperModels.list(host))installedSources.addAll(PiperModels.sourceKeys(m));
        Runnable filter=()->{
            String q=normalize(query.getText().toString());visible.clear();adapter.clear();
            for(PiperCatalog.Voice v:all){if(!normalize(v.name+" "+v.detail).contains(q))continue;
                boolean have=installedSources.contains(v.key());
                visible.add(v);adapter.add((have?"✓ ":"")+v.name+"\n"+v.detail);
            }
            adapter.notifyDataSetChanged();
        };
        query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}public void afterTextChanged(android.text.Editable e){}});
        AlertDialog dialog=UiDialogs.alert(host).setTitle(src+" · Tiếng Việt").setView(box).setNeutralButton("Làm mới",null).setNegativeButton("Đóng",null).create();
        catalogDialog=dialog;
        java.util.function.Consumer<Boolean> load=refresh->{
            if(owned.busy())return;PiperCatalog.Job task=owned.begin();status.setText(refresh?"Đang cập nhật…":"Đang mở danh mục…");dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
            worker.execute(()->{
                List<PiperCatalog.Voice> result=null;String note="";
                try{result=PiperCatalog.load(host.getApplicationContext(),src,refresh,task);note=result.size()+" model tương thích · "+(refresh?"đã cập nhật":"danh mục lưu");}
                catch(Exception e){note="Không cập nhật được · "+e.getMessage();try{result=PiperCatalog.load(host.getApplicationContext(),src,false,task);}catch(Exception ignored){}}
                final List<PiperCatalog.Voice> data=result;final String msg=note;
                host.runOnUiThread(()->{if(!owned.complete(task)||host.isDestroyed()||!dialog.isShowing())return;dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);status.setText(msg);if(data!=null){all.clear();all.addAll(data);all.sort(Comparator.comparing(v->normalize(v.name)));filter.run();}});
            });
        };
        dialog.setOnDismissListener(d->{owned.cancel();if(catalogDialog==dialog){catalogDialog=null;catalogJob=null;}if(!destroyed&&!host.isDestroyed()&&!host.isFinishing())render();});
        list.setOnItemClickListener((p,v,pos,id)->{
            if(owned.busy()||pos>=visible.size())return;PiperCatalog.Voice voice=visible.get(pos);
            for(PiperModels.Model m:PiperModels.list(host))if(PiperModels.hasSource(m,voice)){dialog.dismiss();chooseModel(m);return;}
            String info=voice.detail+"\nTải model và JSON qua mạng.\n"+(voice.sample.isEmpty()?"Nguồn chưa có audio mẫu.":("Nghe mẫu online"+(PiperCatalog.HUB.equals(voice.source)?" (speaker 0)":"")+" · không tải model."));
            AlertDialog.Builder builder=UiDialogs.alert(host).setTitle("Tải "+voice.name+"?").setMessage(info).setPositiveButton("Tải",(d,i)->{dialog.dismiss();download(voice);}).setNegativeButton("Hủy",null);
            if(!voice.sample.isEmpty())builder.setNeutralButton("Nghe thử",null);
            AlertDialog choice=builder.create();
            choice.setOnDismissListener(d->{if(sampleDialog==choice)stopSample();});
            if(!UiDialogs.show(host,choice))return;
            if(!voice.sample.isEmpty())choice.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(x->{
                if(sampleDialog==choice){stopSample();choice.setMessage(info);return;}
                playSample(choice,voice,info);
            });
        });
        if(!UiDialogs.show(host,dialog))return;dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->load.accept(true));load.accept(false);
    }
    private void stopSample(){
        sampleJob.cancel();android.media.MediaPlayer p=samplePlayer;samplePlayer=null;
        if(p!=null)p.release();
        AlertDialog d=sampleDialog;sampleDialog=null;
        if(d!=null&&d.isShowing()){d.getButton(AlertDialog.BUTTON_NEUTRAL).setText("Nghe thử");d.setMessage(sampleInfo);}
        sampleInfo=null;
    }
    private void playSample(AlertDialog d,PiperCatalog.Voice voice,String info){
        stopSample();sampleDialog=d;sampleInfo=info;PiperCatalog.Job job=sampleJob.begin();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setText("Dừng");d.setMessage(info+"\nĐang mở audio mẫu…");
        sampleWorker.execute(()->{
            java.io.File file=null;String error=null;boolean cached=false;
            try{file=java.io.File.createTempFile("piper-sample-",".wav",host.getCacheDir());cached=PiperCatalog.prepareSample(host.getApplicationContext(),job,voice,file);}
            catch(Exception e){error=e.getMessage()==null?"Không tải được mẫu":e.getMessage();}
            final java.io.File wav=file;final String failure=error;final boolean fromCache=cached;
            host.runOnUiThread(()->{
                try{
                    if(!sampleJob.complete(job)||sampleDialog!=d||!d.isShowing()||!foreground||host.isDestroyed())return;
                    if(failure!=null){stopSample();d.setMessage(info+"\n"+failure);return;}
                    android.media.MediaPlayer p=new android.media.MediaPlayer();samplePlayer=p;
                    p.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
                    try(java.io.FileInputStream in=new java.io.FileInputStream(wav)){p.setDataSource(in.getFD());}
                    p.setOnPreparedListener(player->{if(samplePlayer==player&&foreground&&d.isShowing()){player.start();d.setMessage(info+(fromCache?"\nĐang phát mẫu từ cache":"\nĐang phát mẫu"));}});
                    p.setOnCompletionListener(player->{if(samplePlayer==player){stopSample();d.setMessage(info);}});
                    p.setOnErrorListener((player,what,extra)->{if(samplePlayer==player){stopSample();d.setMessage(info+"\nKhông phát được mẫu.");}return true;});
                    p.prepareAsync();
                }catch(Exception e){stopSample();d.setMessage(info+"\nKhông phát được mẫu.");}
                finally{if(wav!=null)wav.delete();}
            });
        });
    }
    private static String normalize(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace('đ','d');}
    private void download(PiperCatalog.Voice v){
        if(importing||downloadJob.busy())return;importing=true;refreshButtons();PiperCatalog.Job task=downloadJob.begin();note("Đang tải "+v.name+"…");BridgeLog.add(v.source+" · bắt đầu tải "+v.name);
        LinearLayout box=new LinearLayout(host);box.setOrientation(1);box.setPadding(dp(24),dp(12),dp(24),dp(12));TextView status=text("Đang tải và kiểm tra JSON…",15);box.addView(status);
        ProgressBar bar=new com.google.android.material.progressindicator.LinearProgressIndicator(io.nmd29.wvttsbridge.shell.UiStyle.material(host));io.nmd29.wvttsbridge.shell.UiStyle.tintWidget(bar);bar.setIndeterminate(true);bar.setMax(100);box.addView(bar);
        AlertDialog dialog=UiDialogs.alert(host).setTitle(v.name).setView(box).setNegativeButton("Hủy tải",null).setCancelable(false).create();downloadDialog=dialog;dialog.setOnDismissListener(d->{if(downloadDialog==dialog)downloadDialog=null;});if(!UiDialogs.show(host,dialog))task.cancel();else dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(x->{task.cancel();status.setText("Đang hủy…");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
        Context context=host.getApplicationContext();worker.execute(()->{
            try{PiperModels.Model m=PiperModels.download(context,v,task,(bytes,total)->host.runOnUiThread(()->{if(!dialog.isShowing()||task.canceled)return;bar.setIndeterminate(total<=0);if(total>0)bar.setProgress((int)(bytes*100/total));status.setText(String.format(Locale.US,"%.1f MB%s",bytes/1048576.0,total>0?String.format(Locale.US," / %.1f MB",total/1048576.0):""));}));
                host.runOnUiThread(()->{if(!downloadJob.complete(task)||host.isDestroyed())return;dialog.dismiss();importing=false;render();note("Đã tải "+m.label+(nativeMode()?" · chạm để sử dụng hoặc nghe thử.":" · chạm để nhập vào Piper."));BridgeLog.add(v.source+" · đã cài "+m.label);});
            }catch(Exception e){host.runOnUiThread(()->{if(!downloadJob.complete(task)||host.isDestroyed())return;dialog.dismiss();importing=false;render();String error=task.canceled?"Đã hủy tải":"Lỗi tải model · "+e.getMessage();note(error);BridgeLog.add(v.source+" · "+error);if(!task.canceled&&!host.isFinishing())UiDialogs.alert(host).setTitle("Không tải được "+v.name).setMessage(error).setPositiveButton("Thử lại",(d,i)->download(v)).setNegativeButton("Đóng",null).show();});}
        });
    }
    void resume(){foreground=true;}
    void pause(){foreground=false;stopSample();if(preview!=null){preview.close();preview=null;}}
    void destroy(){destroyed=true;foreground=false;if(catalogJob!=null)catalogJob.cancel();downloadJob.cancel();AlertDialog activeSample=sampleDialog;stopSample();if(activeSample!=null)activeSample.dismiss();if(toolsSheet!=null)toolsSheet.dismiss();if(catalogDialog!=null)catalogDialog.dismiss();if(downloadDialog!=null)downloadDialog.dismiss();sampleWorker.shutdownNow();worker.shutdownNow();if(preview!=null)preview.close();}
    private void refreshButtons(){
        if(modelButton==null||configButton==null||importButton==null||lexiconButton==null)return;
        modelButton.setText(modelUri==null?"Chọn model ONNX":"ONNX · "+PiperModels.name(host,modelUri));
        configButton.setText(configUri==null?"Chọn config JSON":"JSON · "+PiperModels.name(host,configUri));
        modelButton.setEnabled(!importing);configButton.setEnabled(!importing);importButton.setEnabled(!importing&&modelUri!=null&&configUri!=null);lexiconButton.setEnabled(!importing);
    }
    private void pick(int code){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{host.startActivityForResult(i,code);}catch(Exception e){note("Không mở được trình chọn file.");}
    }
    boolean result(int req,int result,Intent data){
        if(req!=MODEL&&req!=CONFIG&&req!=LEXICONS)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();
        try{host.getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        if(req==LEXICONS){importExtra(uri);return true;}
        if(req==MODEL)modelUri=uri;else configUri=uri;refreshButtons();return true;
    }
    private void importExtra(Uri uri){
        if(importing)return;importing=true;refreshButtons();note("Đang kiểm tra gói từ điển…");
        Context context=host.getApplicationContext();
        worker.execute(()->{
            try{
                PiperRuntime.get(context).importLexicons(uri);
                PiperRuntime.warmSelected(context);
                host.runOnUiThread(()->{if(host.isDestroyed())return;importing=false;render();note("Đã cài từ điển bổ sung.");});
            }catch(Exception e){host.runOnUiThread(()->{if(host.isDestroyed())return;importing=false;refreshButtons();note("Lỗi từ điển · "+e.getMessage());});}
        });
    }
    private void install(){
        if(importing||modelUri==null||configUri==null)return;
        importing=true;refreshButtons();note("Đang kiểm tra JSON và sao chép model…");
        final Uri m=modelUri,c=configUri;final Context context=host.getApplicationContext();
        worker.execute(()->{
            try{
                PiperModels.Model item=PiperModels.install(context,m,c);if(PiperRuntime.available(context))PiperModels.select(context,item);
                host.runOnUiThread(()->{if(host.isDestroyed())return;importing=false;modelUri=configUri=null;render();note("Đã nhập "+item.label+(nativeMode()?". Dùng Thử TTS để kiểm tra model.":" · chạm để nhập vào Piper."));});
            }catch(Exception e){host.runOnUiThread(()->{if(host.isDestroyed())return;importing=false;refreshButtons();note("Lỗi nhập model · "+e.getMessage());});}
        });
    }
}
