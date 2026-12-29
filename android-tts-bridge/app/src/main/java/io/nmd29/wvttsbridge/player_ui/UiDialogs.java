package io.nmd29.wvttsbridge.player_ui;
import android.app.Activity;
import android.content.DialogInterface;
import android.content.Context;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDragHandleView;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiStyle;
/** Material components only; lifecycle guard shared with the single player activity. */
public final class UiDialogs {
    public static MaterialAlertDialogBuilder alert(Activity owner){
        return new MaterialAlertDialogBuilder(UiStyle.material(owner)){
            @Override public AlertDialog show(){AlertDialog dialog=create();UiStyle.show(owner,dialog);return dialog;}
        };
    }
    /** Long configuration pages use a full-window native Material form, not a nested sheet. */
    public static MaterialAlertDialogBuilder form(Activity owner){
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(UiStyle.material(owner)){
            @Override public AlertDialog create(){
                AlertDialog dialog=super.create();
                dialog.setOnShowListener(d->{Window w=dialog.getWindow();if(w!=null){w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(UiStyle.bg(owner)));w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}});
                return dialog;
            }
            @Override public AlertDialog show(){AlertDialog d=create();UiStyle.show(owner,d);return d;}
        };
        return builder.setBackgroundInsetStart(0).setBackgroundInsetEnd(0).setBackgroundInsetTop(0).setBackgroundInsetBottom(0);
    }
    public static boolean show(Activity owner,android.app.Dialog dialog){return UiStyle.show(owner,dialog);}
    public static BottomSheetDialog sheet(Activity owner,String title,View view,CharSequence close){
        BottomSheetDialog dialog=new BottomSheetDialog(UiStyle.material(owner));
        LinearLayout root=new LinearLayout(dialog.getContext());root.setOrientation(LinearLayout.VERTICAL);
        root.addView(new BottomSheetDragHandleView(dialog.getContext()),new LinearLayout.LayoutParams(-1,UiStyle.dp(owner,24)));
        if(title!=null&&!title.isEmpty()){TextView heading=new TextView(dialog.getContext());heading.setText(title);heading.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall);int p=UiStyle.dp(owner,20);heading.setPadding(p,p/2,p,p/2);root.addView(heading);}
        root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        if(close!=null){MaterialButton b=new MaterialButton(dialog.getContext(),null,android.R.attr.borderlessButtonStyle);b.setText(close);b.setOnClickListener(v->dialog.dismiss());root.addView(b);}
        int max=(int)(owner.getResources().getDisplayMetrics().heightPixels*.78f);root.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1,max));dialog.setContentView(root);dialog.getBehavior().setMaxHeight(max);dialog.getBehavior().setFitToContents(true);dialog.getBehavior().setSkipCollapsed(true);dialog.getBehavior().setDraggableOnNestedScroll(false);dialog.setOnShowListener(d->dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED));
        return dialog;
    }
    public static Menu menu(Activity owner){return new Menu(owner);}
    /** Content assembler only: the Material dialog owns gestures, state, insets, animation and theme. */
    public static final class Menu{
        private final Activity owner;private String title="";private CharSequence[] items=new CharSequence[0];private int selected=-1;private boolean choice;private DialogInterface.OnClickListener listener;private DialogInterface.OnDismissListener dismiss;
        private final java.util.List<CharSequence> labels=new java.util.ArrayList<>();private final java.util.List<DialogInterface.OnClickListener> actions=new java.util.ArrayList<>();private final java.util.List<Integer> which=new java.util.ArrayList<>();
        Menu(Activity owner){this.owner=owner;}
        public Menu setTitle(CharSequence s){title=s==null?"":s.toString();return this;}
        public Menu setItems(CharSequence[] values,DialogInterface.OnClickListener run){items=values;listener=run;choice=false;return this;}
        public Menu setSingleChoiceItems(CharSequence[] values,int checked,DialogInterface.OnClickListener run){items=values;selected=checked;choice=true;listener=run;return this;}
        private Menu button(CharSequence label,int id,DialogInterface.OnClickListener action){labels.add(label);actions.add(action);which.add(id);return this;}
        public Menu setNegativeButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_NEGATIVE,action);}
        public Menu setNeutralButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_NEUTRAL,action);}
        public Menu setPositiveButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_POSITIVE,action);}
        public Menu setOnDismissListener(DialogInterface.OnDismissListener l){dismiss=l;return this;}
        public BottomSheetDialog show(){
            Context c=UiStyle.material(owner);LinearLayout box=new LinearLayout(c);box.setOrientation(LinearLayout.VERTICAL);
            RecyclerView list=new RecyclerView(c);list.setLayoutManager(new LinearLayoutManager(c));
            box.addView(list,new LinearLayout.LayoutParams(-1,0,1));LinearLayout footer=new LinearLayout(c);footer.setGravity(Gravity.END);box.addView(footer);
            BottomSheetDialog dialog=sheet(owner,title,box,null);
            int desired=UiStyle.dp(owner,Math.min(720,Math.max(150,items.length*52+128)));int max=Math.min(desired,(int)(owner.getResources().getDisplayMetrics().heightPixels*.78f));dialog.getBehavior().setMaxHeight(max);
            list.setAdapter(new RecyclerView.Adapter<Row>(){
                public int getItemCount(){return items.length;}
                public Row onCreateViewHolder(ViewGroup parent,int type){TextView row=choice?new MaterialRadioButton(c):new TextView(c);row.setTextSize(16);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(UiStyle.dp(c,20),0,UiStyle.dp(c,20),0);row.setMinimumHeight(UiStyle.dp(c,52));row.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));return new Row(row);}
                public void onBindViewHolder(Row h,int i){TextView row=(TextView)h.itemView;row.setText(items[i]);if(row instanceof MaterialRadioButton)((MaterialRadioButton)row).setChecked(i==selected);row.setOnClickListener(v->{int index=h.getBindingAdapterPosition();if(index==RecyclerView.NO_POSITION)return;if(choice){int old=selected;selected=index;if(old>=0)notifyItemChanged(old);notifyItemChanged(index);}else dialog.dismiss();if(listener!=null)listener.onClick(dialog,index);});}
            });
            for(int i=0;i<labels.size();i++){final int k=i;MaterialButton b=new MaterialButton(c,null,android.R.attr.borderlessButtonStyle);b.setText(labels.get(i));footer.addView(b);b.setOnClickListener(v->{dialog.dismiss();if(actions.get(k)!=null)actions.get(k).onClick(dialog,which.get(k));});}
            if(dismiss!=null)dialog.setOnDismissListener(dismiss);UiStyle.show(owner,dialog);return dialog;
        }
        private static final class Row extends RecyclerView.ViewHolder{Row(View v){super(v);}}
    }
    public static void quickSwitch(android.view.View control,java.util.function.IntConsumer switchBy){
        final float threshold=28*control.getResources().getDisplayMetrics().density;
        control.setOnTouchListener(new android.view.View.OnTouchListener(){float x,y;boolean swipe,cancelled;
            public boolean onTouch(android.view.View v,android.view.MotionEvent e){
                int action=e.getActionMasked();
                if(action==android.view.MotionEvent.ACTION_DOWN){x=e.getRawX();y=e.getRawY();swipe=cancelled=false;if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(true);return false;}
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                if(action==android.view.MotionEvent.ACTION_POINTER_DOWN){cancelled=true;cancel(v,e);return true;}
                if(action==android.view.MotionEvent.ACTION_MOVE){
                    if(!swipe&&!cancelled&&Math.abs(dy)>threshold*.4f&&Math.abs(dy)>Math.abs(dx)*1.3f){swipe=true;cancel(v,e);}
                    return swipe||cancelled;
                }
                if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
                    if(v.getParent()!=null)v.getParent().requestDisallowInterceptTouchEvent(false);
                    if(swipe&&!cancelled&&action==android.view.MotionEvent.ACTION_UP&&Math.abs(dy)>=threshold){v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);switchBy.accept(dy<0?1:-1);}
                    return swipe||cancelled;
                }return swipe||cancelled;
            }
            private void cancel(android.view.View v,android.view.MotionEvent e){v.cancelLongPress();android.view.MotionEvent cancel=android.view.MotionEvent.obtain(e);cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);v.onTouchEvent(cancel);cancel.recycle();v.setPressed(false);}
        });
    }
}
