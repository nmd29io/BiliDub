package io.nmd29.wvttsbridge;

/** Persisted text rules and the original one-time, backup-preserving migration. */
final class SpeechRuleSettings {
    static final PreferenceStore.Key<Boolean> REPLACE=PreferenceStore.key("ttsTextReplaceEnabled",true);
    static final PreferenceStore.Key<String> RULES=PreferenceStore.key("ttsTextReplacements",""),OMIT=PreferenceStore.key("ttsTextOmissions",""),INACTIVE=PreferenceStore.key("ttsTextLegacyInactive","");
    private static final PreferenceStore.Key<Boolean> MIGRATED=PreferenceStore.key("ttsTextUnifiedV1",false);
    static boolean isRuleKey(String key){return REPLACE.matches(key)||RULES.matches(key)||OMIT.matches(key);}
    static synchronized void migrate(PreferenceStore p){
        if(p.get(MIGRATED))return;
        TextRuleConfig.Migration m=TextRuleConfig.migrate(p.get(PreferenceStore.key("ttsTextFilterEnabled",true)),
            p.get(PreferenceStore.key("ttsTextFilterTerms",SpeechTextRules.DEFAULT_TERMS)),p.get(REPLACE),p.get(RULES),p.get(OMIT));
        p.edit().put(PreferenceStore.key("ttsTextLegacyRulesBackup",""),p.get(RULES)).put(PreferenceStore.key("ttsTextLegacyOmitBackup",""),p.get(OMIT))
            .put(RULES,m.replacements).put(OMIT,m.omissions).put(INACTIVE,m.inactive).put(MIGRATED,true).apply();
    }
    static SpeechTextRules read(PreferenceStore p){
        migrate(p);
        try{return SpeechTextRules.create(p.get(REPLACE),p.get(RULES),p.get(OMIT));}
        catch(IllegalArgumentException e){return SpeechTextRules.create(false,"","");}
    }
}
