package io.nmd29.wvttsbridge;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodChannel;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Experimental Android-only bridge, same in-process scheduler; no second video player. */
public final class FlutterDubChannel implements AutoCloseable {
    private final MethodChannel channel;
    private final Context app;
    private final AudioOutput output;
    private final Playback playback;
    private final FlutterDubTimeline timeline;
    private final Softsub translator;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CountDownLatch initialized = new CountDownLatch(1);
    private volatile TextToSpeech tts;
    private volatile boolean ready, closed;
    private volatile String pending;
    private volatile CompletableFuture<Boolean> synthesis;

    public FlutterDubChannel(Context context, BinaryMessenger messenger) {
        app = context.getApplicationContext();
        channel = new MethodChannel(messenger, "io.nmd29.bilidub/narration-v1");
        BridgeLog.init(app);
        // Prototype deliberately does not import credentials or overwrite existing settings.
        try {
            translator = new Softsub(new Settings(new JSONObject()
                .put("engine", "android").put("translate", true).put("provider", "index")
                .put("model", Settings.INDEX_35B).put("batch", 8)
                .put("prompt", "Translate each Chinese subtitle into natural Vietnamese.")));
        } catch (Exception e) { throw new IllegalStateException("Narration settings", e); }
        output = new AudioOutput(app);
        playback = new Playback(new Playback.Renderer() {
            public byte[] render(String language, JSONArray items, java.util.function.Consumer<String> translated) throws Exception {
                String text = translator.first(language, new JSONArray().put(items.getString(0)));
                translated.accept(text);
                return text.trim().isEmpty() ? Playback.SILENT_AUDIO : synthesize(text);
            }
            @Override public int batchSize() { return translator.settings.batch; }
            @Override public void cancel() { translator.cancelPending(); cancelSpeech(); }
        }, output, SystemClock::elapsedRealtime, null, BridgeLog::add);
        timeline = new FlutterDubTimeline(playback);
        channel.setMethodCallHandler((call, result) -> {
            try {
                if (closed) throw new IllegalStateException("Bridge closed");
                Map<?,?> args = call.arguments instanceof Map ? (Map<?,?>)call.arguments : Collections.emptyMap();
                switch (call.method) {
                    case "open":
                        String raw = (String)args.get("track");
                        if (raw == null || raw.length() > 4_000_000) throw new IllegalArgumentException("Track size");
                        JSONObject request = new JSONObject(raw);
                        result.success(timeline.open(request.getJSONObject("metadata"), request.getString("language"), request.getJSONArray("cues")));
                        break;
                    case "sync":
                        result.success(timeline.sync((String)args.get("id"), num(args,"time"), num(args,"rate"),
                            flag(args,"playing"), flag(args,"seek"), flag(args,"ended")));
                        break;
                    case "close": result.success(timeline.close((String)args.get("id"))); break;
                    default: result.notImplemented();
                }
            } catch (Exception e) {
                BridgeLog.add("Flutter TTS · " + e.getClass().getSimpleName());
                result.error("DUB", "Narration request failed", null);
            }
        });
        tts = new TextToSpeech(app, status -> main.post(() -> {
            if (closed) { initialized.countDown(); return; }
            TextToSpeech engine = tts;
            if (status == TextToSpeech.SUCCESS && engine != null) {
                engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {}
                    @Override public void onDone(String id) { complete(id, true); }
                    @Override public void onError(String id) { complete(id, false); }
                    @Override public void onStop(String id, boolean interrupted) { complete(id, false); }
                });
                ready = engine.setLanguage(Locale.forLanguageTag("vi-VN")) >= 0;
                engine.setSpeechRate(1f); engine.setPitch(1f);
            }
            initialized.countDown();
        }));
    }

    private static double num(Map<?,?> a, String key) { return ((Number)a.get(key)).doubleValue(); }
    private static boolean flag(Map<?,?> a, String key) { return Boolean.TRUE.equals(a.get(key)); }
    private void complete(String id, boolean ok) {
        CompletableFuture<Boolean> f = synthesis;
        if (f != null && id.equals(pending)) f.complete(ok);
    }
    private void cancelSpeech() {
        CompletableFuture<Boolean> f = synthesis;
        if (f != null) f.complete(false);
        TextToSpeech engine = tts;
        if (engine != null) engine.stop();
    }
    private byte[] synthesize(String text) throws Exception {
        if (!initialized.await(15, TimeUnit.SECONDS) || !ready || closed)
            throw new IOException("Vietnamese Android TTS unavailable");
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        String id = UUID.randomUUID().toString();
        File file = File.createTempFile("bilidub-flutter-", ".wav", app.getCacheDir());
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        pending = id; synthesis = f;
        try {
            if (tts.synthesizeToFile(text, new android.os.Bundle(), file, id) != TextToSpeech.SUCCESS
                || !f.get(30, TimeUnit.SECONDS)) throw new IOException("TTS synthesis failed");
            long length = file.length();
            if (length < 44 || length > 8 * 1024 * 1024) throw new IOException("Invalid WAV length");
            byte[] bytes = new byte[(int)length];
            try (DataInputStream input = new DataInputStream(new FileInputStream(file))) { input.readFully(bytes); }
            if (!Double.isFinite(AdaptiveDubScheduler.wavSeconds(bytes))) throw new IOException("Invalid WAV");
            return bytes;
        } finally { pending = null; synthesis = null; file.delete(); }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        channel.setMethodCallHandler(null);
        initialized.countDown();
        try { timeline.close(); } catch (Exception ignored) {}
        playback.close(); output.close(); translator.stop();
        cancelSpeech();
        if (tts != null) tts.shutdown();
    }
}
