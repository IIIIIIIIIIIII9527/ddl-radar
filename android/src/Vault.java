package cn.ddlradar.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Vault {
    private static final String NAME = "ddl.deepseek";
    private final SharedPreferences prefs;

    Vault(Context c) { prefs = c.getSharedPreferences("vault", Context.MODE_PRIVATE); }
    boolean configured() { return prefs.contains("token"); }

    private KeyStore store() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return ks;
    }
    void save(String token) throws Exception {
        KeyStore ks = store();
        if (!ks.containsAlias(NAME)) {
            KeyGenerator g = KeyGenerator.getInstance("AES","AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, ks.getKey(NAME,null));
        byte[] data = cipher.doFinal(token.getBytes(UTF_8));
        if(!prefs.edit().putString("token", Base64.encodeToString(data,Base64.NO_WRAP))
            .putString("iv", Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)).commit())
            throw new java.io.IOException();
    }
    String read() throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,store().getKey(NAME,null),
            new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(prefs.getString("token",""),Base64.NO_WRAP)),UTF_8);
    }
    void clear() throws Exception {
        store().deleteEntry(NAME);
        if (!prefs.edit().clear().commit()) throw new java.io.IOException();
    }
}
