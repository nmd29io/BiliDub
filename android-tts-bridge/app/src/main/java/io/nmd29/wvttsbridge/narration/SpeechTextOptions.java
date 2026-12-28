package io.nmd29.wvttsbridge.narration;

import androidx.appcompat.app.AlertDialog;
import io.nmd29.wvttsbridge.player_ui.UiDialogs;
import io.nmd29.wvttsbridge.settings.AndroidPreferenceStore;

import io.nmd29.wvttsbridge.settings.PreferenceStore;
import io.nmd29.wvttsbridge.shell.UiStyle;
import android.app.*;

import android.text.InputFilter;
import android.widget.*;
import java.util.*;
import static io.nmd29.wvttsbridge.narration.SpeechRuleSettings.*;

public final class SpeechTextOptions {
    public static void show(Activity a,Runnable changed){
        PreferenceStore p=new AndroidPreferenceStore(a);migrate(p);
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=UiStyle.dp(a,20);box.setPadding(pad,pad,pad,0);
        com.google.android.material.materialswitch.MaterialSwitch music=new com.google.android.material.materialswitch.MaterialSwitch(io.nmd29.wvttsbridge.shell.UiStyle.material(a));music.setText("Bỏ đọc lời nhạc / tiếng hát");music.setChecked(p.get(PreferenceStore.SKIP_MUSIC));box.addView(music);
        com.google.android.material.materialswitch.MaterialSwitch replace=new com.google.android.material.materialswitch.MaterialSwitch(io.nmd29.wvttsbridge.shell.UiStyle.material(a));replace.setText("Thay thế từ / cụm từ");replace.setChecked(p.get(REPLACE));box.addView(replace);
        TextView hint=new TextView(a);hint.setText("Mỗi dòng: từ gốc => từ thay thế. Áp dụng cho bản dịch và giọng đọc.");box.addView(hint);
        EditText rules=new EditText(a);rules.setText(p.get(RULES));rules.setHint("tiểu tỷ tỷ => chị gái");rules.setMinLines(3);rules.setGravity(android.view.Gravity.TOP);rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});box.addView(rules);
        rules.setEnabled(replace.isChecked());replace.setOnCheckedChangeListener((b,v)->rules.setEnabled(v));
        TextView label=new TextView(a);label.setText("Bỏ đọc từ / cụm từ (chỉ TTS)");box.addView(label);
        EditText omit=new EditText(a);omit.setText(p.get(OMIT));omit.setHint("Mỗi dòng một từ hoặc cụm từ");omit.setMinLines(3);omit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12000)});box.addView(omit);
        String inactive=p.get(INACTIVE);final boolean[] restored={false};
        if(!inactive.isEmpty()){
            Button restore=new com.google.android.material.button.MaterialButton(io.nmd29.wvttsbridge.shell.UiStyle.material(a));restore.setText("Nhập lại từ từng tắt");box.addView(restore);
            restore.setOnClickListener(v->{omit.setText(TextRuleConfig.merge(omit.getText().toString(),inactive));restored[0]=true;restore.setEnabled(false);});
        }
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        AlertDialog dialog=UiDialogs.alert(a).setTitle("Xử lý văn bản").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        if(!UiDialogs.show(a,dialog))return;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String r=rules.getText().toString(),o=omit.getText().toString();
            try{SpeechTextRules.create(replace.isChecked(),r,o);}
            catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return;}
            PreferenceStore.Editor edit=p.edit().put(PreferenceStore.SKIP_MUSIC,music.isChecked()).put(REPLACE,replace.isChecked()).put(RULES,r).put(OMIT,o);
            if(restored[0])edit.remove(INACTIVE);edit.apply();changed.run();dialog.dismiss();
        });
    }
    public static Map<String,String> matches(Activity a,String key){PreferenceStore p=new AndroidPreferenceStore(a);migrate(p);return TextRuleConfig.matching(p.get(RULES),key);}
    static boolean omitted(Activity a,String key){PreferenceStore p=new AndroidPreferenceStore(a);migrate(p);return TextRuleConfig.omitted(p.get(OMIT),key);}
    public static boolean editMarked(Activity a,String key,String value,boolean omission,boolean remove,SpeechTextRules.Mark mark,Runnable changed){
        if(mark==null||mark.omission==omission||remove)return save(a,key,value,omission,remove,changed);
        PreferenceStore p=new AndroidPreferenceStore(a);migrate(p);
        String rules=p.get(RULES),omit=p.get(OMIT);
        if(omission){rules=TextRuleConfig.replacement(rules,key,null);omit=TextRuleConfig.omit(omit,key,true);}
        else{value=SpeechTextRules.norm(value);if(value.isEmpty())return false;omit=TextRuleConfig.omit(omit,key,false);rules=TextRuleConfig.replacement(rules,key,value);}
        boolean replace=p.get(REPLACE)||!omission;
        try{SpeechTextRules.create(replace,rules,omit);}catch(IllegalArgumentException e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();return false;}
        p.edit().put(REPLACE,replace).put(RULES,rules).put(OMIT,omit).apply();changed.run();return true;
    }
    public static boolean save(Activity a,String key,String value,boolean omission,boolean remove,Runnable changed){
        PreferenceStore p=new AndroidPreferenceStore(a);migrate(p);key=SpeechTextRules.norm(key);value=value==null?null:SpeechTextRules.norm(value);
        if(key.isEmpty()||key.length()>150||key.contains("=>")||(!omission&&!remove&&(value==null||value.isEmpty()))){
            Toast.makeText(a,"Từ hoặc cụm từ không hợp lệ",Toast.LENGTH_SHORT).show();return false;
        }
        String rules=p.get(RULES),omit=p.get(OMIT);boolean replace=p.get(REPLACE);
        if(omission)omit=TextRuleConfig.omit(omit,key,!remove);
        else{rules=TextRuleConfig.replacement(rules,key,remove?null:value);if(!remove)replace=true;}
        try{SpeechTextRules.create(replace,rules,omit);}
        catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return false;}
        p.edit().put(REPLACE,replace).put(RULES,rules).put(OMIT,omit).apply();
        changed.run();Toast.makeText(a,remove?"Đã xóa quy tắc":"Đã lưu quy tắc",Toast.LENGTH_SHORT).show();return true;
    }
}

