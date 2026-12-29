package io.nmd29.wvttsbridge.shell;
import android.content.Context;
import android.view.View;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import com.google.android.material.appbar.AppBarLayout;
/** AppBar presentation configuration; Material owns scrolling and snap behavior. */
final class BrowseHeader extends CoordinatorLayout {
    private final AppBarLayout appBar;
    private final View header,content;
    private final AppBarLayout.LayoutParams headerParams;
    private boolean search,allowed=true;private int offset;
    BrowseHeader(Context c,View header,View content,int height){
        super(UiStyle.material(c));this.header=header;this.content=content;
        appBar=new AppBarLayout(getContext());
        headerParams=new AppBarLayout.LayoutParams(-1,height);
        headerParams.setScrollFlags(AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL|AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS|AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP);
        appBar.addView(header,headerParams);appBar.setBackgroundColor(UiStyle.bg(c));appBar.setLiftOnScroll(false);appBar.addOnOffsetChangedListener((bar,value)->offset=value);
        CoordinatorLayout.LayoutParams body=new CoordinatorLayout.LayoutParams(-1,-1);body.setBehavior(new AppBarLayout.ScrollingViewBehavior());
        addView(content,body);addView(appBar,new CoordinatorLayout.LayoutParams(-1,-2));
    }
    void searchMode(boolean value){
        if(search==value)return;search=value;
        if(value)appBar.setExpanded(true,false);
        appBar.setVisibility(value?GONE:VISIBLE);
        CoordinatorLayout.LayoutParams body=(CoordinatorLayout.LayoutParams)content.getLayoutParams();
        body.setBehavior(value?null:new AppBarLayout.ScrollingViewBehavior());content.setLayoutParams(body);
        if(value)offset=0;
        apply();
    }
    static boolean hidden(View child){for(android.view.ViewParent parent=child.getParent();parent!=null;parent=parent.getParent())if(parent instanceof BrowseHeader)return ((BrowseHeader)parent).offset<0;return false;}
    void reveal(){appBar.setExpanded(true,true);}
    void allow(boolean value){if(allowed==value)return;allowed=value;apply();}
    private void apply(){headerParams.setScrollFlags(!search&&allowed?AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL|AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS|AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP:0);header.setLayoutParams(headerParams);if(!search&&!allowed)appBar.setExpanded(true,false);requestLayout();}
}
