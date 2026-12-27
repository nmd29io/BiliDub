package io.nmd29.wvttsbridge.catalog;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Dedicated encrypted store; no Bilibili account/cache mutation. */
public final class XSessionStore {
    private static final String PREF="x_session_v1",ALIAS="bilidub-x-session-v1";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    public static String scope(Context c){return prefs(c).getString("scope","guest");}
    public static boolean present(Context c){return prefs(c).contains("encrypted");}
    private static SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            gen.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS,null);
    }
    public static synchronized XSession read(Context c)throws Exception{
        String enc=prefs(c).getString("encrypted","");
        if(enc.isEmpty())return null;
        String[] p=enc.split(":",2);
        if(p.length!=2)throw new IllegalStateException("X session invalid");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p[0],Base64.NO_WRAP)));
        XSession session=XSession.parse(new String(cipher.doFinal(Base64.decode(p[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
        if(session==null)throw new IllegalStateException("X session invalid");
        return session;
    }
    public static synchronized void save(Context c,XSession session)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String enc=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(session.cookie.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!prefs(c).edit().putString("encrypted",enc).putString("scope",UUID.randomUUID().toString()).commit())throw new IllegalStateException("X session save failed");
    }
    public static synchronized boolean clear(Context c){
        boolean ok=prefs(c).edit().clear().putString("scope",UUID.randomUUID().toString()).commit();
        if(ok)try{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(ALIAS);}catch(Exception ignored){}
        return ok;
    }
}
