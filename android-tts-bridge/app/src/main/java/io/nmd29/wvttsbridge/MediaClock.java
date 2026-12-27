package io.nmd29.wvttsbridge;
import java.util.Locale;

/** Platform-neutral elapsed media time formatting. */
final class MediaClock {
    static String format(long seconds){
        long s=Math.max(0,seconds);
        return s<3600?String.format(Locale.ROOT,"%d:%02d",s/60,s%60):
            String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60);
    }
}
