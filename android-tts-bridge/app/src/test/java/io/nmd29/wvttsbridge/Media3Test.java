package io.nmd29.wvttsbridge;

import android.app.Application;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.HandlerThread;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,manifest=Config.NONE,application=Application.class)
public class Media3Test {
    @Test public void serviceControlsAndNarrationClock(){
        ArrayList<String> events=new ArrayList<>();
        SessionPlayer player=new SessionPlayer(events::add,t->events.add("seek="+t));
        MediaSession session=new MediaSession.Builder(RuntimeEnvironment.getApplication(),player).build();
        try{
            assertNotNull(session.getPlatformToken());
            player.metadata("video1","Video","Channel",90,null);
            player.update(PlaybackState.STATE_PAUSED,12,1);
            assertEquals("Video",player.getMediaMetadata().title);
            assertEquals(90000,player.getDuration());
            assertEquals(12000,player.getCurrentPosition());
            player.play();
            player.update(PlaybackState.STATE_BUFFERING,12,1);
            assertEquals(Player.STATE_BUFFERING,player.getPlaybackState());
            player.update(PlaybackState.STATE_PLAYING,13,1.25);
            assertTrue(player.isPlaying());
            player.pause();player.seekTo(20000);player.stop();
            assertEquals(Arrays.asList("PLAY","PAUSE","seek=20000","STOP"),events);
            player.clearItem();assertEquals(0,player.getMediaItemCount());
        }finally{session.release();player.release();}
    }
    @Test public void transportUsesItsWorkerLooper() throws Exception{
        HandlerThread thread=new HandlerThread("transport-test");thread.start();
        Application app=RuntimeEnvironment.getApplication();
        FutureTask<Boolean> task=new FutureTask<>(()->{
            ExoPlayer p=Media3Sources.create(app,()->"auto-safe");
            try{
                p.setPlaybackSpeed(1.25f);p.setVolume(.4f);
                assertEquals(.4f,p.getVolume(),.001f);
                assertEquals(1.25f,p.getPlaybackParameters().speed,.001f);
                return p.getApplicationLooper()==thread.getLooper();
            }finally{p.release();}
        });
        try{
            new Handler(thread.getLooper()).post(task);
            assertTrue(task.get(20,TimeUnit.SECONDS));
        }finally{thread.quitSafely();}
    }
}
