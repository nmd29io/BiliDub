package io.nmd29.wvttsbridge.catalog;

import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Separate schema and quota, same atomic cache/epoch/LRU. Never serialize media stream URL. */
final class WebSnapshot {
    final List<WebVideoMetadata.Item> rows;final int first,top;final long updated;
    WebSnapshot(List<WebVideoMetadata.Item> rows,int first,int top,long updated){this.rows=new ArrayList<>(rows.subList(0,Math.min(rows.size(),WebVideoMetadata.MAX_ROWS)));this.first=Math.max(0,Math.min(first,Math.max(0,this.rows.size()-1)));this.top=Math.max(-10000,Math.min(10000,top));this.updated=updated;}
    byte[] encode()throws Exception{
        JSONArray a=new JSONArray();
        for(WebVideoMetadata.Item r:rows)if(!WebVideoMetadata.publicLink(r.page,r.page).isEmpty()&&!WebVideoMetadata.mediaLink(r.page))a.put(new JSONArray().put(r.page).put(r.title).put(r.cover).put(r.description).put(r.duration).put(r.kind));
        return new JSONObject().put("v",1).put("complete",a.length()==rows.size()).put("first",first).put("top",top).put("updated",updated).put("rows",a).toString().getBytes(StandardCharsets.UTF_8);
    }
    static WebSnapshot decode(byte[] bytes,long now)throws Exception{
        if(bytes==null||bytes.length==0||bytes.length>1024*1024)return null;
        JSONObject j=new JSONObject(new String(bytes,StandardCharsets.UTF_8));long timestamp=j.getLong("updated");if(j.getInt("v")!=1||!j.optBoolean("complete")||timestamp<=0||timestamp>now+60000||now-timestamp>7L*86400000)return null;
        JSONArray a=j.getJSONArray("rows");if(a.length()>WebVideoMetadata.MAX_ROWS)return null;
        Set<String> seen=new HashSet<>();List<WebVideoMetadata.Item> rows=new ArrayList<>();
        for(int i=0;i<a.length();i++){JSONArray x=a.getJSONArray(i);if(x.length()!=6)return null;String page=x.getString(0),cover=x.getString(2);
            if(!page.equals(WebVideoMetadata.publicLink(page,page))||page.isEmpty()||WebVideoMetadata.mediaLink(page)||!seen.add(page)||!cover.isEmpty()&&!cover.equals(WebVideoMetadata.publicLink(cover,cover)))return null;
            WebVideoMetadata.Item row=new WebVideoMetadata.Item(page,x.getString(1),cover,x.getString(3),x.getString(4),x.getString(5),"");if(row.title.isEmpty())return null;rows.add(row);
        }
        return new WebSnapshot(rows,j.getInt("first"),j.getInt("top"),timestamp);
    }
}
