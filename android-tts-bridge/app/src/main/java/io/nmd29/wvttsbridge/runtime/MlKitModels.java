package io.nmd29.wvttsbridge.runtime;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Offline translation model store managed by ML Kit. No shared native engine or app data mutations. */
public final class MlKitModels {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean busy=new AtomicBoolean();
    private MlKitModels(){}
    private static TranslateRemoteModel model(String lang){return new TranslateRemoteModel.Builder(lang).build();}
    private static final String[] LANGUAGES={TranslateLanguage.CHINESE,TranslateLanguage.VIETNAMESE};
    public static boolean busy(){return busy.get();}
    private static boolean installed()throws Exception{
        RemoteModelManager manager=RemoteModelManager.getInstance();
        for(String lang:LANGUAGES)if(!Tasks.await(manager.isModelDownloaded(model(lang))))return false;
        return true;
    }
    public static void status(Consumer<ModelEntry> success,Consumer<String> failure){
        WORKER.execute(()->{
            try{success.accept(new ModelEntry("mlkit-zh-vi","Google ML Kit","Trung → Việt · dịch offline",0,installed(),false));}
            catch(Exception e){failure.accept("Không đọc được trạng thái ML Kit: "+reason(e));}
        });
    }
    private interface Work {String run()throws Exception;}
    private static void submit(Work work,Consumer<String> done){
        if(!busy.compareAndSet(false,true)){done.accept("ML Kit đang có tác vụ");return;}
        WORKER.execute(()->{
            String message;
            try{message=work.run();}catch(Exception e){message="Lỗi ML Kit: "+reason(e);}
            finally{busy.set(false);}
            done.accept(message);
        });
    }
    public static void download(Consumer<String> done){
        submit(()->{
            RemoteModelManager manager=RemoteModelManager.getInstance();
            DownloadConditions conditions=new DownloadConditions.Builder().requireWifi().build();
            for(String lang:LANGUAGES)if(!Tasks.await(manager.isModelDownloaded(model(lang))))Tasks.await(manager.download(model(lang),conditions));
            if(!installed())throw new IllegalStateException("Model chưa sẵn sàng");
            return "Đã tải model Trung và Việt";
        },done);
    }
    public static void delete(Consumer<String> done){
        submit(()->{
            RemoteModelManager manager=RemoteModelManager.getInstance();
            for(String lang:LANGUAGES)if(Tasks.await(manager.isModelDownloaded(model(lang))))Tasks.await(manager.deleteDownloadedModel(model(lang)));
            return "Đã xóa model ML Kit";
        },done);
    }
    /** Manual smoke test only. No background download, no fallback or cache writes. */
    public static void test(String input,Consumer<String> done){
        submit(()->{
            if(!installed())throw new IllegalStateException("Tải đủ model trước khi thử dịch");
            String text=input.trim();if(text.isEmpty()||text.length()>4000)throw new IllegalArgumentException("Nhập 1–4000 ký tự");
            Translator client=Translation.getClient(new TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(TranslateLanguage.VIETNAMESE).build());
            try{
                String result=Tasks.await(client.translate(text));
                if(result==null||result.trim().isEmpty())throw new IllegalStateException("Kết quả trống");
                return "Google Translate · "+result;
            }finally{client.close();}
        },done);
    }
    private static String reason(Exception e){
        Throwable cause=e.getCause()==null?e:e.getCause();return cause.getMessage()==null?cause.getClass().getSimpleName():cause.getMessage();
    }
}
