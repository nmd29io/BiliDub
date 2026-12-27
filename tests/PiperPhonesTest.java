package io.nmd29.wvttsbridge;

import io.nmd29.wvttsbridge.narration.ViSpeech;
import java.io.*;
public class PiperPhonesTest {
    public static void main(String[] args)throws Exception{
        for(String lang:new String[]{"vi","en-us","vi"}){
            String text=lang.equals("vi")?ViSpeech.normalize("Xin chào Việt Nam. Hẹn lúc 08:05 ngày 27/12/2026!"):"Hello, welcome to BiliDub!";
            int[][] sentences=PiperPhones.convert(new File(args[0]),lang,text);
            if(sentences.length!=(lang.equals("vi")?2:1)||sentences[0].length<5)throw new AssertionError(lang);
            System.out.println("PASS eSpeak "+lang+" · "+new String(sentences[0],0,sentences[0].length));
        }
    }
}
