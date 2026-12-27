package io.nmd29.wvttsbridge.runtime;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.*;
public final class PiperDownloadTest {
    public static void main(String[] args)throws Exception{
        byte[] model=new byte[256*1024];new java.util.Random(1).nextBytes(model);
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/resolve",x->{x.getResponseHeaders().set("Location","/cdn/model.onnx");x.sendResponseHeaders(302,-1);x.close();});
        server.createContext("/cdn/model.onnx",x->{x.getResponseHeaders().set("Content-Type","application/octet-stream");x.sendResponseHeaders(200,model.length);try(OutputStream out=x.getResponseBody()){out.write(model);}});
        server.createContext("/html",x->{byte[] b="<html>login</html>".getBytes("UTF-8");x.getResponseHeaders().set("Content-Type","text/html");x.sendResponseHeaders(200,b.length);try(OutputStream out=x.getResponseBody()){out.write(b);}});
        server.start();
        File dir=Files.createTempDirectory("piper-download").toFile(),file=new File(dir,"model.onnx");
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            PiperCatalog.JobSlot catalog=new PiperCatalog.JobSlot(),downloads=new PiperCatalog.JobSlot();
            PiperCatalog.Job old=catalog.begin();catalog.complete(old);
            PiperCatalog.Job download=downloads.begin();catalog.cancel();
            AtomicLong progress=new AtomicLong();
            PiperCatalog.download(download,base+"/resolve",file,model.length,(count,total)->progress.set(count));
            if(progress.get()!=model.length||!java.util.Arrays.equals(Files.readAllBytes(file.toPath()),model))throw new AssertionError("redirect/progress/data");
            downloads.complete(download);
            try{PiperCatalog.download(new PiperCatalog.Job(),base+"/html",file,model.length,null);throw new AssertionError("HTML accepted");}catch(IOException expected){}
            try{PiperCatalog.download(new PiperCatalog.Job(),base+"/resolve",file,1024,null);throw new AssertionError("oversized accepted");}catch(IOException expected){}
            PiperCatalog.Job aborted=downloads.begin();downloads.cancel();
            try{PiperCatalog.download(aborted,base+"/resolve",file,model.length,null);throw new AssertionError("canceled accepted");}catch(IOException expected){}
            System.out.println("PASS actual HTTP redirect, progress, binary content, limit, HTML rejection and dialog cancellation isolation");
        }finally{server.stop(0);file.delete();dir.delete();PiperCatalog.HTTP.dispatcher().executorService().shutdownNow();PiperCatalog.HTTP.connectionPool().evictAll();}
    }
}
