package io.nmd29.wvttsbridge.runtime;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class PiperOnnxTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("piper-test");
        File source=dir.resolve("voice.onnx").toFile(),dst=dir.resolve("converted.onnx").toFile();
        Map<String,String> fields=Collections.singletonMap("voice","vi");
        byte[] input={8,8,58,2,8,1,114,10,10,5,118,111,105,99,101,18,1,97,114,6,10,1,120,18,1,121};
        byte[] expected={8,8,58,2,8,1,114,6,10,1,120,18,1,121,114,11,10,5,118,111,105,99,101,18,2,118,105};
        try{
            Files.write(source.toPath(),input);
            PiperOnnx.convert(source,dst,fields);
            check(Arrays.equals(Files.readAllBytes(dst.toPath()),expected));
            check(Arrays.equals(Files.readAllBytes(source.toPath()),input));
            try{PiperOnnx.convert(source,dst,fields);throw new AssertionError();}catch(IOException ok){}
            check(dst.delete());
            for(byte[] bad:new byte[][]{{8,8,58,45,8},{8,8},{8,8,58,2,8,1,114,1,10},{8,8,58,-1}}){
                Files.write(source.toPath(),bad);
                try{PiperOnnx.convert(source,dst,fields);throw new AssertionError();}catch(IOException ok){}
                check(!dst.exists());
            }
            System.out.println("PASS metadata replacement, graph preservation, source safety and truncated models");
        }finally{dst.delete();source.delete();dir.toFile().delete();}
    }
}
