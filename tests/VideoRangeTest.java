package io.nmd29.wvttsbridge;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
final class VideoRangeTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static byte[] fetch(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setReadTimeout(3000);c.setRequestProperty("Range","bytes=2-5");
        try(InputStream in=c.getInputStream()){
            check(c.getResponseCode()==206&&"bytes 2-5/9".equals(c.getHeaderField("Content-Range")));
            byte[] b=new byte[4];new DataInputStream(in).readFully(b);return b;
        }finally{c.disconnect();}
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("ranges").toFile();
        AtomicInteger calls=new AtomicInteger();
        byte[] body={2,3,4,5};
        URL.setURLStreamHandlerFactory(protocol->!"https".equals(protocol)?null:new URLStreamHandler(){
            protected URLConnection openConnection(URL u){
                calls.incrementAndGet();
                return new HttpURLConnection(u){
                    public int getResponseCode(){return 206;}
                    public long getContentLengthLong(){return 4;}
                    public String getHeaderField(String key){return "Content-Range".equals(key)?"bytes 2-5/9":null;}
                    public InputStream getInputStream(){return new ByteArrayInputStream(body);}
                    public void disconnect(){}
                    public void connect(){}
                    public boolean usingProxy(){return false;}
                };
            }
        });
        String url="https://example.bilivideo.com/v.m4s?token=test";
        VideoRangeStore cache=new VideoRangeStore(dir,1024);
        check(!VideoRangeStore.valid("bytes=2-5","bytes 2-5/9",3));
        check(!VideoRangeStore.valid("bytes=2-5","bytes 1-4/9",4));
        check(VideoRangeStore.valid("bytes=2-","bytes 2-5/6",4));
        try(VideoRangeRelay relay=new VideoRangeRelay(cache,"A","https://www.bilibili.com","test")){
            String local=relay.route(url);
            check(!local.contains("token")&&calls.get()==0);
            check(Arrays.equals(fetch(local),body));
            for(int i=0;i<100&&VideoRangeStore.bytes(dir)==0;i++)Thread.sleep(10);
            check(Arrays.equals(fetch(local),body)&&calls.get()==1);
            check(cache.read(CueContext.hash("B",url),"bytes=2-5")==null);
            VideoRangeStore.clear(dir);
            check(Arrays.equals(fetch(local),body)&&calls.get()==2);
        }
        check(VideoRangeStore.bytes(dir)==0);
        VideoRangeStore small=new VideoRangeStore(dir,200);
        for(int i=0;i<20;i++)small.write("key"+i,"bytes=2-5","bytes 2-5/9",body);
        check(VideoRangeStore.bytes(dir)>0&&VideoRangeStore.bytes(dir)<=200);
        VideoRangeStore.clear(dir);check(dir.delete());
    }
}
