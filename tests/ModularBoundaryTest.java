package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.playback.PlayerSessionPort;
import io.nmd29.wvttsbridge.player_ui.PlayerUiState;
import io.nmd29.wvttsbridge.narration.SpeechTextRules;
import io.nmd29.wvttsbridge.history_storage.TitleRef;
import java.util.*;
final class ModularBoundaryTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    public static void main(String[] args){
        PlayerUiState state=new PlayerUiState(true,false,true,true,false,true,false,true,false);
        check(state.supported("comments")&&!state.supported("series")&&state.supported("author")&&!state.supported("subtitleApi"),"UI capabilities");
        check(CatalogMode.Platform.BILIBILI.supports(CatalogMode.RELATED)&&CatalogMode.Platform.X.supports(CatalogMode.RELATED)&&!CatalogMode.Platform.WEB.supports(CatalogMode.RELATED),"dedicated related catalogue capabilities");
        check(CatalogMode.Platform.X.supports(CatalogMode.BOOKMARKS)&&CatalogMode.Platform.BILIBILI.supports(CatalogMode.SAVED),"legacy identifiers");
        check(CatalogMode.accounts(CatalogMode.FOLLOWERS)&&!CatalogMode.accounts(null),"account rows");
        List<CatalogPort.Folder> folders=new ArrayList<>();folders.add(new CatalogPort.Folder("123","Saved"));
        CatalogPort.Query q=new CatalogPort.Query(CatalogMode.SAVED,"","opaque++/=",4,false,"123",folders);folders.clear();
        check(q.folders.size()==1&&q.cursor.equals("opaque++/=")&&q.author.isEmpty(),"snapshot/opaque cursor");
        CatalogPort.Query related=new CatalogPort.Query(CatalogMode.RELATED,"123456","next",1,true,"",Collections.emptyList(),"example");
        check(related.subject.equals("123456")&&related.author.equals("example")&&related.cursor.equals("next"),"related seed metadata");
        try{q.folders.clear();throw new AssertionError("mutable request");}catch(UnsupportedOperationException expected){}
        PlayerSessionPort.Quality quality=new PlayerSessionPort.Quality(80,"avc","1080p");
        check(quality.qn==80&&quality.label().equals("1080p"),"display quality");
        List<SpeechTextRules.Mark> marks=new ArrayList<>();marks.add(new SpeechTextRules.Mark(0,1,"a","b",false));
        PlayerSessionPort.TranscriptRow row=new PlayerSessionPort.TranscriptRow(1,"a","b",false,false,marks);marks.clear();
        check(row.marks.size()==1,"immutable transcript projection");
        check(TitleRef.normalize(" <b>中文</b> &amp; hi ").equals("中文 & hi"),"title cleanup");
        System.out.println("PASS native UI, session and catalogue contracts");
    }
}
