package io.nmd29.wvttsbridge.history_storage;

/** A deletion suppresses only the matching active session, never a different account/platform. */
final class HistoryScopePolicy {
    static final String LOCAL="local";
    static boolean includes(String scope,String activeScope){return LOCAL.equals(scope)||scope.equals(activeScope);}
    static boolean suppressDelete(String scope,String activeScope,boolean sameVideo){return includes(scope,activeScope)&&sameVideo;}
    static boolean suppressClear(String scope,String activeScope,boolean x,boolean activeX){
        return LOCAL.equals(scope)?x==activeX:includes(scope,activeScope);
    }
}
