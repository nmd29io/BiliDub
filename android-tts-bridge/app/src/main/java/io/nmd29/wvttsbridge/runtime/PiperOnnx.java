package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Stream ModelProto without parsing weights. Only replace named metadata_props (field 14). */
public final class PiperOnnx {
    // Appended last, so the commit marker and graph are published by the same rename.
    private static final String FORMAT="bilidub.voice.format";
    private static final String VERSION="sherpa-vits-1";
    private static byte[] marker()throws IOException{
        ByteArrayOutputStream pair=new ByteArrayOutputStream(),field=new ByteArrayOutputStream();
        field(pair,1,FORMAT.getBytes(StandardCharsets.UTF_8));
        field(pair,2,VERSION.getBytes(StandardCharsets.UTF_8));
        field(field,14,pair.toByteArray());return field.toByteArray();
    }
    public static boolean ready(File file)throws IOException{
        byte[] suffix=marker(),actual=new byte[suffix.length];
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            if(f.length()<suffix.length)return false;
            f.seek(f.length()-suffix.length);f.readFully(actual);
            return java.util.Arrays.equals(actual,suffix);
        }
    }
    public static void stage(File source,File target,Map<String,String> fields)throws IOException{
        if(ready(source))throw new IOException("Model đã chuyển");
        Map<String,String> all=new java.util.LinkedHashMap<>(fields);
        all.put(FORMAT,VERSION);
        convert(source,target,all);
    }
    private static long read(RandomAccessFile f)throws IOException{
        long x=0;
        for(int shift=0;shift<64;shift+=7){
            int b=f.readUnsignedByte();
            if(shift==63&&b>1)throw new IOException("ONNX varint");
            x|=(long)(b&127)<<shift;
            if(b<128)return x;
        }
        throw new IOException("ONNX varint");
    }
    private static void put(OutputStream out,long x)throws IOException{
        while(x>=128){out.write((int)x|128);x>>>=7;}
        out.write((int)x);
    }
    private static void field(OutputStream out,int number,byte[] bytes)throws IOException{
        put(out,number*8+2);put(out,bytes.length);out.write(bytes);
    }
    private static long end(RandomAccessFile f,long len,long limit)throws IOException{
        if(len<0||len>limit-f.getFilePointer())throw new IOException("ONNX truncated");
        return f.getFilePointer()+len;
    }
    private static long skip(RandomAccessFile f,long tag,long limit)throws IOException{
        if(tag<8||tag>0xffffffffL)throw new IOException("ONNX tag");
        switch((int)tag&7){
            case 0: read(f);return end(f,0,limit);
            case 1:return end(f,8,limit);
            case 2:return end(f,read(f),limit);
            case 5:return end(f,4,limit);
            default:throw new IOException("ONNX wire");
        }
    }
    private static String key(RandomAccessFile f,long limit)throws IOException{
        while(f.getFilePointer()<limit){
            long tag=read(f),next=skip(f,tag,limit);
            if(tag==10){
                long n=next-f.getFilePointer();
                if(n>4096)throw new IOException("ONNX key");
                byte[] bytes=new byte[(int)n];f.readFully(bytes);return new String(bytes,StandardCharsets.UTF_8);
            }
            f.seek(next);
        }
        throw new IOException("ONNX metadata");
    }
    public static void convert(File source,File target,Map<String,String> fields)throws IOException{
        if(!target.createNewFile())throw new IOException("ONNX destination exists");
        boolean complete=false;
        try{
            try(RandomAccessFile f=new RandomAccessFile(source,"r");OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
                long size=f.length();boolean graph=false,version=false;
                byte[] buf=new byte[131072];
                while(f.getFilePointer()<size){
                    long start=f.getFilePointer(),tag=read(f),next=skip(f,tag,size);
                    if(tag==8)version=true;
                    if(tag==58&&next>f.getFilePointer())graph=true;
                    if(tag==114&&fields.containsKey(key(f,next))){f.seek(next);continue;}
                    f.seek(start);
                    while(f.getFilePointer()<next){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        int n=(int)Math.min(buf.length,next-f.getFilePointer());
                        f.readFully(buf,0,n);out.write(buf,0,n);
                    }
                }
                if(!version||!graph)throw new IOException("ONNX thiếu graph hoặc phiên bản");
                for(Map.Entry<String,String> entry:fields.entrySet()){
                    ByteArrayOutputStream pair=new ByteArrayOutputStream();
                    field(pair,1,entry.getKey().getBytes(StandardCharsets.UTF_8));
                    field(pair,2,entry.getValue().getBytes(StandardCharsets.UTF_8));
                    field(out,14,pair.toByteArray());
                }
            }
            complete=true;
        }finally{if(!complete)target.delete();}
    }
}
