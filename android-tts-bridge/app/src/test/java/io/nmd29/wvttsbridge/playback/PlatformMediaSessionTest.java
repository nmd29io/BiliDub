package io.nmd29.wvttsbridge.playback;

import android.app.Application;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowMediaSession;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,manifest=Config.NONE,application=Application.class,
    shadows={PlatformMediaSessionTest.RecordingSessionShadow.class})
public class PlatformMediaSessionTest {
    /**
     * Robolectric 4.14's controller shadow does not receive state published through
     * MediaSession's binder. Capture the actual arguments to the platform API;
     * do not inject the expected data into MediaController or skip any assertion.
     * A physical Android test is still required for system controller delivery.
     */
    @Implements(MediaSession.class)
    public static class RecordingSessionShadow extends ShadowMediaSession {
        MediaMetadata metadata;
        PlaybackState state;
        MediaSession.Callback callback;
        Handler callbackHandler;
        @Implementation protected void setMetadata(MediaMetadata value){metadata=value;}
        @Implementation protected void setPlaybackState(PlaybackState value){state=value;}
        @Implementation protected void setCallback(MediaSession.Callback value,Handler handler){
            callback=value;callbackHandler=handler;
        }
    }
    @Test public void serviceControlsAndNarrationClock(){
        ArrayList<String> events=new ArrayList<>();
        SessionPlayer player=new SessionPlayer(RuntimeEnvironment.getApplication(),events::add,t->events.add("seek="+t));
        try{
            assertNotNull(player.token());
            assertNotNull(player.controller());
            MediaSession platform=ReflectionHelpers.getField(player,"session");
            RecordingSessionShadow recorded=Shadow.extract(platform);
            assertNotNull(recorded.callback);
            assertSame(Looper.getMainLooper(),recorded.callbackHandler.getLooper());
            assertFalse(platform.isActive());
            recorded.callback.onPlay();assertTrue(events.isEmpty());
            player.metadata("video1","Video","Channel",90,null);
            player.update(PlaybackState.STATE_PAUSED,12,1);
            assertTrue(platform.isActive());
            assertNotNull(recorded.metadata);
            assertEquals("video1",recorded.metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID));
            assertEquals("Video",recorded.metadata.getString(MediaMetadata.METADATA_KEY_TITLE));
            assertEquals("Channel",recorded.metadata.getString(MediaMetadata.METADATA_KEY_ARTIST));
            assertEquals(90000,recorded.metadata.getLong(MediaMetadata.METADATA_KEY_DURATION));
            assertEquals(12000,recorded.state.getPosition());
            assertEquals(0f,recorded.state.getPlaybackSpeed(),0f);
            recorded.callback.onPlay();
            player.update(PlaybackState.STATE_BUFFERING,12,1);
            assertEquals(PlaybackState.STATE_BUFFERING,recorded.state.getState());
            assertEquals(0f,recorded.state.getPlaybackSpeed(),0f);
            player.update(PlaybackState.STATE_PLAYING,13,1.25);
            assertEquals(PlaybackState.STATE_PLAYING,recorded.state.getState());
            assertEquals(1.25f,recorded.state.getPlaybackSpeed(),0f);
            recorded.callback.onPause();recorded.callback.onSeekTo(20000);recorded.callback.onStop();
            assertEquals(Arrays.asList("PLAY","PAUSE","seek=20000","STOP"),events);
            player.clearItem();
            assertFalse(platform.isActive());
            assertNull(recorded.metadata);
            assertEquals(PlaybackState.STATE_NONE,recorded.state.getState());
            assertEquals(0,recorded.state.getActions());
            recorded.callback.onSeekTo(10000);assertEquals(4,events.size());
            player.metadata("live","Live","Channel",0,null);
            player.update(PlaybackState.STATE_PLAYING,10,1);
            assertEquals(0,recorded.state.getActions()&PlaybackState.ACTION_SEEK_TO);
            recorded.callback.onSeekTo(10000);assertEquals(4,events.size());
        }finally{player.release();}
    }
}
