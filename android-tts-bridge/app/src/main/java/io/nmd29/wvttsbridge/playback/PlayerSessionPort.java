package io.nmd29.wvttsbridge.playback;

import io.nmd29.wvttsbridge.narration.SpeechTextRules;

import java.util.*;
import java.util.function.Consumer;

/** Commands and presentation state. No transport implementation or Android surface dependency. */
public interface PlayerSessionPort<S> {
    int AUTO=-1;
    String AUDIO_ONLY="AUDIO_ONLY";
    public interface Listener {
        void frame(Frame frame);
        void loading(String quality,String message);
        void ready(String quality,boolean recovered);
        void failed(String reason);
        void closeRequested();
        void audioOnlyRequested();
        void gesture(String text,int duration);
        void holdSpeed(boolean active);
        void qualityList();
        void message(String text);
    }
    public static final class Frame {
        public final double position; public final boolean running,stopped,ended,buffering,seeking,ready; public final String caption,retry,error; public final int active; public final long revision;public final boolean translating,synthesizing;public final int[] translatingRange;public final int cueCount;
        public Frame(double p,boolean run,boolean stop,boolean end,boolean buf,boolean seek,String text,boolean ready,String retry,String error,int active,long revision){
            this(p,run,stop,end,buf,seek,text,ready,retry,error,active,revision,false,false);
        }
        public Frame(double p,boolean run,boolean stop,boolean end,boolean buf,boolean seek,String text,boolean ready,String retry,String error,int active,long revision,boolean translating,boolean synthesizing){
            this(p,run,stop,end,buf,seek,text,ready,retry,error,active,revision,translating,synthesizing,new int[0]);
        }
        public Frame(double p,boolean run,boolean stop,boolean end,boolean buf,boolean seek,String text,boolean ready,String retry,String error,int active,long revision,boolean translating,boolean synthesizing,int[] range){
            this(p,run,stop,end,buf,seek,text,ready,retry,error,active,revision,translating,synthesizing,range,-1);
        }
        public Frame(double p,boolean run,boolean stop,boolean end,boolean buf,boolean seek,String text,boolean ready,String retry,String error,int active,long revision,boolean translating,boolean synthesizing,int[] range,int cueCount){
            this.cueCount=cueCount;this.translatingRange=range.clone();this.translating=translating;this.synthesizing=synthesizing;position=p;running=run;stopped=stop;ended=end;buffering=buf;seeking=seek;caption=text;this.ready=ready;this.retry=retry;this.error=error;this.active=active;this.revision=revision;
        }
    }
    public final class Quality {
        public final int qn;public final String codec,label;
        public Quality(int qn,String codec,String label){this.qn=qn;this.codec=codec;this.label=label;}
        public String label(){return label;}
    }
    public final class TranscriptRow {
        public final double start;public final String original,text;public final boolean failed,music;public final List<SpeechTextRules.Mark> marks;
        public TranscriptRow(double start,String original,String text,boolean failed,boolean music,List<SpeechTextRules.Mark> marks){
            this.start=start;this.original=original;this.text=text;this.failed=failed;this.music=music;this.marks=Collections.unmodifiableList(new ArrayList<>(marks));
        }
    }
    public final class TranscriptItem {
        public final int index;public final TranscriptRow row;final Object backendRow;
        public TranscriptItem(int index,TranscriptRow row,Object backendRow){this.index=index;this.row=row;this.backendRow=backendRow;}
    }
    boolean ready(); boolean failed(); boolean changingQuality(); boolean qualityRequest();
    boolean intent(); boolean observes(Listener listener); boolean canTranslateComments();
    double position(); double speed(); void speed(double value);
    String playbackLabel();
    Quality selectedQuality(); List<Quality> qualityChoices(); int qualityPreference();
    void requestQuality(int pref); void refreshQualityMenu();
    void start(); void togglePlayback(); void setPlaying(boolean value); void relativeSeek(int seconds);
    void seekAbsolute(double t); void startHold(); void endHold(); void zoom(double value);
    void presentation(boolean visible,boolean pip,boolean requesting,boolean dismissed,boolean transitioning);
    void enableBackgroundAudio(); void retainAudioAfterPip(); void restoreVideo(); void saveHistory();
    long surfaceCreated(S handle); void surfaceDestroyed(long generation); void surfaceSize(long generation,int w,int h);
    void transcript(String query,Consumer<List<TranscriptItem>> done); boolean transcriptMusic(TranscriptItem item);
    void updateTitle(String title); boolean retryCurrent(); void retryAsr(); default void selectSubtitle(String track){}
}
