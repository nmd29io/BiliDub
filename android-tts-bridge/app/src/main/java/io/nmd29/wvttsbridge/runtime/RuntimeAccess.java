package io.nmd29.wvttsbridge.runtime;

/** Process-local gate: a runtime mutation cannot overlap a pending video opening. */
public final class RuntimeAccess {
    private static int opening;
    private static boolean mutating;
    public static synchronized boolean beginOpen(){if(mutating)return false;opening++;return true;}
    public static synchronized void endOpen(){if(opening>0)opening--;}
    public static synchronized boolean beginMutation(boolean inUse){if(inUse||opening>0||mutating)return false;mutating=true;return true;}
    public static synchronized void endMutation(){mutating=false;}
    public static synchronized boolean busy(){return opening>0||mutating;}
}
