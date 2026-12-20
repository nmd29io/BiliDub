package io.nmd29.wvttsbridge;
import android.app.*;
import android.content.*;
import android.graphics.drawable.ColorDrawable;
import android.text.*;
import android.text.style.BackgroundColorSpan;
import android.view.*;
import android.widget.*;
import java.util.*;

/** One popup and one highlighted span, never one View per word. */
final class TranscriptWordPopup {
    private final Activity host;
    private final TextView anchor,phrase,source;
    private final WordSelection selection;
    private final EditText replacement;
    private final PopupWindow window;
    private final View.OnAttachStateChangeListener anchorState=new View.OnAttachStateChangeListener(){
        public void onViewAttachedToWindow(View v){}
        public void onViewDetachedFromWindow(View v){dismiss();}
    };
    private final Button growLeft,shrinkLeft,shrinkRight,growRight,remove;
    private final Runnable changed,closed;
    private Map<String,String> matches=Collections.emptyMap();
    private String key;
    TranscriptWordPopup(Activity a,TextView anchor,WordSelection selection,Runnable changed,Runnable closed){
        host=a;this.anchor=anchor;this.selection=selection;this.changed=changed;this.closed=closed;
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);box.setPadding(dp(12),dp(10),dp(12),dp(8));
        box.setBackground(UiStyle.rounded(a,UiStyle.bg(a),12));box.setFocusableInTouchMode(true);
        phrase=new TextView(a);phrase.setMaxLines(3);phrase.setEllipsize(android.text.TextUtils.TruncateAt.END);phrase.setTextSize(17);phrase.setGravity(Gravity.CENTER);phrase.setTypeface(null,android.graphics.Typeface.BOLD);box.addView(phrase,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout steps=new LinearLayout(a);box.addView(steps,new LinearLayout.LayoutParams(-1,dp(48)));
        growLeft=button(steps,"← +","Mở rộng trái",()->{selection.expandLeft();refresh();});
        shrinkLeft=button(steps,"→ −","Thu hẹp trái",()->{selection.shrinkLeft();refresh();});
        shrinkRight=button(steps,"− ←","Thu hẹp phải",()->{selection.shrinkRight();refresh();});
        growRight=button(steps,"+ →","Mở rộng phải",()->{selection.expandRight();refresh();});
        source=new TextView(a);source.setTextSize(12);box.addView(source);
        replacement=new EditText(a);replacement.setSingleLine(true);replacement.setHint("Thay bằng");replacement.setFilters(new InputFilter[]{new InputFilter.LengthFilter(250)});box.addView(replacement,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout actions=new LinearLayout(a);box.addView(actions,new LinearLayout.LayoutParams(-1,dp(48)));
        button(actions,"Thay thế","Lưu từ thay thế",this::saveReplacement);
        button(actions,"Bỏ đọc","Bỏ đọc cụm từ",()->{if(SpeechTextOptions.save(host,key,null,true,false,changed))dismiss();});
        button(actions,"Sao chép","Sao chép cụm từ",()->{((android.content.ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("BiliDub",selection.phrase()));dismiss();});
        remove=new Button(a);remove.setText("Xóa quy tắc");remove.setAllCaps(false);remove.setOnClickListener(v->removeRule());box.addView(remove,new LinearLayout.LayoutParams(-1,dp(44)));
        // Do not use a dropdown anchored to a ListView row: bottom rows can overshoot the window.
        ScrollView scroll=new ScrollView(a){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                android.graphics.Rect frame=new android.graphics.Rect();anchor.getWindowVisibleDisplayFrame(frame);
                int available=Math.max(dp(96),frame.height()-dp(24));
                int mode=View.MeasureSpec.getMode(heightSpec);
                if(mode!=View.MeasureSpec.UNSPECIFIED)available=Math.min(available,View.MeasureSpec.getSize(heightSpec));
                super.onMeasure(widthSpec,View.MeasureSpec.makeMeasureSpec(available,View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);scroll.setBackground(UiStyle.rounded(a,UiStyle.bg(a),12));scroll.addView(box,new ScrollView.LayoutParams(-1,-2));
        android.graphics.Rect viewport=new android.graphics.Rect();anchor.getWindowVisibleDisplayFrame(viewport);
        int width=Math.max(1,Math.min(dp(420),viewport.width()-dp(24)));
        window=new PopupWindow(scroll,width,-2,true);window.setClippingEnabled(true);
        window.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));window.setElevation(dp(8));window.setOutsideTouchable(true);window.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.setOnDismissListener(()->{anchor.removeOnAttachStateChangeListener(anchorState);if(selection.text.contentEquals(anchor.getText()))anchor.setText(selection.text);closed.run();});
        refresh();box.requestFocus();
    }
    void show(){
        window.showAtLocation(anchor.getRootView(),Gravity.CENTER,0,0);
        anchor.addOnAttachStateChangeListener(anchorState);
    }
    void dismiss(){window.dismiss();}
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(LinearLayout row,String title,String description,Runnable action){
        Button b=new Button(host);b.setText(title);b.setAllCaps(false);b.setTextSize(13);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setContentDescription(description);b.setOnClickListener(v->action.run());
        row.addView(b,new LinearLayout.LayoutParams(0,-1,1));return b;
    }
    private void refresh(){
        key=SpeechTextRules.norm(selection.phrase());phrase.setText(selection.phrase());
        SpannableString span=new SpannableString(selection.text);span.setSpan(new BackgroundColorSpan(0x6651C5AD),selection.start(),selection.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);anchor.setText(span);
        growLeft.setEnabled(selection.canExpandLeft());growRight.setEnabled(selection.canExpandRight());shrinkLeft.setEnabled(selection.canShrink());shrinkRight.setEnabled(selection.canShrink());
        matches=SpeechTextOptions.matches(host,key);boolean omitted=SpeechTextOptions.omitted(host,key);
        String first=matches.size()==1?matches.keySet().iterator().next():null;
        replacement.setText(first==null?"":matches.get(first));
        source.setText(first!=null?"Quy tắc: "+first:matches.size()>1?"Có nhiều quy tắc khớp":omitted?"Đang bỏ đọc":"");
        source.setVisibility(source.length()==0?View.GONE:View.VISIBLE);
        remove.setVisibility(omitted||!matches.isEmpty()?View.VISIBLE:View.GONE);
    }
    private void saveReplacement(){
        String value=replacement.getText().toString();
        if(matches.isEmpty()){if(SpeechTextOptions.save(host,key,value,false,false,changed))dismiss();return;}
        if(matches.size()==1){if(SpeechTextOptions.save(host,matches.keySet().iterator().next(),value,false,false,changed))dismiss();return;}
        String[] keys=matches.keySet().toArray(new String[0]);
        new AlertDialog.Builder(host).setTitle("Chọn quy tắc cần sửa").setItems(keys,(d,i)->{if(SpeechTextOptions.save(host,keys[i],value,false,false,changed))dismiss();}).setNegativeButton("Hủy",null).show();
    }
    private void removeRule(){
        List<String> names=new ArrayList<>(),keys=new ArrayList<>();
        boolean omitted=SpeechTextOptions.omitted(host,key);if(omitted){names.add("Bỏ đọc: "+key);keys.add(key);}
        for(String k:matches.keySet()){names.add("Thay thế: "+k);keys.add(k);}
        if(names.size()==1){if(SpeechTextOptions.save(host,keys.get(0),null,omitted,true,changed))dismiss();return;}
        new AlertDialog.Builder(host).setTitle("Xóa quy tắc").setItems(names.toArray(new String[0]),(d,i)->{if(SpeechTextOptions.save(host,keys.get(i),null,omitted&&i==0,true,changed))dismiss();}).setNegativeButton("Hủy",null).show();
    }
}
