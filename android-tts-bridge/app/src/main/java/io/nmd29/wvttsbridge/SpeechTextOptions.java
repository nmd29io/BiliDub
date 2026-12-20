package io.nmd29.wvttsbridge;
import android.app.*;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.*;

final class SpeechTextOptions {
    static final String FILTER="ttsTextFilterEnabled",TERMS="ttsTextFilterTerms",REPLACE="ttsTextReplaceEnabled",RULES="ttsTextReplacements",OMIT="ttsTextOmissions";
    static boolean isRuleKey(String key){return FILTER.equals(key)||TERMS.equals(key)||REPLACE.equals(key)||RULES.equals(key)||OMIT.equals(key);}
    static SpeechTextRules read(SharedPreferences p){
        try{return SpeechTextRules.create(p.getBoolean(FILTER,true),p.getString(TERMS,SpeechTextRules.DEFAULT_TERMS),p.getBoolean(REPLACE,true),p.getString(RULES,""),p.getString(OMIT,""));}
        catch(IllegalArgumentException e){return SpeechTextRules.create(false,"",false,"");}
    }
    static void show(Activity a,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,0);
        Switch music=new Switch(a);music.setText("Bỏ đọc lời nhạc / tiếng hát đã nhận diện");music.setChecked(p.getBoolean("skipMusicTts",true));box.addView(music);
        Switch filter=new Switch(a);filter.setText("Lọc từ cảm thán");filter.setChecked(p.getBoolean(FILTER,true));box.addView(filter);
        EditText terms=new EditText(a);terms.setText(p.getString(TERMS,SpeechTextRules.DEFAULT_TERMS));terms.setHint("Từ hoặc cụm từ, cách nhau bằng dấu phẩy");terms.setMinLines(2);terms.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});box.addView(terms);
        Switch replace=new Switch(a);replace.setText("Thay thế từ / cụm từ");replace.setChecked(p.getBoolean(REPLACE,true));box.addView(replace);
        TextView hint=new TextView(a);hint.setText("Mỗi dòng: từ gốc => từ thay thế. Để trống vế sau để bỏ từ. Thay thế trên phụ đề, bản chép lời và giọng đọc. Vế sau trống chỉ bỏ đọc.");box.addView(hint);
        EditText rules=new EditText(a);rules.setText(p.getString(RULES,""));rules.setHint("tiểu tỷ tỷ => chị gái");rules.setMinLines(3);rules.setGravity(android.view.Gravity.TOP);rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});box.addView(rules);
        TextView omitLabel=new TextView(a);omitLabel.setText("Bỏ đọc (chỉ TTS)");box.addView(omitLabel);
        EditText omit=new EditText(a);omit.setText(p.getString(OMIT,""));omit.setHint("Từ hoặc cụm từ, cách nhau bằng dấu phẩy");omit.setMinLines(2);omit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});box.addView(omit);
        terms.setEnabled(filter.isChecked());rules.setEnabled(replace.isChecked());
        filter.setOnCheckedChangeListener((b,v)->terms.setEnabled(v));replace.setOnCheckedChangeListener((b,v)->rules.setEnabled(v));
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Xử lý văn bản").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String t=terms.getText().toString(),r=rules.getText().toString(),o=omit.getText().toString();
            try{SpeechTextRules.create(filter.isChecked(),t,replace.isChecked(),r,o);}
            catch(IllegalArgumentException e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();return;}
            p.edit().putBoolean("skipMusicTts",music.isChecked()).putBoolean(FILTER,filter.isChecked()).putString(TERMS,t).putBoolean(REPLACE,replace.isChecked()).putString(RULES,r).putString(OMIT,o).apply();
            changed.run();dialog.dismiss();
        });
    }
    static void addSelection(Activity a,String selected,int action,Runnable changed){
        String key=SpeechTextRules.norm(selected);
        if(key.isEmpty()||key.length()>150||key.contains("=>")||(action!=0&&(key.contains(",")||key.contains(";")))){
            Toast.makeText(a,"Cụm từ không hợp lệ hoặc quá dài",Toast.LENGTH_SHORT).show();return;
        }
        if(action==0){
            EditText input=new EditText(a);input.setSingleLine(true);input.setHint("Từ thay thế");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(250)});
            AlertDialog d=new AlertDialog.Builder(a).setTitle("Thay thế: "+key).setView(input).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
            d.show();d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String value=SpeechTextRules.norm(input.getText().toString());
                if(value.isEmpty()){Toast.makeText(a,"Nhập từ thay thế hoặc dùng Bỏ đọc",Toast.LENGTH_SHORT).show();return;}
                if(save(a,key,value,action,changed))d.dismiss();
            });
        }else save(a,key,"",action,changed);
    }
    private static boolean save(Activity a,String key,String value,int action,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);
        String terms=p.getString(TERMS,SpeechTextRules.DEFAULT_TERMS),rules=p.getString(RULES,""),omit=p.getString(OMIT,"");
        boolean f=p.getBoolean(FILTER,true),r=p.getBoolean(REPLACE,true);
        if(action==0){
            StringBuilder out=new StringBuilder();
            for(String line:rules.split("\\r?\\n")){int cut=line.indexOf("=>");if(cut>=0&&SpeechTextRules.norm(line.substring(0,cut)).equalsIgnoreCase(key))continue;if(!line.trim().isEmpty())out.append(line).append('\n');}
            rules=out.append(key).append(" => ").append(value).toString();r=true;
        }else if(action==1)omit=appendTerm(omit,key);
        else{terms=appendTerm(terms,key);f=true;}
        try{SpeechTextRules.create(f,terms,r,rules,omit);}
        catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return false;}
        p.edit().putBoolean(FILTER,f).putString(TERMS,terms).putBoolean(REPLACE,r).putString(RULES,rules).putString(OMIT,omit).apply();
        changed.run();Toast.makeText(a,"Đã lưu quy tắc",Toast.LENGTH_SHORT).show();return true;
    }
    private static String appendTerm(String raw,String key){
        for(String token:raw.split("[,;\\n]"))if(SpeechTextRules.norm(token).equalsIgnoreCase(key))return raw;
        return raw.trim().isEmpty()?key:raw.trim()+", "+key;
    }
}
