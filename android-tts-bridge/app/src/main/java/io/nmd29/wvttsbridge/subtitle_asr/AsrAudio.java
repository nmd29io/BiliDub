package io.nmd29.wvttsbridge.subtitle_asr;

import io.nmd29.wvttsbridge.catalog.BiliPlaySession;
import io.nmd29.wvttsbridge.infrastructure.BridgeLog;
import io.nmd29.wvttsbridge.playback.NativeMedia;
import io.nmd29.wvttsbridge.catalog.WebStreamResolver;

import android.media.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Independent audio-only decoder. No microphone, PCM file, or MPV surface changes. */
final class AsrAudio implements AutoCloseable {
    private MediaExtractor extractor=new MediaExtractor();
    private final NativeMedia media;private final java.util.function.Consumer<AsrHttpDataSource> onRange;private int segmentIndex=-1;
    private final java.util.List<NativeMedia.Segment> segments;
    private final boolean separateAudio;
    private MediaCodec decoder;
    private AsrHttpDataSource range;
    static final class Failure extends IOException {Failure(String label,Throwable e){super(label,e);}}
    static String error(Throwable e){
        if("Runtime ASR sai SHA-256".equals(e.getMessage()))return "runtime Sherpa sai SHA-256";
        if(e instanceof LinkageError)return "JNI Sherpa · "+e.getClass().getSimpleName();
        if(e instanceof EOFException)return "audio bị ngắt";
        if(e instanceof java.net.SocketException)return "kết nối bị ngắt";
        if(e instanceof IOException&&String.valueOf(e.getMessage()).matches("ASR API · HTTP [0-9]{3}"))return e.getMessage();
        return e instanceof Failure?e.getMessage():e instanceof AsrRangeReader.BiliRangeException?e.getMessage():BiliSubtitle.error(e);}
    private boolean inputEnd,outputEnd;
    private int rate,channels,encoding=AudioFormat.ENCODING_PCM_16BIT;
    private float[] frame;
    private long frameUs;
    private double cursor=-1;
    AsrAudio(NativeMedia media,java.util.function.Consumer<AsrHttpDataSource> onRange)throws Exception{
        this.media=media;this.onRange=onRange;
        io.nmd29.wvttsbridge.playback.StreamQuality refreshed=media.refreshedAudio();segments=refreshed==null?media.segments:refreshed.segments;
        String audio=refreshed==null?media.audio:refreshed.audio,video=refreshed==null?media.video:refreshed.video;
        separateAudio=!audio.isEmpty();
        if(segments.isEmpty())open(audio.isEmpty()?video:audio);
    }
    private void open(String url)throws Exception{
        String stage="nguồn";
        try{
            Map<String,String> headers=new HashMap<>();
            if(media.isX||media.isWeb)headers.put("android-allow-cross-domain-redirect","0");
            headers.put("User-Agent",media.isWeb?WebStreamResolver.UA:BiliPlaySession.PLAYBACK_UA);if(media.isWeb){if(!media.webReferrer.isEmpty())headers.put("Referer",media.webReferrer);}else headers.put("Referer",media.isX?"https://x.com/":BiliPlaySession.REFERER);
            if(!media.isX&&!media.isWeb){
                stage="HTTP Range";range=new AsrHttpDataSource(url);onRange.accept(range);range.getSize();
                stage="MediaExtractor sau HTTP 206";extractor.setDataSource(range);range.check();
                BridgeLog.add("ASR · Bilibili Range 206 · "+(separateAudio?"audio riêng":"audio trong video"));
            }else extractor.setDataSource(url,headers);
            stage="track audio";
            MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("audio/")){extractor.selectTrack(i);format=f;break;}
            }
            if(format==null)throw new Failure("không có luồng âm thanh",null);
            if(!media.isX&&!media.isWeb&&segments.isEmpty()&&format.containsKey(MediaFormat.KEY_DURATION)){
                double seconds=format.getLong(MediaFormat.KEY_DURATION)/1000000.0;
                if(seconds>0){
                    BridgeLog.add(String.format(java.util.Locale.ROOT,"ASR · audio %.2fs · CID %.2fs",seconds,media.duration));
                    if(!media.matches(seconds))throw new Failure("thời lượng audio không khớp CID",null);
                }
            }
            rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            stage="MediaCodec";decoder=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            format.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            decoder.configure(format,null,null,0);decoder.start();
        }catch(Exception e){IOException failed=range==null?null:range.failure;close();throw new Failure(stage+" · "+error(failed==null?e:failed),e);}
    }
    private void seek(double t){
        extractor.seekTo(Math.round(t*1000000),MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        decoder.flush();inputEnd=outputEnd=false;frame=null;cursor=t;
    }
    void invalidate(){cursor=-1;}
    float[] read(double start,double end)throws Exception{
        if(segments.isEmpty())return readLocal(start,end);
        float[] result=new float[(int)Math.round((end-start)*16000)];double offset=0;
        for(int i=0;i<segments.size();i++){
            NativeMedia.Segment part=segments.get(i);double a=Math.max(start,offset),b=Math.min(end,offset+part.duration);
            if(b>a){
                if(segmentIndex!=i){close();extractor=new MediaExtractor();decoder=null;range=null;cursor=-1;frame=null;open(part.url);segmentIndex=i;}
                float[] pcm=readLocal(a-offset,b-offset);int at=Math.max(0,(int)Math.round((a-start)*16000));
                System.arraycopy(pcm,0,result,at,Math.min(pcm.length,result.length-at));
            }
            offset+=part.duration;if(offset>=end)break;
        }
        return result;
    }
    private float[] readLocal(double start,double end)throws Exception{
        if(range!=null)range.check();
        if(cursor<0||Math.abs(cursor-start)>.001)seek(start);
        int size=(int)Math.round((end-start)*16000);float[] samples=new float[size];
        long deadline=android.os.SystemClock.elapsedRealtime()+15000;
        while(!outputEnd||frame!=null){
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            if(android.os.SystemClock.elapsedRealtime()>deadline)throw new Failure("timeout giải mã PCM",null);
            if(frame==null){pump();continue;}
            double a=frameUs/1000000.0,b=a+(double)frame.length/rate;
            if(a>=end)break;
            int from=Math.max(0,(int)Math.ceil((a-start)*16000)),to=Math.min(size,(int)Math.ceil((b-start)*16000));
            for(int i=from;i<to;i++){
                int j=(int)Math.floor((start+i/16000.0-a)*rate);
                if(j>=0&&j<frame.length){int stop=Math.min(frame.length,Math.max(j+1,(int)Math.floor((start+(i+1)/16000.0-a)*rate)));float value=0;for(int k=j;k<stop;k++)value+=frame[k];samples[i]=value/(stop-j);}
            }
            if(b>end)break;frame=null;
        }
        if(range!=null)range.check();cursor=end;return samples;
    }
    private void pump()throws IOException{
        if(!inputEnd){
            int i=decoder.dequeueInputBuffer(0);
            if(i>=0){
                ByteBuffer buf=decoder.getInputBuffer(i);if(buf==null)throw new IOException("Không có bộ đệm audio");
                buf.clear();int n=extractor.readSampleData(buf,0);if(range!=null)range.check();
                if(n<0){decoder.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                else{decoder.queueInputBuffer(i,0,n,extractor.getSampleTime(),0);extractor.advance();}
            }
        }
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        int i=decoder.dequeueOutputBuffer(info,10000);
        if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
            MediaFormat f=decoder.getOutputFormat();rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
            return;
        }
        if(i<0)return;
        try{
            outputEnd=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
            if(info.size==0)return;
            ByteBuffer buf=decoder.getOutputBuffer(i);if(buf==null)throw new IOException("Không có PCM");
            buf.order(ByteOrder.LITTLE_ENDIAN);buf.position(info.offset);buf.limit(info.offset+info.size);
            if(rate<8000||rate>192000||channels<1||channels>8)throw new IOException("PCM không hỗ trợ");
            if(encoding!=AudioFormat.ENCODING_PCM_16BIT&&encoding!=AudioFormat.ENCODING_PCM_FLOAT)throw new IOException("Định dạng PCM không hỗ trợ");
            int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;
            frame=new float[info.size/(bytes*channels)];frameUs=info.presentationTimeUs;
            for(int k=0;k<frame.length;k++){float sum=0;for(int ch=0;ch<channels;ch++)sum+=bytes==4?buf.getFloat():buf.getShort()/32768f;frame[k]=sum/channels;}
        }finally{decoder.releaseOutputBuffer(i,false);}
    }
    public void close(){if(decoder!=null){try{decoder.stop();}catch(Exception ignored){}try{decoder.release();}catch(Exception ignored){}}if(range!=null)range.close();extractor.release();}
}

