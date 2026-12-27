package io.nmd29.wvttsbridge;

import org.json.JSONArray;
import org.json.JSONObject;

/** Flutter owns the media clock. This adapter owns only the narration track. */
final class FlutterDubTimeline implements AutoCloseable {
    private final Playback playback;
    private String token;
    private long sequence;

    FlutterDubTimeline(Playback playback) { this.playback = playback; }

    synchronized String open(JSONObject metadata, String language, JSONArray cues) throws Exception {
        if (!"zh".equals(language) && !"vi".equals(language))
            throw new IllegalArgumentException("Unsupported narration language");
        String route = "/video/" + metadata.getString("bvid") + "?p=" + metadata.getInt("part");
        TrackInfo info = new TrackInfo(metadata, route); // validate before replacing the current source
        if (!"native".equals(info.method) || cues.length() == 0)
            throw new IllegalArgumentException("No verified subtitle");
        close();
        String id = playback.source(new JSONObject().put("state", "searching").put("route", route)).getString("id");
        try {
            playback.load(id, language, cues, metadata);
            token = id;
            sequence = 0;
            return id;
        } catch (Exception e) {
            playback.source(new JSONObject().put("state", "close").put("id", id));
            throw e;
        }
    }

    synchronized boolean sync(String id, double seconds, double rate, boolean playing,
                              boolean seek, boolean ended) throws Exception {
        if (token == null || !token.equals(id)) return false;
        playback.sync(new JSONObject().put("id", id).put("seq", ++sequence)
                .put("time", seconds).put("rate", rate).put("userRate", rate)
                .put("native", true).put("allowSlow", false)
                .put("playing", playing).put("seek", seek).put("ended", ended));
        return true;
    }

    synchronized boolean close(String id) throws Exception {
        if (token == null || !token.equals(id)) return false;
        playback.source(new JSONObject().put("id", token).put("state", "close"));
        token = null;
        return true;
    }

    @Override public synchronized void close() throws Exception {
        if (token != null) close(token);
    }
}
