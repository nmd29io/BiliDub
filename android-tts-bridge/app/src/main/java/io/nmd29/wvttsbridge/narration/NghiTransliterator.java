package io.nmd29.wvttsbridge.narration;

import java.util.*;
import java.util.regex.*;

/** Adapted from NghiTTS transliterator.js and vietnamese-detector.js, Apache-2.0.
 * Source revision and license: assets/nghitts/NOTICE.txt. */
final class NghiTransliterator {
    private static final class Rule {
        final Pattern pattern; final String replacement;
        Rule(String p,String r){pattern=Pattern.compile(p);replacement=r;}
    }
    private static final Rule[] highPriorityRules={
        new Rule("tion$","ân"),
        new Rule("sion$","ân"),
        new Rule("age$","ây"),
        new Rule("ing$","ing"),
        new Rule("ture$","chờ"),
        new Rule("cial$","xô"),
        new Rule("tial$","xô"),
        new Rule("aught","ót"),
        new Rule("ought","ót"),
        new Rule("ound","ao"),
        new Rule("ight","ai"),
        new Rule("eigh","ây"),
        new Rule("ough","ao"),
        new Rule("\\bst(?!r)","t"),
        new Rule("\\bstr","tr"),
        new Rule("\\bsch","c"),
        new Rule("\\bsc(?=h)","c"),
        new Rule("\\bsc|sk","c"),
        new Rule("\\bsp","p"),
        new Rule("\\btr","tr"),
        new Rule("\\bbr","r"),
        new Rule("\\bcr|pr|gr|dr|fr","r"),
        new Rule("\\bbl|cl|sl|pl","l"),
        new Rule("\\bfl","ph"),
        new Rule("ck","c"),
        new Rule("sh","s"),
        new Rule("ch","ch"),
        new Rule("th","th"),
        new Rule("ph","ph"),
        new Rule("wh","q"),
        new Rule("qu","q"),
        new Rule("kn","n"),
        new Rule("wr","r")
    };
    private static final Rule[] endingRules={
        new Rule("le$","ồ"),
        new Rule("ook$","úc"),
        new Rule("ood$","út"),
        new Rule("ool$","un"),
        new Rule("oom$","um"),
        new Rule("oon$","un"),
        new Rule("oot$","út"),
        new Rule("iend$","en"),
        new Rule("end$","en"),
        new Rule("eau$","iu"),
        new Rule("ail$","ain"),
        new Rule("ain$","ain"),
        new Rule("ait$","ât"),
        new Rule("oat$","ốt"),
        new Rule("oad$","ốt"),
        new Rule("oal$","ôn"),
        new Rule("eep$","íp"),
        new Rule("eet$","ít"),
        new Rule("eel$","in"),
        new Rule("atch$","át"),
        new Rule("etch$","éch"),
        new Rule("itch$","ích"),
        new Rule("otch$","ốt"),
        new Rule("utch$","út"),
        new Rule("edge$","ét"),
        new Rule("idge$","ít"),
        new Rule("odge$","ót"),
        new Rule("udge$","út"),
        new Rule("ack$","ác"),
        new Rule("eck$","éc"),
        new Rule("ick$","ích"),
        new Rule("ock$","óc"),
        new Rule("uck$","úc"),
        new Rule("ash$","át"),
        new Rule("esh$","ét"),
        new Rule("ish$","ít"),
        new Rule("osh$","ốt"),
        new Rule("ush$","út"),
        new Rule("ath$","át"),
        new Rule("eth$","ét"),
        new Rule("ith$","ít"),
        new Rule("oth$","ót"),
        new Rule("uth$","út"),
        new Rule("ate$","ây"),
        new Rule("ete$","ét"),
        new Rule("ite$","ai"),
        new Rule("ote$","ốt"),
        new Rule("ute$","út"),
        new Rule("ade$","ây"),
        new Rule("ede$","ét"),
        new Rule("ide$","ai"),
        new Rule("ode$","ốt"),
        new Rule("ude$","út"),
        new Rule("ake$","ây"),
        new Rule("ame$","am"),
        new Rule("ane$","an"),
        new Rule("ape$","ếp"),
        new Rule("eke$","ét"),
        new Rule("eme$","êm"),
        new Rule("ene$","en"),
        new Rule("ike$","íc"),
        new Rule("ime$","am"),
        new Rule("ine$","ai"),
        new Rule("oke$","ốc"),
        new Rule("ome$","om"),
        new Rule("one$","oăn"),
        new Rule("uke$","ấc"),
        new Rule("ume$","uym"),
        new Rule("une$","uyn"),
        new Rule("ase$","ây"),
        new Rule("ise$","ai"),
        new Rule("ose$","âu"),
        new Rule("all$","âu"),
        new Rule("ell$","eo"),
        new Rule("ill$","iu"),
        new Rule("oll$","ôn"),
        new Rule("ull$","un"),
        new Rule("ang$","ang"),
        new Rule("eng$","ing"),
        new Rule("ong$","ong"),
        new Rule("ung$","âng"),
        new Rule("air$","e"),
        new Rule("ear$","ia"),
        new Rule("ire$","ai"),
        new Rule("ure$","iu"),
        new Rule("our$","ao"),
        new Rule("ore$","o"),
        new Rule("ound$","ao"),
        new Rule("ight$","ai"),
        new Rule("aught$","ót"),
        new Rule("ought$","ót"),
        new Rule("eigh$","ây"),
        new Rule("ork$","ót"),
        new Rule("ee$","i"),
        new Rule("ea$","i"),
        new Rule("oo$","u"),
        new Rule("oa$","oa"),
        new Rule("oe$","oe"),
        new Rule("ai$","ai"),
        new Rule("ay$","ay"),
        new Rule("au$","au"),
        new Rule("aw$","â"),
        new Rule("ei$","ây"),
        new Rule("ey$","ây"),
        new Rule("oi$","oi"),
        new Rule("oy$","oi"),
        new Rule("ou$","u"),
        new Rule("ow$","ô"),
        new Rule("ue$","ue"),
        new Rule("ui$","ui"),
        new Rule("ie$","ai"),
        new Rule("eu$","iu"),
        new Rule("ar$","a"),
        new Rule("er$","ơ"),
        new Rule("ir$","ơ"),
        new Rule("or$","o"),
        new Rule("ur$","ơ"),
        new Rule("al$","an"),
        new Rule("el$","eo"),
        new Rule("il$","iu"),
        new Rule("ol$","ôn"),
        new Rule("ul$","un"),
        new Rule("ab$","áp"),
        new Rule("ad$","át"),
        new Rule("ag$","ác"),
        new Rule("ak$","át"),
        new Rule("ap$","áp"),
        new Rule("at$","át"),
        new Rule("eb$","ép"),
        new Rule("ed$","ét"),
        new Rule("eg$","ét"),
        new Rule("ek$","éc"),
        new Rule("ep$","ép"),
        new Rule("et$","ét"),
        new Rule("ib$","íp"),
        new Rule("id$","ít"),
        new Rule("ig$","íc"),
        new Rule("ik$","íc"),
        new Rule("ip$","íp"),
        new Rule("it$","ít"),
        new Rule("ob$","óp"),
        new Rule("od$","ót"),
        new Rule("og$","óc"),
        new Rule("ok$","óc"),
        new Rule("op$","óp"),
        new Rule("ot$","ót"),
        new Rule("ub$","úp"),
        new Rule("ud$","út"),
        new Rule("ug$","úc"),
        new Rule("uk$","úc"),
        new Rule("up$","úp"),
        new Rule("ut$","út"),
        new Rule("am$","am"),
        new Rule("an$","an"),
        new Rule("em$","em"),
        new Rule("en$","en"),
        new Rule("im$","im"),
        new Rule("in$","in"),
        new Rule("om$","om"),
        new Rule("on$","on"),
        new Rule("um$","âm"),
        new Rule("un$","ân"),
        new Rule("as$","ẹt"),
        new Rule("es$","ẹt"),
        new Rule("is$","ít"),
        new Rule("os$","ọt"),
        new Rule("us$","ợt"),
        new Rule("aa$","a"),
        new Rule("ii$","i"),
        new Rule("uu$","u")
    };
    private static final Rule[] generalRules={
        new Rule("j","d"),
        new Rule("z","d"),
        new Rule("w","u"),
        new Rule("x","x"),
        new Rule("v","v"),
        new Rule("f","ph"),
        new Rule("s","x"),
        new Rule("c","k"),
        new Rule("q","ku"),
        new Rule("a","a"),
        new Rule("e","e"),
        new Rule("i","i"),
        new Rule("o","o"),
        new Rule("u","u")
    };

