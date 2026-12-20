package io.nmd29.wvttsbridge;
public final class BiliApplication extends android.app.Application {
    @Override public void onCreate(){super.onCreate();BridgeLog.init(this);CrashLog.install(this);BridgeLog.add("BiliDub · khởi động");}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);
        if(level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL||level>=android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE)PiperRuntime.trimMemory("trim "+level);
    }
    @Override public void onLowMemory(){super.onLowMemory();PiperRuntime.trimMemory("low-memory");}
}
