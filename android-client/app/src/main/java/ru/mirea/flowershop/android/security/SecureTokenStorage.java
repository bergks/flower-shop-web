package ru.mirea.flowershop.android.security;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class SecureTokenStorage {
    private static final String ALIAS = "flower_shop_refresh";
    private static final String SLOT = "refresh";
    private final SharedPreferences preferences;

    public SecureTokenStorage(Context context) {
        preferences = context.getSharedPreferences("secure_session", Context.MODE_PRIVATE);
    }

    public String read() throws IOException {
        String stored = preferences.getString(SLOT, null);
        if (stored == null) return null;
        try {
            String[] parts = stored.split(":", -1);
            if (parts.length != 2) throw new GeneralSecurityException("Malformed ciphertext");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(false),
                    new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException error) {
            clear();
            return null;
        }
    }

    public void write(String token) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            String stored = encode(cipher.getIV()) + ":" +
                    encode(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)));
            if (!preferences.edit().putString(SLOT, stored).commit()) throw new IOException("Session write failed");
        } catch (GeneralSecurityException error) {
            throw new IOException("Secure storage unavailable", error);
        }
    }

    public void clear() throws IOException {
        if (!preferences.edit().remove(SLOT).commit()) throw new IOException("Session erase failed");
    }

    private static SecretKey key(boolean create) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
        if (existing != null || !create) return existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private static String encode(byte[] bytes) { return Base64.encodeToString(bytes, Base64.NO_WRAP); }
}
