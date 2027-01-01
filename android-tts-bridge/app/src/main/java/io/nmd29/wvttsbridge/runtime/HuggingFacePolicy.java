package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Format registry, not an extension-based inference guess. No user-supplied code, URL or path is executed. */
public final class HuggingFacePolicy {
    private HuggingFacePolicy(){}
    public static final String TINY="TelegramMessenger/TinyASR", TINY_REV="444b8ff30da9237f4b0e9532bf483d158dde40cb";
    public static final String DONG="DongLao/DongLao-TTS-v1-q8_0-gguf";
    public static final String DONG_ID="hf-donglao-q8", TINY_PREFIX="hf-tinyasr-";
    public static final long MAX_FILE=256L*1024*1024, MAX_PACK=300L*1024*1024;
    static boolean revision(String value){return value!=null&&value.matches("[a-f0-9]{40}");}
    static boolean language(String value){return value!=null&&value.matches("[a-z]{2,3}(-[a-z]{2,3}){0,7}");}
    public static String repo(String input){
        if(input==null)return "";
        String s=input.trim();
        if(s.startsWith("https://")){
            try{
                URI u=URI.create(s);
                if(!"huggingface.co".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getRawQuery()!=null||u.getRawFragment()!=null)return "";
                s=u.getRawPath().replaceFirst("^/","").replaceFirst("/$","");
            }catch(IllegalArgumentException e){return "";}
        }
        if(TINY.equalsIgnoreCase(s))return TINY;
        if(DONG.equalsIgnoreCase(s))return DONG;
        return "";
    }
    static String tinyLanguage(String path){
        if(path==null||!path.startsWith("models/")||!path.endsWith(".tzf.gz"))return "";
        String value=path.substring(7,path.length()-7);
        return language(value)?value:"";
    }
    public static final class Spec {
        final String id,repo,revision,title,detail;
        final List<String> paths;
        final long estimate;
        private Spec(String id,String repo,String revision,String title,String detail,List<String> paths,long estimate){
            this.id=id;this.repo=repo;this.revision=revision;this.title=title;this.detail=detail;
            this.paths=Collections.unmodifiableList(new ArrayList<>(paths));this.estimate=estimate;
        }
        boolean asr(){return TINY.equals(repo);}
    }
    public static Spec tiny(String lang){
        if(!language(lang))throw new IllegalArgumentException("Ngôn ngữ TinyASR không hợp lệ");
        String label=lang.equals("zh")?"Tiếng Trung":lang.equals("vi")?"Tiếng Việt":lang.equals("yue")?"Quảng Đông":lang;
        return new Spec(TINY_PREFIX+lang,TINY,TINY_REV,"TinyASR · "+label,"INT4 Zipformer · "+lang+" · Apache-2.0",
            Collections.singletonList("models/"+lang+".tzf.gz"),lang.equals("zh")?37_200_000:lang.equals("vi")?36_800_000:0);
    }
    public static Spec dong(){return new Spec(DONG_ID,DONG,"","DongLao-TTS v1 · Q8_0","GGUF · Việt / Anh · MIT",
        Arrays.asList("student-q8_0.gguf","phonemes.json"),60L*1024*1024);}
    static Spec spec(String id){
        if(DONG_ID.equals(id))return dong();
        if(id!=null&&id.startsWith(TINY_PREFIX)){String lang=id.substring(TINY_PREFIX.length());if(language(lang))return tiny(lang);}
        return null;
    }
    static String basename(String path){return path.substring(path.lastIndexOf('/')+1);}
    static boolean hash(String value,boolean lfs){return value!=null&&value.matches(lfs?"[a-f0-9]{64}":"[a-f0-9]{40}");}
    static String digest(File file,boolean lfs)throws Exception{
        MessageDigest md=MessageDigest.getInstance(lfs?"SHA-256":"SHA-1");
        if(!lfs)md.update(("blob "+file.length()+"\0").getBytes(StandardCharsets.UTF_8));
        try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();md.update(buffer,0,n);}}
        StringBuilder out=new StringBuilder();for(byte b:md.digest()){int n=b&255;out.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}return out.toString();
    }
}
