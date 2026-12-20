package io.nmd29.wvttsbridge;
import android.app.*;
import android.widget.*;
import android.text.InputType;
import android.view.View;
import java.util.Arrays;

final class TranslationOptions {
    private static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static LinearLayout form(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(a,20),dp(a,8),dp(a,20),dp(a,12));return l;}
    private static ScrollView scroll(Activity a,LinearLayout l){ScrollView s=new ScrollView(a);s.addView(l);return s;}
    private static EditText field(Activity a,LinearLayout box,String label,String value,String hint,int type){TextView t=new TextView(a);t.setText(label);box.addView(t);EditText e=new EditText(a);e.setInputType(type);e.setHint(hint);e.setText(value);box.addView(e);return e;}
    static void custom(Activity a,Runnable changed){
        try{
            Settings s=Settings.load(a.getFilesDir());LinearLayout box=form(a);
            EditText name=field(a,box,"Tên bộ dịch",s.customName,"API tùy chỉnh",InputType.TYPE_CLASS_TEXT);
            EditText url=field(a,box,"Base URL",s.customUrl,"https://example.com/v1",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
            EditText model=field(a,box,"Model",s.customModel,"Tên model",InputType.TYPE_CLASS_TEXT);
            EditText key=field(a,box,"API key","","Để trống: giữ key nếu cùng endpoint",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
            CheckBox clear=new CheckBox(a);clear.setText("Xóa key đã lưu / API không cần key");box.addView(clear);
            EditText batch=field(a,box,"Số câu mỗi batch",String.valueOf("custom".equals(s.provider)?s.batch:8),"1–32",InputType.TYPE_CLASS_NUMBER);
            TextView hint=new TextView(a);hint.setText("API chat/completions tương thích OpenAI. HTTPS hoặc HTTP localhost. Phụ đề và context được gửi đến endpoint đã chọn.");box.addView(hint);
            AlertDialog d=new PlayerDialogs.Builder(a).setTitle("API tùy chỉnh").setView(scroll(a,box)).setPositiveButton("Lưu và dùng",null).setNeutralButton("Lưu và thử",null).setNegativeButton("Hủy",null).create();if(!PlayerDialogs.show(a,d))return;
            java.util.function.Consumer<Boolean> save=test->{
                try{
                    String n=name.getText().toString().trim(),u=url.getText().toString().trim(),m=model.getText().toString().trim();
                    String endpoint=Settings.endpoint(u);int count=Integer.parseInt(batch.getText().toString());
                    if(n.isEmpty()||n.length()>80||m.isEmpty()||m.length()>200||count<1||count>32)throw new IllegalArgumentException("Kiểm tra tên, model và batch (1–32)");
                    String oldEndpoint=s.customUrl.isEmpty()?"":Settings.endpoint(s.customUrl);
                    String k=key.getText().toString().trim();
                    if(clear.isChecked()||!k.isEmpty()||!endpoint.equals(oldEndpoint))ApiSecret.save(a,u,clear.isChecked()?"":k);
                    Settings.configureCustom(a.getFilesDir(),n,u,m,count);
                    PlaybackService.refreshSettings(a);changed.run();d.dismiss();
                    if(test)TranslationTest.run(a,message->{if(!a.isDestroyed())new PlayerDialogs.Builder(a).setTitle("Kết quả thử dịch").setMessage(message).setPositiveButton("Đóng",null).show();});
                }catch(Exception e){hint.setText("Lỗi cấu hình · "+e.getMessage());}
            };
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->save.accept(false));
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->save.accept(true));
        }catch(Exception e){Toast.makeText(a,"Không mở được cấu hình API",Toast.LENGTH_SHORT).show();}
    }
    static void style(Activity a,Runnable changed){
        try{Settings s=Settings.load(a.getFilesDir());LinearLayout box=form(a);TextView t=new TextView(a);t.setText("Phong cách dịch");box.addView(t);
            Spinner spinner=new Spinner(a);ArrayAdapter<String> aa=new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,Settings.STYLES);spinner.setAdapter(aa);spinner.setSelection(Math.max(0,Arrays.asList(Settings.STYLE_KEYS).indexOf(s.style)));box.addView(spinner);
            int promptLabelIndex=box.getChildCount();EditText prompt=field(a,box,"Prompt tùy chỉnh",s.stylePrompt,"Ví dụ: dùng tôi/bạn, giữ tên riêng",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);prompt.setMinLines(3);View promptLabel=box.getChildAt(promptLabelIndex);
            spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> av){}public void onItemSelected(android.widget.AdapterView<?> av,View v,int i,long id){prompt.setVisibility(i==6?View.VISIBLE:View.GONE);promptLabel.setVisibility(i==6?View.VISIBLE:View.GONE);}});
            EditText glossary=field(a,box,"Từ điển tên / thuật ngữ",s.glossary,"Ví dụ: 主角 = tên nhân vật",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);glossary.setMinLines(2);
            CheckBox ctx=new CheckBox(a);ctx.setText("Context: tiêu đề, lời trước/sau, bản dịch trước");ctx.setChecked(s.context);box.addView(ctx);
            TextView hint=new TextView(a);hint.setText("Áp dụng Index và API tùy chỉnh. Sáng Tác Việt không hỗ trợ prompt/context.");box.addView(hint);
            AlertDialog d=new PlayerDialogs.Builder(a).setTitle("Context và phong cách dịch").setView(scroll(a,box)).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();if(!PlayerDialogs.show(a,d))return;d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{Settings.configureStyle(a.getFilesDir(),Settings.STYLE_KEYS[spinner.getSelectedItemPosition()],prompt.getText().toString(),glossary.getText().toString(),ctx.isChecked());PlaybackService.refreshSettings(a);changed.run();d.dismiss();}
                catch(Exception e){hint.setText("Lỗi · "+e.getMessage());}
            });
        }catch(Exception e){Toast.makeText(a,"Không mở được phong cách dịch",Toast.LENGTH_SHORT).show();}
    }
}

