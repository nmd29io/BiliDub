package io.nmd29.wvttsbridge.runtime;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

public class PiperTokensTest {
    private static void migration(JSONObject symbols)throws Exception{
        File dir=Files.createTempDirectory("voice-fixture").toFile();
        try{
            File original=new File(dir,"voice.onnx"),json=new File(dir,"voice.onnx.json");
            JSONObject config=new JSONObject().put("audio",new JSONObject().put("sample_rate",16000))
                .put("espeak",new JSONObject().put("voice","vi")).put("num_symbols",symbols.length())
                .put("phoneme_id_map",symbols).put("num_speakers",2);
            Files.write(json.toPath(),config.toString().getBytes("UTF-8"));
            byte[] raw=new byte[1029];raw[0]=8;raw[1]=8;raw[2]=58;raw[3]=(byte)128;raw[4]=8;
            Files.write(original.toPath(),raw);
            String hash=PiperModels.sha(original);
            PiperModels.Model voice=new PiperModels.Model(dir);
            try(SherpaPiperFiles first=new SherpaPiperFiles(voice)){
                if(!first.pending||!first.model.isFile())throw new AssertionError();
            }
            if(!Arrays.equals(raw,Files.readAllBytes(original.toPath())))throw new AssertionError("aborted conversion");
            try(SherpaPiperFiles next=new SherpaPiperFiles(voice)){
                float[] probe=new float[1024];probe[10]=.5f;
                next.publish(probe,16000,16000);
            }
            byte[] converted=Files.readAllBytes(original.toPath());
            for(int i=0;i<2;i++){
                try(SherpaPiperFiles direct=new SherpaPiperFiles(new PiperModels.Model(dir))){
                    if(direct.pending||!direct.model.equals(original)||direct.tokens.length()==0)throw new AssertionError("direct open");
                    if(i==0&&!direct.tokens.delete())throw new AssertionError("remove tokens");
                }
                if(!Arrays.equals(converted,Files.readAllBytes(original.toPath())))throw new AssertionError("repeated conversion");
            }
            if(!hash.equals(PiperModels.hash(voice))||voice.info.speakers!=2)throw new AssertionError("voice identity");
            System.out.println("PASS persistent VITS files, interrupted staging, token repair, source hash and speaker count");
        }finally{PiperModels.erase(dir);}
    }
    public static void main(String[] args)throws Exception{
        File file=File.createTempFile("piper-", ".txt");
        try{
            JSONObject map=new JSONObject();
            String[] keys={"_","^","$"," ","ə","ɲ","ɔ","ː"};
            for(int i=0;i<keys.length;i++)map.put(keys[i],new JSONArray().put(i));
            SherpaPiperFiles.writeTokens(map,file);
            List<String> lines=Files.readAllLines(file.toPath());
            if(!lines.contains("  3")||!lines.contains("ɲ 5")||lines.size()!=8)throw new AssertionError();
            migration(map);
            map.put("x",new JSONArray().put(1).put(2));
            try{SherpaPiperFiles.writeTokens(map,file);throw new AssertionError();}catch(IOException ok){}
            map.remove("_");
            try{SherpaPiperFiles.writeTokens(map,file);throw new AssertionError();}catch(IOException ok){}
            System.out.println("PASS Piper tokens, space, IPA, incompatible maps");
        }finally{file.delete();}
    }
}
