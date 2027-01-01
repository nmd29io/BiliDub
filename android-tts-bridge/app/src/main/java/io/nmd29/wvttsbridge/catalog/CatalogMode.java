package io.nmd29.wvttsbridge.catalog;
/** Application query names retain existing persisted mode keys. */
public enum CatalogMode {
    RECOMMEND,POPULAR,FOLLOWING,SEARCH,RELATED,CHANNEL,FOR_YOU,VIDEO_SEARCH,PEOPLE_SEARCH,PROFILE,LIKES,SAVED,BOOKMARKS,FOLLOWED_USERS,FOLLOWERS;
    public enum Platform {
        BILIBILI,X,WEB;
        boolean supports(CatalogMode m){
            if(m==null)return false;
            if(this==BILIBILI)return m.biliFeed()||m==CHANNEL||m==LIKES||m==SAVED||m==FOLLOWED_USERS;
            if(this==X)return m==RELATED||m==FOR_YOU||m==FOLLOWING||m==VIDEO_SEARCH||m==PEOPLE_SEARCH||m==PROFILE||m==LIKES||m==BOOKMARKS||m.peopleList();
            return false;
        }
    }
    boolean biliFeed(){return this==RECOMMEND||this==POPULAR||this==FOLLOWING||this==SEARCH||this==RELATED;}
    boolean peopleList(){return this==FOLLOWED_USERS||this==FOLLOWERS;}
    static boolean accounts(CatalogMode m){return m==PEOPLE_SEARCH||m!=null&&m.peopleList();}
}
