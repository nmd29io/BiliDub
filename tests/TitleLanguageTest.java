package io.nmd29.wvttsbridge.history_storage;
final class TitleLanguageTest {
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    static TitleRef row(String id,String title,String author,boolean multilingual){
        return new TitleRef(){public String titleId(){return id;}public String originalTitle(){return title;}public String originalAuthor(){return author;}public boolean multilingual(){return multilingual;}};
    }
    public static void main(String[] args){
        check(TitleRef.needsTranslation("中文 video",false),"old Bilibili Han policy");
        check(!TitleRef.needsTranslation("English",false),"old Bilibili Latin policy");
        for(String title:new String[]{"English title","中文","日本語の動画","한국어","Привет","Tiếng Việt"})
            check(TitleRef.supported(true,title,true),"API multilingual: "+title);
        check(!TitleRef.needsTranslation("... 123",true),"no letter, no request");
        check(TitleRef.supported(false,"中文",true),"STV Chinese");
        for(String title:new String[]{"English","日本語の動画","한국어"})
            check(!TitleRef.supported(false,title,true),"STV skips non-Chinese: "+title);
        TitleRef a=row("a","English","中文作者",false),b=row("b","另一个视频","中文作者",false);
        java.util.Map<String,String> known=new java.util.HashMap<>();
        java.util.List<TitleRef> work=TitleRef.cardWork(java.util.Arrays.asList(a,b),known);
        check(TitleRef.cardNeeds(a)&&TitleRef.cardMissing(a,known),"author-only translation eligible");
        check(work.size()==2&&work.get(0).titleId().equals(a.authorTranslationId())&&work.get(1).titleId().equals("b"),"one shared author and one eligible title");
        known.put(a.authorTranslationId(),"Tác giả Trung Quốc");
        check(!TitleRef.cardMissing(a,known)&&TitleRef.cardMissing(b,known),"reuse same author translation across cards");
        check(TitleRef.cardWork(java.util.Arrays.asList(a,b),known).size()==1,"skip cached author");
        check(TitleRef.withAuthor("中文作者 · 12K lượt xem · 4 ngày trước","中文作者","Tác giả Trung Quốc")
            .equals("Tác giả Trung Quốc · 12K lượt xem · 4 ngày trước"),"only substitute author metadata");
        check(TitleRef.withAuthor("12K lượt xem · 4 ngày trước","中文作者","Tác giả Trung Quốc").equals("12K lượt xem · 4 ngày trước"),"missing author stays absent");
        check(TitleRef.withAuthor("中文作者 · 12K lượt xem","中文作者",null).equals("中文作者 · 12K lượt xem"),"original fallback");
        check(!TitleRef.cardNeeds(row("handle","","@example",true)),"never translate handles");
        check(TitleRef.cardNeeds(row("x","","日本語",true)),"X author multilingual");
        System.out.println("PASS shared title language policy and deduplicated author metadata");
    }
}
