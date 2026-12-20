package io.nmd29.wvttsbridge;

import android.animation.ValueAnimator;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.ListView;
import java.util.*;

/** Presentation only: never schedules data requests or changes selection. */
final class NativeMotion {
    private static final DecelerateInterpolator EASE=new DecelerateInterpolator();
    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}
    static void reset(View v){v.animate().withEndAction(null).cancel();v.setAlpha(1);v.setTranslationX(0);v.setTranslationY(0);v.setScaleX(1);v.setScaleY(1);}
    static void enter(View v,int direction,int duration){
        reset(v);if(!enabled()||!v.isAttachedToWindow())return;
        v.setAlpha(.65f);v.setTranslationX(UiStyle.dp(v.getContext(),16)*direction);
        v.animate().alpha(1).translationX(0).setInterpolator(EASE).setDuration(duration).start();
    }
    static void fade(View v,boolean visible,boolean immediate){
        if(immediate||!enabled()||!v.isAttachedToWindow()){
            v.animate().withEndAction(null).cancel();v.setAlpha(1);v.setVisibility(visible?View.VISIBLE:View.GONE);return;
        }
        v.animate().withEndAction(null).cancel();
        if(visible&&v.getVisibility()==View.VISIBLE&&v.getAlpha()==1)return;
        if(!visible&&v.getVisibility()!=View.VISIBLE)return;
        if(visible){
            if(v.getVisibility()!=View.VISIBLE){v.setAlpha(0);v.setVisibility(View.VISIBLE);}
            v.animate().alpha(1).setInterpolator(EASE).setDuration(150).start();
        }else{
            v.animate().alpha(0).setInterpolator(EASE).setDuration(150).withEndAction(()->{v.setVisibility(View.GONE);v.setAlpha(1);}).start();
        }
    }
    /** Animate only actual structural updates, not ordinary recycled rows or cache restores. */
    static Map<Long,Integer> rowPositions(ListView list){
        Map<Long,Integer> result=new HashMap<>();if(!enabled()||!list.isShown())return result;
        int first=list.getFirstVisiblePosition();
        for(int i=0;i<list.getChildCount();i++){
            int pos=first+i;if(pos>=list.getCount())break;
            long id=list.getItemIdAtPosition(pos);if(id!=-1)result.put(id,list.getChildAt(i).getTop());
        }
        return result;
    }
    static void rowsChanged(ListView list,Map<Long,Integer> old){
        if(!enabled()||!list.isShown())return;
        ViewTreeObserver observer=list.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                if(list.getViewTreeObserver().isAlive())list.getViewTreeObserver().removeOnPreDrawListener(this);
                if(!list.isShown())return true;
                int first=list.getFirstVisiblePosition();
                for(int i=0;i<list.getChildCount();i++){
                    int pos=first+i;if(pos>=list.getCount())break;long id=list.getItemIdAtPosition(pos);if(id==-1)continue;
                    View row=list.getChildAt(i);reset(row);Integer top=old.get(id);
                    if(top==null){row.setAlpha(.35f);row.setTranslationY(UiStyle.dp(list.getContext(),6));}
                    else {int delta=top-row.getTop();if(delta==0)continue;row.setTranslationY(Math.max(-row.getHeight(),Math.min(row.getHeight(),delta)));}
                    row.animate().alpha(1).translationY(0).setInterpolator(EASE).setDuration(150).start();
                }return true;
            }
        });
    }
}
