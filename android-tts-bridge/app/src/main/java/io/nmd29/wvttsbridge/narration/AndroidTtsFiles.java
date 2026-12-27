package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.history_storage.DiskCache;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.*;
import java.io.*;
/** Shared voice configuration and WAV validation. Each caller owns its TTS lifecycle. */
final class AndroidTtsFiles {
    private static boolean sameLanguage(Locale a,Locale b){String x=a.getLanguage(),y=b.getLanguage();return x.equals(y)||"vi".equals(x)&&"vie".equals(y)||"zh".equals(x)&&("zho".equals(y)||"cmn".equals(y));}
    static void configure(TextToSpeech t,String id,String language){
        Locale locale=Locale.forLanguageTag(language.replace('_','-'));
        if(locale.getLanguage().isEmpty()||t.setLanguage(locale)<0)throw new IllegalArgumentException("Engine không hỗ trợ "+language);
        if(!id.isEmpty()&&!"default".equals(id)){
            Set<Voice> available=t.getVoices();Voice selected=null;
            if(available!=null)for(Voice v:available)if(id.equals(v.getName())&&sameLanguage(locale,v.getLocale())){selected=v;break;}
            if(selected!=null&&t.setVoice(selected)!=TextToSpeech.SUCCESS)throw new IllegalArgumentException("Không chọn được giọng "+id);
        }
        t.setSpeechRate(1f);t.setPitch(1f);
    }
    static String cacheKey(TextToSpeech t,String pkg,String id,String language,String text){
        Voice actual=t.getVoice();String engineId=pkg.isEmpty()?t.getDefaultEngine():pkg;
        String voiceId=actual==null?id:actual.getName();
        return engineId==null||engineId.isEmpty()||voiceId==null||voiceId.isEmpty()?null:CueContext.hash("android-wav-v1",engineId,voiceId,language,text);
    }
    static byte[] readWav(File file)throws IOException{
        long n=file.length();if(n<44||n>8*1024*1024)throw new IOException("Invalid WAV size");
        byte[] bytes=new byte[(int)n];try(DataInputStream input=new DataInputStream(new FileInputStream(file))){input.readFully(bytes);}
        if(!DiskCache.wav(bytes))throw new IOException("Engine did not return WAV");return bytes;
    }
}
