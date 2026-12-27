package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.runtime.RuntimeAccess;

import java.io.IOException;
import java.util.*;

final class VideoOpenPolicyTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static final class Checks implements VideoOpenPolicy.Checks {
        final List<String> calls=new ArrayList<>();
        boolean valid=true,web=false,runtime=true;
        public void validate(String raw)throws Exception{calls.add("validate:"+raw);if(!valid)throw new IOException("invalid");}
        public boolean needsWebSelection(String raw){calls.add("web");return web;}
        public boolean runtimeUsable(){calls.add("runtime");return runtime;}
        VideoOpenPolicy.Destination decide(boolean current)throws Exception{
            calls.clear();return VideoOpenPolicy.decide("link",()->{calls.add("current");return current;},this);
        }
    }
    public static void main(String[] args)throws Exception{
        Checks c=new Checks();
        c.valid=false;
        try{c.decide(true);throw new AssertionError("invalid link accepted");}
        catch(IOException expected){check(c.calls.equals(List.of("validate:link")),"invalid must not touch UI or runtime");}
        c.valid=true;c.web=true;c.runtime=false;
        check(c.decide(true)==VideoOpenPolicy.Destination.CURRENT,"select existing player even when runtime unavailable");
        check(c.calls.equals(List.of("validate:link","current")),"current shortcut");
        check(c.decide(false)==VideoOpenPolicy.Destination.WEB_SELECTION,"web selection before runtime");
        check(c.calls.equals(List.of("validate:link","current","web")),"no runtime check before web selection");
        c.web=false;
        check(c.decide(false)==VideoOpenPolicy.Destination.RUNTIME_SETUP,"runtime missing");
        check(c.calls.equals(List.of("validate:link","current","web","runtime")),"decision order");
        c.runtime=true;
        check(c.decide(false)==VideoOpenPolicy.Destination.NEW_PLAYER,"prepared link or platform media");
        check(RuntimeAccess.beginOpen()&&!RuntimeAccess.beginMutation(false),"opening prevents runtime mutation");
        RuntimeAccess.endOpen();
        check(RuntimeAccess.beginMutation(false)&&!RuntimeAccess.beginOpen(),"mutation prevents opening");
        RuntimeAccess.endMutation();
        check(!RuntimeAccess.beginMutation(true),"active session prevents runtime mutation");
        check(!RuntimeAccess.busy(),"gate released");
        System.out.println("PASS open route ordering, invalid input, current video, web selection, runtime readiness and runtime gate");
    }
}
