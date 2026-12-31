package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

public final class VietTinyTextTest {
    static void check(boolean condition,String msg){if(!condition)throw new AssertionError(msg);}
    static String ipa(VietTinyText.Sentence s){return new String(s.phones,0,s.phones.length);}
    static Set<Integer> alphabet(){Set<Integer> out=new HashSet<>();" abcdefghijklmnopqrstuvwxyz0123456789,.?!ˈˌːʃəʊɛʌɔɜɪŋɗ̪æɑɹθðʒɾɚɡᵻɐɲ".codePoints().forEach(out::add);return out;}
    interface Throwing { void run()throws Exception; }
    static void rejects(Throwing r)throws Exception{try{r.run();throw new AssertionError("Invalid input accepted");}catch(IOException expected){}}
    static void policy()throws Exception{
        Set<Integer> a=alphabet();
        List<VietTinyText.Sentence> mixed=VietTinyText.decodeStyled("0\tsˈin tʃˈaː2w bˈaː6n!\n1\thəlˈoʊ, wˈɛlkʌm!",a);
        check(mixed.size()==2&&!mixed.get(0).english&&mixed.get(1).english,"official rhythm transport");
        check(ipa(mixed.get(0)).equals("sˈin tʃˈaː2w bˈaː6n!"),"UTF-8 IPA transport");
        check(ipa(VietTinyText.decodeStyled("0\tsˈin 😀!",a).get(0)).equals("sˈin !"),"unknown codepoint filtered");
        String longText=String.join(" ",Collections.nCopies(140,"tʃˈaː2w"));
        List<VietTinyText.Sentence> chunks=VietTinyText.decodeStyled("0\t"+longText,a);
        check(chunks.size()>1&&chunks.stream().allMatch(s->s.phones.length<=512),"bounded speech chunks");
        rejects(()->VietTinyText.decodeStyled("2\tx",a));rejects(()->VietTinyText.decodeStyled("0\t😀!",a));
        rejects(()->VietTinyText.checkInput(""));rejects(()->VietTinyText.checkInput(String.join("",Collections.nCopies(4097,"x"))));
        Thread.currentThread().interrupt();
        try{VietTinyText.checkInput("Xin chào");throw new AssertionError("Cancellation ignored");}catch(InterruptedIOException expected){}finally{Thread.interrupted();}
        String dict="xin\tsˈin\n\nABC\t*\n\nabc\n\nxin\t1\n\nread\ta\tb\t0\n";
        ByteArrayOutputStream zipped=new ByteArrayOutputStream();try(GZIPOutputStream z=new GZIPOutputStream(zipped)){z.write(dict.getBytes(StandardCharsets.UTF_8));}
        byte[] tok="  16\n. 17\nx 18\n".getBytes(StandardCharsets.UTF_8);
        VietTinyText.validatePackage(new ByteArrayInputStream(zipped.toByteArray()),new ByteArrayInputStream(tok));
        rejects(()->VietTinyText.validatePackage(new ByteArrayInputStream(new byte[]{1,2,3}),new ByteArrayInputStream(tok)));
        rejects(()->VietTinyText.tokens(new ByteArrayInputStream("bogus".getBytes(StandardCharsets.UTF_8))));
    }
    static void nativeCheck(String[] a)throws Exception{
        System.load(a[0]);
        try(InputStream dict=Files.newInputStream(Paths.get(a[2]));InputStream tok=Files.newInputStream(Paths.get(a[3]))){
            VietTinyText.validatePackage(dict,tok);
        }
        try(VietTinyText t=new VietTinyText(Files.newInputStream(Paths.get(a[1])),Files.newInputStream(Paths.get(a[2])),
                 Files.newInputStream(Paths.get(a[3])),a[4],a[5])){
            List<VietTinyText.Sentence> vi=t.prepare("Xin chào bạn!");
            check(vi.size()==1&&!vi.get(0).english&&ipa(vi.get(0)).equals("sˈin tʃˈaː2w bˈaː6n!"),"real Vietnamese");
            check(ipa(t.prepare("Xin cha\u0300o bạn!").get(0)).equals(ipa(vi.get(0))),"NFC");
            List<VietTinyText.Sentence> mixed=t.prepare("Máy in đang hoạt động. Hello, welcome to VietTiny.");
            check(mixed.size()==2&&!mixed.get(0).english&&mixed.get(1).english,"real bilingual rhythm");
            check(ipa(mixed.get(0)).startsWith("mˈaɜj ˈin "),"real compound");
            check(ipa(t.prepare("John works with Zyfloquix and Xylotern.").get(0)).contains("zˈaɪfləkwˌɪks"),"actual letters.onnx inference");
            check(ipa(t.prepare("I have 12 apples.").get(0)).contains("twˈɛlv"),"official number expansion");
            rejects(()->t.prepare("😀"));
        }
    }
    public static void main(String[] args)throws Exception{
        policy();
        if(args.length==6)nativeCheck(args);
        System.out.println("PASS VietTiny official output transport, model validation, bounds and cancellation"+(args.length==6?" + QuickJS/letters JNI":""));
    }
}
