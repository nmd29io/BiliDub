package io.nmd29.wvttsbridge.runtime;

import android.content.Context;
import android.content.Intent;
import java.io.File;
import java.util.*;
import io.nmd29.wvttsbridge.narration.TtsChoices;
import io.nmd29.wvttsbridge.subtitle_asr.AsrModels;

/** Shared read-only inventory and navigation. Existing stores retain all mutation ownership. */
public final class ModelManager {
    private ModelManager(){}
    public enum Page { TTS, TRANSLATION, ASR, RUNTIME }
    public static Intent intent(Context c,Page page){return new Intent(c,RuntimeManagerActivity.class).putExtra("modelPage",page.name());}
    public static Page page(String value){
        try{return Page.valueOf(value);}catch(Exception ignored){return Page.RUNTIME;}
    }
    public static boolean selected(Context c,PiperModels.Model model){
        return PiperModels.ENGINE.equals(TtsChoices.prefs(c).getString("ttsEngine",""))
            &&model.id.equals(TtsChoices.prefs(c).getString("ttsVoice",""));
    }
    public static ModelEntry entry(Context c,PiperModels.Model m){
        long bytes=m.model.length()+m.config.length()+new File(m.model.getParentFile(),"tokens.txt").length();
        String detail=m.info.language.isEmpty()?"Piper VITS":m.info.language+" · Piper VITS";
        if(new File(m.model.getParentFile(),".sherpa-probe").isFile())detail+=" · Nghe thử để tiếp tục chuyển giọng";
        return new ModelEntry(m.id,m.label,detail,bytes,true,selected(c,m));
    }
    public static List<ModelEntry> entries(Context c,Page page)throws Exception{
        if(page==Page.ASR){List<ModelEntry> entries=AsrModels.entries(c);entries.addAll(HuggingFaceModels.entries(c,true));return entries;}
        if(page==Page.TRANSLATION)return TranslationModels.entries(c);
        return page==Page.TTS?voices(c):Collections.emptyList();
    }
    private static List<ModelEntry> voices(Context c){
        List<ModelEntry> entries=new ArrayList<>();
        entries.add(VietTinyModels.entry(c));
        entries.addAll(HuggingFaceModels.entries(c,false));
        for(PiperModels.Model m:PiperModels.list(c))entries.add(entry(c,m));
        return entries;
    }
}
