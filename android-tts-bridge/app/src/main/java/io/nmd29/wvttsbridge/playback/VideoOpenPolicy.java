package io.nmd29.wvttsbridge.playback;

import java.util.function.BooleanSupplier;

/** Route an open request before starting any network/session work. */
public final class VideoOpenPolicy {
    public enum Destination { CURRENT, WEB_SELECTION, RUNTIME_SETUP, NEW_PLAYER }
    public interface Checks {
        void validate(String raw)throws Exception;
        boolean needsWebSelection(String raw);
        boolean runtimeUsable();
    }
    public static Destination decide(String raw,BooleanSupplier current,Checks checks)throws Exception{
        checks.validate(raw);
        if(current.getAsBoolean())return Destination.CURRENT;
        if(checks.needsWebSelection(raw))return Destination.WEB_SELECTION;
        return checks.runtimeUsable()?Destination.NEW_PLAYER:Destination.RUNTIME_SETUP;
    }
}
