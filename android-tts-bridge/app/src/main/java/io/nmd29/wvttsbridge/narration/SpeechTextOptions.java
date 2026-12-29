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
        AlertDialog dialog=UiDialogs.form(a).setTitle("Xử lý văn bản").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
        if(!UiDialogs.show(a,dialog))return;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String r=rules.getText().toString(),o=omit.getText().toString();
            try{SpeechTextRules.create(replace.isChecked(),r,o);}
            catch(IllegalArgumentException ex){Toast.makeText(a,ex.getMessage(),Toast.LENGTH_LONG).show();return;}
            PreferenceStore.Editor edit=p.edit().put(PreferenceStore.SKIP_MUSIC,music.isChecked()).put(REPLACE,replace.isChecked()).put(RULES,r).put(OMIT,o);
            if(restored[0])edit.remove(INACTIVE);edit.apply();changed.run();dialog.dismiss();
        });
    }
    private static final PreferenceStore.Key<String> CUSTOM_DICTIONARY=new PreferenceStore.Key<>(NghiLexicon.KEY,"");
    private static PreferenceStore dictionaryPrefs(Activity a){return new AndroidPreferenceStore(a,NghiLexicon.PREFS);}
    private static String customCsv(Activity a){return dictionaryPrefs(a).get(CUSTOM_DICTIONARY);}
    private static void saveDictionary(Activity a,String csv){NghiLexicon.overrides(csv);if(!dictionaryPrefs(a).edit().put(CUSTOM_DICTIONARY,csv).commit())throw new IllegalStateException("Không lưu được từ điển");}
    private static void dictionaryError(Activity a,Exception e){Toast.makeText(a,e.getMessage(),Toast.LENGTH_LONG).show();}
    public static void dictionary(Activity a,java.util.function.Consumer<String> preview){
        new Thread(()->{try{
            NghiLexicon dictionary=NghiLexicon.load(a.getAssets().open("nghitts/non-vietnamese-words.csv"),a.getAssets().open("nghitts/acronyms.csv")).withOverrides(customCsv(a));
            Map<String,String> entries=dictionary.entries(),custom=NghiLexicon.overrides(customCsv(a));String[] keys=entries.keySet().toArray(new String[0]),labels=new String[keys.length];
            for(int i=0;i<keys.length;i++)labels[i]=keys[i]+"  ·  "+entries.get(keys[i])+(custom.containsKey(keys[i])?"  (tùy chỉnh)":"");
            a.runOnUiThread(()->{if(a.isFinishing()||a.isDestroyed())return;
                UiDialogs.menu(a).setTitle("Từ điển phát âm · "+keys.length+" từ").searchable(true).setItems(labels,(d,i)->editWord(a,keys[i],entries.get(keys[i]),preview))
                    .setNeutralButton("Dữ liệu",(d,i)->dictionaryData(a,preview)).setPositiveButton("Thêm từ",(d,i)->editWord(a,"","",preview)).setNegativeButton("Đóng",null).show();
            });
        }catch(Exception e){a.runOnUiThread(()->dictionaryError(a,e));}},"pronunciation-dictionary").start();
    }
    private static void editWord(Activity a,String key,String reading,java.util.function.Consumer<String> preview){
        LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=UiStyle.dp(a,20);box.setPadding(pad,0,pad,0);
        EditText word=new EditText(UiStyle.material(a));word.setSingleLine(true);word.setHint("Từ gốc (ví dụ: hello)");word.setText(key);word.setEnabled(key.isEmpty());box.addView(word);
        EditText value=new EditText(UiStyle.material(a));value.setSingleLine(true);value.setHint("Phiên âm (ví dụ: hê-lô)");value.setText(reading);box.addView(value);
        if(preview!=null){Button listen=new com.google.android.material.button.MaterialButton(UiStyle.material(a));listen.setText("Nghe thử phiên âm");listen.setOnClickListener(v->preview.accept(value.getText().toString()));box.addView(listen);}
        com.google.android.material.dialog.MaterialAlertDialogBuilder builder=UiDialogs.alert(a).setTitle(key.isEmpty()?"Thêm từ":"Sửa cách đọc").setView(box).setPositiveButton("Lưu",null).setNegativeButton("Hủy",(d,i)->dictionary(a,preview));
        if(NghiLexicon.overrides(customCsv(a)).containsKey(key))builder.setNeutralButton("Bỏ tùy chỉnh",(d,i)->{try{Map<String,String> map=new TreeMap<>(NghiLexicon.overrides(customCsv(a)));map.remove(key);saveDictionary(a,NghiLexicon.csv(map));dictionary(a,preview);}catch(Exception e){dictionaryError(a,e);}});
        AlertDialog dialog=builder.show();if(!dialog.isShowing())return;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
            String k=word.getText().toString().trim().toLowerCase(Locale.ROOT),r=value.getText().toString().trim();
            Map<String,String> map=new TreeMap<>(NghiLexicon.overrides(customCsv(a)));map.put(k,r);saveDictionary(a,NghiLexicon.csv(map));dialog.dismiss();dictionary(a,preview);
        }catch(Exception e){value.setError(e.getMessage());}});
    }
    private static final int DICTIONARY_IMPORT=8622,DICTIONARY_EXPORT=8623;
    private static void dictionaryData(Activity a,java.util.function.Consumer<String> preview){
        UiDialogs.menu(a).setTitle("Dữ liệu từ điển").setItems(new String[]{"Nhập CSV (gộp từ tùy chỉnh)","Xuất CSV tùy chỉnh","Khôi phục từ điển mặc định"},(d,i)->{
            if(i==2){UiDialogs.alert(a).setTitle("Xóa mọi từ tùy chỉnh?").setMessage("Từ điển NghiTTS gốc không bị thay đổi.").setPositiveButton("Khôi phục",(x,y)->{try{saveDictionary(a,"");dictionary(a,preview);}catch(Exception e){dictionaryError(a,e);}}).setNegativeButton("Hủy",null).show();return;}
            try{android.content.Intent intent=new android.content.Intent(i==0?android.content.Intent.ACTION_OPEN_DOCUMENT:android.content.Intent.ACTION_CREATE_DOCUMENT).setType(i==0?"*/*":"text/csv").addCategory(android.content.Intent.CATEGORY_OPENABLE);if(i==1)intent.putExtra(android.content.Intent.EXTRA_TITLE,"BiliDub-pronunciation.csv");a.startActivityForResult(intent,i==0?DICTIONARY_IMPORT:DICTIONARY_EXPORT);}catch(Exception e){dictionaryError(a,e);}
        }).setNegativeButton("Hủy",null).show();
    }
    public static boolean dictionaryResult(Activity a,int request,int result,android.content.Intent data){
        if(request!=DICTIONARY_IMPORT&&request!=DICTIONARY_EXPORT)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        new Thread(()->{try{
            if(request==DICTIONARY_EXPORT){try(java.io.OutputStream out=a.getContentResolver().openOutputStream(data.getData())){if(out==null)throw new java.io.IOException("Không mở được tệp");out.write(NghiLexicon.csv(NghiLexicon.overrides(customCsv(a))).getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
            else{Map<String,String> incoming;try(java.io.InputStream in=a.getContentResolver().openInputStream(data.getData())){if(in==null)throw new java.io.IOException("Không mở được tệp");java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];for(int n;(n=in.read(buffer))!=-1;){if(out.size()+n>500000)throw new java.io.IOException("CSV quá lớn");out.write(buffer,0,n);}incoming=NghiLexicon.overrides(out.toString("UTF-8"));}
                a.runOnUiThread(()->{try{Map<String,String> map=new TreeMap<>(NghiLexicon.overrides(customCsv(a)));map.putAll(incoming);saveDictionary(a,NghiLexicon.csv(map));Toast.makeText(a,"Đã nhập "+incoming.size()+" từ",Toast.LENGTH_SHORT).show();}catch(Exception e){dictionaryError(a,e);}});return;}
            a.runOnUiThread(()->Toast.makeText(a,"Đã xuất từ điển",Toast.LENGTH_SHORT).show());
        }catch(Exception e){a.runOnUiThread(()->dictionaryError(a,e));}},"pronunciation-file").start();return true;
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

