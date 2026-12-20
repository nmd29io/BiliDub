package io.nmd29.wvttsbridge;
import java.util.*;
import java.util.regex.*;

/** UTF-16 offsets used by Android TextView; punctuation belongs between selected words. */
final class WordSelection {
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}\\p{N}_]+");
    final String text;
    private final List<int[]> words=new ArrayList<>();
    private int left,right;
    private WordSelection(String text,int offset){
        this.text=text;Matcher m=WORD.matcher(text);
        while(m.find())words.add(new int[]{m.start(),m.end()});
        int best=Integer.MAX_VALUE;
        for(int i=0;i<words.size();i++){int[] w=words.get(i);
            int distance=offset<w[0]?w[0]-offset:offset>=w[1]?offset-w[1]+1:0;
            if(distance<best){best=distance;left=right=i;}
        }
    }
    static WordSelection at(String text,int offset){WordSelection s=new WordSelection(text,Math.max(0,Math.min(text.length(),offset)));return s.words.isEmpty()?null:s;}
    int start(){return words.get(left)[0];}
    int end(){return words.get(right)[1];}
    String phrase(){return text.substring(start(),end());}
    boolean canExpandLeft(){return left>0;}
    boolean canExpandRight(){return right+1<words.size();}
    boolean canShrink(){return left<right;}
    void expandLeft(){if(canExpandLeft())left--;}
    void expandRight(){if(canExpandRight())right++;}
    void shrinkLeft(){if(canShrink())left++;}
    void shrinkRight(){if(canShrink())right--;}
}
