package io.nmd29.wvttsbridge.infrastructure;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.*;

/** Bounded local diagnostics, redacted before storage. Coalesce routine writes off the UI thread. */
public final class BridgeLog {
    private static final int LIMIT=500;
    private static final ArrayDeque<String> rows=new ArrayDeque<>();
    private static final SimpleDateFormat format=new SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.ROOT);
    private static final ScheduledExecutorService IO=Executors.newSingleThreadScheduledExecutor(r->new Thread(r,"bilidub-log"));
    private static AtomicFile file;private static boolean scheduled,dirty;
    private static final java.util.concurrent.atomic.AtomicBoolean memoryPending=new java.util.concurrent.atomic.AtomicBoolean();
    /** Android PSS and private memory categories, KiB. No sampling or allocation on the player/UI thread. */
    public static void captureMemory(){
        if(!memoryPending.compareAndSet(false,true))return;
        IO.execute(()->{
            try{
                android.os.Debug.MemoryInfo m=new android.os.Debug.MemoryInfo();
                android.os.Debug.getMemoryInfo(m);
                add("RAM KiB · PSS="+m.getTotalPss()+" Java="+m.getMemoryStat("summary.java-heap")+
                    " Native="+m.getMemoryStat("summary.native-heap")+" Graphics="+m.getMemoryStat("summary.graphics")+
                    " Other="+m.getMemoryStat("summary.private-other")+" Swap="+m.getMemoryStat("summary.total-swap"));
            }catch(RuntimeException e){add("RAM · không đọc được thống kê bộ nhớ");}
            finally{memoryPending.set(false);}
        });
    }
    public static synchronized void init(Context context){
        if(file!=null)return;
        file=new AtomicFile(new File(context.getFilesDir(),"bridge-log-v1.txt"));
        try(BufferedReader r=new BufferedReader(new InputStreamReader(file.openRead(),StandardCharsets.UTF_8))){
            String line;while((line=r.readLine())!=null)append(line);
        }catch(IOException ignored){}
    }
    private static void append(String value){if(rows.size()==LIMIT)rows.removeFirst();rows.addLast(value);}
    private static final java.util.regex.Pattern[] REDACT={
        java.util.regex.Pattern.compile("[\\r\\n]+"),
        java.util.regex.Pattern.compile("(?i)https?://\\S+"),
        java.util.regex.Pattern.compile("(?i)\\b(?:cookie|authorization)\\s*[:=].*"),
        java.util.regex.Pattern.compile("(?i)\\b(?:SESSDATA|bili_jct|DedeUserID|api[_ -]?key|access[_ -]?token|refresh[_ -]?token|password|sign)\\s*[:=]\\s*[^\\s;,]+"),
        java.util.regex.Pattern.compile("(?i)\\bbearer\\s+\\S+"),
        java.util.regex.Pattern.compile("(?i)\\b[a-f0-9]{64}\\b")
    };
    private static final String[] REDACT_WITH={" ","[URL]","[credential]","[credential]","[credential]","[token]"};
    private static final java.util.regex.Pattern ERROR_URL=java.util.regex.Pattern.compile("https?://\\S+");
    static String redact(String message){
        String value=message;
        for(int i=0;i<REDACT.length;i++)value=REDACT[i].matcher(value).replaceAll(REDACT_WITH[i]);
        return value.length()>240?value.substring(0,240):value;
    }
    public static String shortError(String message){
        if(message==null)return "";
        String value=ERROR_URL.matcher(message).replaceAll("[URL]");
        return value.substring(0,Math.min(160,value.length()));
    }
    public static synchronized void add(String message){
        if(message==null)return;
        append(format.format(new Date())+"  "+redact(message));dirty=true;
        if(file!=null&&!scheduled){scheduled=true;IO.schedule(BridgeLog::backgroundFlush,200,TimeUnit.MILLISECONDS);}
    }
    private static synchronized void backgroundFlush(){scheduled=false;flushNow();}
    public static synchronized void flushNow(){
        if(file==null||!dirty)return;
        FileOutputStream out=null;
        try{out=file.startWrite();out.write(snapshot().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);dirty=false;}
        catch(IOException e){if(out!=null)file.failWrite(out);}
    }
    public static synchronized String snapshot(){return String.join("\n",rows);}
    public static synchronized long bytes(){return file==null?0:file.getBaseFile().length();}
    public static synchronized void clear(){rows.clear();dirty=true;flushNow();}
}
