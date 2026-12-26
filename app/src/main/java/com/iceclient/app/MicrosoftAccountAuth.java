package com.iceclient.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

/** Microsoft device-code OAuth for an Ice-owned public client registration. */
public final class MicrosoftAccountAuth {
    private static final String AUTHORITY =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final String SCOPES = "xboxlive.signin xboxlive.offline_access";
    private static final String PREFS = "ice_microsoft_auth";
    private static final String KEY_CLIENT_ID = "client_id";
    private static final String KEY_REFRESH_ENCRYPTED = "refresh_token_encrypted";
    private static final String KEY_REFRESH_IV = "refresh_token_iv";
    private static final String KEY_CONNECTED = "connected";
    private static final String KEYSTORE_ALIAS = "ice_microsoft_refresh_v1";
    private MicrosoftAccountAuth() {}

    public static String getClientId(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CLIENT_ID, "");
    }

    public static void saveClientId(Context context, String clientId) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CLIENT_ID, clientId).apply();
    }

    public static boolean isConnected(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CONNECTED, false);
    }

    public static JSONObject requestDeviceCode(String clientId) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("client_id", clientId);
        values.put("scope", SCOPES);
        JSONObject response = postForm(AUTHORITY + "devicecode", values);
        if (response.optString("device_code", "").isEmpty()
                || response.optString("user_code", "").isEmpty()) {
            throw oauthError(response, "Microsoft did not return a device sign-in code.");
        }
        return response;
    }

    public static JSONObject pollForToken(String clientId, String deviceCode) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("client_id", clientId);
        values.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
        values.put("device_code", deviceCode);
        return postForm(AUTHORITY + "token", values);
    }

    public static void saveSession(Context context, String clientId, String refreshToken)
            throws GeneralSecurityException, IOException {
        if (refreshToken == null || refreshToken.isEmpty()) {
            throw new IOException("Microsoft did not return a refresh token.");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] encrypted = cipher.doFinal(refreshToken.getBytes(StandardCharsets.UTF_8));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_CLIENT_ID, clientId)
                .putString(KEY_REFRESH_ENCRYPTED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_REFRESH_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putBoolean(KEY_CONNECTED, true)
                .apply();
    }

    /** Used by the future Xbox/XSTS bridge; never expose the token in UI or logs. */
    public static String readRefreshToken(Context context) throws GeneralSecurityException, IOException {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String encryptedValue = prefs.getString(KEY_REFRESH_ENCRYPTED, "");
        String ivValue = prefs.getString(KEY_REFRESH_IV, "");
        if (encryptedValue.isEmpty() || ivValue.isEmpty()) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                new GCMParameterSpec(128, Base64.decode(ivValue, Base64.NO_WRAP)));
        byte[] plaintext = cipher.doFinal(Base64.decode(encryptedValue, Base64.NO_WRAP));
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    public static void clearSession(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(KEYSTORE_ALIAS)) store.deleteEntry(KEYSTORE_ALIAS);
        } catch (Exception ignored) {
            // The encrypted token has already been removed from preferences.
        }
    }

    private static SecretKey getOrCreateKey() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(KEYSTORE_ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            generator.generateKey();
        }
        java.security.Key key = store.getKey(KEYSTORE_ALIAS, null);
        if (!(key instanceof SecretKey)) throw new GeneralSecurityException("Could not access the Android Keystore key.");
        return (SecretKey) key;
    }

    private static JSONObject postForm(String endpoint, Map<String, String> values) throws IOException {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (body.length() > 0) body.append('&');
            body.append(URLEncoder.encode(entry.getKey(), "UTF-8"));
            body.append('=');
            body.append(URLEncoder.encode(entry.getValue(), "UTF-8"));
        }
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }
            int status = connection.getResponseCode();
            InputStream responseStream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (responseStream == null) throw new IOException("Microsoft returned an empty response (HTTP " + status + ").");
            byte[] responseBytes;
            try (InputStream input = responseStream; ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                int count;
                while ((count = input.read(chunk)) != -1) buffer.write(chunk, 0, count);
                responseBytes = buffer.toByteArray();
            }
            JSONObject response;
            try {
                response = new JSONObject(new String(responseBytes, StandardCharsets.UTF_8));
            } catch (JSONException error) {
                throw new IOException("Microsoft returned an unreadable response (HTTP " + status + ").", error);
            }
            if (status >= 500) throw oauthError(response, "Microsoft authentication service is temporarily unavailable.");
            return response;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static IOException oauthError(JSONObject response, String fallback) {
        String detail = response.optString("error_description", "");
        if (detail.isEmpty()) detail = response.optString("error", fallback);
        return new IOException(detail);
    }
}
