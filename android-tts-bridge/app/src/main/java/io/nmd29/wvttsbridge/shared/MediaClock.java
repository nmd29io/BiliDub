package io.nmd29.wvttsbridge.shared;

/** Platform-neutral elapsed media time formatting. */
public final class MediaClock {
    public static String format(long seconds){
        long s=Math.max(0,seconds);
        StringBuilder text=new StringBuilder(24);
        if(s>=3600){
            text.append(s/3600).append(':');
            twoDigits(text,(int)(s/60%60));
        }else text.append(s/60);
        text.append(':');
        twoDigits(text,(int)(s%60));
        return text.toString();
    }
    private static void twoDigits(StringBuilder text,int value){
        if(value<10)text.append('0');
        text.append(value);
    }
}