    private static final String VOWELS="aeiouăâêôơưáàảãạắằẳẵặấầẩẫậéèẻẽẹếềễệíìỉĩịóòỏõọốồổỗộớờởỡợúùủũụứừửữựýỳỷỹỵ";
    private static final String CONSONANTS="bcdfghjklmnpqrstvwxz";
    private static final Set<String> ONSETS=new HashSet<>(Arrays.asList("b","c","d","đ","g","h","k","l","m","n","p","q","r","s","t","v","x","ch","gh","gi","kh","ng","nh","ph","qu","th","tr"));
    private static final Set<String> ENDINGS=new HashSet<>(Arrays.asList("p","t","c","m","n","ng","ch","nh"));
    private static final Set<String> PAIRS=new HashSet<>(Arrays.asList("ch","th","ph","sh","ng","tr","nh","gh","kh"));
    private static final Pattern STRUCTURE=Pattern.compile("^([^ueoaiy]*)([ueoaiy]+)([^ueoaiy]*)$");
    private static final Pattern SYLLABLE=Pattern.compile("([^"+VOWELS+"]*["+VOWELS+"]+[ptcmngs]?(?!["+VOWELS+"]))");
    static boolean vietnamese(String word){
        if(!word.matches("[a-z]+"))return true;
        if(word.matches(".*[fwzj].*"))return false;
        Matcher m=STRUCTURE.matcher(word);
        if(!m.matches())return false;
        String a=m.group(1),v=m.group(2),b=m.group(3);
        return (a.isEmpty()||ONSETS.contains(a))&&(b.isEmpty()||ENDINGS.contains(b))
                &&(!v.matches(".*(?:ee|oo|ea|oa|ae|ie).*")||Arrays.asList("oa","oe","ua","uy").contains(v));
    }
    private static String rules(String w){
        for(Rule[] list:new Rule[][]{highPriorityRules,endingRules,generalRules})
            for(Rule r:list)w=r.pattern.matcher(w).replaceAll(r.replacement);
        return w.replaceAll("([bcdfghjklmnpqrstvwxz])y","$1i").replaceAll("y$","i");
    }
    static String convert(String word){
        if(word.length()<2||vietnamese(word))return word;
        String w=word.startsWith("y")?"d"+word.substring(1):word;
        if(w.startsWith("d"))w="đ"+w.substring(1);
        w=rules(w);Matcher m=SYLLABLE.matcher(w);List<String> pieces=new ArrayList<>();
        while(m.find()){
            String p=m.group().trim();if(p.startsWith("y"))p="d"+p.substring(1);
            p=rules(p).replaceAll("([brlptdgmnckxsvfzjwqh])\\1+","$1");
            StringBuilder b=new StringBuilder();
            for(int i=0;i<p.length();){
                if(i+1<p.length()&&CONSONANTS.indexOf(p.charAt(i))>=0&&CONSONANTS.indexOf(p.charAt(i+1))>=0){
                    String pair=p.substring(i,i+2);b.append(PAIRS.contains(pair)?pair:pair.substring(1));i+=2;
                }else b.append(p.charAt(i++));
            }
            p=b.toString();
            if(p.length()>1&&(p.startsWith("c")||p.startsWith("k"))&&!p.startsWith("ch"))
                p=("iey".indexOf(p.charAt(1))>=0?"k":"c")+p.substring(1);
            if(p.length()>1&&VOWELS.indexOf(p.charAt(p.length()-1))<0&&"ptcmngs".indexOf(p.charAt(p.length()-1))<0)
                p=p.substring(0,p.length()-1)+(p.endsWith("l")?"n":"");
            if(!p.isEmpty())pieces.add(p);
        }
        return pieces.isEmpty()?word:String.join("-",pieces);
    }
}
