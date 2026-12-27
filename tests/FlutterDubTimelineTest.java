package io.nmd29.wvttsbridge;

import org.json.*;
import java.util.concurrent.atomic.AtomicLong;

final class FlutterDubTimelineTest {
    static JSONObject metadata(String cid) throws Exception {
        return new JSONObject().put("bvid", "BV1fhU4z2EsA").put("aid", "123")
            .put("cid", cid).put("part", 1).put("duration", 20).put("expected", 20)
            .put("title", "Fixture").put("track", "zh-CN")
            .put("method", "native").put("verification", "native");
    }
    static void check(boolean outcome, String message) {
        if (!outcome) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        AtomicLong now = new AtomicLong(100);
        AdaptivePlaybackTest.Output out = new AdaptivePlaybackTest.Output();
        Playback playback = new Playback((language, items, cb) -> {
            cb.accept(items.getString(0));
            return SpeechSyncTest.wav(100);
        }, out, now::get, null);
        try (FlutterDubTimeline link = new FlutterDubTimeline(playback)) {
            JSONArray cues = new JSONArray("[[1,2,\"cue 1\"],[4,5,\"cue 2\"]]");
            String first = link.open(metadata("11"), "zh", cues);
            check(link.sync(first, 1, 1, false, true, false), "current pause and seek");
            try {
                link.open(metadata("11").put("duration", 50), "zh", cues);
                throw new AssertionError("mismatched timeline accepted");
            } catch (IllegalArgumentException expected) {}
            check(link.sync(first, 1, 1.25, false, false, false), "invalid open must retain previous track");
            String second = link.open(metadata("12"), "zh", cues);
            check(!first.equals(second), "new video must receive unique token");
            check(!link.sync(first, 4, 1, true, true, false), "old timeline rejected");
            check(!link.close(first), "stale close cannot stop current source");
            check(link.sync(second, 4, 1.5, false, true, false), "new timeline accepted");
            check(link.close(second), "current source closes");
            check(!link.sync(second, 5, 1, true, false, false), "closed timeline rejected");
            System.out.println("PASS Flutter narration source identity, stale callbacks, seek and close");
        } finally {
            playback.close();
        }
    }
}
