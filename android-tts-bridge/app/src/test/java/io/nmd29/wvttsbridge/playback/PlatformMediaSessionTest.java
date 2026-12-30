package io.nmd29.wvttsbridge.playback;

import android.app.Application;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,manifest=Config.NONE,application=Application.class)
public class PlatformMediaSessionTest {
    @Test public void serviceControlsAndNarrationClock(){
        ArrayList<String> events=new ArrayList<>();
        SessionPlayer player=new SessionPlayer(RuntimeEnvironment.getApplication(),events::add,t->events.add("seek="+t));
        try{
            assertNotNull(player.token());
            MediaController controller=player.controller();
            player.callback.onPlay();assertTrue(events.isEmpty());
            player.metadata("video1","Video","Channel",90,null);
            player.update(PlaybackState.STATE_PAUSED,12,1);
            assertEquals("Video",controller.getMetadata().getString(MediaMetadata.METADATA_KEY_TITLE));
            assertEquals(90000,controller.getMetadata().getLong(MediaMetadata.METADATA_KEY_DURATION));
            assertEquals(12000,controller.getPlaybackState().getPosition());
            assertEquals(0f,controller.getPlaybackState().getPlaybackSpeed(),0f);
            player.callback.onPlay();
            player.update(PlaybackState.STATE_BUFFERING,12,1);
            assertEquals(PlaybackState.STATE_BUFFERING,controller.getPlaybackState().getState());
            assertEquals(0f,controller.getPlaybackState().getPlaybackSpeed(),0f);
            player.update(PlaybackState.STATE_PLAYING,13,1.25);
            assertEquals(PlaybackState.STATE_PLAYING,controller.getPlaybackState().getState());
            assertEquals(1.25f,controller.getPlaybackState().getPlaybackSpeed(),0f);
            player.callback.onPause();player.callback.onSeekTo(20000);player.callback.onStop();
            assertEquals(Arrays.asList("PLAY","PAUSE","seek=20000","STOP"),events);
            player.clearItem();
            assertNull(controller.getMetadata());
            assertEquals(PlaybackState.STATE_NONE,controller.getPlaybackState().getState());
            player.callback.onSeekTo(10000);assertEquals(4,events.size());
            player.metadata("live","Live","Channel",0,null);
            player.update(PlaybackState.STATE_PLAYING,10,1);
            assertEquals(0,controller.getPlaybackState().getActions()&PlaybackState.ACTION_SEEK_TO);
            player.callback.onSeekTo(10000);assertEquals(4,events.size());
        }finally{player.release();}
    }
}
