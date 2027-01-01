package io.nmd29.wvttsbridge.history_storage;
import java.util.*;
class HistoryViewModelTest {
    public static void main(String[] args){
        String url="https://www.bilibili.com/video/BV1hLUhzVEgE/";
        WatchEntry a=new WatchEntry(url,"中文",100,1,1),b=new WatchEntry(url,"中文",100,12,2);
        WatchEntry known=new WatchEntry(url,"中文",100,1,1,"","123","456");
        WatchEntry missing=new WatchEntry(url,"中文",100,12,2,"","0","0");
        WatchEntry merged=missing.withMissingIdentityFrom(known);
        if(!"123".equals(merged.aid)||!"456".equals(merged.cid)||merged.position!=12)throw new AssertionError("history preserves verified identifiers");
        WatchEntry changed=new WatchEntry(url,"中文",100,12,2,"","","789");
        if(!"789".equals(changed.withMissingIdentityFrom(known).cid)||!changed.withMissingIdentityFrom(known).aid.isEmpty())throw new AssertionError("new CID is not overwritten");
        WatchEntry wrongDuration=new WatchEntry(url,"中文",200,12,2,"","","");
        if(!wrongDuration.withMissingIdentityFrom(known).cid.isEmpty())throw new AssertionError("do not reuse metadata for changed timeline");
        WatchEntry dated=new WatchEntry(url,"中文",100,1,1,"","123","456",1000,42,"Author");
        WatchEntry restored=missing.withMissingIdentityFrom(dated);
        if(restored.published!=1000||restored.views!=42||!"Author".equals(restored.author))throw new AssertionError("retain publication metadata");
        if(changed.withMissingIdentityFrom(dated).published!=0)throw new AssertionError("no publication copied across changed CID");
        long now=System.currentTimeMillis();
        WatchEntry old=new WatchEntry(url,"Video",100,12,now-4*86400000L);
        if(!old.cardMetadata().equals("Đã xem 4 ngày trước")||!HistoryViewModel.cardSummary(old).equals(old.cardMetadata()))throw new AssertionError("watch time is clearly distinguished from publication");
        WatchEntry complete=new WatchEntry(url,"Video",100,12,now,"","","",now/1000-4*86400,24500,"Author");
        if(!complete.cardMetadata().equals("Author · 24,5K lượt xem · 4 ngày trước"))throw new AssertionError("shared card metadata");
        List<WatchEntry> rows=Collections.singletonList(a);
        Map<String,String> titles=Collections.singletonMap(a.url,"Bản dịch");
        if(!HistoryViewModel.sameStructure(rows,Collections.singletonList(b))
           ||HistoryViewModel.sameStructure(rows,Collections.emptyList())
           ||HistoryViewModel.filter(rows,titles," DỊCH ").size()!=1
           ||HistoryViewModel.filter(rows,titles,"中文").size()!=1
           ||!HistoryViewModel.duration(22525).equals("6:15:25"))throw new AssertionError();
    }
}
