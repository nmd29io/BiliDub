package io.nmd29.wvttsbridge.catalog;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** X public web metadata, protocol reference: yt-dlp 2026.12.12 Twitter extractor (Unlicense).
 * No external resolver; request auth is attached separately by XSource. Restricted content remains unsupported.
 */
final class XGraphql {
    // Public web-client identifier, not a user/developer credential.
    private static final String WEB_BEARER="AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA";
    private static final String TWEET="2ICDjqPd81tulZcYrtpTuQ/TweetResultByRestId";
    static final String USER_AGENT="Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    static Request.Builder request(HttpUrl url){
        return new Request.Builder().url(url).header("User-Agent",USER_AGENT).header("Accept","application/json").header("Authorization","Bearer "+WEB_BEARER);
    }
    static Request activate(){
        return request(HttpUrl.parse("https://api.x.com/1.1/guest/activate.json")).post(RequestBody.create(null,new byte[0])).build();
    }
    static Request tweet(String id,String guest)throws Exception{
        JSONObject variables=new JSONObject().put("tweetId",id).put("withCommunity",false).put("includePromotedContent",false).put("withVoice",false);
        JSONObject features=new JSONObject()
        .put("creator_subscriptions_tweet_preview_api_enabled",true)
        .put("tweetypie_unmention_optimization_enabled",true)
        .put("responsive_web_edit_tweet_api_enabled",true)
        .put("graphql_is_translatable_rweb_tweet_is_translatable_enabled",true)
        .put("view_counts_everywhere_api_enabled",true)
        .put("longform_notetweets_consumption_enabled",true)
        .put("responsive_web_twitter_article_tweet_consumption_enabled",false)
        .put("tweet_awards_web_tipping_enabled",false)
        .put("freedom_of_speech_not_reach_fetch_enabled",true)
        .put("standardized_nudges_misinfo",true)
        .put("tweet_with_visibility_results_prefer_gql_limited_actions_policy_enabled",true)
        .put("longform_notetweets_rich_text_read_enabled",true)
        .put("longform_notetweets_inline_media_enabled",true)
        .put("responsive_web_graphql_exclude_directive_enabled",true)
        .put("verified_phone_label_enabled",false)
        .put("responsive_web_media_download_video_enabled",false)
        .put("responsive_web_graphql_skip_user_profile_image_extensions_enabled",false)
        .put("responsive_web_graphql_timeline_navigation_enabled",true)
        .put("responsive_web_enhance_cards_enabled",false);
        HttpUrl url=HttpUrl.parse("https://x.com/i/api/graphql/"+TWEET).newBuilder()
            .addQueryParameter("variables",variables.toString()).addQueryParameter("features",features.toString())
            .addQueryParameter("fieldToggles",new JSONObject().put("withArticleRichContentState",false).toString()).build();
        return request(url).header("x-guest-token",guest).build();
    }
    private static JSONObject at(JSONObject root,String... path){
        for(String key:path){if(root==null)return null;root=root.optJSONObject(key);}return root;
    }
    static JSONObject publicTweet(JSONObject tweet)throws IOException{
        if(tweet==null)throw new IOException("X · bài không khả dụng");
        // Visibility wrappers may include actual restriction information. Fail closed.
        if("TweetWithVisibilityResults".equals(tweet.optString("__typename"))){
            if(tweet.has("limitedActionResults")||tweet.has("tweetInterstitial")||tweet.has("tweetTombstone"))throw new IOException("X · bài bị giới hạn");
            tweet=tweet.optJSONObject("tweet");
        }
        if(tweet==null||!"Tweet".equals(tweet.optString("__typename")))throw new IOException("X · bài không công khai hoặc không khả dụng");
        JSONObject user=at(tweet,"core","user_results","result");
        if(user==null||!"User".equals(user.optString("__typename")))throw new IOException("X · không xác minh được tác giả");
        JSONObject privacy=user.optJSONObject("privacy"),legacy=user.optJSONObject("legacy");
        if((privacy!=null&&privacy.optBoolean("protected"))||(legacy!=null&&legacy.optBoolean("protected")))throw new IOException("X · bài không công khai");
        if(tweet.has("tombstone")||tweet.optJSONObject("legacy")==null)throw new IOException("X · bài không khả dụng");
        return tweet;
    }
    interface VmapReader{String read(String url)throws Exception;}
    static JSONObject parse(JSONObject response,String id,int part)throws Exception{return parse(response,id,part,null);}
    static JSONObject parse(JSONObject response,String id,int part,VmapReader reader)throws Exception{return parse(response,id,part,reader,false);}
    static JSONObject parse(JSONObject response,String id,int part,VmapReader reader,boolean low)throws Exception{
        JSONArray errors=response.optJSONArray("errors");
        if(errors!=null)for(int i=0;i<errors.length();i++){
            JSONObject error=errors.optJSONObject(i);
            if(error==null||!"Dependency: Unspecified".equalsIgnoreCase(error.optString("message")))throw new IOException("X · GraphQL báo lỗi hoặc bài không khả dụng");
        }
        JSONObject tweet=publicTweet(at(response,"data","tweetResult","result"));
        JSONObject legacy=tweet.getJSONObject("legacy");
        if(!id.equals(tweet.optString("rest_id"))||!id.equals(legacy.optString("id_str")))throw new IOException("X · ID không khớp");
        List<JSONObject> videos=new ArrayList<>();
        collect(tweet,videos);
        // Quoted/reposted native media: validate the nested author and visibility before use.
        if(videos.isEmpty()){
            JSONObject nested=at(tweet,"quoted_status_result","result");
            if(nested==null)nested=at(legacy,"retweeted_status_result","result");
            if(nested!=null)collect(publicTweet(nested),videos);
        }
        if(videos.isEmpty()&&reader!=null&&part==1){
            JSONObject card=at(tweet,"card","legacy");
            JSONObject media=cardMedia(card,reader);
            if(media!=null)videos.add(media);
        }
        if(part<1||part>videos.size())throw new IOException("X · không có video công khai");
        JSONObject selected=videos.get(part-1),info=selected.getJSONObject("video_info");
        String best=XMetadata.selectMp4(info.optJSONArray("variants"),low);
        JSONObject user=at(tweet,"core","user_results","result");
        JSONObject author=at(user,"core");if(author==null)author=at(user,"legacy");
        JSONObject size=selected.optJSONObject("original_info");
        JSONObject resolved=XMetadata.result(id,part,info.optLong("duration_millis")/1000.0,legacy.optString("full_text"),author==null?"X":author.optString("name","X"),best,size==null?0:size.optInt("width"),size==null?0:size.optInt("height"));
        JSONObject metadata=resolved.getJSONObject("metadata").put("cover",XMetadata.cover(selected.optString("media_url_https")));
        JSONObject av=user.optJSONObject("avatar"),oldUser=user.optJSONObject("legacy");
        metadata.put("xAvatar",XMetadata.cover(av==null?(oldUser==null?"":oldUser.optString("profile_image_url_https")):av.optString("image_url")));
        String handle=author==null?"":author.optString("screen_name");
        if(handle.matches("[A-Za-z0-9_]{1,15}"))metadata.put("xHandle",handle);
        JSONObject note=at(tweet,"note_tweet","note_tweet_results","result");
        String text=note==null?legacy.optString("full_text"):note.optString("text",legacy.optString("full_text"));
        metadata.put("xText",text.substring(0,Math.min(4000,text.length())));
        JSONObject views=tweet.optJSONObject("views");
        if(views!=null)metadata.put("views",Math.max(-1,views.optLong("count",-1)));
        try{java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("EEE MMM dd HH:mm:ss Z yyyy",Locale.US);date.setLenient(false);metadata.put("published",date.parse(legacy.optString("created_at")).getTime()/1000);}catch(Exception ignored){}
        if(metadata.optLong("published",0)<=0)metadata.put("published",XMetadata.published(id));
        metadata.put("xLikes",legacy.optLong("favorite_count",-1)).put("xReplies",legacy.optLong("reply_count",-1)).put("xReposts",legacy.optLong("retweet_count",-1));
        return resolved;
    }
    /** Timeline preview contains only public native X video posts; no stream URL is retained. */
    static List<XMetadata.Entry> preview(JSONObject candidate){
        List<XMetadata.Entry> out=new ArrayList<>();
        try{
            JSONObject tweet=publicTweet(candidate),legacy=tweet.getJSONObject("legacy");
            String id=tweet.optString("rest_id");if(!id.matches("[1-9][0-9]{0,19}")||!id.equals(legacy.optString("id_str")))return out;
            JSONObject author=at(tweet,"core","user_results","result","core");if(author==null)author=at(tweet,"core","user_results","result","legacy");
            String name=author==null?"X":author.optString("name","X");
            JSONObject user=at(tweet,"core","user_results","result"),avatar=at(user,"avatar"),oldUser=at(user,"legacy"),views=at(tweet,"views");
            JSONObject preview=new JSONObject().put("title",XMetadata.bounded(legacy.optString("full_text","Video X"),250))
                .put("author",XMetadata.bounded(name,100)).put("xHandle",author==null?"":author.optString("screen_name"))
                .put("xAvatar",XMetadata.cover(avatar==null?(oldUser==null?"":oldUser.optString("profile_image_url_https")):avatar.optString("image_url")))
                .put("views",views==null?-1:Math.max(-1,views.optLong("count",-1)));
            List<JSONObject> videos=new ArrayList<>();collect(tweet,videos);
            if(videos.isEmpty()){
                JSONObject nested=at(tweet,"quoted_status_result","result");if(nested==null)nested=at(legacy,"retweeted_status_result","result");
                if(nested!=null)collect(publicTweet(nested),videos);
            }
            for(int i=0;i<videos.size();i++)try{
                JSONObject v=videos.get(i),info=v.getJSONObject("video_info");
                JSONArray variants=info.optJSONArray("variants");boolean valid=false;
                if(variants!=null)for(int j=0;j<Math.min(64,variants.length());j++){
                    JSONObject item=variants.optJSONObject(j);
                    if(item!=null&&"video/mp4".equals(item.optString("content_type")))try{XMetadata.mp4(item.getString("url"));valid=true;break;}catch(Exception ignored){}
                }
                double duration=info.optLong("duration_millis")/1000d;
                if(valid&&duration>0&&duration<=86400)out.add(new XMetadata.Entry(id,i+1,preview.put("duration",duration).put("cover",XMetadata.cover(v.optString("media_url_https")))));
            }catch(Exception ignored){}
            if(out.isEmpty()&&videos.isEmpty()){
                JSONObject card=at(tweet,"card","legacy");
                if(card!=null){
                    String cardName=card.optString("name");
                    if(cardName.matches("(?:[^:]+:)?(?:amplify|promo_video_website|promo_video_convo|appplayer|poll[234]choice_video)")){
                        String url=XMetadata.cdn(binding(card,cardName.endsWith("amplify")?"amplify_url_vmap":"player_stream_url"));
                        int seconds=number(binding(card,"content_duration_seconds"));
                        if(new java.net.URI(url).getPath().endsWith(".vmap")&&seconds>0&&seconds<=86400)
                            out.add(new XMetadata.Entry(id,1,preview.put("duration",seconds).put("cover",cardCover(card))));
                    }
                }
            }
        }catch(Exception ignored){}
        return out;
    }
    private static void collect(JSONObject tweet,List<JSONObject> videos)throws Exception{
        JSONObject entities=at(tweet,"legacy","extended_entities");
        JSONArray media=entities==null?null:entities.optJSONArray("media");
        if(media!=null)for(int i=0;i<Math.min(media.length(),16);i++)add(media.optJSONObject(i),videos);
        if(!videos.isEmpty())return;
        JSONObject card=at(tweet,"card","legacy");
        if(card==null||!card.optString("name").endsWith("unified_card"))return;
        JSONArray bindings=card.optJSONArray("binding_values");
        if(bindings==null)return;
        for(int i=0;i<Math.min(bindings.length(),64);i++){
            JSONObject b=bindings.optJSONObject(i);
            if(b==null||!"unified_card".equals(b.optString("key")))continue;
            JSONObject value=b.optJSONObject("value");if(value==null)continue;
            String json=value.optString("string_value");if(json.isEmpty()||json.length()>1024*1024)continue;
            JSONObject items=new JSONObject(json).optJSONObject("media_entities");
            if(items!=null){
                // JSONObject key order is unspecified: sort by media ID for stable part identity.
                List<String> keys=new ArrayList<>();Iterator<String> it=items.keys();while(it.hasNext())keys.add(it.next());
                Collections.sort(keys);
                for(String key:keys){if(videos.size()>=4)break;add(items.optJSONObject(key),videos);}
            }
            break;
        }
    }
    private static String cardCover(JSONObject card){
        JSONArray bindings=card.optJSONArray("binding_values");
        if(bindings==null)return "";
        for(String name:new String[]{"player_image","player_image_small","player_image_large","player_image_original"})for(int i=0;i<Math.min(bindings.length(),64);i++){
            JSONObject b=bindings.optJSONObject(i);
            if(b==null||!name.equals(b.optString("key")))continue;
            JSONObject image=at(b,"value","image_value");
            String url=image==null?"":XMetadata.cover(image.optString("url"));
            if(!url.isEmpty())return url;
        }
        return "";
    }
    private static String binding(JSONObject card,String name){
        JSONArray bindings=card.optJSONArray("binding_values");
        if(bindings!=null)for(int i=0;i<Math.min(bindings.length(),64);i++){
            JSONObject entry=bindings.optJSONObject(i);
            if(entry!=null&&name.equals(entry.optString("key"))){
                JSONObject value=entry.optJSONObject("value");return value==null?"":value.optString("string_value");
            }
        }
        return "";
    }
    private static JSONObject cardMedia(JSONObject card,VmapReader reader)throws Exception{
        if(card==null)return null;
        String name=card.optString("name");
        // Only native video-card formats, never cards that lead to another site or live streams.
        if(!name.matches("(?:[^:]+:)?(?:amplify|promo_video_website|promo_video_convo|appplayer|video_direct_message|poll[234]choice_video)"))return null;
        String raw=binding(card,name.endsWith("amplify")?"amplify_url_vmap":"player_stream_url");
        if(raw.isEmpty())return null;
        String url=XMetadata.cdn(raw);
        if(!new java.net.URI(url).getPath().endsWith(".vmap"))return null;
        int seconds=number(binding(card,"content_duration_seconds"));
        if(seconds<=0)return null;
        JSONArray variants=vmap(reader.read(url));
        return new JSONObject().put("type","video").put("media_url_https",cardCover(card)).put("original_info",new JSONObject().put("width",number(binding(card,"player_width"))).put("height",number(binding(card,"player_height"))))
            .put("video_info",new JSONObject().put("duration_millis",seconds*1000L).put("variants",variants));
    }
    private static int number(String value){try{return Integer.parseInt(value);}catch(Exception e){return 0;}}
    static JSONArray vmap(String xml)throws Exception{
        // Parse bounded XML as characters, reject DTD/entity declarations and any external resolution.
        if(xml.length()>2*1024*1024||xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE")||xml.toUpperCase(Locale.ROOT).contains("<!ENTITY"))throw new IOException("X · VMAP không hợp lệ");
        javax.xml.parsers.DocumentBuilderFactory factory=javax.xml.parsers.DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);factory.setExpandEntityReferences(false);
        javax.xml.parsers.DocumentBuilder builder=factory.newDocumentBuilder();
        builder.setEntityResolver((publicId,systemId)->{throw new org.xml.sax.SAXException("External entity rejected");});
        org.w3c.dom.Document doc=builder.parse(new org.xml.sax.InputSource(new java.io.StringReader(xml)));
        org.w3c.dom.NodeList nodes=doc.getElementsByTagNameNS("http://twitter.com/schema/videoVMapV2.xsd","videoVariant");
        JSONArray out=new JSONArray();
        for(int i=0;i<Math.min(nodes.getLength(),64);i++){
            org.w3c.dom.Element node=(org.w3c.dom.Element)nodes.item(i);
            if(!"video/mp4".equals(node.getAttribute("content_type")))continue;
            try{
                String u=XMetadata.mp4(java.net.URLDecoder.decode(node.getAttribute("url").replace("+","%2B"),"UTF-8"));
                java.util.regex.Matcher size=java.util.regex.Pattern.compile("/([0-9]{1,5})x([0-9]{1,5})/").matcher(new java.net.URI(u).getPath());
                long score=size.find()?(long)number(size.group(1))*number(size.group(2)):0;
                out.put(new JSONObject().put("content_type","video/mp4").put("url",u).put("bitrate",score));
            }catch(Exception ignored){}
        }
        return out;
    }
    private static void add(JSONObject media,List<JSONObject> videos){
        if(media!=null&&"video".equals(media.optString("type"))&&media.optJSONObject("video_info")!=null&&videos.size()<4)videos.add(media);
    }
}
