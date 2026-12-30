package io.nmd29.wvttsbridge.runtime;

import java.util.*;
import org.json.*;

/** Model-specific traditional/simplified normalization, not global TTS rules. */
final class HachimiText {
        final Map<String,String> full=new HashMap<>(),light=new HashMap<>(),phrases=new HashMap<>();
        final Map<Integer,List<String>> index=new HashMap<>();
        final int min;final double share;
        HachimiText(JSONObject j)throws Exception{
            Set<String> protect=set(j.getJSONArray("protect")),keep=set(j.getJSONArray("keep_in_simplified"));
            JSONObject det=j.getJSONObject("detection");min=det.getInt("min_chars");share=det.getDouble("share");
            JSONObject chars=j.getJSONObject("char_map");Iterator<String> keys=chars.keys();
            while(keys.hasNext()){String key=keys.next();if(!protect.contains(key)){String value=chars.getString(key);full.put(key,value);if(!keep.contains(key))light.put(key,value);}}
            JSONObject p=j.getJSONObject("phrases");keys=p.keys();while(keys.hasNext()){String k=keys.next();if(k.isEmpty()||k.codePoints().anyMatch(cp->protect.contains(new String(Character.toChars(cp)))))continue;phrases.put(k,p.getString(k));index.computeIfAbsent(k.codePointAt(0),x->new ArrayList<>()).add(k);}
            for(List<String> values:index.values())values.sort(Comparator.comparingInt(String::length).reversed());
        }
        static Set<String> set(JSONArray a)throws Exception{Set<String> result=new HashSet<>();for(int i=0;i<a.length();i++)result.add(a.getString(i));return result;}
        String convert(String line){
            int han=0,trad=0;
            for(int i=0;i<line.length();){int cp=line.codePointAt(i);String k=new String(Character.toChars(cp));if(light.containsKey(k)){trad++;han++;}else if(Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN)han++;i+=Character.charCount(cp);}
            boolean all=trad>=min&&trad>share*han;StringBuilder result=new StringBuilder();
            for(int i=0;i<line.length();){int cp=line.codePointAt(i);String k=new String(Character.toChars(cp));String hit=null;
                if(all){List<String> candidates=index.get(cp);if(candidates!=null)for(String candidate:candidates)if(line.startsWith(candidate,i)){hit=candidate;break;}}
                if(hit!=null){result.append(phrases.get(hit));i+=hit.length();}else{result.append((all?full:light).getOrDefault(k,k));i+=k.length();}
            }return result.toString();
        }
    }
