package io.nmd29.wvttsbridge.subtitle_asr;
import java.io.*;
import java.util.*;
final class AsrRangeReaderTest {
    static void ok(boolean value){if(!value)throw new AssertionError();}
    static void reject(AsrRangeReader.Part p)throws Exception{
        try{new AsrRangeReader((a,b)->p).size();throw new AssertionError("invalid range accepted");}
        catch(AsrRangeReader.BiliRangeException expected){}
    }
    public static void main(String[] args)throws Exception{
        int block=AsrRangeReader.BLOCK,total=block*6+13;List<Long> requests=new ArrayList<>();
        AsrRangeReader reader=new AsrRangeReader((a,b)->{
            requests.add(a);b=Math.min(b,total-1);
            byte[] data=new byte[(int)(b-a+1)];for(int i=0;i<data.length;i++)data[i]=(byte)((a+i)%251);
            return new AsrRangeReader.Part(206,"bytes "+a+"-"+b+"/"+total,data);
        });
        ok(new AsrRangeReader((a,b)->new AsrRangeReader.Part(206,"Bytes  0-2/3 ",new byte[3])).size()==3);
        ok(reader.size()==total&&requests.size()==1);
        byte[] out=new byte[50];ok(reader.read(block-10,out,3,30)==30);
        for(int i=0;i<30;i++)ok(out[i+3]==(byte)((block-10L+i)%251));
        ok(requests.size()==2);reader.read(0,out,0,1);ok(requests.size()==2);
        for(int i=2;i<7;i++)reader.read(i*(long)block,out,0,1);
        int n=requests.size();reader.read(0,out,0,1);ok(requests.size()==n+1);
        ok(reader.read(total-5,out,0,50)==5&&reader.read(total,out,0,50)==-1);
        reject(new AsrRangeReader.Part(200,null,new byte[1]));
        reject(new AsrRangeReader.Part(403,null,new byte[0]));
        reject(new AsrRangeReader.Part(206,"bytes 1-3/4",new byte[3]));
        reject(new AsrRangeReader.Part(206,"bytes 0-3/4",new byte[3]));
        reject(new AsrRangeReader.Part(206,"bytes 0-2/4",new byte[3]));
        System.out.println("PASS bounded ASR Range, seek, EOF, LRU, HTTP and truncated body");
    }
}
