package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Thin UTF-8 transport and bounds around the official VietTiny G2P ES module.
 * The native QuickJS owner is the existing serialized Sherpa TTS worker. */
public final class VietTinyText implements AutoCloseable {
    static final String VERSION="upstream-g2p-d52da44-quickjs-0.19.0-letters-v1";
    private final Set<Integer> alphabet;
    private long handle;
    public static final class Sentence {
        public final int[] phones;public final boolean english;
        Sentence(String ipa,boolean english){phones=ipa.codePoints().toArray();this.english=english;}
    }
    private static byte[] bounded(InputStream input,int limit)throws IOException{
        try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[16384];int n;
            while((n=in.read(b))!=-1){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã hủy VietTiny");
                if(out.size()+n>limit)throw new IOException("Dữ liệu VietTiny quá lớn");
                out.write(b,0,n);
            }
            if(out.size()==0)throw new IOException("Thiếu dữ liệu VietTiny");
            return out.toByteArray();
        }
    }
    private static byte[] dictionary(InputStream input)throws IOException{
        try(InputStream in=input){return bounded(new GZIPInputStream(in),8*1024*1024);}
    }
    static Set<Integer> tokens(InputStream input)throws IOException{
        byte[] data=bounded(input,8192);
        Set<Integer> out=new HashSet<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new ByteArrayInputStream(data),StandardCharsets.UTF_8))){
            for(String line;(line=r.readLine())!=null;){
                int sep=line.lastIndexOf(' ');
                if(sep<1||line.substring(0,sep).codePointCount(0,sep)!=1||!line.substring(sep+1).matches("[0-9]+"))
                    throw new IOException("Token VietTiny không hợp lệ");
                out.add(line.codePointAt(0));
            }
        }
        if(!out.contains((int)' ')||!out.contains((int)'.'))throw new IOException("Thiếu token VietTiny");
        return out;
    }
    static void validatePackage(InputStream compressed,InputStream tokenFile)throws IOException{
        try(InputStream dict=compressed;InputStream tok=tokenFile){
            byte[] d=dictionary(dict);
            // Same five sections as the official ES module. SHA-256 verifies exact contents.
            int sections=0;for(int i=1;i<d.length;i++)if(d[i-1]=='\n'&&d[i]=='\n')sections++;
            if(sections!=4)throw new IOException("Từ điển VietTiny không hợp lệ");
            tokens(tok);
        }
    }
    VietTinyText(InputStream script,InputStream compressed,InputStream tokenFile,String ort,String letters)throws IOException{
        try(InputStream js=script;InputStream dict=compressed;InputStream tok=tokenFile){
            alphabet=tokens(tok);
            handle=nativeOpen(bounded(js,128*1024),dictionary(dict),ort,letters);
            if(handle==0)throw new IOException("Không nạp được G2P VietTiny chính thức / letters.onnx");
        }
    }
    public List<Sentence> prepare(String text)throws IOException{
        checkInput(text);
        if(handle==0)throw new IOException("G2P VietTiny đã đóng");
        byte[] result=nativeRead(handle,text.getBytes(StandardCharsets.UTF_8));
        if(result==null)throw new IOException("G2P VietTiny thất bại hoặc quá thời gian");
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã hủy VietTiny");
        return decodeStyled(new String(result,StandardCharsets.UTF_8),alphabet);
    }
    static void checkInput(String text)throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã hủy VietTiny");
        if(text==null||text.trim().isEmpty()||text.length()>4096)throw new IOException("Văn bản VietTiny không hợp lệ");
    }
    /** Official styled() provides style + IPA; only bound native TTS batches and
     * omit codepoints absent from the pinned model's vocabulary (as upstream native bridge does). */
    static List<Sentence> decodeStyled(String result,Set<Integer> alphabet)throws IOException{
        if(result.length()>32768)throw new IOException("Âm vị VietTiny quá dài");
        List<Sentence> out=new ArrayList<>();int total=0;
        for(String line:result.split("\n",-1)){
            if(line.isEmpty())continue;
            if(line.length()<3||line.charAt(1)!='\t'||(line.charAt(0)!='0'&&line.charAt(0)!='1'))throw new IOException("G2P VietTiny trả dữ liệu không hợp lệ");
            boolean english=line.charAt(0)=='1';
            StringBuilder valid=new StringBuilder();
            line.substring(2).codePoints().filter(alphabet::contains).forEach(valid::appendCodePoint);
            String ipa=valid.toString().trim();if(ipa.replaceAll("[,.?!\\s]","").isEmpty())continue;
            total+=ipa.length();if(total>16384)throw new IOException("Âm vị VietTiny quá dài");
            StringBuilder chunk=new StringBuilder();
            for(String word:ipa.split(" +")){
                if(word.length()>512)throw new IOException("Âm vị VietTiny quá dài");
                if(chunk.length()+word.length()+(chunk.length()>0?1:0)>512){out.add(new Sentence(chunk.toString(),english));chunk.setLength(0);}
                if(chunk.length()>0)chunk.append(' ');chunk.append(word);
            }
            if(chunk.length()>0)out.add(new Sentence(chunk.toString(),english));
            if(out.size()>128)throw new IOException("Văn bản VietTiny quá dài");
        }
        if(out.isEmpty())throw new IOException("Không có âm vị VietTiny");
        return out;
    }
    @Override public void close(){long h=handle;handle=0;if(h!=0)nativeClose(h);}
    private static native long nativeOpen(byte[] source,byte[] lexicon,String ort,String letters);
    private static native byte[] nativeRead(long handle,byte[] text);
    private static native void nativeClose(long handle);
}
