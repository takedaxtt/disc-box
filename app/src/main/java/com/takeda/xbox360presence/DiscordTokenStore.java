package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public final class DiscordTokenStore {

    private static final String PREFS = "discbox_discord_secure";
    private static final String TOKEN_DATA = "oauth_tokens";
    private static final String KEY_ALIAS = "DiscBoxDiscordTokenKey";

    private final SharedPreferences prefs;

    public DiscordTokenStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
        );
    }

    public synchronized boolean save(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresAt
    ) {
        if (accessToken == null || accessToken.isEmpty()
                || refreshToken == null || refreshToken.isEmpty()) {
            return false;
        }

        try {
            JSONObject data = new JSONObject();
            data.put("access_token", accessToken);
            data.put("refresh_token", refreshToken);
            data.put("token_type", tokenType);
            data.put("expires_at", expiresAt);

            String encrypted = encrypt(data.toString());

            return prefs.edit()
                    .putString(TOKEN_DATA, encrypted)
                    .commit();

        } catch (Exception e) {
            return false;
        }
    }

    public synchronized JSONObject load() {
        try {
            String encrypted = prefs.getString(TOKEN_DATA, null);

            if (encrypted == null || encrypted.isEmpty()) {
                return null;
            }

            String decrypted = decrypt(encrypted);

            if (decrypted == null) {
                return null;
            }

            return new JSONObject(decrypted);

        } catch (Exception e) {
            return null;
        }
    }

    public synchronized long getExpirationRemainingMillis() {
        JSONObject data = load();

        if (data == null) {
            return -1L;
        }

        long expiresAt = data.optLong("expires_at", 0L);

        if (expiresAt <= 0L) {
            return -1L;
        }

        return expiresAt - System.currentTimeMillis();
    }

    public synchronized boolean exists() {
        return prefs.contains(TOKEN_DATA);
    }

    public synchronized void clear() {
        prefs.edit().remove(TOKEN_DATA).commit();

        try {
            KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
            keyStore.load(null);

            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS);
            }
        } catch (Exception ignored) {
        }
    }

    private SecretKey getSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);

        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        }

        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
        );

        generator.init(new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
        )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());

        return generator.generateKey();
    }

    private String encrypt(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey());

        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(
                value.getBytes(StandardCharsets.UTF_8)
        );

        byte[] combined = new byte[iv.length + encrypted.length];

        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private String decrypt(String value) throws Exception {
        byte[] combined = Base64.decode(value, Base64.NO_WRAP);

        if (combined.length <= 12) {
            throw new IllegalArgumentException("Invalid encrypted data");
        }

        byte[] iv = new byte[12];
        byte[] encrypted = new byte[combined.length - 12];

        System.arraycopy(combined, 0, iv, 0, 12);
        System.arraycopy(combined, 12, encrypted, 0, encrypted.length);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

        cipher.init(
                Cipher.DECRYPT_MODE,
                getSecretKey(),
                new GCMParameterSpec(128, iv)
        );

        return new String(
                cipher.doFinal(encrypted),
                StandardCharsets.UTF_8
        );
    }
}
