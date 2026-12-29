package io.nmd29.wvttsbridge.narration;
import java.io.*;
final class ViSpeechTest {
    static void check(NghiLexicon lex,String raw,String expected){
        String actual=ViSpeech.normalize(raw,lex);
        if(!expected.equals(actual))throw new AssertionError(raw+" => "+actual+" != "+expected);
    }
    public static void main(String[] args)throws Exception{
        File dir=new File(args.length==0?"android-tts-bridge/app/src/main/assets/nghitts":args[0]);
        NghiLexicon lex=NghiLexicon.load(new FileInputStream(new File(dir,"non-vietnamese-words.csv")),new FileInputStream(new File(dir,"acronyms.csv")));
        if(lex.wordCount()!=17711||lex.acronymCount()!=9)throw new AssertionError("dictionary counts");
        check(lex,"27/12/2026 08:05","ngày hai mươi bảy tháng mười hai năm hai nghìn không trăm hai mươi sáu tám giờ năm phút");
        check(lex,"2024-02-29 23:59:01","ngày hai mươi chín tháng hai năm hai nghìn không trăm hai mươi tư hai mươi ba giờ năm mươi chín phút một giây");
        check(lex,"ngày 01/01/2025","ngày một tháng một năm hai nghìn không trăm hai mươi lăm");
        check(lex,"29/02/2025 24:61","29/02/2025 24:61");
        check(lex,"8h30 và 12:00","tám giờ ba mươi phút và mười hai giờ");
        check(lex,"AI: 12,05%","ây ai: mười hai phẩy không năm phần trăm");
        check(lex,"https://x.com/12/02/2025 0.12.69","https://x.com/12/02/2025 0.12.69");
        check(lex,"1.500.000đ","một triệu năm trăm nghìn đồng");
        check(lex,"500đ, 2×, 12:30","năm trăm đồng, hai lần, mười hai giờ ba mươi phút");
        check(lex,"@ # $ % & * ( ) — 3.14, 100%, 12:30.","a còng dấu thăng đô la phần trăm và dấu sao mở ngoặc đóng ngoặc — ba phẩy một bốn, một trăm phần trăm, mười hai giờ ba mươi phút.");
        check(lex,"mail@example.com #tag 1.2.3 08:61","mail@example.com #tag 1.2.3 08:61");
        check(lex,"Hello, Việt Nam!","hê-lô, Việt Nam!");
        check(lex,"Hãy download video, dùng computer và Google Facebook Android!","Hãy đao-lốt vi-đê-ô, dùng com-piu-tơ và gu-gồ phây-búc an-đroi!");
        check(lex,"Tập IV, thứ 1, số 4","Tập bốn, thứ nhất, số bốn");
        check(lex,"ngày 25-26/12/2026","ngày hai mươi lăm đến hai mươi sáu tháng mười hai năm hai nghìn không trăm hai mươi sáu");
        check(lex,"tháng 1-3/2027","tháng một đến tháng ba năm hai nghìn không trăm hai mươi bảy");
        check(lex,"1-10kg, 1/10kg, 90 km/h, 30°C, 100 ms","một đến mười ki-lô-gam, một phần mười ki-lô-gam, chín mươi ki-lô-mét trên giờ, ba mươi độ xê, một trăm mi-li-giây");
        check(lex,"hai cm, 3m², 5,05 lít","hai xăng-ti-mét, ba mét vuông, năm phẩy không năm lít");
        check(lex,"0901234567 +84901234567","không chín không một hai ba bốn năm sáu bảy tám bốn chín không một hai ba bốn năm sáu bảy");
        check(lex,"$12.50, 3-5%","mười hai phẩy năm không đô la, ba đến năm phần trăm");
        check(lex,"BV1gUCjzoErc v0.13.34 video.mp4 1080p","BV1gUCjzoErc v0.13.34 video.mp4 1080p");
        check(lex,"xin chào tôi là người Việt. xăng-ti-mét","xin chào tôi là người Việt. xăng-ti-mét");
        check(lex,"foobarxyz","phu-ba-xi");
        check(lex,"💡 123…","một trăm hai mươi ba...");
        check(lex,"UBND, NASA, FBI","ủy ban nhân dân, na-sa, ép-bi-ai");
        check(lex,"MPV, ASR, TTS","em pi vi, ây ét a, ti ti ét");
        check(lex,"12.034,05%","mười hai nghìn không trăm ba mươi tư phẩy không năm phần trăm");
        check(lex,"2020-2024","hai nghìn không trăm hai mươi đến hai nghìn không trăm hai mươi tư");
        check(lex,"đã tải","đã tải");
        NghiLexicon custom=lex.withOverrides("word,pronunciation\nhello,he lô mới\nAI,trí tuệ\nfoobarxyz,từ mới\n");
        check(custom,"Hello AI foobarxyz","he lô mới trí tuệ từ mới");
        check(lex,"Hello","hê-lô");
        if(!NghiLexicon.overrides(NghiLexicon.csv(NghiLexicon.overrides("hello,hê lô"))).get("hello").equals("hê lô"))throw new AssertionError("CSV roundtrip");
        try{NghiLexicon.overrides("a b,c");throw new AssertionError("invalid custom word accepted");}catch(IllegalArgumentException expected){}
        System.out.println("PASS NghiTTS "+lex.wordCount()+" words, "+lex.acronymCount()+" acronyms, normalization, mixed language and protected tokens");
    }
}
