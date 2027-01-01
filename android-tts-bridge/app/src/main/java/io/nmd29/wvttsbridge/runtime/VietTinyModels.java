package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.subtitle_asr.AsrRuntime;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

/** One optional, immutable VietTiny Sherpa pack. No model or dictionary in Base APK. */
public final class VietTinyModels {
    private VietTinyModels(){}
    public static final String ENGINE="builtin:viettiny", ID="viettiny-0.6.1-int8-v2", TITLE="VietTiny-TTS 0.6.1";
    private static final String HF="https://huggingface.co/anhnq1130/VietTiny-TTS/resolve/ec4e2dd8c2af1948273f7c7b7a4974f5f7541d8d/sherpa-onnx/";
    private static final String GH="https://raw.githubusercontent.com/quzanh1130/VietTiny-TTS/d52da446866f915357a6bcd8a1fb6a180da6a971/web/";
    private static final String[][] FILES={
        {"model.onnx",HF,"5f8fa473c0dba3a8645e6f0a8b6c9914e49003a221d9080f572ada450b07c63d","6219485"},
        {"tokens.txt",HF,"de65c6226d5cd4df080cfdc091938b48ad9df13ad34fd58baa272b2456e1d05d","744"},
        {"lexicon.txt.gz",GH,"78784c017d306f233d32cf63510d6dcb3b894f35903ecb7b6eef8eefe99bb145","820786"},
        {"letters.onnx",GH,"cd0529547052dd051baf0457110ed0cf284ee1051b2961c11af564a80d1bc8aa","753282"}
    };
    private static final long DOWNLOAD_BYTES=7_794_297; // exact model + lexicon + letters.onnx + tokens
    private static final String[] VOICES={"truc_ly","ngoc_huyen","hai_dang","quang_son","ngoc_tran","thai_son","thuc_doan","adam_bua","thien_minh","mai_anh","thuy_dung","thien_tam_duc","minh_duc","pham_tuyen","xuan_vinh","thanh_binh","ngoc_linh","doan_trang","minh_triet","my_duyen","quynh_anh","duc_tri","kim_thanh","quoc_tuan"};
    private static final String[] LABELS={"Trúc Ly · Nữ miền Bắc","Ngọc Huyền · Nữ miền Bắc","Hải Đăng · Nam miền Bắc","Quang Sơn · Nam miền Trung","Ngọc Trân · Nữ miền Trung","Thái Sơn · Nam miền Nam","Thục Đoan · Nữ miền Nam","Adam bựa · Nam miền Bắc","Thiện Minh · Nam miền Bắc","Mai Anh · Nữ miền Bắc","Thùy Dung · Nữ miền Nam","Thiền Tâm Đức · Nam miền Bắc","Minh Đức · Nam miền Bắc","Phạm Tuyên · Nam miền Bắc","Xuân Vĩnh · Nam miền Bắc","Thanh Bình · Nam miền Bắc","Ngọc Linh · Nữ miền Bắc","Đoan Trang · Nữ miền Bắc","Minh Triết · Nam miền Nam","Mỹ Duyên · Nữ miền Nam","Quỳnh Anh · Nữ miền Bắc","Đức Trí · Nam miền Nam","Kim Thanh · Nữ miền Nam","Quốc Tuấn · Nam miền Bắc"};
    public static final int VOICE_COUNT=24, SAMPLE_RATE=24000;
    public static final String DEFAULT_VOICE="hai_dang";
    static final String MARKER="verified-v1";
    public static String[] voices(){return VOICES.clone();}
    public static String[] labels(){return LABELS.clone();}
    public static int sid(String voice){return Arrays.asList(VOICES).indexOf(voice);}
    public static String voice(String voice){return sid(voice)>=0?voice:DEFAULT_VOICE;}
    public static String voiceLabel(String voice){return LABELS[sid(voice(voice))];}
    public static String key(String voice,String text){return CueContext.hash(ID,VietTinyText.VERSION,voice(voice),text);}
    public static File directory(Context c){return new File(c.getFilesDir(),"tts-models/"+ID);}
    public static boolean installed(Context c){
        File d=directory(c);if(!new File(d,MARKER).isFile())return false;
        for(String[] f:FILES){
            File file=new File(d,f[0]);long limit=Long.parseLong(f[3]);
            if(!file.isFile()||file.length()!=limit)return false;
        }
        return true;
    }
    public static boolean ready(Context c){return installed(c)&&AsrRuntime.installed(c)&&VietTinyRuntimePack.ready(c);}
    public static ModelEntry entry(Context c){
        boolean installed=installed(c);long size=0;
        if(installed)for(String[] f:FILES)size+=new File(directory(c),f[0]).length();
        boolean selected=ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine",""));
        return new ModelEntry(ID,TITLE,"Việt / Anh · 24 giọng · Offline"+(installed&&!ready(c)?" · Cần runtime":""),size>0?size:DOWNLOAD_BYTES,installed,selected);
    }
    private static void verify(File d)throws Exception{
        for(String[] f:FILES)if(!f[2].equals(PiperModels.sha(new File(d,f[0]))))throw new IOException("VietTiny sai SHA-256: "+f[0]);
    }
    public static void verify(Context c)throws Exception{verify(directory(c));}
    public static void download(Context c,PiperCatalog.Job job,PiperCatalog.Progress progress)throws Exception{
        File dst=directory(c),parent=dst.getParentFile();
        if(installed(c)){verify(dst);return;}
        if(dst.exists())throw new IOException("Gói VietTiny chưa hoàn chỉnh; xóa gói lỗi trước khi tải lại");
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Không tạo được thư mục VietTiny");
        File tmp=Files.createTempDirectory(parent.toPath(),"viettiny-stage-").toFile();
        try{
            long done=0;
            for(String[] f:FILES){
                job.check();File out=new File(tmp,f[0]);long offset=done;
                PiperCatalog.download(job,f[1]+f[0],out,Long.parseLong(f[3]),(n,t)->{if(progress!=null)progress.update(offset+n,DOWNLOAD_BYTES);});
                job.check();if(!f[2].equals(PiperModels.sha(out)))throw new IOException("VietTiny sai SHA-256: "+f[0]);done+=out.length();
            }
            job.check();
            try(InputStream lex=new FileInputStream(new File(tmp,"lexicon.txt.gz"));InputStream tokens=new FileInputStream(new File(tmp,"tokens.txt"))){
                VietTinyText.validatePackage(lex,tokens);
            }
            job.check();if(!new File(tmp,MARKER).createNewFile())throw new IOException("Không tạo được xác minh VietTiny");
            Files.move(tmp.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{if(tmp.exists())MpvRuntimePack.delete(tmp);}
    }
    public static void select(Context c,String voice){
        if(!ready(c)||sid(voice)<0)return;
        TtsChoices.prefs(c).edit().putString("ttsEngine",ENGINE).putString("ttsVoice",voice).apply();
        DongLaoRuntime.releaseMemory();PiperRuntime.warmSelected(c);
    }
    public static void remove(Context c)throws Exception{
        if(ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine","")))throw new IOException("Chọn bộ máy TTS khác trước khi xóa VietTiny");
        PiperRuntime.removeVietTiny(c);
    }
}
