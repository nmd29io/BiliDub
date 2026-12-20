package io.nmd29.wvttsbridge;
import android.app.*;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.*;

final class SpeechTextOptions {
    static final String FILTER="ttsTextFilterEnabled",TERMS="ttsTextFilterTerms",REPLACE="ttsTextReplaceEnabled",RULES="ttsTextReplacements";
    static boolean isRuleKey(String key){return FILTER.equals(key)||TERMS.equals(key)||REPLACE.equals(key)||RULES.equals(key);}
    static SpeechTextRules read(SharedPreferences p){
        try{return SpeechTextRules.create(p.getBoolean(FILTER,true),p.getString(TERMS,SpeechTextRules.DEFAULT_TERMS),p.getBoolean(REPLACE,true),p.getString(RULES,""));}
        catch(IllegalArgumentException e){return SpeechTextRules.create(false,"",false,"");}
    }
    static void show(Activity a,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,0);
        Switch music=new Switch(a);music.setText("Bỏ đọc lời nhạc / tiếng hát đã nhận diện");music.setChecked(p.getBoolean("skipMusicTts",true));box.addView(music);
        Switch filter=new Switch(a);filter.setText("Lọc từ cảm thán");filter.setChecked(p.getBoolean(FILTER,true));box.addView(filter);
        EditText terms=new EditText(a);terms.setText(p.getString(TERMS,SpeechTextRules.DEFAULT_TERMS));terms.setHint("Từ hoặc cụm từ, cách nhau bằng dấu phẩy");terms.setMinLines(2);terms.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});box.addView(terms);
        Switch replace=new Switch(a);replace.setText("Thay thế từ / cụm từ");replace.setChecked(p.getBoolean(REPLACE,true));box.addView(replace);
        TextView hint=new TextView(a);hint.setText("Mỗi dòng: từ gốc => từ thay thế. Để trống vế sau để bỏ từ. Chỉ ảnh hưởng giọng đọc.");box.addView(hint);
        EditText rules=new EditText(a);rules.setText(p.getString(RULES,""));rules.setHint("tiểu tỷ tỷ => chị gái");rules.setMinLines(3);rules.setGravity(android.view.Gravity.TOP);rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});box.addView(rules);
        terms.setEnabled(filter.isChecked());rules.setEnabled(replace.isChecked());
        filter.setOnCheckedChangeListener((b,v)->terms.setEnabled(v));replace.setOnCheckedChangeListener((b,v)->rules.setEnabled(v));
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Xử lý văn bản TTS").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String t=terms.getText().toString(),r=rules.getText().toString();
            try{SpeechTextRules.create(filter.isChecked(),t,replace.isChecked(),r);}
            catch(IllegalArgumentException e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();return;}
            p.edit().putBoolean("skipMusicTts",music.isChecked()).putBoolean(FILTER,filter.isChecked()).putString(TERMS,t).putBoolean(REPLACE,replace.isChecked()).putString(RULES,r).apply();
            changed.run();dialog.dismiss();
        });
    }
}
