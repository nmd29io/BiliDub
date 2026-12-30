package io.nmd29.wvttsbridge.subtitle_asr;

import android.content.Context;
import io.nmd29.wvttsbridge.SherpaLoader;

/** Sherpa ABI version; all inference uses the same shared native pack. */
public final class AsrRuntime {
    private AsrRuntime(){}
    public static final String VERSION="2.0.4";
    public static boolean installed(Context c){return SherpaLoader.ready(c);}
}
