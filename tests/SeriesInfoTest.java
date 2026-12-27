package io.nmd29.wvttsbridge.catalog;
import org.json.*;
public final class SeriesInfoTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        JSONObject info=new JSONObject().put("title","Series parts");
        JSONArray pages=new JSONArray().put(new JSONObject().put("cid","11").put("part","One").put("duration",10)).put(new JSONObject().put("cid","22").put("part","Two").put("duration",20));
        JSONObject meta=new JSONObject();SeriesInfo.video(meta,info,pages,"BV1cD7a6gEAS");
        SeriesInfo s=new SeriesInfo(new JSONObject(meta.toString()));check(s.episodes.size()==2&&s.current("/video/BV1cD7a6gEAS/?p=2","22")==1);check(s.episodes.get(1).seconds==20);
        JSONArray eps=new JSONArray().put(new JSONObject().put("bvid","BV1cD7a6gEAS").put("cid","11").put("title","One")).put(new JSONObject().put("bvid","BV1eCnQ64E2W").put("cid","33").put("title","Other")).put(new JSONObject().put("bvid","invalid"));
        info.put("ugc_season",new JSONObject().put("title","Collection").put("sections",new JSONArray().put(new JSONObject().put("episodes",eps))));
        meta=new JSONObject();SeriesInfo.video(meta,info,pages,"BV1cD7a6gEAS");s=new SeriesInfo(meta);check(s.episodes.size()==2&&s.title.equals("Collection")&&s.current("","33")==1);
        JSONObject season=new JSONObject().put("title","Bangumi").put("episodes",new JSONArray().put(new JSONObject().put("id",1).put("duration",2000)).put(new JSONObject().put("id",2)));
        meta=new JSONObject();SeriesInfo.bangumi(meta,season);s=new SeriesInfo(meta);check(s.episodes.size()==2&&s.episodes.get(0).seconds==2&&s.current("/bangumi/play/ep2","")==1);
        check(new SeriesInfo(new JSONObject()).episodes.isEmpty());
        System.out.println("PASS series collection, multipart, Bangumi and absent metadata");
    }
}
