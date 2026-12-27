package io.nmd29.wvttsbridge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Only the serialized TTS worker calls eSpeak. Inference belongs to Sherpa. */
public final class PiperPhones {
    private static native byte[] ipa(String root,String voice,byte[] text);
    private static final Pattern CLAUSE=Pattern.compile("[^.!?;:,。！？；，]+[.!?;:,。！？；，]*");
    private static boolean loaded;
    public static synchronized int[][] convert(File data,String voice,String text)throws IOException{
        if(!loaded){
            try{System.loadLibrary("bilidub_g2p");loaded=true;}
            catch(LinkageError e){throw new IOException("Không nạp được bộ tạo âm vị",e);}
        }
        if(!voice.matches("[a-zA-Z0-9_+\\-]{1,48}"))throw new IOException("Mã giọng eSpeak không hợp lệ");
        ArrayList<int[]> rows=new ArrayList<>();
        Matcher m=CLAUSE.matcher(text);
        StringBuilder sentence=new StringBuilder();
        while(m.find()){
            String chunk=m.group().trim();if(chunk.isEmpty())continue;
            int end=chunk.length();
            while(end>0&&".!?;:,。！？；，".indexOf(chunk.charAt(end-1))>=0)end--;
            if(end==0)continue;
            byte[] bytes=ipa(data.getParent(),voice,chunk.substring(0,end).getBytes(StandardCharsets.UTF_8));
            if(bytes==null)throw new IOException("Không tạo được âm vị eSpeak · "+voice);
            if(sentence.length()>0)sentence.append(' ');
            sentence.append(new String(bytes,StandardCharsets.UTF_8).trim()).append(chunk.substring(end));
            if(end<chunk.length()&&".!?。！？".indexOf(chunk.charAt(end))>=0){
                add(rows,sentence);sentence.setLength(0);
            }
        }
        add(rows,sentence);
        if(rows.isEmpty())throw new IOException("Không có âm vị");
        return rows.toArray(new int[rows.size()][]);
    }
    private static void add(List<int[]> rows,StringBuilder text){
        if(text.length()>0)rows.add(Normalizer.normalize(text,Normalizer.Form.NFD).codePoints().toArray());
    }
}
