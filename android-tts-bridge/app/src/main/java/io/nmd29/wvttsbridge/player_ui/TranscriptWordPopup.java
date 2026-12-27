package io.nmd29.wvttsbridge.player_ui;

import io.nmd29.wvttsbridge.narration.SpeechTextOptions;
import io.nmd29.wvttsbridge.narration.SpeechTextRules;
import io.nmd29.wvttsbridge.shell.TextActions;
import io.nmd29.wvttsbridge.shell.UiStyle;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;

/** One anchored toolbar; selection handles are presentation-only drawables on the existing TextView. */
final class TranscriptWordPopup {
    private final Activity host;
    private final TextView anchor;
    private final WordSelection selection;
    private final CharSequence original;
    private final EditText replacement;
    private final PopupWindow window;
    private final Button remove;
    private final SpeechTextRules.Mark mark;
    private final Runnable changed,closed;
    private final GradientDrawable leftHandle=new GradientDrawable(),rightHandle=new GradientDrawable();
    private final Rect leftHit=new Rect(),rightHit=new Rect();
    private int drag, width,x,y;
    private final View.OnAttachStateChangeListener anchorState=new View.OnAttachStateChangeListener(){
        public void onViewAttachedToWindow(View v){}
        public void onViewDetachedFromWindow(View v){dismiss();}
    };
    TranscriptWordPopup(Activity a,TextView anchor,WordSelection selection,SpeechTextRules.Mark mark,Runnable changed,Runnable closed){
        host=a;this.anchor=anchor;this.selection=selection;this.mark=mark;this.changed=changed;this.closed=closed;original=anchor.getText();
        LinearLayout box=new LinearLayout(a);box.setGravity(Gravity.CENTER_VERTICAL);box.setPadding(dp(5),dp(3),dp(5),dp(3));
        box.setBackground(UiStyle.rounded(a,UiStyle.bg(a),10));box.setFocusableInTouchMode(true);
        replacement=new EditText(a);replacement.setSingleLine(true);replacement.setTextSize(15);replacement.setHint("Thay bằng…");replacement.setFilters(new InputFilter[]{new InputFilter.LengthFilter(250)});
        if(mark!=null&&!mark.omission)replacement.setText(mark.value);
        box.addView(replacement,new LinearLayout.LayoutParams(0,dp(42),1));
        button(box,"✓","Lưu thay thế",()->save(false,false));
        button(box,"⊘","Bỏ đọc",()->save(true,false));
        remove=button(box,"↶","Hủy quy tắc",()->save(mark!=null&&mark.omission,true));remove.setVisibility(mark==null?View.GONE:View.VISIBLE);
        LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(UiStyle.rounded(a,UiStyle.bg(a),10));
        LinearLayout actions=new LinearLayout(a);panel.addView(actions);panel.addView(box);
        for(int i=0;i<2;i++){
            final boolean copy=i==0;
            Button b=new Button(a);b.setText(copy?"Sao chép":"Tra từ");b.setAllCaps(false);
            b.setOnClickListener(v->{String text=selection.phrase();dismiss();if(copy)TextActions.copy(a,text);else TextActions.lookup(a,text);});
            actions.addView(b,new LinearLayout.LayoutParams(0,dp(44),1));
        }
        window=new PopupWindow(panel,dp(280),dp(92),false);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setElevation(dp(8));window.setClippingEnabled(true);
        window.setOutsideTouchable(false);window.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        replacement.setOnTouchListener((v,e)->{if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&!window.isFocusable()){window.setFocusable(true);window.setOutsideTouchable(true);window.update();replacement.requestFocus();}return false;});
        window.setOnDismissListener(()->{anchor.removeOnAttachStateChangeListener(anchorState);anchor.getOverlay().remove(leftHandle);anchor.getOverlay().remove(rightHandle);anchor.setText(original);closed.run();});
        for(GradientDrawable d:new GradientDrawable[]{leftHandle,rightHandle}){d.setShape(GradientDrawable.OVAL);d.setColor(UiStyle.accent(a));}
        refresh();box.requestFocus();
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(LinearLayout row,String title,String description,Runnable action){Button b=new Button(host);b.setText(title);b.setAllCaps(false);b.setTextSize(19);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setContentDescription(description);b.setTooltipText(description);b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(dp(42),dp(42)));return b;}
    private void save(boolean omission,boolean remove){
        String key=mark==null?SpeechTextRules.norm(selection.phrase()):mark.key;
        if(SpeechTextOptions.editMarked(host,key,replacement.getText().toString(),omission,remove,mark,changed))dismiss();
    }
    void show(){position();window.showAtLocation(anchor.getRootView(),Gravity.TOP|Gravity.LEFT,x,y);anchor.addOnAttachStateChangeListener(anchorState);}
    void dismiss(){window.dismiss();}
    private void refresh(){
        SpannableString span=new SpannableString(original);span.setSpan(new BackgroundColorSpan(0x9951C5AD),selection.start(),selection.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);anchor.setText(span);
        if(mark==null){anchor.post(()->{if(window.isShowing()){position();window.update(x,y,width,dp(92));}});}
    }
    private void handle(GradientDrawable d,Rect hit,int offset,boolean end){
        Layout l=anchor.getLayout();int line=l.getLineForOffset(Math.max(0,offset-(end?1:0)));
        int cx=Math.round(l.getPrimaryHorizontal(offset))+anchor.getTotalPaddingLeft(),cy=l.getLineBottom(line)+anchor.getTotalPaddingTop()-dp(5);
        int r=dp(6);d.setBounds(cx-r,cy-r,cx+r,cy+r);hit.set(cx-dp(18),cy-dp(18),cx+dp(18),cy+dp(18));anchor.getOverlay().add(d);
    }
    private void position(){
        Layout l=anchor.getLayout();if(l==null)return;
        Rect frame=new Rect();anchor.getWindowVisibleDisplayFrame(frame);int[] at=new int[2];anchor.getLocationOnScreen(at);
        int line=l.getLineForOffset(selection.start());float px=l.getPrimaryHorizontal(selection.start()),end=l.getPrimaryHorizontal(selection.end());
        width=Math.max(dp(130),Math.min(dp(280),frame.width()-dp(16)));window.setWidth(width);
        x=Math.max(frame.left+dp(8),Math.min(frame.right-width-dp(8),at[0]+anchor.getTotalPaddingLeft()+Math.round((px+end)/2)-width/2));
        y=at[1]+anchor.getTotalPaddingTop()+l.getLineTop(line)-dp(96);
        if(y<frame.top)y=Math.min(frame.bottom-dp(92),at[1]+anchor.getTotalPaddingTop()+l.getLineBottom(line)+dp(4));
        if(mark==null){handle(leftHandle,leftHit,selection.start(),false);handle(rightHandle,rightHit,selection.end(),true);}
    }
    /** Activity dispatch lets handles consume their drag without turning the transcript into an editable field. */
    boolean touch(MotionEvent e){
        int a=e.getActionMasked();int[] at=new int[2];anchor.getLocationOnScreen(at);int px=Math.round(e.getRawX())-at[0],py=Math.round(e.getRawY())-at[1];
        if(a==MotionEvent.ACTION_DOWN){
            if(mark==null&&(leftHit.contains(px,py)||rightHit.contains(px,py))){drag=leftHit.contains(px,py)&&(!rightHit.contains(px,py)||Math.abs(px-leftHit.centerX())<Math.abs(px-rightHit.centerX()))?1:2;return true;}
            dismiss();return false;
        }
        if(drag==0)return false;
        if(a==MotionEvent.ACTION_MOVE){int offset=anchor.getOffsetForPosition(px,py);if(drag==1)selection.moveLeft(offset);else selection.moveRight(offset);refresh();position();window.update(x,y,width,dp(92));}
        if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL)drag=0;
        return true;
    }
}
