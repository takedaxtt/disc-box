package com.takeda.xbox360presence;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class ConnectionStore {

    private static final String PREFS = "discbox_connections";
    private static final String KEY_ALIAS = "DiscBoxConnectionKey";
    private static final int MAX_HISTORY = 5;

    private final SharedPreferences prefs;

    public ConnectionStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void save(String category, String value, boolean encrypted) {
        if (value == null || value.trim().isEmpty()) return;

        try {
            String stored = encrypted ? encrypt(value) : value;
            if (stored == null) return;

            JSONArray history = new JSONArray();
            history.put(stored);

            for (String item : getStored(category)) {
                if (history.length() >= MAX_HISTORY) break;

                String existingValue = encrypted ? decrypt(item) : item;

                if (existingValue != null && !existingValue.equals(value)) {
                    history.put(item);
                }
            }

            prefs.edit().putString(category, history.toString()).apply();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public List<String> getValues(String category, boolean encrypted) {
        List<String> result = new ArrayList<>();

        for (String item : getStored(category)) {
            if (encrypted) {
                String decrypted = decrypt(item);
                if (decrypted != null) result.add(decrypted);
            } else {
                result.add(item);
            }
        }

        return result;
    }

    private List<String> getStored(String category) {
        List<String> result = new ArrayList<>();

        try {
            String json = prefs.getString(category, "[]");
            JSONArray array = new JSONArray(json);

            for (int i = 0; i < array.length(); i++) {
                result.add(array.getString(i));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return result;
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
        byte[] data = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));

        byte[] combined = new byte[iv.length + data.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(data, 0, combined, iv.length, data.length);

        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private String decrypt(String value) {
        try {
            byte[] combined = Base64.decode(value, Base64.NO_WRAP);

            if (combined.length <= 12) return null;

            byte[] iv = new byte[12];
            byte[] data = new byte[combined.length - 12];

            System.arraycopy(combined, 0, iv, 0, 12);
            System.arraycopy(combined, 12, data, 0, data.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    getSecretKey(),
                    new GCMParameterSpec(128, iv)
            );

            return new String(cipher.doFinal(data), StandardCharsets.UTF_8);

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
