package io.nmd29.wvttsbridge.infrastructure;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Keep only exception types and stack locations, no error messages or account information. */
public final class CrashLog {
    public static void install(Context c){
        File report=new File(c.getFilesDir(),"previous-java-crash.txt");
        if(report.isFile()){
            try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(report),StandardCharsets.UTF_8))){
                for(int i=0;i<45;i++){String row=r.readLine();if(row==null)break;BridgeLog.add(row);}
            }catch(Exception ignored){}finally{BridgeLog.flushNow();report.delete();}
        }
        if(android.os.Build.VERSION.SDK_INT>=30)new Thread(()->previousExit(c.getApplicationContext()),"bilidub-exit-info").start();
        final Thread.UncaughtExceptionHandler old=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try(FileOutputStream out=new FileOutputStream(report)){
                out.write(describe(error).getBytes(StandardCharsets.UTF_8));out.flush();
            }catch(Throwable ignored){}
            try{BridgeLog.add("Crash Java · "+error.getClass().getName());BridgeLog.flushNow();}catch(Throwable ignored){}
            if(old!=null)old.uncaughtException(thread,error);
            else {android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}
        });
    }
    @android.annotation.TargetApi(30)
    private static void previousExit(Context c){
        try{
            android.app.ActivityManager am=(android.app.ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
            android.content.SharedPreferences p=c.getSharedPreferences("crash-log",0);
            long last=p.getLong("lastExit",0),latest=last;
            for(android.app.ApplicationExitInfo e:am.getHistoricalProcessExitReasons(c.getPackageName(),0,8)){
                long when=e.getTimestamp();if(when<=last)continue;latest=Math.max(latest,when);
                String reason;
                switch(e.getReason()){
                    case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE:reason="Crash native";break;
                    case android.app.ApplicationExitInfo.REASON_CRASH:reason="Crash Java";break;
                    case android.app.ApplicationExitInfo.REASON_ANR:reason="ANR";break;
                    case android.app.ApplicationExitInfo.REASON_LOW_MEMORY:reason="Thiếu bộ nhớ";break;
                    default:continue;
                }
                BridgeLog.add("Android · lần thoát trước · "+reason+" · status "+e.getStatus()+" · "+new java.util.Date(when));
            }
            p.edit().putLong("lastExit",latest).apply();BridgeLog.flushNow();
        }catch(Exception ignored){}
    }
    public static String describe(Throwable error){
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
