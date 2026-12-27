package io.nmd29.wvttsbridge.history_storage;
import java.util.List;
import java.util.function.*;
public interface HistoryAccess {
    boolean signedIn();boolean canSync();String session();String scope(boolean device);long revision();AutoCloseable observe(Runnable changed);
    void read(String scope,BiConsumer<String,List<WatchEntry>> result,Consumer<RuntimeException> failure);
    void delete(String scope,WatchEntry item);void clear(String scope);void pull(boolean manual,Consumer<String> result);
}
