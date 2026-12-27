package io.nmd29.wvttsbridge.subtitle_asr;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

final class AsrApiTest {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicReference<String> request=new AtomicReference<>();
        server.createContext("/v1/audio/transcriptions",e->{
            request.set(e.getRequestMethod()+"\n"+e.getRequestHeaders().getFirst("Authorization")+"\n"+new String(e.getRequestBody().readAllBytes(),StandardCharsets.ISO_8859_1));
            byte[] result="{\"text\":\"hello\"}".getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,result.length);try(java.io.OutputStream out=e.getResponseBody()){out.write(result);}
        });
        server.start();
        try(AsrRecognizer.Remote r=new AsrRecognizer.Remote("http://127.0.0.1:"+server.getAddress().getPort()+"/v1","mock-asr","en","test-key")){
            check(r.recognize(new float[1600]).equals("hello"),"JSON text");
            String body=request.get();
            check(body.startsWith("POST\nBearer test-key\n"),"authorization");
            check(body.contains("name=\"model\"")&&body.contains("mock-asr")&&body.contains("name=\"language\"")&&body.contains("name=\"file\"; filename=\"chunk.wav\"")&&body.contains("RIFF")&&body.contains("audio/wav"),"multipart WAV");
        }finally{server.stop(0);}
        System.out.println("PASS OpenAI-compatible ASR request, WAV, endpoint and JSON response");
    }
}
