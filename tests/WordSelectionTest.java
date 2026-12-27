package io.nmd29.wvttsbridge.player_ui;
final class WordSelectionTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void eq(String a,String b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        String text="Đợi, binh tuyến\ntiếp theo!";
        WordSelection s=WordSelection.at(text,text.indexOf("tuyến")+2);
        eq(s.phrase(),"tuyến");s.expandLeft();eq(s.phrase(),"binh tuyến");
        s.expandRight();eq(s.phrase(),"binh tuyến\ntiếp");s.shrinkLeft();eq(s.phrase(),"tuyến\ntiếp");
        s.shrinkRight();eq(s.phrase(),"tuyến");check(!s.canShrink());
        s.expandLeft();s.expandLeft();eq(s.phrase(),"Đợi, binh tuyến");check(!s.canExpandLeft());
        WordSelection u=WordSelection.at("a bi\u0300nh 😃!",4);eq(u.phrase(),"bi\u0300nh");
        check(WordSelection.at("… ? 😀",0)==null);
        WordSelection z=WordSelection.at("một hai",99);eq(z.phrase(),"hai");check(!z.canExpandRight());
        WordSelection han=WordSelection.at("你好吗ABC",1);eq(han.phrase(),"好");
        han.moveLeft(0);eq(han.phrase(),"你好");han.moveRight(2);eq(han.phrase(),"你好吗");
        han.moveRight(4);eq(han.phrase(),"你好吗ABC");
        WordSelection rare=WordSelection.at("你𠀀好",2);eq(rare.phrase(),"𠀀");
        System.out.println("PASS word offsets, Vietnamese combining marks, punctuation, multiline and boundaries");
    }
}
