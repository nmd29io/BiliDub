package io.nmd29.wvttsbridge;
import android.app.*;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.*;
import java.util.*;

final class SpeechTextOptions {
    static final String REPLACE="ttsTextReplaceEnabled",RULES="ttsTextReplacements",OMIT="ttsTextOmissions";
    private static final String MIGRATED="ttsTextUnifiedV1",INACTIVE="ttsTextLegacyInactive";
    static boolean isRuleKey(String key){return REPLACE.equals(key)||RULES.equals(key)||OMIT.equals(key);}
    static synchronized void migrate(SharedPreferences p){
        if(p.getBoolean(MIGRATED,false))return;
        TextRuleConfig.Migration m=TextRuleConfig.migrate(p.getBoolean("ttsTextFilterEnabled",true),
            p.getString("ttsTextFilterTerms",SpeechTextRules.DEFAULT_TERMS),p.getBoolean(REPLACE,true),p.getString(RULES,""),p.getString(OMIT,""));
        p.edit().putString("ttsTextLegacyRulesBackup",p.getString(RULES,"")).putString("ttsTextLegacyOmitBackup",p.getString(OMIT,""))
            .putString(RULES,m.replacements).putString(OMIT,m.omissions).putString(INACTIVE,m.inactive).putBoolean(MIGRATED,true).apply();
    }
    static SpeechTextRules read(SharedPreferences p){
        migrate(p);
        try{return SpeechTextRules.create(p.getBoolean(REPLACE,true),p.getString(RULES,""),p.getString(OMIT,""));}
        catch(IllegalArgumentException e){return SpeechTextRules.create(false,"","");}
    }
    static void show(Activity a,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);migrate(p);
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=UiStyle.dp(a,20);box.setPadding(pad,pad,pad,0);
        Switch music=new Switch(a);music.setText("Bỏ đọc lời nhạc / tiếng hát");music.setChecked(p.getBoolean("skipMusicTts",true));box.addView(music);
        Switch replace=new Switch(a);replace.setText("Thay thế từ / cụm từ");replace.setChecked(p.getBoolean(REPLACE,true));box.addView(replace);
        TextView hint=new TextView(a);hint.setText("Mỗi dòng: từ gốc => từ thay thế. Áp dụng cho bản dịch và giọng đọc.");box.addView(hint);
        EditText rules=new EditText(a);rules.setText(p.getString(RULES,""));rules.setHint("tiểu tỷ tỷ => chị gái");rules.setMinLines(3);rules.setGravity(android.view.Gravity.TOP);rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});box.addView(rules);
        rules.setEnabled(replace.isChecked());replace.setOnCheckedChangeListener((b,v)->rules.setEnabled(v));
        TextView label=new TextView(a);label.setText("Bỏ đọc từ / cụm từ (chỉ TTS)");box.addView(label);
        EditText omit=new EditText(a);omit.setText(p.getString(OMIT,""));omit.setHint("Mỗi dòng một từ hoặc cụm từ");omit.setMinLines(3);omit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12000)});box.addView(omit);
        String inactive=p.getString(INACTIVE,"");final boolean[] restored={false};
        if(!inactive.isEmpty()){
            Button restore=new Button(a);restore.setText("Nhập lại từ từng tắt");box.addView(restore);
            restore.setOnClickListener(v->{omit.setText(TextRuleConfig.merge(omit.getText().toString(),inactive));restored[0]=true;restore.setEnabled(false);});
        }
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        AlertDialog dialog=new PlayerDialogs.Builder(a).setTitle("Xử lý văn bản").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        if(!PlayerDialogs.show(a,dialog))return;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String r=rules.getText().toString(),o=omit.getText().toString();
            try{SpeechTextRules.create(replace.isChecked(),r,o);}
            catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return;}
            SharedPreferences.Editor edit=p.edit().putBoolean("skipMusicTts",music.isChecked()).putBoolean(REPLACE,replace.isChecked()).putString(RULES,r).putString(OMIT,o);
            if(restored[0])edit.remove(INACTIVE);edit.apply();changed.run();dialog.dismiss();
        });
    }
    static Map<String,String> matches(Activity a,String key){SharedPreferences p=TtsChoices.prefs(a);migrate(p);return TextRuleConfig.matching(p.getString(RULES,""),key);}
    static boolean omitted(Activity a,String key){SharedPreferences p=TtsChoices.prefs(a);migrate(p);return TextRuleConfig.omitted(p.getString(OMIT,""),key);}
    static boolean editMarked(Activity a,String key,String value,boolean omission,boolean remove,SpeechTextRules.Mark mark,Runnable changed){
        if(mark==null||mark.omission==omission||remove)return save(a,key,value,omission,remove,changed);
        SharedPreferences p=TtsChoices.prefs(a);migrate(p);
        String rules=p.getString(RULES,""),omit=p.getString(OMIT,"");
        if(omission){rules=TextRuleConfig.replacement(rules,key,null);omit=TextRuleConfig.omit(omit,key,true);}
        else{value=SpeechTextRules.norm(value);if(value.isEmpty())return false;omit=TextRuleConfig.omit(omit,key,false);rules=TextRuleConfig.replacement(rules,key,value);}
        boolean replace=p.getBoolean(REPLACE,true)||!omission;
        try{SpeechTextRules.create(replace,rules,omit);}catch(IllegalArgumentException e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();return false;}
        p.edit().putBoolean(REPLACE,replace).putString(RULES,rules).putString(OMIT,omit).apply();changed.run();return true;
    }
    static boolean save(Activity a,String key,String value,boolean omission,boolean remove,Runnable changed){
        SharedPreferences p=TtsChoices.prefs(a);migrate(p);key=SpeechTextRules.norm(key);value=value==null?null:SpeechTextRules.norm(value);
        if(key.isEmpty()||key.length()>150||key.contains("=>")||(!omission&&!remove&&(value==null||value.isEmpty()))){
            Toast.makeText(a,"Từ hoặc cụm từ không hợp lệ",Toast.LENGTH_SHORT).show();return false;
        }
        String rules=p.getString(RULES,""),omit=p.getString(OMIT,"");boolean replace=p.getBoolean(REPLACE,true);
        if(omission)omit=TextRuleConfig.omit(omit,key,!remove);
        else{rules=TextRuleConfig.replacement(rules,key,remove?null:value);if(!remove)replace=true;}
        try{SpeechTextRules.create(replace,rules,omit);}
        catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return false;}
        p.edit().putBoolean(REPLACE,replace).putString(RULES,rules).putString(OMIT,omit).apply();
        changed.run();Toast.makeText(a,remove?"Đã xóa quy tắc":"Đã lưu quy tắc",Toast.LENGTH_SHORT).show();return true;
    }
}

