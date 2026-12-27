package io.nmd29.wvttsbridge.player_ui;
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
        while(m.find()){
            int start=m.start();
            for(int i=start;i<m.end();){
                int cp=text.codePointAt(i),next=i+Character.charCount(cp);
                if(Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN){
                    if(start<i)words.add(new int[]{start,i});
                    while(next<m.end()&&Character.getType(text.codePointAt(next))==Character.NON_SPACING_MARK)
                        next+=Character.charCount(text.codePointAt(next));
                    words.add(new int[]{i,next});start=next;
                }
                i=next;
            }
            if(start<m.end())words.add(new int[]{start,m.end()});
        }
        left=right=nearest(offset);
    }
    private int nearest(int offset){
        int result=0,best=Integer.MAX_VALUE;
        for(int i=0;i<words.size();i++){int[] w=words.get(i);
            int distance=offset<w[0]?w[0]-offset:offset>=w[1]?offset-w[1]+1:0;
            if(distance<best){best=distance;result=i;}
        }
        return result;
    }
    static WordSelection at(String text,int offset){WordSelection s=new WordSelection(text,Math.max(0,Math.min(text.length(),offset)));return s.words.isEmpty()?null:s;}
    void range(int start,int end){for(int i=0;i<words.size();i++){if(words.get(i)[0]<=start&&words.get(i)[1]>start)left=i;if(words.get(i)[0]<end&&words.get(i)[1]>=end)right=i;}if(right<left)right=left;}
    void moveLeft(int offset){left=Math.min(right,nearest(offset));}
    void moveRight(int offset){right=Math.max(left,nearest(offset));}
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
