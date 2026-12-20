package io.nmd29.wvttsbridge;

/** Distinguish playing while hidden from explicit pause/close and PiP dismissal. */
final class BackgroundPolicy {
    static final String AUTO_PIP="autoPip", AUDIO="backgroundAudio";
    /** Publish the complete lifecycle state atomically, not four independent flags. */
    static final class Presentation {
        final boolean visible,pip,requesting,dismissed;
        Presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed){
            this.visible=visible;this.pip=pip;this.requesting=requesting;this.dismissed=dismissed;
        }
        boolean showsVideo(){return visible||pip||requesting;}
        boolean mayPlay(boolean audio,boolean closing){return BackgroundPolicy.mayPlay(visible,pip||requesting,audio,dismissed,closing);}
    }
    static boolean mayPlay(boolean started,boolean pip,boolean audio,boolean dismissed,boolean closing){
        return !closing&&!dismissed&&(started||pip||audio);
    }
    static boolean stopOnHidden(boolean pipWasVisible,boolean interactive){
        return pipWasVisible&&interactive;
    }
}
