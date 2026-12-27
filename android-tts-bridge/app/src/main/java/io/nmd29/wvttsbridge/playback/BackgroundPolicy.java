package io.nmd29.wvttsbridge.playback;

/** Distinguish playing while hidden from explicit pause/close and PiP dismissal. */
public final class BackgroundPolicy {
    public static final String AUTO_PIP="autoPip", AUDIO="backgroundAudio";
    /** Publish the complete lifecycle state atomically, not independent flags. */
    public static final class Presentation {
        public final boolean visible,pip,requesting,dismissed,transitioning;
        public Presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed){
            this(visible,pip,requesting,dismissed,requesting);
        }
        public Presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed,boolean transitioning){
            this.visible=visible;this.pip=pip;this.requesting=requesting;this.dismissed=dismissed;this.transitioning=transitioning;
        }
        boolean sameOutputState(Presentation other){return visible==other.visible&&pip==other.pip&&requesting==other.requesting&&dismissed==other.dismissed&&transitioning==other.transitioning;}
        boolean canCheckOutput(){return showsVideo()&&!transitioning&&!dismissed;}
        boolean showsVideo(){return visible||pip||requesting;}
        boolean mayPlay(boolean audio,boolean closing){return BackgroundPolicy.mayPlay(visible,pip||requesting,audio,dismissed,closing);}
    }
    static boolean mayPlay(boolean started,boolean pip,boolean audio,boolean dismissed,boolean closing){
        return !closing&&!dismissed&&(started||pip||audio);
    }
    public static boolean stopOnHidden(boolean pipWasVisible,boolean interactive){
        return stopOnHidden(pipWasVisible,interactive,false);
    }
    public static boolean stopOnHidden(boolean pipWasVisible,boolean interactive,boolean explicitAudioExit){
        return pipWasVisible&&interactive&&!explicitAudioExit;
    }
}

