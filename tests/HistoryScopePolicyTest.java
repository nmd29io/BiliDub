package io.nmd29.wvttsbridge.history_storage;

import io.nmd29.wvttsbridge.shared.MediaClock;

final class HistoryScopePolicyTest {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args){
        check(HistoryScopePolicy.LOCAL.equals("local"),"legacy local scope");
        check(HistoryScopePolicy.suppressDelete("uid:1","uid:1",true),"delete active video");
        check(!HistoryScopePolicy.suppressDelete("uid:2","uid:1",true),"different account");
        check(!HistoryScopePolicy.suppressDelete("uid:1","uid:1",false),"different video");
        check(HistoryScopePolicy.suppressDelete("local","uid:1",true),"local row also suppresses active account recording");
        check(HistoryScopePolicy.suppressClear("local","local",true,true),"X local clear");
        check(!HistoryScopePolicy.suppressClear("local","local",false,true),"Bilibili clear leaves X");
        check(!HistoryScopePolicy.suppressClear("local","uid:1",true,false),"X clear leaves Bilibili");
        check(HistoryScopePolicy.suppressClear("uid:1","uid:1",false,false),"Bilibili account clear");
        check(!HistoryScopePolicy.suppressClear("uid:2","uid:1",false,false),"other account clear");
        check(MediaClock.format(-12).equals("0:00"),"negative time");
        check(MediaClock.format(0).equals("0:00"),"zero");
        check(MediaClock.format(59).equals("0:59"),"seconds");
        check(MediaClock.format(60).equals("1:00"),"minutes");
        check(MediaClock.format(3599).equals("59:59"),"before hour");
        check(MediaClock.format(3600).equals("1:00:00"),"hour");
        check(MediaClock.format(3661).equals("1:01:01"),"mixed time");
        check(MediaClock.format(90000).equals("25:00:00"),"no rollover");
        System.out.println("PASS history active-session suppression, account/platform isolation and shared media clock");
    }
}
