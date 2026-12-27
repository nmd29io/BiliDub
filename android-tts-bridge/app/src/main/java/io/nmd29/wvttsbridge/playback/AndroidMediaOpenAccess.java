package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.runtime.MpvRuntime;
import io.nmd29.wvttsbridge.catalog.VideoLink;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/** Application-scoped adapter; a job is owned and closed by its caller. */
public final class AndroidMediaOpenAccess implements MediaOpenAccess {
    private final Context app;
    private final Handler main=new Handler(Looper.getMainLooper());
    public AndroidMediaOpenAccess(Context context){app=context.getApplicationContext();}
    public void validate(String raw)throws Exception{VideoLink.validate(raw);}
    public boolean needsWebSelection(String raw){return VideoLink.needsWebSelection(raw);}
    public boolean runtimeUsable(){return MpvRuntime.usable(app);}
    public boolean isX(String raw){return VideoLink.isX(raw);}
    public String webPage(String raw){return VideoLink.webPage(raw);}
    public Job create(Listener listener){return new MediaOpenCoordinator(app,main::post,listener);}
}
