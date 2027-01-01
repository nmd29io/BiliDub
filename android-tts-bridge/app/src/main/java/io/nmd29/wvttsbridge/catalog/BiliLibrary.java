package io.nmd29.wvttsbridge.catalog;

import java.io.IOException;
import java.util.*;
import okhttp3.HttpUrl;
import okhttp3.FormBody;
import okhttp3.Request;
import org.json.*;

/** Account-scoped library endpoints. Likes returns recent items (no documented web cursor). */
final class BiliLibrary {
    enum Mode {LIKES,SAVED}
    static final String LATER="later";
    static final class Folder {
        final String id,title;
        Folder(String id,String title){this.id=id;this.title=title;}
    }
    static boolean isEndpoint(HttpUrl url){
        return BiliCookie.api(url)&&Arrays.asList("/x/v3/fav/folder/created/list-all","/x/v3/fav/resource/list","/x/space/like/video","/x/v2/history/toview/web").contains(url.encodedPath());
    }
    static Request watchLaterAdd(String bvid,String csrf)throws IOException{
        if(bvid==null||!bvid.matches("BV[0-9A-Za-z]{10}")||csrf==null||csrf.isEmpty())throw new IOException("Thiếu video hoặc CSRF");
        return new Request.Builder().url(endpoint("/x/v2/history/toview/add").build())
            .post(new FormBody.Builder().add("bvid",bvid).add("csrf",csrf).build()).build();
    }
    static HttpUrl folders(String uid)throws IOException{
        return endpoint("/x/v3/fav/folder/created/list-all").addQueryParameter("up_mid",id(uid)).addQueryParameter("type","2").build();
    }
    static HttpUrl videos(Mode mode,String uid,String folder,int page)throws IOException{
        if(page<1||page>100)throw new IOException("Bilibili · trang không hợp lệ");
        id(uid);
        if(mode==Mode.LIKES)return endpoint("/x/space/like/video").addQueryParameter("vmid",uid).build();
        if(LATER.equals(folder))return endpoint("/x/v2/history/toview/web").addQueryParameter("jsonp","jsonp").build();
        return endpoint("/x/v3/fav/resource/list").addQueryParameter("media_id",id(folder)).addQueryParameter("pn",String.valueOf(page))
            .addQueryParameter("ps","20").addQueryParameter("platform","web").addQueryParameter("order","mtime").addQueryParameter("type","0").build();
    }
    private static HttpUrl.Builder endpoint(String path){return HttpUrl.parse("https://api.bilibili.com"+path).newBuilder();}
    private static String id(String raw)throws IOException{if(raw==null||!raw.matches("[1-9][0-9]{0,19}"))throw new IOException("Bilibili · tài khoản hoặc thư mục không hợp lệ");return raw;}
    private static void check(JSONObject root)throws IOException{int code=root.optInt("code",-999);if(code!=0)throw new IOException("Bilibili · API "+code+(code==-101?" · đăng nhập lại":""));}
    static List<Folder> parseFolders(JSONObject root)throws IOException{
        check(root);JSONObject data=root.optJSONObject("data");if(data==null)throw new IOException("Bilibili · không đọc được thư mục");
        JSONArray arr=data.optJSONArray("list");List<Folder> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(arr!=null)for(int i=0;i<Math.min(200,arr.length());i++){
            JSONObject f=arr.optJSONObject(i);if(f==null)continue;String id=f.optString("id"),title=BiliFeed.clean(f.optString("title"));
            if(id.matches("[1-9][0-9]{0,19}")&&!title.isEmpty()&&seen.add(id))out.add(new Folder(id,title));
        }
        out.add(new Folder(LATER,"Xem sau"));return out;
    }
    static BiliFeed.Page parse(Mode mode,String folder,JSONObject root,int page)throws IOException{
        check(root);JSONObject data=root.optJSONObject("data");
        JSONArray arr=mode==Mode.LIKES?root.optJSONArray("data"):data==null?null:data.optJSONArray(LATER.equals(folder)?"list":"medias");
        if(arr==null){
            if(mode==Mode.LIKES||data==null)throw new IOException("Bilibili · không nhận được danh sách");
            arr=new JSONArray();
        }
        List<BiliFeed.Item> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<Math.min(100,arr.length());i++){
            JSONObject o=arr.optJSONObject(i);if(o==null)continue;
            if(mode==Mode.SAVED&&!LATER.equals(folder)&&o.optInt("type",2)!=2)continue;
            String id=o.optString("bvid"),title=BiliFeed.clean(o.optString("title"));
            if(!id.matches("BV[0-9A-Za-z]{10}")||title.isEmpty()||"已失效视频".equals(title)||!seen.add(id))continue;
            JSONObject owner=o.optJSONObject("upper");if(owner==null)owner=o.optJSONObject("owner");
            String author=BiliFeed.clean(owner==null?o.optString("author"):owner.optString("name",o.optString("author")));
            out.add(new BiliFeed.Item(id,title,author,BiliFeed.cover(o.optString("cover",o.optString("pic"))),BiliFeed.duration(o),"","",BiliFeed.views(o),owner==null?o.optString("mid"):owner.optString("mid"),owner==null?"":owner.optString("face"),BiliFeed.publication(o)));
        }
        boolean more=mode==Mode.SAVED&&!LATER.equals(folder)&&page<100&&data!=null&&data.optBoolean("has_more");
        return new BiliFeed.Page(out,more);
    }
}
