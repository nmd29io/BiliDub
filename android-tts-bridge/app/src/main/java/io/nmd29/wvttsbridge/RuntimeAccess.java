package io.nmd29.wvttsbridge;

/** Process-local gate: a runtime mutation cannot overlap a pending video opening. */
final class RuntimeAccess {
    private static int opening;
    private static boolean mutating;
    static synchronized boolean beginOpen(){if(mutating)return false;opening++;return true;}
    static synchronized void endOpen(){if(opening>0)opening--;}
    static synchronized boolean beginMutation(boolean inUse){if(inUse||opening>0||mutating)return false;mutating=true;return true;}
    static synchronized void endMutation(){mutating=false;}
    static synchronized boolean busy(){return opening>0||mutating;}
}
