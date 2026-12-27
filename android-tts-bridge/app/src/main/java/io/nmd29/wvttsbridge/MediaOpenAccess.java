package io.nmd29.wvttsbridge;

/** Presentation-facing opening job: no service, resolver, Activity, or Surface type. */
interface MediaOpenAccess extends VideoOpenPolicy.Checks {
    interface Listener {void available(String session);void failed(Exception error);}
    interface Job extends AutoCloseable {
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
