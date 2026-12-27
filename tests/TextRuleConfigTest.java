package io.nmd29.wvttsbridge.narration;
final class TextRuleConfigTest {
    public static void main(String[] args){
        TextRuleConfig.Migration m=TextRuleConfig.migrate(true,"ah, ừ ừ",true,"bỏ =>\nbinh tuyến => wave lính","AH; thôi");
        SpeechTextRulesTest.eq(m.omissions,"AH\nthôi\nừ ừ\nbỏ");
        SpeechTextRulesTest.eq(m.replacements,"binh tuyến => wave lính");
        SpeechTextRulesTest.eq(m.inactive,"");
        m=TextRuleConfig.migrate(false,"ah, ừ ừ",false,"bỏ =>\na => b","thôi");
        SpeechTextRulesTest.eq(m.omissions,"thôi");
        SpeechTextRulesTest.eq(m.inactive,"ah\nừ ừ\nbỏ");
        SpeechTextRulesTest.eq(m.replacements,"a => b");
        String merged=TextRuleConfig.merge(m.omissions,m.inactive);
        SpeechTextRulesTest.eq(merged,"thôi\nah\nừ ừ\nbỏ");
        SpeechTextRulesTest.eq(TextRuleConfig.omit(merged,"AH",false),"thôi\nừ ừ\nbỏ");
        String r=TextRuleConfig.replacement("a => b","a","c");
        SpeechTextRulesTest.eq(r,"a => c");SpeechTextRulesTest.eq(TextRuleConfig.matching(r,"c").get("a"),"c");
        SpeechTextRulesTest.eq(TextRuleConfig.replacement(r,"a",null),"");
        SpeechTextRulesTest.eq(SpeechTextRules.create(true,"","đợi, đã").apply("đợi, đã!"),"");
        System.out.println("PASS legacy migration, inactive preservation, edit/delete and reverse match");
    }
}
