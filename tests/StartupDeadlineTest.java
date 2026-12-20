package io.nmd29.wvttsbridge;

final class StartupDeadlineTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        long now=1000;
        check(!StartupDeadline.expired(now+9999,now,StartupDeadline.VIDEO_MS),"video before deadline");
        check(StartupDeadline.expired(now+10000,now,StartupDeadline.VIDEO_MS),"video retry at 10s");
        check(!StartupDeadline.expired(now+4999,now,StartupDeadline.AUDIO_MS),"audio before deadline");
        check(StartupDeadline.expired(now+5000,now,StartupDeadline.AUDIO_MS),"audio retry at 5s");
        long seekAt=now+5000;
        check(!StartupDeadline.expired(seekAt+7999,seekAt,StartupDeadline.SEEK_MS),"seek gets its own deadline");
        check(StartupDeadline.expired(seekAt+8000,seekAt,StartupDeadline.SEEK_MS),"seek retry at 8s");
        System.out.println("PASS independent MPV phase deadlines");
    }
}
