package io.nmd29.wvttsbridge.catalog;

import io.nmd29.wvttsbridge.narration.CueContext;
import io.nmd29.wvttsbridge.history_storage.FeedCache;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public final class BiliAccountStore {
    private static final String ALIAS="bilidub-bilibili-session-v1",PREFS="bili_account";
    private static synchronized SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS,null);
    }
    public static boolean exists(Context c){return !c.getSharedPreferences(PREFS,0).getString("session","").isEmpty();}
    public static String feedScope(Context c){String blob=c.getSharedPreferences(PREFS,0).getString("session","");return blob.isEmpty()?"guest":CueContext.hash("feed-session-v1",blob);}
    public static String label(Context c){return exists(c)?"Đã lưu phiên":"Chưa đăng nhập";}
    public static synchronized String read(Context c)throws Exception{
        String blob=c.getSharedPreferences(PREFS,0).getString("session","");
        if(blob.isEmpty())return "";
        String[] p=blob.split(":",2);if(p.length!=2)throw new IllegalStateException("Phiên không đọc được");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p[0],Base64.NO_WRAP)));
        return BiliCookie.normalize(new String(cipher.doFinal(Base64.decode(p[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
    }
    public static synchronized void save(Context c,String raw)throws Exception{
        String cookie=BiliCookie.normalize(raw);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String blob=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(cookie.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!c.getSharedPreferences(PREFS,0).edit().putString("session",blob).commit())throw new IllegalStateException("Không lưu được phiên");
        FeedCache.clearLists(c);
    }
    public static synchronized void clear(Context c)throws Exception{
        if(!c.getSharedPreferences(PREFS,0).edit().clear().commit())throw new IllegalStateException("Không xóa được phiên");
        FeedCache.clearLists(c);
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(ks.containsAlias(ALIAS))ks.deleteEntry(ALIAS);
    }
}
