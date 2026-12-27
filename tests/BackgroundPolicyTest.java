package io.nmd29.wvttsbridge.playback;
public final class BackgroundPolicyTest {
    private static void check(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] args){
        check(BackgroundPolicy.mayPlay(true,false,false,false,false)); // visible player
        check(BackgroundPolicy.mayPlay(false,true,false,false,false)); // PiP transition
        check(BackgroundPolicy.mayPlay(false,false,true,false,false)); // locked/background
        check(!BackgroundPolicy.mayPlay(false,false,false,false,false)); // opted out
        check(!BackgroundPolicy.mayPlay(true,true,true,true,false)); // explicit dismissal
        check(!BackgroundPolicy.mayPlay(true,true,true,false,true)); // closed session
        check(BackgroundPolicy.stopOnHidden(true,true)); // close PiP while interactive
        check(!BackgroundPolicy.stopOnHidden(true,false)); // screen locked
        check(!BackgroundPolicy.stopOnHidden(true,true,true)); // headphone action, not X dismissal
        check(BackgroundPolicy.stopOnHidden(true,true,false));
        check(!BackgroundPolicy.stopOnHidden(false,true)); // ordinary background
        BackgroundPolicy.Presentation visible=new BackgroundPolicy.Presentation(true,false,false,false);
        BackgroundPolicy.Presentation enteringPip=new BackgroundPolicy.Presentation(false,false,true,false);
        BackgroundPolicy.Presentation pip=new BackgroundPolicy.Presentation(false,true,false,false);
        BackgroundPolicy.Presentation audio=new BackgroundPolicy.Presentation(false,false,false,false);
        check(visible.showsVideo()&&enteringPip.showsVideo()&&pip.showsVideo()&&!audio.showsVideo());
        check(visible.mayPlay(false,false)&&enteringPip.mayPlay(false,false)&&pip.mayPlay(false,false));
        check(audio.mayPlay(true,false)&&!audio.mayPlay(false,false));
        check(!new BackgroundPolicy.Presentation(false,false,false,true).mayPlay(true,false));
        // A permission check queued before a foreground/PiP return must use the new snapshot.
        check(!audio.mayPlay(false,false)&&visible.mayPlay(false,false));
        BackgroundPolicy.Presentation preparing=new BackgroundPolicy.Presentation(true,false,false,false,true);
        BackgroundPolicy.Presentation exiting=new BackgroundPolicy.Presentation(true,false,false,false,true);
        check(preparing.mayPlay(false,false)&&!preparing.canCheckOutput());
        check(exiting.sameOutputState(preparing)&&!exiting.sameOutputState(visible));
        check(!enteringPip.canCheckOutput()&&pip.canCheckOutput()&&visible.canCheckOutput()&&!audio.canCheckOutput());
        check(!new BackgroundPolicy.Presentation(true,false,false,true).canCheckOutput());
        System.out.println("PASS PiP transition, background audio, opt-out, dismissal and screen lock policy");
    }
}

