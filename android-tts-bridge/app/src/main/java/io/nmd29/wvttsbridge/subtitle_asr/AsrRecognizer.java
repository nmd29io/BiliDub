package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.narration.ApiSecret;
import io.nmd29.wvttsbridge.narration.Settings;
import io.nmd29.wvttsbridge.SherpaLoader;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import okhttp3.*;
import org.json.*;
import java.util.concurrent.TimeUnit;

interface AsrRecognizer extends AutoCloseable {
    String recognize(float[] pcm)throws Exception;
    default String detectedLanguage(){return "auto";}
    default void cancelRequest(){}
    default void cancel(){}
    @Override void close();
    static AsrRecognizer open(Context c,AsrConfig cfg)throws Exception{
        if("api".equals(cfg.mode))return new Remote(c,cfg);
        if(!"offline".equals(cfg.mode))throw new IOException("ASR tắt");
        AsrModels.Pack pack=null;for(AsrModels.Pack p:AsrModels.list(c))if(p.id.equals(cfg.model)){pack=p;break;}
        if(pack==null||!AsrModels.installed(AsrModels.root(c),pack))throw new IOException("Chưa cài model ASR");
        if(!AsrConfig.compatible(pack,cfg.language))throw new IOException("Model không hỗ trợ ngôn ngữ đã chọn");
        SherpaLoader.prepare(AsrRuntime.file(c));
        return new Local(pack,new File(AsrModels.root(c),pack.id),cfg.language);
    }
    final class Local implements AsrRecognizer {
        private OfflineRecognizer offline;
        private OnlineRecognizer online;
        private final String language;private String detected="auto";
        public String detectedLanguage(){return detected;}
        Local(AsrModels.Pack pack,File dir,String lang)throws Exception{
            language=lang;if(pack.id.startsWith("sensevoice")){
                OfflineRecognizerConfig c=new OfflineRecognizerConfig();
                OfflineModelConfig m=c.getModelConfig();m.setNumThreads(2);m.setProvider("cpu");m.setTokens(new File(dir,"tokens.txt").getPath());
                m.getSenseVoice().setModel(new File(dir,"model.int8.onnx").getPath());m.getSenseVoice().setLanguage(lang);m.getSenseVoice().setUseInverseTextNormalization(true);
                offline=new OfflineRecognizer(null,c);
            }else{
                OnlineRecognizerConfig c=new OnlineRecognizerConfig();c.setEnableEndpoint(false);c.setDecodingMethod("greedy_search");
                OnlineModelConfig m=c.getModelConfig();m.setNumThreads(2);m.setProvider("cpu");m.setTokens(new File(dir,"tokens.txt").getPath());
                OnlineTransducerModelConfig t=m.getTransducer();
                for(AsrModels.Part p:pack.parts){String f=new File(dir,p.name).getPath();if(p.name.startsWith("encoder"))t.setEncoder(f);else if(p.name.startsWith("decoder"))t.setDecoder(f);else if(p.name.startsWith("joiner"))t.setJoiner(f);}
                online=new OnlineRecognizer(null,c);
            }
        }
        public String recognize(float[] pcm)throws Exception{
            if(offline!=null){OfflineStream s=offline.createStream();try{s.acceptWaveform(pcm,16000);offline.decode(s);OfflineRecognizerResult result=offline.getResult(s);detected="auto".equals(language)?AsrConfig.detected(result.getLang()):language;return result.getText();}finally{s.release();}}
            OnlineStream s=online.createStream("");try{
                s.acceptWaveform(pcm,16000);s.acceptWaveform(new float[4800],16000);s.inputFinished();
                while(online.isReady(s)){if(Thread.currentThread().isInterrupted())throw new InterruptedException();online.decode(s);}
                String text=online.getResult(s).getText();detected="auto".equals(language)?AsrConfig.bilingual(text):language;return text;
            }finally{s.release();}
        }
        public void close(){if(offline!=null)offline.release();if(online!=null)online.release();}
    }
    final class Remote implements AsrRecognizer {
        private final String endpoint,model,language,key;
        private final OkHttpClient client=new OkHttpClient.Builder().connectTimeout(6,TimeUnit.SECONDS).readTimeout(15,TimeUnit.SECONDS).callTimeout(20,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build();
        private volatile Call call;private volatile boolean canceled;
        private String detected="auto";public String detectedLanguage(){return detected;}
        Remote(Context c,AsrConfig cfg)throws Exception{
            this(cfg.url,cfg.apiModel,cfg.language,ApiSecret.readAsr(c,cfg.url));
        }
        Remote(String url,String model,String language,String key)throws Exception{
            this.endpoint=AsrConfig.endpoint(url);this.model=model;this.language=language;this.key=key;
            if(!Settings.validModel(model)||!AsrConfig.language(language))throw new IOException("Cấu hình API ASR không hợp lệ");
        }
        public String recognize(float[] pcm)throws Exception{
            MultipartBody.Builder parts=new MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("model",model);
            if(!"auto".equals(language))parts.addFormDataPart("language","yue".equals(language)?"zh":language);
            MultipartBody body=parts.addFormDataPart("response_format","json")
                .addFormDataPart("file","chunk.wav",RequestBody.create(MediaType.get("audio/wav"),AsrWindow.wave(pcm))).build();
            Request.Builder b=new Request.Builder().url(endpoint).post(body);if(!key.isEmpty())b.header("Authorization","Bearer "+key);
            Call current=client.newCall(b.build());call=current;if(canceled)current.cancel();
            try(Response r=current.execute()){
                if(!r.isSuccessful()||r.body()==null)throw new IOException("ASR API · HTTP "+r.code());
                if(r.body().source().request(65537))throw new IOException("ASR API trả dữ liệu quá lớn");
                JSONObject result=new JSONObject(r.body().string());detected="auto".equals(language)?AsrConfig.detected(result.optString("language")):language;return result.getString("text");
            }finally{call=null;}
        }
        public void cancelRequest(){Call c=call;if(c!=null)c.cancel();}
        public void cancel(){canceled=true;cancelRequest();}
        public void close(){cancel();client.connectionPool().evictAll();client.dispatcher().executorService().shutdown();}
    }
}
