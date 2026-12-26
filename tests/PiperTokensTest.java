package io.nmd29.wvttsbridge;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

public class PiperTokensTest {
    public static void main(String[] args)throws Exception{
        File file=File.createTempFile("piper-", ".txt");
        try{
            JSONObject map=new JSONObject();
            String[] keys={"_","^","$"," ","ə","ɲ","ɔ","ː"};
            for(int i=0;i<keys.length;i++)map.put(keys[i],new JSONArray().put(i));
            SherpaPiperFiles.writeTokens(map,file);
            List<String> lines=Files.readAllLines(file.toPath());
            if(!lines.contains("  3")||!lines.contains("ɲ 5")||lines.size()!=8)throw new AssertionError();
            map.put("x",new JSONArray().put(1).put(2));
            try{SherpaPiperFiles.writeTokens(map,file);throw new AssertionError();}catch(IOException ok){}
            map.remove("_");
            try{SherpaPiperFiles.writeTokens(map,file);throw new AssertionError();}catch(IOException ok){}
            System.out.println("PASS Piper tokens, space, IPA, incompatible maps");
        }finally{file.delete();}
    }
}
