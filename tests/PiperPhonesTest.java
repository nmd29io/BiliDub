package io.nmd29.wvttsbridge;

import io.nmd29.wvttsbridge.narration.ViSpeech;
import io.nmd29.wvttsbridge.narration.NghiLexicon;
import java.io.*;
public class PiperPhonesTest {
    public static void main(String[] args)throws Exception{
        File dict=new File(args[1]);
        NghiLexicon lex=NghiLexicon.load(new FileInputStream(new File(dict,"non-vietnamese-words.csv")),new FileInputStream(new File(dict,"acronyms.csv")));
        for(String lang:new String[]{"vi","en-us","vi"}){
            String text=lang.equals("vi")?ViSpeech.normalize("Xin chào Việt Nam. Hẹn lúc 08:05 ngày 27/12/2026!",lex):"Hello, welcome to BiliDub!";
            int[][] sentences=PiperPhones.convert(new File(args[0]),lang,text);
            if(sentences.length!=(lang.equals("vi")?2:1)||sentences[0].length<5)throw new AssertionError(lang);
            System.out.println("PASS eSpeak "+lang+" · "+new String(sentences[0],0,sentences[0].length));
        }
        String sample=ViSpeech.normalize("Hello, Việt Nam! @ # $ % & * ( ) — 3.14, 100%, 12:30.",lex);
        int[][] mixed=PiperPhones.convert(new File(args[0]),"vi",sample);
        if(mixed.length!=2||mixed[0].length<5||mixed[1].length<5)throw new AssertionError("mixed vi phonemes");
        for(int[] row:mixed)System.out.println("PASS mixed vi IPA · "+new String(row,0,row.length));
        // This verifies phonemization only; a Vietnamese VITS voice may not have learned English acoustics.
        for(String lang:new String[]{"vi","en-us"}){
            int[][] english=PiperPhones.convert(new File(args[0]),lang,"Hello, welcome to BiliDub!");
            if(english.length!=1||english[0].length<5)throw new AssertionError("english input · "+lang);
            System.out.println("English input · "+lang+" IPA · "+new String(english[0],0,english[0].length));
        }
    }
}
