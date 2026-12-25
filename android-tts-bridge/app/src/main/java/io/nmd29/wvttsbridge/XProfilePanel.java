package io.nmd29.wvttsbridge;

import android.app.Activity;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Public profile video feed, independent of Bilibili account/cache and active player. */
final class XProfilePanel {
    final LinearLayout view;
    private final Activity host;
    private final EditText handle;
    private final TextView status;
    private final Button more;
    private final ListView list;
    private final ArrayAdapter<String> adapter;
    private final ArrayList<XMetadata.Entry> entries=new ArrayList<>();
    private final HashSet<String> seen=new HashSet<>();
    private XSource job;
    private int generation;
    private String current="",cursor="";
    private boolean active;
    XProfilePanel(Activity a,Consumer<String> open){
        host=a;view=new LinearLayout(a);view.setOrientation(1);view.setPadding(dp(12),0,dp(12),dp(4));view.setBackgroundColor(UiStyle.bg(a));
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
        handle=new EditText(a);handle.setSingleLine(true);handle.setTextSize(15);handle.setHint("@tài_khoản X");handle.setImeOptions(EditorInfo.IME_ACTION_SEARCH);row.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        Button search=button("Xem video",this::search);row.addView(search);view.addView(row);
        handle.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEARCH){search();return true;}return false;});
        status=new TextView(a);status.setTextSize(13);status.setPadding(dp(5),dp(6),dp(5),dp(6));status.setText("Video công khai qua FxEmbed · tìm theo @tài khoản");view.addView(status);
        list=new ListView(a);list.setNestedScrollingEnabled(true);list.setDividerHeight(dp(1));
        more=button("Tải thêm",()->load(false));more.setVisibility(View.GONE);list.addFooterView(more,null,false);
        adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id)->{if(i>=0&&i<entries.size())open.accept(entries.get(i).url);});
        view.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }
    private int dp(int n){return UiStyle.dp(host,n);}
    private Button button(String label,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(label);b.setOnClickListener(v->action.run());return b;}
    void focus(){handle.requestFocus();handle.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(handle,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    void inset(int px){list.setClipToPadding(false);list.setPadding(0,0,0,px);}
    void resume(){active=true;}
    void suspend(){active=false;if(job!=null){cancel();status.setText(entries.isEmpty()?"Đã dừng tải · nhấn Xem video để thử lại":"Đã dừng tải thêm");more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);}}
    void close(){suspend();}
    private void cancel(){generation++;XSource previous=job;job=null;if(previous!=null)previous.close();}
    private void search(){
        String name=handle.getText().toString().trim();if(name.startsWith("@"))name=name.substring(1);
        if(!name.matches("[A-Za-z0-9_]{1,15}")){handle.setError("Nhập @tài khoản X hợp lệ");return;}
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(handle.getWindowToken(),0);
        handle.clearFocus();current=name;load(true);
    }
    private void load(boolean reset){
        if(!active||current.isEmpty()||!reset&&cursor.isEmpty())return;
        cancel();if(reset){entries.clear();seen.clear();adapter.clear();cursor="";}
        int request=generation;String name=current,next=cursor;
        XSource source=new XSource();job=source;more.setVisibility(View.GONE);status.setText("Đang tải video công khai…");
        new Thread(()->{
            try(XSource ignored=source){
                XMetadata.Page page=source.profile(name,next);
                host.runOnUiThread(()->{
                    if(!active||generation!=request)return;job=null;
                    for(XMetadata.Entry item:page.entries)if(entries.size()<500&&seen.add(item.url)){entries.add(item);adapter.add(item.label());}
                    cursor=entries.size()>=500||next.equals(page.cursor)?"":page.cursor;
                    status.setText(entries.size()+" video · @"+name+(page.entries.isEmpty()?" · trang này không có MP4":""));more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!active||generation!=request)return;job=null;
                String detail=e.getMessage();status.setText("X · chưa tải được feed · "+(detail!=null&&detail.startsWith("FxEmbed · ")?detail:e.getClass().getSimpleName()));more.setVisibility(cursor.isEmpty()?View.GONE:View.VISIBLE);
            });}
        },"x-profile").start();
    }
}
