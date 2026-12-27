package io.nmd29.wvttsbridge.playback;

final class StartupDeadlineTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        long now=1000;
        check(!StartupDeadline.expired(now+5999,now,StartupDeadline.VIDEO_MS),"video before deadline");
        check(StartupDeadline.expired(now+6000,now,StartupDeadline.VIDEO_MS),"video retry at 6s");
        check(!StartupDeadline.expired(now+3999,now,StartupDeadline.AUDIO_MS),"audio before deadline");
        check(StartupDeadline.expired(now+4000,now,StartupDeadline.AUDIO_MS),"audio retry at 4s");
        long seekAt=now+5000;
        check(!StartupDeadline.expired(seekAt+4999,seekAt,StartupDeadline.SEEK_MS),"seek gets its own deadline");
        check(StartupDeadline.expired(seekAt+5000,seekAt,StartupDeadline.SEEK_MS),"seek retry at 5s");
        check(!StartupDeadline.expired(now+17999,now,StartupDeadline.TOTAL_MS),"total before limit");
        check(StartupDeadline.expired(now+18000,now,StartupDeadline.TOTAL_MS),"global startup cap");
        System.out.println("PASS independent MPV phase deadlines");
    }
}
