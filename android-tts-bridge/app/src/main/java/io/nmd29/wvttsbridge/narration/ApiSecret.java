package io.nmd29.wvttsbridge.narration;

import io.nmd29.wvttsbridge.subtitle_asr.AsrConfig;
import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;

/** Key stored separately from settings, protected by Android Keystore. */
public final class ApiSecret {
    private static final String ALIAS="bilidub-custom-api-v1";
    private static synchronized javax.crypto.SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();
        }
        return (javax.crypto.SecretKey)ks.getKey(ALIAS,null);
    }
    public static String read(Context c,Settings settings)throws Exception{
        return settings.isApi()?read(c,settings.isIndex(),settings.apiUrl()):"";
    }
    public static String read(Context c,boolean preset,String endpoint)throws Exception{
        return readProfile(c,preset?"index_":"",Settings.endpoint(endpoint));
    }
    public static String readAsr(Context c,String endpoint)throws Exception{return readProfile(c,"asr_",AsrConfig.endpoint(endpoint));}
    private static String readProfile(Context c,String prefix,String endpoint)throws Exception{
        if(!CueContext.hash(endpoint).equals(c.getSharedPreferences("api_secrets",0).getString(prefix+"endpoint","")))return "";
        String s=c.getSharedPreferences("api_secrets",0).getString(prefix+"key","");
        if(s.isEmpty())return "";
        String[] parts=s.split(":",2);if(parts.length!=2)throw new IllegalStateException("API key không hợp lệ");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    public static void save(Context c,boolean preset,String endpoint,String s)throws Exception{
        saveProfile(c,preset?"index_":"",Settings.endpoint(endpoint),s);
    }
    public static void saveAsr(Context c,String endpoint,String s)throws Exception{saveProfile(c,"asr_",AsrConfig.endpoint(endpoint),s);}
    private static void saveProfile(Context c,String prefix,String endpoint,String s)throws Exception{
        if(s.isEmpty()){if(!c.getSharedPreferences("api_secrets",0).edit().remove(prefix+"key").remove(prefix+"endpoint").commit())throw new IllegalStateException("Không lưu được API key");return;}
        if(s.length()>4096||s.contains("\r")||s.contains("\n"))throw new IllegalArgumentException("API key không hợp lệ");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String encrypted=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(s.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!c.getSharedPreferences("api_secrets",0).edit().putString(prefix+"key",encrypted).putString(prefix+"endpoint",CueContext.hash(endpoint)).commit())throw new IllegalStateException("Không lưu được API key");
    }
}
