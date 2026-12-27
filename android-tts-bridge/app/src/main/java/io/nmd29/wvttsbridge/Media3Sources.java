package io.nmd29.wvttsbridge;

import android.content.Context;
import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import okhttp3.OkHttpClient;

/** URLs are already resolved. Keep the public HTTPS policy for manifests, segments and redirects. */
final class Media3Sources {
    private static final OkHttpClient HTTP=WebSource.HTTP.newBuilder()
        .callTimeout(0,TimeUnit.MILLISECONDS).followRedirects(true).followSslRedirects(false)
        .addInterceptor(chain->{
            if(!chain.request().url().isHttps())throw new IOException("HTTPS required");
            return chain.proceed(chain.request());
        }).build();

    static ExoPlayer create(Context app,Supplier<String> decoder){
        DefaultRenderersFactory renderers=new DefaultRenderersFactory(app);
        renderers.setMediaCodecSelector((mime,secure,tunnel)->{
            List<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> codecs=
                MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunnel);
            if(!MimeTypes.isVideo(mime))return codecs;
            String preference=decoder.get();
            if("auto-safe".equals(preference))return codecs;
            List<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> ordered=new ArrayList<>(codecs);
            if("no".equals(preference))ordered.removeIf(codec->!codec.softwareOnly);
            else ordered.sort(Comparator.comparingInt(codec->codec.hardwareAccelerated?0:1));
            return ordered;
        });
        return new ExoPlayer.Builder(app,renderers).setLooper(Looper.myLooper()).build();
    }
    static MediaSource build(NativeMedia media,StreamQuality source,MediaMode mode)throws IOException{
        Map<String,String> headers=new HashMap<>();
        headers.put("Accept-Encoding","identity");
        if(!media.isWeb)headers.put("Referer",media.isX?"https://x.com/":BiliPlaySession.REFERER);
        OkHttpClient client=HTTP;
        if(media.isWeb){
            client=HTTP.newBuilder().followRedirects(false).addInterceptor(chain->{
                if(!WebStreamResolver.sameOrigin(source.video,chain.request().url().toString()))
                    throw new IOException("Cross-origin web media");
                return chain.proceed(chain.request());
            }).build();
        }
        OkHttpDataSource.Factory network=new OkHttpDataSource.Factory(client);
        network.setUserAgent(media.isWeb?WebStreamResolver.UA:BiliPlaySession.PLAYBACK_UA);
        network.setDefaultRequestProperties(headers);
        DefaultMediaSourceFactory factory=new DefaultMediaSourceFactory(network);
        if(mode==MediaMode.AUDIO)return track(factory,source.audio);
        MediaSource video;
        if(media.isWeb&&("HLS".equals(media.webFormat)||"DASH".equals(media.webFormat))){
            String type="HLS".equals(media.webFormat)?MimeTypes.APPLICATION_M3U8:MimeTypes.APPLICATION_MPD;
            video=factory.createMediaSource(new MediaItem.Builder().setUri(source.video).setMimeType(type).build());
        }else video=track(factory,source.video);
        return source.audio.isEmpty()?video:new MergingMediaSource(true,true,video,track(factory,source.audio));
    }
    private static MediaSource track(DefaultMediaSourceFactory factory,String url)throws IOException{
        if(url==null||!url.startsWith("https://"))throw new IOException("Invalid media URL");
        return factory.createMediaSource(MediaItem.fromUri(url));
    }
    static String issue(PlaybackException error){
        for(Throwable t=error;t!=null;t=t.getCause()){
            if(t instanceof HttpDataSource.InvalidResponseCodeException)
                return "HTTP "+((HttpDataSource.InvalidResponseCodeException)t).responseCode;
            if(t instanceof javax.net.ssl.SSLException)return "TLS / chứng chỉ";
        }
        return error.getErrorCodeName();
    }
}
