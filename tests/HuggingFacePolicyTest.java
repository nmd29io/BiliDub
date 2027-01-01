package io.nmd29.wvttsbridge.runtime;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
public final class HuggingFacePolicyTest {
    private static void check(boolean test){if(!test)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        check(HuggingFacePolicy.repo("TelegramMessenger/TinyASR").equals(HuggingFacePolicy.TINY));
        check(HuggingFacePolicy.repo(" https://huggingface.co/DongLao/DongLao-TTS-v1-q8_0-gguf/ ").equals(HuggingFacePolicy.DONG));
        for(String value:new String[]{"http://huggingface.co/TelegramMessenger/TinyASR","https://huggingface.co.evil.test/TelegramMessenger/TinyASR","https://evil@huggingface.co/TelegramMessenger/TinyASR","https://huggingface.co/TelegramMessenger/TinyASR?token=abc","https://huggingface.co:444/TelegramMessenger/TinyASR","https://huggingface.co/../TelegramMessenger/TinyASR","unrelated/model","https://huggingface.co/%54elegramMessenger/TinyASR"})check(HuggingFacePolicy.repo(value).isEmpty());
        check(HuggingFacePolicy.tinyLanguage("models/zh.tzf.gz").equals("zh"));
        check(HuggingFacePolicy.tinyLanguage("models/en-es-it-pt.tzf.gz").equals("en-es-it-pt"));
        for(String value:new String[]{"models/../zh.tzf.gz","models/zh.tzf","models/silero_vad.onnx.gz","models/zh.tzf.gz.exe","models//zh.tzf.gz","models/.tzf.gz","../models/vi.tzf.gz"})check(HuggingFacePolicy.tinyLanguage(value).isEmpty());
        check(HuggingFacePolicy.spec("hf-tinyasr-zh").revision.equals(HuggingFacePolicy.TINY_REV));
        check(HuggingFacePolicy.spec("hf-tinyasr-../zh")==null);
        check(HuggingFacePolicy.dong().paths.size()==2&&!HuggingFacePolicy.dong().asr());
        check(HuggingFacePolicy.revision(HuggingFacePolicy.TINY_REV)&&!HuggingFacePolicy.revision("main"));
        File f=File.createTempFile("hf-hash-", ".bin");
        try{
            Files.write(f.toPath(),"abc".getBytes(StandardCharsets.UTF_8));
            check(HuggingFacePolicy.digest(f,true).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
            check(HuggingFacePolicy.digest(f,false).equals("f2ba8f84ab5c1bce84a7b441cb1959cfc7093b7f"));
            Files.write(f.toPath(),"abd".getBytes(StandardCharsets.UTF_8));
            check(!HuggingFacePolicy.digest(f,true).equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        }finally{f.delete();}
        System.out.println("PASS Hugging Face public repository validation, safe model paths and Git/LFS integrity");
    }
}
