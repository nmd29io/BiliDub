package io.nmd29.wvttsbridge.subtitle_asr;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Bounded raw subtitle cache, independent of translation/audio cache and MPV. */
public final class SubtitleCache {
    private static final Object LOCK=new Object();
    private static final long TTL=7L*24*60*60*1000;
    private static final int MAX_FILES=512;
    private static long generation;
    private final File dir;
    public SubtitleCache(File dir){this.dir=dir;}
    public static int limit(int mb){return Math.max(0,Math.min(128,mb));}
    public long epoch(){synchronized(LOCK){return generation;}}
    private static String hash(String value)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder s=new StringBuilder();for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    private static String prefix(JSONObject media,String scope)throws Exception{
        JSONObject m=media.getJSONObject("metadata");
        return hash(scope+"|"+media.getString("route")+"|"+m.getString("aid")+"|"+m.getString("cid")+"|"+m.getInt("part"))+"-";
    }
    private File[] entries(){
        File[] files=dir.listFiles(f->f.isFile()&&f.getName().matches("[0-9a-f]{64}-[0-9a-f]{64}\\.json"));
        return files==null?new File[0]:files;
    }
    private JSONObject load(File f)throws Exception{
        if(f.length()<=0||f.length()>BiliSubtitle.MAX_BODY)throw new IOException("size");
        JSONObject j=new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));
        long created=j.getLong("created"),now=System.currentTimeMillis();
        if(j.getInt("schema")!=1||created>now||now-created>TTL)throw new IOException("expired");
        return j;
    }
    // Cache stores normalized original cues, not edited/translated text or streaming URLs.
    private static JSONArray validate(JSONObject entry,double duration)throws Exception{
        JSONArray lines=entry.getJSONArray("cues");
        if(lines.length()==0||lines.length()>50000)throw new IOException("cues");
        double previous=-1;
        for(int i=0;i<lines.length();i++){
            JSONArray row=lines.getJSONArray(i);
            double a=row.getDouble(0),b=row.getDouble(1);String text=row.getString(2);
            if(row.length()<3||row.length()>4||row.length()==4&&!(row.opt(3) instanceof Boolean)||
                !Double.isFinite(a)||!Double.isFinite(b)||a<0||a<previous||b<=a||b>duration+2||text.trim().isEmpty()||text.length()>3995)throw new IOException("cue");
            previous=a;
        }
        return lines;
    }
    public JSONObject read(JSONObject media,String scope,int mb){return read(media,scope,mb,"");}
    public JSONObject read(JSONObject media,String scope,int mb,String track){
        if(mb<=0||media.optJSONObject("metadata")!=null&&media.optJSONObject("metadata").optBoolean("preview"))return null;
        synchronized(LOCK){
            try{
                String prefix=prefix(media,scope);File[] files=entries();
                Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
                for(File f:files){
                    if(!f.getName().startsWith(prefix))continue;
                    try{
                        JSONObject j=load(f),e=j.getJSONObject("evidence");String source=j.getString("source");
                        if(!track.isEmpty()&&!track.equals(e.getString("track")))continue;
                        if(!source.matches("[a-z]{2,8}")||!source.equals(BiliSubtitle.lang(e.getString("track")))||
                            "none".equals(e.getString("method"))||
                            !f.getName().equals(prefix+hash(source+"|"+e.getString("track"))+".json"))throw new IOException("identity");
                        double duration=media.getJSONObject("metadata").getDouble("duration");
                        if(Math.abs(j.getDouble("duration")-duration)>2)throw new IOException("duration");
                        JSONObject result=BiliSubtitle.result(media,e,source,validate(j,duration));
                        f.setLastModified(System.currentTimeMillis());return result;
                    }catch(Exception bad){f.delete();}
                }
            }catch(Exception ignored){}
            return null;
        }
    }
    public JSONObject badgeTrack(String route,String aid,String cid,int part,String scope,int mb){
        if(mb<=0||aid.isEmpty()||cid.isEmpty())return null;
        synchronized(LOCK){try{
            JSONObject identity=new JSONObject().put("route",route).put("metadata",new JSONObject().put("aid",aid).put("cid",cid).put("part",part));
            String prefix=prefix(identity,scope);File[] files=entries();
            Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
            for(File file:files)if(file.getName().startsWith(prefix))try{
                JSONObject data=load(file);JSONObject evidence=data.getJSONObject("evidence");String source=data.getString("source");
                if(!source.equals(BiliSubtitle.lang(evidence.getString("track")))||!file.getName().equals(prefix+hash(source+"|"+evidence.getString("track"))+".json"))continue;
                validate(data,data.getDouble("duration"));return data;
            }catch(Exception ignored){}
        }catch(Exception ignored){}return null;}
    }
    public boolean write(JSONObject result,String scope,int mb,long epoch){
        if(mb<=0||result.optJSONObject("metadata")!=null&&result.optJSONObject("metadata").optBoolean("preview"))return false;
        synchronized(LOCK){
            if(epoch!=generation)return false;
            File temp=null;
            try{
                String source=result.getString("source");if(!source.matches("[a-z]{2,8}"))return false;
                JSONObject m=result.getJSONObject("metadata"),e=new JSONObject();
                for(String key:new String[]{"track","method","verification","objectPath"})e.put(key,m.getString(key));
                JSONObject j=new JSONObject().put("schema",1).put("created",System.currentTimeMillis())
                    .put("source",source).put("duration",m.getDouble("duration")).put("evidence",e).put("cues",result.getJSONArray("cues"));
                validate(j,m.getDouble("duration"));
                byte[] bytes=j.toString().getBytes(StandardCharsets.UTF_8);
                if(bytes.length>BiliSubtitle.MAX_BODY||bytes.length>mb*1048576L)return false;
                if(!dir.isDirectory()&&!dir.mkdirs())return false;
                String prefix=prefix(result,scope);
                File dst=new File(dir,prefix+hash(source+"|"+e.getString("track"))+".json");
                temp=File.createTempFile("subtitle-", ".tmp",dir);
                Files.write(temp.toPath(),bytes);
                Files.move(temp.toPath(),dst.toPath(),StandardCopyOption.REPLACE_EXISTING);
                // Each successful track is cached independently; global LRU still bounds size.
                trimLocked(mb);return dst.exists();
            }catch(Exception ignored){return false;}finally{if(temp!=null)temp.delete();}
        }
    }
    public void clear(){synchronized(LOCK){generation++;for(File f:entries())f.delete();}}
    public void trim(int mb){synchronized(LOCK){trimLocked(mb);}}
    private void trimLocked(int mb){
        File[] files=entries();Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        long total=0;int kept=0;
        for(File f:files){
            long n=f.length();
            if(mb<=0||n>BiliSubtitle.MAX_BODY||total+n>mb*1048576L||kept>=MAX_FILES||System.currentTimeMillis()-f.lastModified()>TTL){f.delete();continue;}
            total+=n;kept++;
        }
        File[] temporary=dir.listFiles(f->f.isFile()&&f.getName().startsWith("subtitle-")&&f.getName().endsWith(".tmp"));
        if(temporary!=null)for(File f:temporary)f.delete();
    }
    public long[] stats(){synchronized(LOCK){
        long bytes=0,cues=0;Set<String> parts=new HashSet<>();
        for(File f:entries())try{JSONObject j=load(f);cues+=j.getJSONArray("cues").length();bytes+=f.length();parts.add(f.getName().substring(0,64));}catch(Exception bad){f.delete();}
        return new long[]{bytes,parts.size(),cues};
    }}
}
