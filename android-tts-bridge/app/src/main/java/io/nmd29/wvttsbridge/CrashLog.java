package io.nmd29.wvttsbridge;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Keep only exception types and stack locations, no error messages or account information. */
final class CrashLog {
    static void install(Context c){
        File report=new File(c.getFilesDir(),"previous-java-crash.txt");
        if(report.isFile()){
            try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(report),StandardCharsets.UTF_8))){
                for(int i=0;i<45;i++){String row=r.readLine();if(row==null)break;BridgeLog.add(row);}
            }catch(Exception ignored){}finally{report.delete();}
        }
        final Thread.UncaughtExceptionHandler old=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try(FileOutputStream out=new FileOutputStream(report)){
                out.write(describe(error).getBytes(StandardCharsets.UTF_8));out.flush();
            }catch(Throwable ignored){}
            if(old!=null)old.uncaughtException(thread,error);
            else {android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}
        });
    }
    static String describe(Throwable error){
        StringBuilder b=new StringBuilder("Crash Java · ");int count=0;
        for(Throwable t=error;t!=null&&count<3;count++,t=t.getCause()){
            if(count>0)b.append("Nguyên nhân · ");
            b.append(t.getClass().getName()).append('\n');
            StackTraceElement[] trace=t.getStackTrace();
            for(int i=0;i<Math.min(trace.length,14);i++){
                StackTraceElement e=trace[i];
                b.append("  ").append(e.getClassName()).append('.').append(e.getMethodName()).append(':').append(e.getLineNumber()).append('\n');
            }
        }
        return b.toString();
    }
}
