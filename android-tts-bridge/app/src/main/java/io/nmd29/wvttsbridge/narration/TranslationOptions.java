package io.nmd29.wvttsbridge.narration;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.infrastructure.NetworkCleanup;
import io.nmd29.wvttsbridge.playback.PlaybackService;

import io.nmd29.wvttsbridge.R;
import android.app.*;
import android.widget.*;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;

public final class TranslationOptions {
    private static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static LinearLayout form(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(a,20),dp(a,8),dp(a,20),dp(a,12));return l;}
    private static ScrollView scroll(Activity a,LinearLayout l){ScrollView s=new ScrollView(a);s.addView(l);return s;}
    private static EditText field(Activity a,LinearLayout box,String label,String value,String hint,int type){com.google.android.material.textfield.TextInputLayout wrapper=new com.google.android.material.textfield.TextInputLayout(io.nmd29.wvttsbridge.shell.UiStyle.material(a));wrapper.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);wrapper.setHint(label);EditText e=new com.google.android.material.textfield.TextInputEditText(wrapper.getContext());e.setInputType(type);e.setHint(hint);e.setText(value);wrapper.addView(e,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(a,12);box.addView(wrapper,lp);return e;}
    public static void api(Activity a,boolean preset,Runnable changed){
        try{
            Settings s=Settings.load(a.getFilesDir());LinearLayout box=form(a);
            EditText name=field(a,box,"Tên bộ dịch",s.profileName(preset),"API tùy chỉnh",InputType.TYPE_CLASS_TEXT);
            EditText url=field(a,box,"Base URL",s.profileUrl(preset),"https://example.com/v1",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
            EditText model=field(a,box,"Model",s.profileModel(preset),"Nhập model hoặc chọn từ danh sách",InputType.TYPE_CLASS_TEXT);
            EditText key=field(a,box,"API key","","Để trống: giữ key nếu cùng endpoint",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            com.google.android.material.checkbox.MaterialCheckBox clear=new com.google.android.material.checkbox.MaterialCheckBox(io.nmd29.wvttsbridge.shell.UiStyle.material(a));clear.setText("Xóa key đã lưu / API không cần key");box.addView(clear);
            Button discover=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(a));discover.setText("Lấy danh sách model");box.addView(discover);
            EditText batch=field(a,box,"Số câu mỗi batch",String.valueOf(s.profileBatch(preset)),"1–32",InputType.TYPE_CLASS_NUMBER);
            TextView hint=new TextView(a);hint.setText("API chat/completions tương thích OpenAI. HTTPS hoặc HTTP localhost. Có thể nhập model thủ công.");box.addView(hint);
            AlertDialog d=UiDialogs.form(a).setTitle(preset?"Cấu hình Index Translate":"API tùy chỉnh").setView(scroll(a,box)).setPositiveButton("Lưu và dùng",null).setNeutralButton("Lưu và thử",null).setNegativeButton("Hủy",null).create();if(!UiDialogs.show(a,d))return;
            AtomicBoolean closed=new AtomicBoolean(false);
            AtomicReference<Call> active=new AtomicReference<>();
            d.setOnDismissListener(dialog->{closed.set(true);NetworkCleanup.cancel(active.get());});
            discover.setOnClickListener(v->{
                final String u=url.getText().toString().trim(),k=key.getText().toString().trim();
                final boolean noKey=clear.isChecked();
                try{Settings.modelsEndpoint(u);}catch(Exception e){hint.setText("Base URL không hợp lệ · "+e.getMessage());return;}
                discover.setEnabled(false);hint.setText("Đang lấy danh sách model…");
                new Thread(()->{
                    List<String> models=null;
                    String message="";
                    OkHttpClient client=ApiModels.client(u,s.apiDoh);Call call=null;
                    try{
                        String token=noKey?"":k.isEmpty()?ApiSecret.read(a,preset,u):k;
                        call=client.newCall(ApiModels.request(u,token));active.set(call);
                        if(closed.get())return;
                        models=ApiModels.fetch(call);
                    }catch(ApiModels.Failure e){message=e.getMessage();}
                    catch(Exception e){message="Không lấy được model · kiểm tra URL và API key";}
                    finally{active.compareAndSet(call,null);NetworkCleanup.close(client,call);}
                    final List<String> result=models;final String error=message;
                    a.runOnUiThread(()->{
                        if(closed.get()||!d.isShowing()||a.isFinishing()||a.isDestroyed())return;
                        discover.setEnabled(true);
                        if(!u.equals(url.getText().toString().trim())||!k.equals(key.getText().toString().trim())||noKey!=clear.isChecked()){
                            hint.setText("Cấu hình đã đổi. Hãy lấy lại danh sách model.");return;
                        }
                        if(result!=null){hint.setText("Đã lấy "+result.size()+" model. Chọn hoặc nhập thủ công.");chooseModel(a,d,model,result,"Chọn model");}
                        else{
                            hint.setText(error+" · vẫn có thể nhập model thủ công.");
                            // Index's existing known IDs remain available even if its server cannot list models.
                            if(preset&&Settings.endpoint(u).equals(Settings.endpoint(Settings.INDEX_URL)))
                                chooseModel(a,d,model,Arrays.asList(Settings.INDEX_35B,Settings.INDEX_9B),"Model Index cài sẵn (chưa xác minh)");
                        }
                    });
                },"api-model-list").start();
            });
            java.util.function.Consumer<Boolean> save=test->{
                try{
                    String n=name.getText().toString().trim(),u=url.getText().toString().trim(),m=model.getText().toString().trim();
                    String endpoint=Settings.endpoint(u);int count=Integer.parseInt(batch.getText().toString());
                    Settings.validateProfile(n,u,m,count);
                    String oldUrl=s.profileUrl(preset);
                    String oldEndpoint=oldUrl.isEmpty()?"":Settings.endpoint(oldUrl);
                    String k=key.getText().toString().trim();
                    if(clear.isChecked()||!k.isEmpty()||!endpoint.equals(oldEndpoint))ApiSecret.save(a,preset,u,clear.isChecked()?"":k);
                    Settings.configureApi(a.getFilesDir(),preset,n,u,m,count);
                    PlaybackService.refreshSettings(a);changed.run();d.dismiss();
                    if(test)TranslationTest.run(a,message->{if(!a.isDestroyed())UiDialogs.alert(a).setTitle("Kết quả thử dịch").setMessage(message).setPositiveButton("Đóng",null).show();});
                }catch(Exception e){hint.setText("Lỗi cấu hình · "+e.getMessage());}
            };
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->save.accept(false));
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->save.accept(true));
        }catch(Exception e){Toast.makeText(a,"Không mở được cấu hình API",Toast.LENGTH_SHORT).show();}
    }
    private static void chooseModel(Activity a,AlertDialog owner,EditText model,List<String> ids,String title){
        LinearLayout content=form(a);EditText search=new EditText(a);search.setSingleLine(true);search.setHint("Tìm model");content.addView(search);
        ListView list=new ListView(a);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,ids);list.setAdapter(adapter);
        // Bound list height; the native list scrolls on small screens.
        int height=Math.min(dp(a,320),a.getResources().getDisplayMetrics().heightPixels/3);
        content.addView(list,new LinearLayout.LayoutParams(-1,height));
        AlertDialog picker=UiDialogs.alert(a).setTitle(title).setView(content).setNegativeButton("Nhập thủ công",null).create();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){adapter.getFilter().filter(s);}
            public void afterTextChanged(Editable e){}
        });
        list.setOnItemClickListener((parent,view,position,id)->{if(owner.isShowing())model.setText(adapter.getItem(position));picker.dismiss();});
        UiDialogs.show(a,picker);
    }
    public static void style(Activity a,Runnable changed){
        try{Settings s=Settings.load(a.getFilesDir());LinearLayout box=form(a);TextView t=new TextView(a);t.setText("Phong cách dịch");box.addView(t);
            Spinner spinner=new Spinner(a);ArrayAdapter<String> aa=new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,Settings.STYLES);spinner.setAdapter(aa);spinner.setSelection(Math.max(0,Arrays.asList(Settings.STYLE_KEYS).indexOf(s.style)));box.addView(spinner);
            int promptLabelIndex=box.getChildCount();EditText prompt=field(a,box,"Prompt tùy chỉnh",s.stylePrompt,"Ví dụ: dùng tôi/bạn, giữ tên riêng",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);prompt.setMinLines(3);View promptLabel=box.getChildAt(promptLabelIndex);
            spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> av){}public void onItemSelected(android.widget.AdapterView<?> av,View v,int i,long id){promptLabel.setVisibility(i==6?View.VISIBLE:View.GONE);}});
            EditText glossary=field(a,box,"Từ điển tên / thuật ngữ",s.glossary,"Ví dụ: 主角 = tên nhân vật",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);glossary.setMinLines(2);
            com.google.android.material.checkbox.MaterialCheckBox ctx=new com.google.android.material.checkbox.MaterialCheckBox(io.nmd29.wvttsbridge.shell.UiStyle.material(a));ctx.setText("Context: tiêu đề, lời trước/sau, bản dịch trước");ctx.setChecked(s.context);box.addView(ctx);
            TextView hint=new TextView(a);hint.setText("Áp dụng các API tương thích OpenAI. Sáng Tác Việt không hỗ trợ prompt/context.");box.addView(hint);
            AlertDialog d=UiDialogs.form(a).setTitle("Context và phong cách dịch").setView(scroll(a,box)).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();if(!UiDialogs.show(a,d))return;d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{Settings.configureStyle(a.getFilesDir(),Settings.STYLE_KEYS[spinner.getSelectedItemPosition()],prompt.getText().toString(),glossary.getText().toString(),ctx.isChecked());PlaybackService.refreshSettings(a);changed.run();d.dismiss();}
                catch(Exception e){hint.setText("Lỗi · "+e.getMessage());}
            });
        }catch(Exception e){Toast.makeText(a,"Không mở được phong cách dịch",Toast.LENGTH_SHORT).show();}
    }
}

