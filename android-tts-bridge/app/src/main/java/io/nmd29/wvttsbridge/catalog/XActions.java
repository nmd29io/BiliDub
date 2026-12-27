package io.nmd29.wvttsbridge.catalog;

import okhttp3.*;
import org.json.*;
import java.io.IOException;

/** Explicit account mutations, request shapes from tweetkit-x (2026-10 web reference).
 * The caller must obtain a current state first and confirm it by reading back after POST. */
final class XActions {
    enum Kind { LIKE, BOOKMARK, FOLLOW }
    static String id(String value)throws IOException{if(value==null||!value.matches("[1-9][0-9]{0,19}"))throw new IOException("X · ID không hợp lệ");return value;}
    static Request mutation(Kind kind,String target,boolean on)throws Exception{
        id(target);
        if(kind==Kind.FOLLOW){
            String path="/i/api/1.1/friendships/"+(on?"create":"destroy")+".json";
            return XGraphql.request(HttpUrl.parse("https://x.com"+path)).post(new FormBody.Builder().add("user_id",target).build()).build();
        }
        String name=kind==Kind.LIKE?(on?"FavoriteTweet":"UnfavoriteTweet"):(on?"CreateBookmark":"DeleteBookmark");
        String q=kind==Kind.LIKE?(on?"lI07N6Otwv1PhnEgXILM7A":"ZYKSe-w7KEslx3JhSIk5LA"):(on?"aoDbu3RHznuiSkQ9aNM67Q":"Wlmlj2-xzyS1GN3a6cj-mQ");
        return XGraphql.request(HttpUrl.parse("https://x.com/i/api/graphql/"+q+"/"+name)).post(RequestBody.create(MediaType.parse("application/json"),new JSONObject().put("queryId",q).put("variables",new JSONObject().put("tweet_id",target)).toString())).build();
    }
    static Boolean flag(JSONObject o,String key){Object v=o==null?null:o.opt(key);return v instanceof Boolean?(Boolean)v:null;}
    static Boolean relationship(JSONObject u){
        Boolean v=flag(u.optJSONObject("relationship_perspectives"),"following");
        if(v==null)v=flag(u.optJSONObject("legacy"),"following");return v;
    }
    static final class Profile{
        final String id,name,handle,bio,cover;final Boolean following;final boolean restricted;
        final long follows,followers;
        Profile(JSONObject response,String expected)throws Exception{
            XTimeline.errors(response);JSONObject u=XTimeline.at(response,"data","user","result");
            if(u==null||!"User".equals(u.optString("__typename")))throw new IOException("X · không tìm thấy tài khoản");
            id=id(u.optString("rest_id"));JSONObject core=u.optJSONObject("core"),l=u.optJSONObject("legacy");if(core==null)core=l;
            if(core==null)throw new IOException("X · thiếu hồ sơ");
            handle=core.optString("screen_name");if(!handle.matches("[A-Za-z0-9_]{1,15}")||!expected.equalsIgnoreCase(handle))throw new IOException("X · tài khoản không khớp");
            name=XMetadata.bounded(core.optString("name",handle),100);bio=l==null?"":XMetadata.bounded(l.optString("description"),500);
            JSONObject avatar=u.optJSONObject("avatar");cover=XMetadata.cover(avatar==null?(l==null?"":l.optString("profile_image_url_https")):avatar.optString("image_url"));
            following=relationship(u);JSONObject privacy=u.optJSONObject("privacy");restricted=(l!=null&&l.optBoolean("protected"))||(privacy!=null&&privacy.optBoolean("protected"));
            follows=l==null?-1:l.optLong("friends_count",-1);followers=l==null?-1:l.optLong("followers_count",-1);
        }
    }
    static final class TweetState{
        final Boolean liked,saved;
        TweetState(JSONObject body,String expected)throws Exception{
            XTimeline.errors(body);JSONObject t=XGraphql.publicTweet(XTimeline.at(body,"data","tweetResult","result"));JSONObject l=t.getJSONObject("legacy");
            if(!id(expected).equals(t.optString("rest_id"))||!expected.equals(l.optString("id_str")))throw new IOException("X · bài không khớp");
            liked=flag(l,"favorited");saved=flag(l,"bookmarked");
        }
        Boolean value(Kind kind){return kind==Kind.LIKE?liked:saved;}
    }
    static void accepted(JSONObject body,Kind kind,String target)throws Exception{
        XTimeline.errors(body);
        if(body.has("error")||body.has("errors")&&body.optJSONArray("errors")==null)throw new IOException("X · thao tác bị từ chối");
        if(kind==Kind.FOLLOW){if(!id(target).equals(body.optString("id_str")))throw new IOException("X · chưa xác nhận tài khoản");}
        else if(body.optJSONObject("data")==null)throw new IOException("X · chưa xác nhận thao tác");
    }
}
