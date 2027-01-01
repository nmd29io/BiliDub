package io.nmd29.wvttsbridge.catalog;

import okhttp3.*;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Read-only X web operations. Request shape and timeline paths adapted from QuaX (MIT). */
final class XTimeline {
    enum Mode { FOR_YOU, FOLLOWING, VIDEO_SEARCH, PEOPLE_SEARCH, PROFILE, LIKES, BOOKMARKS, FOLLOWED_USERS, FOLLOWERS, RELATED }
    static boolean peopleList(Mode mode){return mode==Mode.FOLLOWED_USERS||mode==Mode.FOLLOWERS;}
    static boolean accounts(Mode mode){return mode==Mode.PEOPLE_SEARCH||peopleList(mode);}
    private static final String PROFILE_ID="AMIBMjtxEEATh4z8V9GtRg",PROFILE_VIDEO_ID="_p8I37DFdQ7nwUfwmjpu2Q";
    private static final String SEARCH_ID="sWZ1gDRWJeyq091NSuyu8A",HOME_ID="gAjp1FPX2H4BOg7InW6LUA";
    // Following uses the POST shape from tweetkit-x; operation id is versioned upstream.
    private static final String FOLLOWING_ID="iCyHMXVutL66dZyvMtyChA";
    private static final String TIMELINE_FEATURES="{\"articles_preview_enabled\":true,\"c9s_tweet_anatomy_moderator_badge_enabled\":true,\"communities_web_enable_tweet_community_results_fetch\":true,\"content_disclosure_ai_generated_indicator_enabled\":true,\"content_disclosure_indicator_enabled\":true,\"creator_subscriptions_tweet_preview_api_enabled\":true,\"freedom_of_speech_not_reach_fetch_enabled\":true,\"graphql_is_translatable_rweb_tweet_is_translatable_enabled\":true,\"longform_notetweets_consumption_enabled\":true,\"longform_notetweets_inline_media_enabled\":false,\"longform_notetweets_rich_text_read_enabled\":true,\"post_ctas_fetch_enabled\":true,\"premium_content_api_read_enabled\":false,\"profile_label_improvements_pcf_label_in_post_enabled\":true,\"responsive_web_edit_tweet_api_enabled\":true,\"responsive_web_enhance_cards_enabled\":false,\"responsive_web_graphql_timeline_navigation_enabled\":true,\"responsive_web_grok_analysis_button_from_backend\":true,\"responsive_web_grok_analyze_button_fetch_trends_enabled\":false,\"responsive_web_grok_analyze_post_followups_enabled\":true,\"responsive_web_grok_annotations_enabled\":true,\"responsive_web_grok_community_note_auto_translation_is_enabled\":true,\"responsive_web_grok_image_annotation_enabled\":true,\"responsive_web_grok_imagine_annotation_enabled\":true,\"responsive_web_grok_share_attachment_enabled\":true,\"responsive_web_grok_show_grok_translated_post\":true,\"responsive_web_jetfuel_frame\":true,\"responsive_web_jetfuel_supplementary_frame_enabled\":false,\"responsive_web_made_on_x_label_enabled\":false,\"responsive_web_nested_quote_preview_enabled\":true,\"responsive_web_profile_redirect_enabled\":true,\"responsive_web_twitter_article_tweet_consumption_enabled\":true,\"rweb_cashtags_composer_attachment_enabled\":true,\"rweb_cashtags_enabled\":true,\"rweb_conversational_replies_downvote_enabled\":false,\"rweb_tipjar_consumption_enabled\":false,\"rweb_sports_post_context_enabled\":false,\"rweb_video_screen_enabled\":false,\"standardized_nudges_misinfo\":true,\"tweet_with_visibility_results_prefer_gql_limited_actions_policy_enabled\":true,\"verified_phone_label_enabled\":false,\"view_counts_everywhere_api_enabled\":true,\"x_elections_post_context_enabled\":true}";
    private static final String PROFILE_FEATURES="{\"creator_subscriptions_tweet_preview_api_enabled\":true,\"hidden_profile_subscriptions_enabled\":true,\"highlights_tweets_tab_ui_enabled\":true,\"profile_label_improvements_pcf_label_in_post_enabled\":true,\"responsive_web_graphql_timeline_navigation_enabled\":true,\"responsive_web_profile_redirect_enabled\":true,\"responsive_web_twitter_article_notes_tab_enabled\":true,\"rweb_tipjar_consumption_enabled\":false,\"subscriptions_feature_can_gift_premium\":false,\"subscriptions_verification_info_is_identity_verified_enabled\":true,\"subscriptions_verification_info_verified_since_enabled\":true,\"verified_phone_label_enabled\":false}";
    static Request profile(String handle)throws Exception{
        if(!handle.matches("[A-Za-z0-9_]{1,15}"))throw new IOException("X · tên tài khoản không hợp lệ");
        return build(PROFILE_ID,"UserByScreenName",new JSONObject().put("screen_name",handle).put("withGrokTranslatedBio",true),PROFILE_FEATURES,new JSONObject().put("withPayments",false).put("withAuxiliaryUserLabels",true),false);
    }
    static Request timeline(Mode mode,String query,String userId,String cursor)throws Exception{
        if(query.length()>300||cursor.length()>2048)throw new IOException("X · truy vấn không hợp lệ");
        JSONObject v=new JSONObject().put("count",20);if(!cursor.isEmpty())v.put("cursor",cursor);
        JSONObject toggles=new JSONObject().put("withPayments",false);
        switch(mode){
            case PROFILE:
                if(!userId.matches("[1-9][0-9]{0,19}"))throw new IOException("X · tài khoản không hợp lệ");
                v.put("userId",userId).put("includePromotedContent",false).put("withClientEventToken",false).put("withBirdwatchNotes",false).put("withVoice",true);
                return build(PROFILE_VIDEO_ID,"UserVideoTimeline",v,TIMELINE_FEATURES,toggles.put("withArticlePlainText",false),false);
            case FOLLOWED_USERS:case FOLLOWERS:
                if(!userId.matches("[1-9][0-9]{0,19}"))throw new IOException("X · tài khoản không hợp lệ");
                v.put("userId",userId).put("includePromotedContent",false);
                return build(mode==Mode.FOLLOWED_USERS?"C1qZ6bs-L3oc_TKSZyxkXQ":"kuFUYP9eV1FPoEy4N-pi7w",mode==Mode.FOLLOWED_USERS?"Following":"Followers",v,TIMELINE_FEATURES,null,false);
            case VIDEO_SEARCH:case PEOPLE_SEARCH:
                if(query.trim().isEmpty())throw new IOException("X · nhập từ khóa");
                v.put("rawQuery",query).put("querySource","typed_query").put("product",mode==Mode.PEOPLE_SEARCH?"People":"Media")
                    .put("withGrokTranslatedBio",mode==Mode.PEOPLE_SEARCH).put("withQuickPromoteEligibilityTweetFields",false);
                return build(SEARCH_ID,"SearchTimeline",v,TIMELINE_FEATURES,null,false);
            case LIKES:case BOOKMARKS:
                // Read-only session requests observed by tweetxvault in March 2026.
                v.put("includePromotedContent",false).put("withBirdwatchNotes",false).put("withClientEventToken",false).put("withVoice",true).put("withV2Timeline",true);
                if(mode==Mode.LIKES){
                    if(!userId.matches("[1-9][0-9]{0,19}"))throw new IOException("X · tài khoản không hợp lệ");
                    v.put("userId",userId);
                }
                toggles.put("withAuxiliaryUserLabels",true).put("withArticleRichContentState",true).put("withArticlePlainText",true).put("withArticleSummaryText",true).put("withArticleVoiceOver",false).put("withGrokAnalyze",false).put("withDisallowedReplyControls",false);
                JSONObject features=new JSONObject(TIMELINE_FEATURES).put("tweet_awards_web_tipping_enabled",false).put("graphql_timeline_v2_bookmark_timeline",true);
                return build(mode==Mode.LIKES?"a2vYKkx2AtoCmEIRO8Gfbw":"Fy0QMy4q_aZCpkO0PnyLYw",mode==Mode.LIKES?"Likes":"Bookmarks",v,features.toString(),toggles,false);
            case FOLLOWING:case FOR_YOU:
                v.put("includePromotedContent",false).put("withCommunity",true);
                if(mode==Mode.FOLLOWING){v.put("latestControlAvailable",true);return build(FOLLOWING_ID,"HomeLatestTimeline",v,TIMELINE_FEATURES,null,true);}
                if(cursor.isEmpty())v.put("requestContext","launch");
                return build(HOME_ID,"HomeTimeline",v,TIMELINE_FEATURES,toggles,false);
            default:throw new IOException("X · yêu cầu không hợp lệ");
        }
    }
    // ImmersiveMedia: X viewer query observed by x-related-video-feed and reels-for-x (MIT).
    static final String RELATED_FALLBACK="knKMRvWHvFkNPnuaEfjEvw";
    static Request related(String operation,String id,String author,String cursor)throws Exception{
        if(!operation.matches("[A-Za-z0-9_-]{15,64}")||!id.matches("[1-9][0-9]{0,19}")||
            !author.matches("[A-Za-z0-9_]{0,15}")||cursor.length()>2048)throw new IOException("X · ID video liên quan không hợp lệ");
        JSONObject v=new JSONObject().put("pinned_tweet_id",id).put("page_name",author).put("includePromotedContent",false);
        if(!cursor.isEmpty())v.put("cursor",cursor);
        return build(operation,"ImmersiveMedia",v,TIMELINE_FEATURES,null,false);
    }
    // Only inspect known first-party viewer chunks, never execute script or attach cookies.
    private static final java.util.regex.Pattern RELATED_OPERATION=java.util.regex.Pattern.compile(
        "queryId\\s*:\\s*[\"']([A-Za-z0-9_-]{15,64})[\"']\\s*,\\s*operationName\\s*:\\s*[\"']ImmersiveMedia[\"']");
    static String relatedOperation(String js){
        java.util.regex.Matcher m=RELATED_OPERATION.matcher(js);return m.find()?m.group(1):"";
    }
    static String relatedChunk(String html){
        java.util.regex.Matcher direct=java.util.regex.Pattern.compile("https://abs\\.twimg\\.com/responsive-web/client-web/bundle\\.ImmersiveMediaViewer\\.[A-Za-z0-9_-]+\\.js").matcher(html);
        if(direct.find())return direct.group();
        java.util.regex.Matcher named=java.util.regex.Pattern.compile("(\\d+)\\s*:\\s*[\"']bundle\\.ImmersiveMediaViewer[\"']").matcher(html);
        if(!named.find())return "";
        java.util.regex.Matcher hash=java.util.regex.Pattern.compile("[{,]\\s*"+named.group(1)+"\\s*:\\s*[\"']([0-9a-f]{16})[\"']").matcher(html);
        return hash.find()?"https://abs.twimg.com/responsive-web/client-web/bundle.ImmersiveMediaViewer."+hash.group(1)+"a.js":"";
    }
    // TweetDetail request shape and operation ID from QuaX recorded conversation fixture.
    static Request comments(String id,String cursor)throws Exception{
        if(!id.matches("[1-9][0-9]{0,19}")||cursor.length()>2048)throw new IOException("X · ID hoặc cursor không hợp lệ");
        JSONObject v=new JSONObject().put("focalTweetId",id).put("with_rux_injections",false).put("rankingMode","Relevance")
            .put("includePromotedContent",false).put("withCommunity",true).put("withQuickPromoteEligibilityTweetFields",true).put("withBirdwatchNotes",true).put("withVoice",true);
        if(!cursor.isEmpty())v.put("cursor",cursor).put("referrer","tweet");
        JSONObject toggles=new JSONObject().put("withPayments",false).put("withDmBlocks",false).put("withArticleRichContentState",true)
            .put("withArticlePlainText",false).put("withArticleSummaryText",true).put("withArticleVoiceOver",true).put("withGrokAnalyze",false).put("withDisallowedReplyControls",false);
        return build("lAupyVZsL-_LtGuRfwzAaQ","TweetDetail",v,TIMELINE_FEATURES,toggles,false);
    }
    static Page parseComments(JSONObject response,String id)throws Exception{
        errors(response);
        JSONObject timeline=at(response,"data","threaded_conversation_with_injections_v2");
        JSONArray instructions=timeline==null?null:timeline.optJSONArray("instructions");
        if(instructions==null)throw new IOException("X · không nhận được bình luận");
        LinkedHashMap<String,Row> rows=new LinkedHashMap<>();String cursor="";
        for(int i=0;i<Math.min(128,instructions.length());i++){
            JSONObject ins=instructions.optJSONObject(i);if(ins==null)continue;
            JSONArray entries=ins.optJSONArray("entries");
            if("TimelineReplaceEntry".equals(ins.optString("type")))entries=new JSONArray().put(ins.optJSONObject("entry"));
            if(entries==null&&"TimelineAddToModule".equals(ins.optString("type")))entries=ins.optJSONArray("moduleItems");
            if(entries==null)continue;
            for(int j=0;j<Math.min(256,entries.length());j++){
                JSONObject e=entries.optJSONObject(j);if(e==null||e.optString("entryId").startsWith("promoted"))continue;
                JSONObject c=e.optJSONObject("content");if(c==null)c=e.optJSONObject("item");if(c==null)continue;
                if("Bottom".equals(c.optString("cursorType"))){String next=c.optString("value");if(next.length()<=2048)cursor=next;continue;}
                comment(c.optJSONObject("itemContent"),id,rows);
                JSONArray items=c.optJSONArray("items");
                if(items!=null)for(int k=0;k<Math.min(128,items.length());k++)comment(at(items.optJSONObject(k),"item","itemContent"),id,rows);
            }
        }
        return new Page(new ArrayList<>(rows.values()),cursor);
    }
    private static void comment(JSONObject item,String id,Map<String,Row> out){
        if(item==null||out.size()>=100||item.has("promotedMetadata")||item.has("promoted_metadata"))return;
        try{
            JSONObject tweet=XGraphql.publicTweet(at(item,"tweet_results","result"));
            JSONObject legacy=tweet.getJSONObject("legacy");
            String reply=tweet.optString("rest_id");
            if(!reply.matches("[1-9][0-9]{0,19}")||!reply.equals(legacy.optString("id_str"))||!id.equals(legacy.optString("in_reply_to_status_id_str")))return;
            JSONObject user=at(tweet,"core","user_results","result");
            JSONObject author=at(user,"core");if(author==null)author=at(user,"legacy");if(author==null)return;
            String text=XMetadata.bounded(legacy.optString("full_text"),4000);if(text.isEmpty())return;
            String label=XMetadata.bounded(author.optString("name"),100)+" · @"+XMetadata.bounded(author.optString("screen_name"),15)+"\n"+text;
            Row row=new Row(label,"https://x.com/i/status/"+reply,"","");row.commentId=reply;row.commentLikes=legacy.optLong("favorite_count",-1);row.commentReplies=legacy.optLong("reply_count",-1);out.putIfAbsent(reply,row);
        }catch(Exception ignored){}
    }
    private static Request build(String id,String operation,JSONObject vars,String features,JSONObject toggles,boolean post)throws Exception{
        HttpUrl.Builder u=HttpUrl.parse("https://x.com/i/api/graphql/"+id+"/"+operation).newBuilder();
        if(post){
            JSONObject body=new JSONObject().put("queryId",id).put("variables",vars).put("features",new JSONObject(features));
            if(toggles!=null)body.put("fieldToggles",toggles);
            return XGraphql.request(u.build()).post(RequestBody.create(MediaType.parse("application/json"),body.toString())).build();
        }
        u.addQueryParameter("variables",vars.toString()).addQueryParameter("features",features);
        if(toggles!=null)u.addQueryParameter("fieldToggles",toggles.toString());
        return XGraphql.request(u.build()).build();
    }
    static JSONObject at(JSONObject o,String... path){for(String k:path){if(o==null)return null;o=o.optJSONObject(k);}return o;}
    static void errors(JSONObject response)throws IOException{
        JSONArray errors=response.optJSONArray("errors");
        if(errors!=null&&errors.length()>0)throw new IOException("X · GraphQL từ chối yêu cầu hoặc API đã đổi");
    }
    static String userId(JSONObject response)throws Exception{
        errors(response);JSONObject u=at(response,"data","user","result");
        if(u==null||!"User".equals(u.optString("__typename")))throw new IOException("X · không tìm thấy tài khoản");
        String id=u.optString("rest_id");if(!id.matches("[1-9][0-9]{0,19}"))throw new IOException("X · ID tài khoản không hợp lệ");
        return id;
    }
    static final class Row implements VideoListItem{
        String commentId="";long commentLikes=-1,commentReplies=-1;
        final String label,url,handle,cover,authorKey,authorName,authorAvatar;final long views;
        Row(String label,String url,String handle,String cover){this(label,url,handle,cover,"","","");}
        Row(String label,String url,String handle,String cover,String authorKey,String authorName,String authorAvatar){this(label,url,handle,cover,authorKey,authorName,authorAvatar,-1);}
        Row(String label,String url,String handle,String cover,String authorKey,String authorName,String authorAvatar,long views){this.views=Math.max(-1,views);this.label=label;this.url=url;this.handle=handle;this.cover=cover;this.authorKey=authorKey.matches("[A-Za-z0-9_]{1,15}")?authorKey.toLowerCase(Locale.ROOT):"";this.authorName=XMetadata.bounded(authorName,100);this.authorAvatar=XMetadata.cover(authorAvatar);}
        static Row video(XMetadata.Entry e){return new Row(e.label(),e.url,"",e.cover,e.authorHandle,e.author,e.avatar,e.views);}
        static Row account(String name,String handle){return new Row(XMetadata.bounded(name,100)+"\n@"+handle,"",handle,"");}
        public String key(){return url.isEmpty()?"@"+handle.toLowerCase(Locale.ROOT):url;}
        public String title(){int n=label.indexOf('\n');return n<0?label:label.substring(0,n);}
        public boolean video(){return handle.isEmpty()&&XMetadata.videoUrl(url);}
        public long viewCount(){return video()?views:-1;}
        public long publishedAt(){return video()?XMetadata.publishedUrl(url):0;}
        public String detail(){
            int n=label.indexOf('\n');String value=n<0?"":label.substring(n+1);
            if(!video())return value; // preserve accounts and comments verbatim
            return BiliFeed.metadata(originalAuthor(),views,XMetadata.publishedUrl(url),durationLabel());
        }
        public String originalAuthor(){
            if(!video())return "";
            if(!authorName.isEmpty())return authorName;
            int n=label.indexOf('\n');String value=n<0?"":label.substring(n+1),duration=durationLabel();
            return !duration.isEmpty()&&value.endsWith(" · "+duration)?value.substring(0,value.length()-duration.length()-3):value;
        }
        // Existing v1 snapshots preserve the Entry.label() suffix, so old cached
        // videos gain the badge without a cache migration or network request.
        public String durationLabel(){
            if(!video())return "";
            int separator=label.lastIndexOf(" · ");
            if(separator<=label.lastIndexOf('\n')||separator<0)return "";
            String value=label.substring(separator+3);
            return value.matches("(?:[0-9]{1,2}:)?[0-9]{1,2}:[0-5][0-9]")?value:"";
        }
        public String url(){return url;}
        public String cover(){return cover;}
        public String authorKey(){return authorKey;}public String authorName(){return authorName;}public String authorAvatar(){return authorAvatar;}
        public String handle(){return handle;}
        public String titleId(){return key();}
        public String originalTitle(){return url.isEmpty()?"":title();}
        public boolean multilingual(){return true;}
    }
    static final class Page{
        final List<Row> rows;final String cursor;
        Page(List<Row> rows,String cursor){this.rows=rows;this.cursor=cursor;}
    }
    static Page parse(JSONObject response,Mode mode)throws Exception{
        errors(response);
        JSONObject data=response.optJSONObject("data"),timeline=null;
        switch(mode){
            case RELATED:
                JSONObject root=at(data,"immersive_media");if(root==null)root=at(data,"immersiveMedia");
                if(root==null)root=at(data,"immersive_timeline");if(root==null)root=at(data,"immersiveTimeline");
                timeline=root==null?null:root.optJSONObject("timeline");if(timeline==null)timeline=root;
                if(timeline!=null&&timeline.optJSONArray("edges")!=null)return relatedEdges(timeline);
                break;
            case BOOKMARKS:
                timeline=at(data,"bookmark_timeline_v2","timeline");
                if(timeline==null)timeline=at(data,"bookmark_timeline","timeline");
                if(timeline==null)timeline=at(data,"bookmark_timeline_v2");
                break;
            case FOLLOWED_USERS:case FOLLOWERS:case LIKES:case PROFILE:
                JSONObject user=at(data,"user","result");
                if(user!=null){
                    timeline=at(user,"timeline","timeline");
                    if(timeline==null)timeline=at(user,"timeline_v2","timeline");
                    if(timeline==null)timeline=at(user,"video_timeline","timeline");
                    if(timeline==null&&mode==Mode.LIKES)timeline=at(user,"likes_timeline","timeline");
                    if(timeline==null)timeline=at(user,"timeline");
                }
                break;
            case VIDEO_SEARCH:case PEOPLE_SEARCH:timeline=at(data,"search_by_raw_query","search_timeline","timeline");break;
            case FOR_YOU:case FOLLOWING:
                timeline=at(data,"home","home_timeline_urt");
                if(timeline==null)timeline=at(data,"home","home_timeline");
                break;
        }
        JSONArray instructions=timeline==null?null:timeline.optJSONArray("instructions");
        if(instructions==null)throw new IOException("X · không nhận được timeline (endpoint hoặc quyền truy cập thay đổi)");
        Parser parser=new Parser(accounts(mode));
        for(int i=0;i<Math.min(128,instructions.length());i++){
            JSONObject ins=instructions.optJSONObject(i);if(ins==null)continue;
            String kind=ins.optString("type");
            if("TimelineTerminateTimeline".equals(kind)&&"Bottom".equals(ins.optString("direction")))parser.end=true;
            if("TimelineAddEntries".equals(kind))parser.entries(ins.optJSONArray("entries"));
            else if("TimelineAddToModule".equals(kind))parser.entries(ins.optJSONArray("moduleItems"));
            else if("TimelineReplaceEntry".equals(kind)||"TimelinePinEntry".equals(kind))parser.entry(ins.optJSONObject("entry"));
        }
        return new Page(new ArrayList<>(parser.rows.values()),parser.end?"":parser.cursor);
    }
    private static Page relatedEdges(JSONObject timeline)throws Exception{
        Parser parser=new Parser(false);JSONArray edges=timeline.optJSONArray("edges");
        for(int i=0;i<Math.min(edges.length(),256);i++){
            JSONObject edge=edges.optJSONObject(i),node=edge==null?null:edge.optJSONObject("node");
            if(node==null||edge.has("promotedMetadata")||edge.has("promoted_metadata")||node.has("promotedMetadata")||node.has("promoted_metadata"))continue;
            JSONObject tweet=at(node,"tweet_results","result");if(tweet==null)tweet=at(node,"tweetResult","result");if(tweet==null)tweet=node.optJSONObject("tweet");if(tweet==null)tweet=node;
            if(tweet.has("promotedMetadata")||tweet.has("promoted_metadata"))continue;
            for(XMetadata.Entry video:XGraphql.preview(tweet))parser.add(Row.video(video));
        }
        JSONObject info=timeline.optJSONObject("pageInfo");String cursor=info!=null&&info.optBoolean("hasNextPage",true)?info.optString("endCursor"):"";
        return new Page(new ArrayList<>(parser.rows.values()),cursor.length()>2048||"null".equals(cursor)?"":cursor);
    }
    private static final class Parser{
        final boolean people;final LinkedHashMap<String,Row> rows=new LinkedHashMap<>();String cursor="";boolean end;
        Parser(boolean people){this.people=people;}
        void entries(JSONArray a){if(a!=null)for(int i=0;i<Math.min(a.length(),256);i++)entry(a.optJSONObject(i));}
        void entry(JSONObject e){entry(e,0);}
        void entry(JSONObject e,int depth){
            if(e==null||rows.size()>=100||depth>1)return;
            JSONObject content=e.optJSONObject("content");if(content==null)content=e.optJSONObject("item");if(content==null)content=e;
            if(content.has("promotedMetadata")||content.has("promoted_metadata")||e.optString("entryId").startsWith("promoted"))return;
            if("Bottom".equals(content.optString("cursorType"))){String value=content.optString("value");if(value.length()<=2048&&!value.equals("null"))cursor=value;return;}
            if(depth==0)items(content.optJSONArray("items"));
            JSONObject item=content.optJSONObject("itemContent");if(item==null)item=content.optJSONObject("item");if(item==null)item=content;JSONObject inner=item.optJSONObject("content");if(inner!=null)item=inner;
            if(item.has("promotedMetadata")||item.has("promoted_metadata")||e.optString("entryId").startsWith("promoted"))return;
            if(people){
                JSONObject u=at(item,"user_results","result");if(u==null)u=at(item,"userResult","result");if(u==null||!"User".equals(u.optString("__typename")))return;
                JSONObject user=at(u,"core");if(user==null)user=at(u,"legacy");if(user==null)return;
                String h=user.optString("screen_name");if(h.matches("[A-Za-z0-9_]{1,15}"))add(Row.account(user.optString("name",h),h));
            }else{
                if("Bottom".equals(item.optString("cursorType"))){String value=item.optString("value");if(value.length()<=2048&&!value.equals("null"))cursor=value;return;}
                JSONObject tweet=at(item,"tweet_results","result");if(tweet==null)tweet=at(item,"tweetResult","result");if(tweet==null)return;
                for(XMetadata.Entry video:XGraphql.preview(tweet))add(Row.video(video));
            }
        }
        void items(JSONArray a){if(a!=null)for(int i=0;i<Math.min(a.length(),128);i++){
            JSONObject e=a.optJSONObject(i);if(e==null)continue;
            JSONObject item=e.optJSONObject("item");if(item==null)item=e;
            // module items are a single level, do not traverse arbitrary nested JSON.
            JSONObject c=item.optJSONObject("itemContent");if(c==null)c=item.optJSONObject("content");
            if(c!=null)try{entry(new JSONObject().put("content",c),1);}catch(Exception ignored){}
        }}
        void add(Row r){if(rows.size()<100)rows.putIfAbsent(r.key(),r);}
    }
}
