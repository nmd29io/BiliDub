package io.nmd29.wvttsbridge.narration;
public final class SpeechTextRulesTest {
    static void eq(String got,String want){if(!got.equals(want))throw new AssertionError("Expected ["+want+"] got ["+got+"]");}
    public static void main(String[] args){
        SpeechTextRules r=SpeechTextRules.create(true,"tiểu tỷ tỷ => chị gái\nsư phụ => thầy\nchị gái => không nối tiếp",TextRuleConfig.migrate(true,SpeechTextRules.DEFAULT_TERMS,true,"","").omissions);
        eq(r.apply("AH, Tiểu tỷ tỷ!"),"chị gái!");
        eq(r.apply("aaa, hừ hừ!"),"");
        eq(r.apply("Chào ahmad và sư phụ."),"Chào ahmad và thầy.");
        eq(r.apply("sư phụng"),"sư phụng");
        eq(SpeechTextRules.create(false,"a => b","").apply("ah, a"),"ah, a");
        eq(SpeechTextRules.create(true,"","bỏ").apply("bỏ!"),"");
        eq(SpeechTextRules.create(true,"A => $5","").apply("A"),"$5");
        SpeechTextRules split=SpeechTextRules.create(true,"binh => quân\nbinh tuyến => wave lính","ah\nwave lính\nbỏ");
        eq(split.display("AH, Binh tuyến, bỏ!"),"AH, wave lính, bỏ!");
        eq(split.apply("Binh tuyến"),"");
        eq(split.display("binh tuyến khác"),"wave lính khác");
        eq(split.display("binh tuyếnx"),"quân tuyếnx");
        eq(split.display("bi\u0301nh"),"bi\u0301nh");
        eq(SpeechTextRules.create(false,"","bỏ").apply("bỏ!"),"");
        SpeechTextRules smart=SpeechTextRules.create(true,"phản công => đánh trả","à à\nừ ừ\nờ ờ\nhừ hừ\nưm\nah\nha ha");
        eq(smart.apply("à, à à! ừ ừ ừ, hừ hừ, ahhh, ha ha ha ha, ưmmm."),"");
        eq(smart.apply("hahaha"),"");
        eq(smart.apply("anh Hà gặp hàng và hừm"),"anh Hà gặp hàng và hừm");
        eq(smart.apply("à à, phản công"),"đánh trả");
        SpeechTextRules.Display marked=smart.marked("À à, phản công");
        eq(marked.text,"À à, đánh trả");
        if(marked.marks.size()!=2||!marked.marks.get(0).key.equals("phản công")||!marked.marks.get(1).key.equals("à à"))throw new AssertionError("rule identity");
        eq(marked.text.substring(marked.marks.get(1).start,marked.marks.get(1).end),"À à");
        boolean rejected=false;try{SpeechTextRules.create(true,"sai","ah");}catch(IllegalArgumentException e){rejected=true;}
        if(!rejected)throw new AssertionError("invalid rule accepted");
        System.out.println("Speech rules OK");
    }
}
