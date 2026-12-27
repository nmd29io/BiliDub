package io.nmd29.wvttsbridge.history_storage;
import java.util.*;
class HistoryViewModelTest {
    public static void main(String[] args){
        String url="https://www.bilibili.com/video/BV1hLUhzVEgE/";
        WatchEntry a=new WatchEntry(url,"中文",100,1,1),b=new WatchEntry(url,"中文",100,12,2);
        List<WatchEntry> rows=Collections.singletonList(a);
        Map<String,String> titles=Collections.singletonMap(a.url,"Bản dịch");
        if(!HistoryViewModel.sameStructure(rows,Collections.singletonList(b))
           ||HistoryViewModel.sameStructure(rows,Collections.emptyList())
           ||HistoryViewModel.filter(rows,titles," DỊCH ").size()!=1
           ||HistoryViewModel.filter(rows,titles,"中文").size()!=1
           ||!HistoryViewModel.duration(22525).equals("6:15:25"))throw new AssertionError();
    }
}
