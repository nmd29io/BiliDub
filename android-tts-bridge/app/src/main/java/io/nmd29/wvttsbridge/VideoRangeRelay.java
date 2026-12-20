package io.nmd29.wvttsbridge;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

/** Optional private loopback transport. Only session-registered CDN streams are addressable. */
final class VideoRangeRelay implements AutoCloseable {
    private final ServerSocket server;
    private final String scope,referer,agent;
    private final VideoRangeStore store;
    private final Map<String,String> routes=new ConcurrentHashMap<>();
    private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
    private final Set<HttpURLConnection> connections=ConcurrentHashMap.newKeySet();
    private final ExecutorService pool=new ThreadPoolExecutor(0,6,15,TimeUnit.SECONDS,new SynchronousQueue<>());
    VideoRangeRelay(VideoRangeStore cache,String scope,String referer,String agent)throws IOException{
        this.scope=scope;this.referer=referer;this.agent=agent;store=cache;
        server=new ServerSocket(0,6,InetAddress.getByName("127.0.0.1"));
        new Thread(this::accept,"video-cache-accept").start();
    }
    String route(String source){
        if(source.isEmpty())return source;
        String path=routes.computeIfAbsent(source,k->"/"+UUID.randomUUID());
        return "http://127.0.0.1:"+server.getLocalPort()+path;
    }
    private void accept(){
        while(!server.isClosed())try{
            Socket socket=server.accept();sockets.add(socket);
            try{pool.execute(()->serve(socket));}
            catch(RejectedExecutionException e){sockets.remove(socket);socket.close();}
        }catch(IOException e){break;}
    }
    private void serve(Socket socket){
        try(Socket client=socket){
            client.setSoTimeout(5000);
            InputStream in=client.getInputStream();
            ByteArrayOutputStream header=new ByteArrayOutputStream();
            int state=0;
            while(header.size()<16384){
                int b=in.read();if(b<0)return;header.write(b);
                state=(state<<8)|b;if(state==0x0d0a0d0a)break;
            }
            if(state!=0x0d0a0d0a)return;
            String[] lines=header.toString("ISO-8859-1").split("\r\n");
            String[] request=lines[0].split(" ");
            if(request.length!=3||!("GET".equals(request[0])||"HEAD".equals(request[0])))return;
            String source=null;
            for(Map.Entry<String,String> entry:routes.entrySet())if(entry.getValue().equals(request[1]))source=entry.getKey();
            if(source==null)return;
            String range="";
            for(String line:lines)if(line.regionMatches(true,0,"Range:",0,6))range=line.substring(6).trim();
            if(!range.isEmpty()&&!range.matches("bytes=[0-9]{1,19}-[0-9]{0,19}"))return;
            transfer(client.getOutputStream(),source,range,request[0]);
        }catch(javax.net.ssl.SSLException e){BridgeLog.add("HTTP Android · TLS/chứng chỉ");}
        catch(UnknownHostException e){BridgeLog.add("HTTP Android · DNS");}
        catch(SocketTimeoutException e){BridgeLog.add("HTTP Android · timeout");}
        catch(Exception ignored){}finally{sockets.remove(socket);}
    }
    private static void respond(OutputStream out,int code,String range,long length)throws IOException{
        String h="HTTP/1.1 "+code+" "+(code==206?"Partial Content":code==200?"OK":"Error")+"\r\nConnection: close\r\nAccept-Ranges: bytes\r\nContent-Type: application/octet-stream\r\n";
        if(length>=0)h+="Content-Length: "+length+"\r\n";
        if(range!=null&&range.matches("bytes [0-9*-]+/[0-9]+"))h+="Content-Range: "+range+"\r\n";
        out.write((h+"\r\n").getBytes(StandardCharsets.US_ASCII));
    }
    private void transfer(OutputStream out,String source,String range,String method)throws Exception{
        String url=NativeMedia.cdn(source);
        String key=CueContext.hash(scope,url);
        boolean get="GET".equals(method);
        VideoRangeStore.Hit hit=store!=null&&get&&!range.isEmpty()?store.read(key,range):null;
        if(hit!=null){respond(out,206,hit.range,hit.data.length);out.write(hit.data);return;}
        for(int redirects=0;redirects<=4;redirects++){
            HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
            connections.add(c);
            try{
                if(server.isClosed())return;
                c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(5000);c.setReadTimeout(8000);
                c.setRequestMethod(method);c.setRequestProperty("User-Agent",agent);c.setRequestProperty("Referer",referer);
                c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("Origin","https://www.bilibili.com");c.setRequestProperty("Accept","*/*");
                if(!range.isEmpty())c.setRequestProperty("Range",range);
                int code=c.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    url=NativeMedia.cdn(new URL(new URL(url),c.getHeaderField("Location")).toString());continue;
                }
                String actual=c.getHeaderField("Content-Range");
                if(code!=200&&code!=206){BridgeLog.add("HTTP Android · CDN "+code+" · "+new URL(url).getHost());respond(out,code,actual,0);return;}
                long length=c.getContentLengthLong();
                respond(out,code,actual,length);if(!get)return;
                byte[] saved=store!=null&&code==206&&VideoRangeStore.valid(range,actual,length)&&
                    !String.valueOf(c.getHeaderField("Cache-Control")).toLowerCase(Locale.ROOT).contains("no-store")?new byte[(int)length]:null;
                byte[] buf=new byte[32768];long count=0;
                try(InputStream data=c.getInputStream()){
                    int n;
                    while((n=data.read(buf))!=-1){
                        out.write(buf,0,n);
                        if(saved!=null&&count+n<=length)System.arraycopy(buf,0,saved,(int)count,n);
                        count+=n;
                    }
                }
                out.flush();
                if(saved!=null&&count==length&&!server.isClosed())store.write(key,range,actual,saved);
                return;
            }finally{connections.remove(c);c.disconnect();}
        }
        respond(out,502,null,0);
    }
    public void close(){
        try{server.close();}catch(IOException ignored){}
        pool.shutdownNow();
        for(Socket socket:sockets)try{socket.close();}catch(IOException ignored){}
        for(HttpURLConnection c:connections)c.disconnect();
        routes.clear();
    }
}
