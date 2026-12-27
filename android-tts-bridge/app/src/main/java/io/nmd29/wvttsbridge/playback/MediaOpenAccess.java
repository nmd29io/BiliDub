package io.nmd29.wvttsbridge.playback;

/** Presentation-facing opening job: no service, resolver, Activity, or Surface type. */
public interface MediaOpenAccess extends VideoOpenPolicy.Checks {
    public interface Listener {void available(String session);void failed(Exception error);}
    public interface Job extends AutoCloseable {
        long started();
        void start(String raw,double requested);
        String session();
        double position();
        void transfer();
        @Override void close();
    }
    Job create(Listener listener);
    boolean isX(String raw);
    String webPage(String raw);
}
