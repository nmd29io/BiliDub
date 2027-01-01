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
import androidx.recyclerview.widget.GridLayoutManager;
import com.google.android.material.button.MaterialButton;
import io.nmd29.wvttsbridge.shell.UiStyle;
import io.nmd29.wvttsbridge.settings.SettingsUi;
/** Material components only; lifecycle guard shared with the single player activity. */
public final class UiDialogs {
    public static MaterialAlertDialogBuilder alert(Activity owner){
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(UiStyle.dialogContext(owner)){
            @Override public AlertDialog show(){AlertDialog dialog=create();UiStyle.show(owner,dialog);return dialog;}
        };
        android.graphics.drawable.Drawable background=builder.getBackground();
        if(background instanceof com.google.android.material.shape.MaterialShapeDrawable){
            com.google.android.material.shape.MaterialShapeDrawable shape=(com.google.android.material.shape.MaterialShapeDrawable)background.mutate();
            shape.setFillColor(android.content.res.ColorStateList.valueOf(UiStyle.surface(owner)));builder.setBackground(shape);
        }
        return builder;
    }
    /** Long configuration pages use a full-window native Material form, not a nested sheet. */
    public static MaterialAlertDialogBuilder form(Activity owner){
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(UiStyle.dialogContext(owner),io.nmd29.wvttsbridge.R.style.BiliSettingsForm){
            private CharSequence title="";
            @Override public MaterialAlertDialogBuilder setTitle(CharSequence value){title=value;return super.setTitle(value);}
            @Override public MaterialAlertDialogBuilder setTitle(int resId){return setTitle(owner.getText(resId));}
            @Override public MaterialAlertDialogBuilder setView(View view){SettingsUi.prepareContent(view);return super.setView(view);}
            @Override public AlertDialog create(){
                AlertDialog[] ref=new AlertDialog[1];
                setCustomTitle(SettingsUi.toolbar(owner,title==null?"":title.toString(),()->{if(ref[0]!=null)ref[0].cancel();}));
                AlertDialog dialog=super.create();ref[0]=dialog;
                // The window must have its final geometry before its first visible frame.
                Window w=dialog.getWindow();
                if(w!=null){
                    int bg=UiStyle.bg(owner);
                    w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
                    w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
                    w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                    w.setStatusBarColor(bg);w.setNavigationBarColor(bg);
                    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w,true);
                    androidx.core.view.WindowInsetsControllerCompat bars=androidx.core.view.WindowCompat.getInsetsController(w,w.getDecorView());
                    bars.setAppearanceLightStatusBars(!UiStyle.dark(owner));bars.setAppearanceLightNavigationBars(!UiStyle.dark(owner));
                    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
                return dialog;
            }
            @Override public AlertDialog show(){AlertDialog d=create();UiStyle.show(owner,d);return d;}
        };
        return builder.setBackgroundInsetStart(0).setBackgroundInsetEnd(0).setBackgroundInsetTop(0).setBackgroundInsetBottom(0);
    }
    public static boolean show(Activity owner,android.app.Dialog dialog){return UiStyle.show(owner,dialog);}
    /** One cancellable Material download dialog; the caller still owns the task and its mutations. */
    public static final class DownloadProgress {
        public final AlertDialog dialog;
        private final Activity owner;
        private final Runnable cancel;
        private final TextView status;
        private final com.google.android.material.progressindicator.LinearProgressIndicator bar;
        private DownloadProgress(Activity owner,CharSequence title,CharSequence initial,boolean indeterminate,Runnable cancel){
            this.owner=owner;this.cancel=cancel;
            LinearLayout box=new LinearLayout(UiStyle.material(owner));box.setOrientation(LinearLayout.VERTICAL);
            int p=UiStyle.dp(owner,22),v=UiStyle.dp(owner,12);box.setPadding(p,v,p,v);
            status=UiStyle.textView(box.getContext());status.setTextSize(14);status.setText(initial);box.addView(status);
            bar=new com.google.android.material.progressindicator.LinearProgressIndicator(box.getContext());
            UiStyle.tintWidget(bar);bar.setMax(1000);bar.setIndeterminate(indeterminate);
            box.addView(bar,new LinearLayout.LayoutParams(-1,-2));
            dialog=UiDialogs.alert(owner).setTitle(title).setView(box).setCancelable(false).setNegativeButton("Hủy tải",null).create();
        }
        public void show(){
            if(!UiDialogs.show(owner,dialog)){cancel.run();return;}
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
                cancel.run();status.setText("Đang hủy…");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            });
        }
        public void update(long bytes,long total,CharSequence message){
            if(!dialog.isShowing())return;
            bar.setIndeterminate(total<=0);
            if(total>0)bar.setProgress((int)Math.max(0,Math.min(1000,bytes*1000d/total)));
            if(message!=null)status.setText(message);
        }
    }
    public static DownloadProgress downloadProgress(Activity owner,CharSequence title,CharSequence initial,boolean indeterminate,Runnable cancel){
        return new DownloadProgress(owner,title,initial,indeterminate,cancel);
    }
    public static BottomSheetDialog sheet(Activity owner,String title,View view,CharSequence close){
        return sheet(owner,title,view,close,Integer.MAX_VALUE);
    }
    public static BottomSheetDialog sheet(Activity owner,String title,View view,CharSequence close,int desiredHeightDp){
        return sheet(owner,title,view,close,desiredHeightDp,null,null);
    }
    private static BottomSheetDialog sheet(Activity owner,String title,View view,CharSequence close,int desiredHeightDp,String refreshLabel,DialogInterface.OnClickListener refresh){
        BottomSheetDialog dialog=new BottomSheetDialog(UiStyle.dialogContext(owner));
        LinearLayout root=new LinearLayout(dialog.getContext());root.setOrientation(LinearLayout.VERTICAL);
        root.addView(new BottomSheetDragHandleView(dialog.getContext()),new LinearLayout.LayoutParams(-1,UiStyle.dp(owner,24)));
        if(title!=null&&!title.isEmpty()){TextView heading=UiStyle.textView(dialog.getContext());heading.setText(title);heading.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall);heading.setTextColor(UiStyle.text(owner));int p=UiStyle.dp(owner,20);heading.setPadding(p,p/2,p,p/2);LinearLayout header=new LinearLayout(dialog.getContext());header.setGravity(Gravity.CENTER_VERTICAL);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));if(refresh!=null){PlayerIconButton icon=new PlayerIconButton(dialog.getContext(),PlayerIconButton.REFRESH,refreshLabel);icon.setTextColor(UiStyle.accent(owner));icon.setOnClickListener(v->{dialog.dismiss();refresh.onClick(dialog,DialogInterface.BUTTON_NEUTRAL);});header.addView(icon,new LinearLayout.LayoutParams(UiStyle.dp(owner,48),UiStyle.dp(owner,48)));}root.addView(header);}
        root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        if(close!=null){MaterialButton b=UiStyle.textAction(dialog.getContext());b.setText(close);b.setOnClickListener(v->dialog.dismiss());root.addView(b);}
        int max=(int)(owner.getResources().getDisplayMetrics().heightPixels*.78f);
        if(desiredHeightDp!=Integer.MAX_VALUE)max=Math.min(max,UiStyle.dp(owner,desiredHeightDp));
        root.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1,-2));dialog.setContentView(root);View sheet=dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);if(sheet!=null)sheet.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiStyle.surface(owner)));Window w=dialog.getWindow();if(w!=null){w.setNavigationBarColor(UiStyle.surface(owner));androidx.core.view.WindowCompat.getInsetsController(w,w.getDecorView()).setAppearanceLightNavigationBars(!UiStyle.dark(owner));}dialog.getBehavior().setMaxHeight(max);dialog.getBehavior().setFitToContents(true);dialog.getBehavior().setSkipCollapsed(true);dialog.getBehavior().setDraggableOnNestedScroll(false);dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        return dialog;
    }
    public static Menu menu(Activity owner){return new Menu(owner);}
    /** Content assembler only: the Material dialog owns gestures, state, insets, animation and theme. */
    public static final class Menu{
        private final Activity owner;private String title="";private CharSequence[] items=new CharSequence[0];private int selected=-1;private boolean choice,searchable;private String refreshLabel;private DialogInterface.OnClickListener refresh;private int columns=1;private String[] symbols=new String[0];private DialogInterface.OnClickListener listener,preview;private DialogInterface.OnDismissListener dismiss;
        private final java.util.List<CharSequence> labels=new java.util.ArrayList<>();private final java.util.List<DialogInterface.OnClickListener> actions=new java.util.ArrayList<>();private final java.util.List<Integer> which=new java.util.ArrayList<>();
        Menu(Activity owner){this.owner=owner;}
        public Menu setTitle(CharSequence s){title=s==null?"":s.toString();return this;}
        public Menu setItems(CharSequence[] values,DialogInterface.OnClickListener run){items=values;listener=run;choice=false;return this;}
        public Menu setSingleChoiceItems(CharSequence[] values,int checked,DialogInterface.OnClickListener run){items=values;selected=checked;choice=true;listener=run;return this;}
        public Menu refreshAction(String label,DialogInterface.OnClickListener action){refreshLabel=label;refresh=action;return this;}
        public Menu columns(int count){columns=Math.max(1,count);return this;}
        public Menu symbols(String... ids){symbols=ids;return this;}
        public Menu searchable(boolean enabled){searchable=enabled;return this;}
        public Menu previewAction(DialogInterface.OnClickListener listener){preview=listener;return this;}
        private Menu button(CharSequence label,int id,DialogInterface.OnClickListener action){if(action==null&&id==DialogInterface.BUTTON_NEGATIVE&&("Đóng".contentEquals(label)||"Xong".contentEquals(label)))return this;labels.add(label);actions.add(action);which.add(id);return this;}
        public Menu setNegativeButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_NEGATIVE,action);}
        public Menu setNeutralButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_NEUTRAL,action);}
        public Menu setPositiveButton(CharSequence label,DialogInterface.OnClickListener action){return button(label,DialogInterface.BUTTON_POSITIVE,action);}
        public Menu setOnDismissListener(DialogInterface.OnDismissListener l){dismiss=l;return this;}
        public BottomSheetDialog show(){
            Context c=UiStyle.dialogContext(owner);LinearLayout box=new LinearLayout(c);box.setOrientation(LinearLayout.VERTICAL);
            EditText filter=null;
            if(searchable){filter=UiStyle.input(c);filter.setTextSize(15);filter.setSingleLine(true);filter.setHint("Tìm kiếm");UiStyle.field(filter);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.setMargins(UiStyle.dp(c,16),0,UiStyle.dp(c,16),UiStyle.dp(c,8));box.addView(UiStyle.clearableSearch(filter),fp);}
            if(preview!=null){TextView hint=UiStyle.textView(c);hint.setText("Nút phát: chọn giọng và nghe thử");hint.setTextColor(UiStyle.secondary(c));hint.setTextSize(12);hint.setPadding(UiStyle.dp(c,20),0,UiStyle.dp(c,20),UiStyle.dp(c,6));box.addView(hint);}
            RecyclerView list=new RecyclerView(c);list.setLayoutManager(columns==1?new LinearLayoutManager(c):new GridLayoutManager(c,columns));list.setPadding(UiStyle.dp(c,12),0,UiStyle.dp(c,12),UiStyle.dp(c,8));list.setClipToPadding(false);
            box.addView(list,new LinearLayout.LayoutParams(-1,0,1));LinearLayout footer=new LinearLayout(c);footer.setGravity(Gravity.END);box.addView(footer);
            int desired=Integer.MAX_VALUE;
            BottomSheetDialog dialog=sheet(owner,title,box,null,desired,refreshLabel,refresh);
            java.util.ArrayList<Integer> visible=new java.util.ArrayList<>();for(int i=0;i<items.length;i++)visible.add(i);
            RecyclerView.Adapter<Row> adapter=new RecyclerView.Adapter<Row>(){
                public int getItemCount(){return visible.size();}
                public Row onCreateViewHolder(ViewGroup parent,int type){
                    SettingsUi.MenuCard row=new SettingsUi.MenuCard(c,columns>1);
                    LinearLayout line=new LinearLayout(c);line.setGravity(Gravity.CENTER_VERTICAL);
                    RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-1,-2);lp.setMargins(UiStyle.dp(c,4),0,UiStyle.dp(c,4),UiStyle.dp(c,8));line.setLayoutParams(lp);line.addView(row,new LinearLayout.LayoutParams(0,-2,1));
                    if(preview==null)return new Row(line,row,null);
                    PlayerIconButton play=new PlayerIconButton(c,PlayerIconButton.PLAY,"Nghe thử");play.setTextColor(UiStyle.accent(c));play.setBackground(UiStyle.ripple(c,android.graphics.Color.TRANSPARENT,20));line.addView(play,new LinearLayout.LayoutParams(UiStyle.dp(c,48),UiStyle.dp(c,48)));return new Row(line,row,play);
                }
                public void onBindViewHolder(Row h,int i){
                    int original=visible.get(i);SettingsUi.MenuCard row=h.label;String name=items[original].toString();String detail="";int sep=name.indexOf(" · ");if(sep>=0){detail=name.substring(sep+3);name=name.substring(0,sep);}
                    row.bind(name,detail,original<symbols.length?symbols[original]:null,choice,original==selected,()->{});
                    row.setOnClickListener(v->{int index=h.getBindingAdapterPosition();if(index==RecyclerView.NO_POSITION)return;int item=visible.get(index);if(choice){int old=visible.indexOf(selected);selected=item;if(old>=0)notifyItemChanged(old);notifyItemChanged(index);}else dialog.dismiss();if(listener!=null)listener.onClick(dialog,item);});
                    if(h.play!=null){h.play.setContentDescription("Chọn và nghe thử "+items[original]);h.play.setTooltipText(h.play.getContentDescription());h.play.setOnClickListener(v->{int index=h.getBindingAdapterPosition();if(index!=RecyclerView.NO_POSITION)preview.onClick(dialog,visible.get(index));});}
                }
            };list.setAdapter(adapter);
            if(filter!=null)filter.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int st,int count,int after){}
                public void onTextChanged(CharSequence s,int st,int before,int count){String q=s.toString().trim().toLowerCase(java.util.Locale.ROOT);visible.clear();for(int i=0;i<items.length;i++)if(items[i].toString().toLowerCase(java.util.Locale.ROOT).contains(q))visible.add(i);adapter.notifyDataSetChanged();}
                public void afterTextChanged(android.text.Editable e){}
            });
            box.setFocusableInTouchMode(true);box.requestFocus();
            for(int i=0;i<labels.size();i++){final int k=i;MaterialButton b=UiStyle.textAction(c);b.setText(labels.get(i));b.setTextColor(UiStyle.accent(c));footer.addView(b);b.setOnClickListener(v->{dialog.dismiss();if(actions.get(k)!=null)actions.get(k).onClick(dialog,which.get(k));});}
            if(dismiss!=null)dialog.setOnDismissListener(dismiss);UiStyle.show(owner,dialog);return dialog;
        }
        private static final class Row extends RecyclerView.ViewHolder{final SettingsUi.MenuCard label;final PlayerIconButton play;Row(View v,SettingsUi.MenuCard label,PlayerIconButton play){super(v);this.label=label;this.play=play;}}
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
