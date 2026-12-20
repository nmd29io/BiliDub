package io.nmd29.wvttsbridge;
public final class SpeechTextRulesTest {
    static void eq(String got,String want){if(!got.equals(want))throw new AssertionError("Expected ["+want+"] got ["+got+"]");}
    public static void main(String[] args){
        SpeechTextRules r=SpeechTextRules.create(true,SpeechTextRules.DEFAULT_TERMS,true,"tiểu tỷ tỷ => chị gái\nsư phụ => thầy\nchị gái => không nối tiếp");
        eq(r.apply("AH, Tiểu tỷ tỷ!"),"chị gái!");
        eq(r.apply("aaa, hừ hừ!"),"");
        eq(r.apply("Chào ahmad và sư phụ."),"Chào ahmad và thầy.");
        eq(r.apply("sư phụng"),"sư phụng");
        eq(SpeechTextRules.create(false,"ah",false,"a => b").apply("ah, a"),"ah, a");
        eq(SpeechTextRules.create(false,"",true,"bỏ =>").apply("bỏ!"),"");
        eq(SpeechTextRules.create(false,"",true,"A => $5").apply("A"),"$5");
        SpeechTextRules split=SpeechTextRules.create(true,"ah",true,"binh => quân\nbinh tuyến => wave lính\nbỏ =>","wave lính");
        eq(split.display("AH, Binh tuyến, bỏ!"),"AH, wave lính, bỏ!");
        eq(split.apply("Binh tuyến"),"");
        eq(split.display("binh tuyến khác"),"wave lính khác");
        eq(split.display("binh tuyếnx"),"quân tuyếnx");
        eq(split.display("bi\u0301nh"),"bi\u0301nh");
        eq(SpeechTextRules.create(false,"ah",false,"","bỏ").apply("bỏ!"),"");
        boolean rejected=false;try{SpeechTextRules.create(true,"ah",true,"sai");}catch(IllegalArgumentException e){rejected=true;}
        if(!rejected)throw new AssertionError("invalid rule accepted");
        System.out.println("Speech rules OK");
    }
}