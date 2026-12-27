package io.nmd29.wvttsbridge.catalog;
import org.json.*;
import okhttp3.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

final class XActionsTest {
    static void check(boolean state,String message){if(!state)throw new AssertionError(message);}
    interface Try{void call()throws Exception;}
    static void reject(Try action,String reason)throws Exception{try{action.call();}catch(IOException|IllegalArgumentException expected){return;}throw new AssertionError(reason);}
    static final String ID="123456789",TARGET="222222",OWN="111111";
    static JSONObject user(boolean following)throws Exception{
        return new JSONObject().put("__typename","User").put("rest_id",TARGET).put("core",new JSONObject().put("name","Synthetic").put("screen_name","demo"))
            .put("legacy",new JSONObject().put("protected",false).put("following",following));
    }
    static JSONObject profile(boolean following)throws Exception{return new JSONObject().put("data",new JSONObject().put("user",new JSONObject().put("result",user(following))));}
    static JSONObject tweet(boolean liked,boolean saved)throws Exception{
        JSONObject t=new JSONObject().put("__typename","Tweet").put("rest_id",ID).put("legacy",new JSONObject().put("id_str",ID).put("favorited",liked).put("bookmarked",saved))
            .put("core",new JSONObject().put("user_results",new JSONObject().put("result",user(false))));
        return new JSONObject().put("data",new JSONObject().put("tweetResult",new JSONObject().put("result",t)));
    }
    public static void main(String[] args)throws Exception{
        XSession session=XSession.parse("auth_token="+"a".repeat(40)+"; ct0="+"b".repeat(32)+"; twid=u%3D"+OWN);
        for(XActions.Kind kind:XActions.Kind.values())for(boolean on:new boolean[]{true,false}){
            Request r=session.attach(XActions.mutation(kind,kind==XActions.Kind.FOLLOW?TARGET:ID,on));
            check(r.method().equals("POST")&&r.url().host().equals("x.com")&&r.header("x-csrf-token")!=null,"explicit authorized action");
            if(kind==XActions.Kind.FOLLOW)check(r.body() instanceof FormBody&&((FormBody)r.body()).value(0).equals(TARGET),"follow form target");
            else{okio.Buffer b=new okio.Buffer();r.body().writeTo(b);check(new JSONObject(b.readUtf8()).getJSONObject("variables").getString("tweet_id").equals(ID),"post identity");}
        }
        reject(()->XActions.mutation(XActions.Kind.LIKE,"bad",true),"invalid id");
        reject(()->session.attach(new Request.Builder().url("https://x.com/i/api/1.1/friendships/update.json").post(new FormBody.Builder().build()).build()),"unapproved v1 write");
        reject(()->session.attach(new Request.Builder().url("https://x.com/i/api/1.1/friendships/create.json").build()),"GET write path");
        check(new XActions.Profile(profile(true),"demo").following,"relationship state");
        reject(()->new XActions.Profile(profile(true),"different"),"wrong handle");
        check(new XActions.TweetState(tweet(true,false),ID).liked&&!new XActions.TweetState(tweet(true,false),ID).saved,"liked/saved flags");
        JSONObject missing=tweet(false,false);missing.getJSONObject("data").getJSONObject("tweetResult").getJSONObject("result").getJSONObject("legacy").remove("bookmarked");
        check(new XActions.TweetState(missing,ID).saved==null,"missing state unknown");
        reject(()->XActions.accepted(new JSONObject().put("errors",new JSONArray().put(new JSONObject().put("message","denied"))),XActions.Kind.LIKE,ID),"HTTP 200 GraphQL error");
        boolean[] state={false,false,false};AtomicInteger posts=new AtomicInteger();
        OkHttpClient fake=new OkHttpClient.Builder().addInterceptor(chain->{
            Request r=chain.request();String p=r.url().encodedPath();JSONObject output;
            try{
                if(!r.url().host().equals("x.com"))throw new AssertionError("non-X");
                if(p.endsWith("TweetResultByRestId"))output=tweet(state[0],state[1]);
                else if(p.endsWith("UserByScreenName"))output=profile(state[2]);
                else if(p.endsWith("FavoriteTweet")){posts.incrementAndGet();state[0]=true;output=new JSONObject().put("data",new JSONObject().put("favorite_tweet","Done"));}
                else if(p.endsWith("CreateBookmark")){posts.incrementAndGet();output=new JSONObject().put("data",new JSONObject().put("tweet_bookmark_put","Done"));} // response without state change
                else if(p.endsWith("create.json")){posts.incrementAndGet();state[2]=true;output=new JSONObject().put("id_str",TARGET);}
                else throw new AssertionError("unexpected endpoint "+p);
            }catch(Exception e){throw new IOException(e);}
            return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(MediaType.parse("application/json"),output.toString())).build();
        }).build();
        try(XSource source=new XSource(fake,session)){
            check(source.changeTweet(XActions.Kind.LIKE,ID,true),"confirmed like");
            check(source.changeTweet(XActions.Kind.LIKE,ID,true)&&posts.get()==1,"no duplicate write for current state");
            reject(()->source.changeTweet(XActions.Kind.BOOKMARK,ID,true),"unconfirmed bookmark");
            check(posts.get()==2,"no automatic POST retry");
            check(source.changeFollow("demo",TARGET,true)&&posts.get()==3,"confirmed follow");
            reject(()->source.changeFollow("demo",OWN,false),"unexpected profile target");
            check(posts.get()==3,"no wrong follow");
        }
        try(XSource guest=new XSource(new OkHttpClient())){reject(()->guest.changeTweet(XActions.Kind.LIKE,ID,true),"guest mutation");}
        Request list=XTimeline.timeline(XTimeline.Mode.FOLLOWED_USERS,"",OWN,"cursor");
        check(list.method().equals("GET")&&list.url().encodedPath().endsWith("/Following"),"account list separate from feed");
        JSONObject tl=profile(true);
        JSONObject u=tl.getJSONObject("data").getJSONObject("user").getJSONObject("result");
        JSONObject item=new JSONObject().put("user_results",new JSONObject().put("result",user(false)));
        JSONObject entry=new JSONObject().put("content",new JSONObject().put("itemContent",item));
        JSONObject cursor=new JSONObject().put("content",new JSONObject().put("cursorType","Bottom").put("value","next"));
        u.put("timeline",new JSONObject().put("timeline",new JSONObject().put("instructions",new JSONArray().put(new JSONObject().put("type","TimelineAddEntries").put("entries",new JSONArray().put(entry).put(cursor))))));
        XTimeline.Page page=XTimeline.parse(tl,XTimeline.Mode.FOLLOWED_USERS);
        check(page.rows.size()==1&&page.rows.get(0).handle.equals("demo")&&page.cursor.equals("next"),"account rows and cursor");
        System.out.println("PASS X interaction requests, account identity/guest isolation, API error and readback, no duplicate retry, profile lists");
    }
}
