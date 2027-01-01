package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.CueContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Versioned platform-list projection; never persist playback URLs or authentication material. */
final class PlatformSnapshot {
    private static final long TTL=7L*24*60*60*1000;
    private static final int MAX=500,MAX_BYTES=1024*1024;
    final List<VideoListItem> rows;
    final String cursor,folder;
    final List<CatalogPort.Folder> folders;
    final int first,top;
    final long updated;
    PlatformSnapshot(List<VideoListItem> items,String cursor,int first,int top,long updated,List<CatalogPort.Folder> folders,String folder){
        rows=new ArrayList<>(items.subList(0,Math.min(MAX,items.size())));this.cursor=cursor;
        this.first=Math.max(0,Math.min(first,Math.max(0,rows.size()-1)));this.top=Math.max(-10000,Math.min(10000,top));
        this.updated=updated;this.folders=new ArrayList<>(folders);this.folder=folder;
    }
    static String key(String platform,String scope,String mode,String query,String folder){return CueContext.hash("platform-list-v1",platform,scope,mode,query,folder);}
    byte[] encode()throws Exception{
        JSONArray a=new JSONArray(),f=new JSONArray();
        for(VideoListItem row:rows){
            if(row instanceof BiliFeed.Item){BiliFeed.Item b=(BiliFeed.Item)row;a.put(new JSONArray().put(b.id).put(b.title).put(b.author).put(b.cover).put(b.duration).put(b.aid).put(b.cid).put(b.views).put(b.authorMid).put(b.avatar).put(b.published));}
            else if(row instanceof XTimeline.Row){XTimeline.Row x=(XTimeline.Row)row;a.put(new JSONArray().put(x.label).put(x.url).put(x.handle).put(x.cover).put(x.authorKey).put(x.authorName).put(x.authorAvatar).put(x.views));}
            else throw new IOException("Unknown list type");
        }
        for(CatalogPort.Folder item:folders)f.put(new JSONArray().put(item.id).put(item.title));
        return new JSONObject().put("v",1).put("rows",a).put("cursor",cursor).put("first",first).put("top",top).put("updated",updated).put("folders",f).put("folder",folder).toString().getBytes(StandardCharsets.UTF_8);
    }
    private static boolean folderId(String id){return id.isEmpty()||"later".equals(id)||id.matches("[1-9][0-9]{0,19}");}
    static PlatformSnapshot decode(byte[] data,boolean x,long now)throws Exception{
        if(data==null||data.length==0||data.length>MAX_BYTES)return null;
        JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8));long updated=j.getLong("updated");
        if(j.getInt("v")!=1||updated<=0||updated>now+60000||now-updated>TTL)return null;
        String cursor=j.getString("cursor"),folder=j.getString("folder");
        if(cursor.length()>2048||cursor.chars().anyMatch(c->Character.isISOControl(c))||!folderId(folder)||!x&&!cursor.isEmpty()&&!cursor.matches("[1-9][0-9]{0,2}"))throw new IOException("Invalid cursor");
        JSONArray a=j.getJSONArray("rows"),fs=j.getJSONArray("folders");
        if(a.length()>MAX||fs.length()>500||x&&(!folder.isEmpty()||fs.length()!=0))throw new IOException("Invalid cache");
        List<VideoListItem> rows=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<a.length();i++){
            JSONArray r=a.getJSONArray(i);VideoListItem item;
            if(x){
                if(r.length()!=4&&r.length()!=7&&r.length()!=8)throw new IOException("Invalid X row");
                String label=r.getString(0),url=r.getString(1),handle=r.getString(2),cover=r.getString(3);
                if(label.isEmpty()||label.length()>512||(!url.isEmpty()&&!url.matches("https://x\\.com/i/status/[1-9][0-9]{0,19}/video/[1-9][0-9]?"))||(!url.isEmpty()&&!handle.isEmpty())||url.isEmpty()&&!handle.matches("[A-Za-z0-9_]{1,15}"))throw new IOException("Invalid X identity");
                item=new XTimeline.Row(label,url,handle,XMetadata.cover(cover),r.optString(4),r.optString(5),r.optString(6),r.optLong(7,-1));
            }else{
                if(r.length()!=5&&r.length()!=8&&r.length()!=10&&r.length()!=11)throw new IOException("Invalid Bilibili row");
                String id=r.getString(0),title=r.getString(1),author=r.getString(2),cover=r.getString(3),duration=r.getString(4);
                if(!id.matches("BV[0-9A-Za-z]{10}")||title.isEmpty()||title.length()>250||author.length()>250||(!duration.isEmpty()&&!duration.matches("[0-9]{1,5}:[0-9]{2}(:[0-9]{2})?")))throw new IOException("Invalid Bilibili identity");
                item=new BiliFeed.Item(id,title,author,BiliFeed.cover(cover),duration,r.optString(5),r.optString(6),r.optLong(7,-1),r.optString(8),r.optString(9),r.optLong(10,0));
            }
            if(!seen.add(item.key()))throw new IOException("Duplicate row");rows.add(item);
        }
        List<CatalogPort.Folder> folders=new ArrayList<>();seen.clear();
        for(int i=0;i<fs.length();i++){JSONArray f=fs.getJSONArray(i);String id=f.getString(0),name=f.getString(1);if(id.isEmpty()||!folderId(id)||name.length()>250||!seen.add(id))throw new IOException("Invalid folder");folders.add(new CatalogPort.Folder(id,name));}
        return new PlatformSnapshot(rows,rows.size()>=MAX?"":cursor,j.getInt("first"),j.getInt("top"),updated,folders,folder);
    }
}
