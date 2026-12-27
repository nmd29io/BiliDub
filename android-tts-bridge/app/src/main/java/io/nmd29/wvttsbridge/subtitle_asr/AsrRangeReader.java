package io.nmd29.wvttsbridge.subtitle_asr;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Bounded random access for an extractor. No complete download or disk cache. */
final class AsrRangeReader {
    static final int BLOCK=256*1024, BLOCKS=4;
    private static final Pattern RANGE=Pattern.compile("bytes +([0-9]+)-([0-9]+)/([0-9]+)",Pattern.CASE_INSENSITIVE);
    interface Fetcher { Part get(long first,long last)throws IOException; }
    static final class Part {
        final int status;final String range;final byte[] data;
        Part(int status,String range,byte[] data){this.status=status;this.range=range;this.data=data;}
    }
    private final Fetcher fetch;
    private final LinkedHashMap<Long,byte[]> blocks=new LinkedHashMap<>(8,.75f,true);
    private long total=-1;
    AsrRangeReader(Fetcher fetch){this.fetch=fetch;}
    synchronized long size()throws IOException{if(total<0)block(0);return total;}
    synchronized int read(long pos,byte[] out,int offset,int length)throws IOException{
        if(pos<0||offset<0||length<0||offset>out.length-length)throw new IOException("Range arguments");
        if(length==0)return 0;
        if(pos>=size())return -1;
        int n=0;
        while(n<length&&pos<total){
            long first=pos/BLOCK*BLOCK;byte[] b=block(first);int in=(int)(pos-first);
            int count=Math.min(length-n,b.length-in);
            System.arraycopy(b,in,out,offset+n,count);n+=count;pos+=count;
        }
        return n;
    }
    private byte[] block(long first)throws IOException{
        byte[] hit=blocks.get(first);if(hit!=null)return hit;
        long last=first+Math.min(BLOCK-1L,Long.MAX_VALUE-first);
        if(total>=0)last=Math.min(last,total-1);
        Part p=fetch.get(first,last);
        if(p.status!=206)throw new BiliRangeException("HTTP "+p.status+" (cần 206)");
        Matcher m=RANGE.matcher(p.range==null?"":p.range.trim());
        if(!m.matches())throw new BiliRangeException("Content-Range thiếu/sai");
        long a,b,t;
        try{a=Long.parseLong(m.group(1));b=Long.parseLong(m.group(2));t=Long.parseLong(m.group(3));}
        catch(NumberFormatException e){throw new BiliRangeException("Content-Range sai");}
        if(t<=0||a!=first||b!=Math.min(last,t-1)||b<a||total>=0&&total!=t||p.data.length!=b-a+1)
            throw new BiliRangeException("Content-Range/body không khớp");
        total=t;blocks.put(first,p.data);
        if(blocks.size()>BLOCKS)blocks.remove(blocks.keySet().iterator().next());
        return p.data;
    }
    static final class BiliRangeException extends IOException {
        BiliRangeException(String label){super(label);}
    }
}
