package com.iceclient.app;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.os.SystemClock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.lenni0451.commons.httpclient.HttpClient;
import net.raphimc.minecraftauth.MinecraftAuth;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.minecraftauth.bedrock.model.MinecraftCertificateChain;
import net.raphimc.minecraftauth.msa.data.MsaConstants;
import net.raphimc.minecraftauth.msa.data.MsaEnvironment;
import net.raphimc.minecraftauth.msa.exception.MsaRequestException;
import net.raphimc.minecraftauth.msa.model.MsaApplicationConfig;
import net.raphimc.minecraftauth.msa.model.MsaDeviceCode;
import net.raphimc.minecraftauth.msa.model.MsaToken;
import net.raphimc.minecraftauth.msa.request.MsaDeviceCodeRequest;
import net.raphimc.minecraftauth.msa.request.MsaDeviceCodeTokenRequest;
import net.raphimc.minecraftauth.xbl.model.XblUserProfile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Ice's Microsoft sign-in and Bedrock session store.
 *
 * Uses MinecraftAuth's Bedrock Android application configuration, device-code
 * sign-in, Xbox profile exchange and Minecraft certificate chain. Tokens are
 * encrypted with an Android Keystore AES-GCM key.
 */
public final class MicrosoftAccountAuth {
    private static final String PREFS = "ice_microsoft_auth";
    private static final String KEY_CONNECTED = "connected";
    private static final String KEY_AUTH_ENCRYPTED = "bedrock_auth_encrypted";
    private static final String KEY_AUTH_IV = "bedrock_auth_iv";
    private static final String KEY_MINECRAFT_NAME = "minecraft_name";
    private static final String KEY_GAMERTAG = "xbox_gamertag";
    private static final String KEY_XUID = "xuid";
    private static final String KEYSTORE_ALIAS = "ice_bedrock_auth_v1";

    // The Bedrock version targeted by this Ice alpha.
    public static final String GAME_VERSION = "1.26.70.3";

    private MicrosoftAccountAuth() {}

    public static boolean isConnected(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_CONNECTED, false)
                && !prefs.getString(KEY_AUTH_ENCRYPTED, "").isEmpty()
                && !prefs.getString(KEY_AUTH_IV, "").isEmpty();
    }

    public static String getMinecraftName(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_MINECRAFT_NAME, "");
    }

    public static String getGamertag(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_GAMERTAG, "");
    }

    public static String getXuid(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_XUID, "");
    }

    /**
     * Performs Microsoft device-code sign-in, then verifies the Xbox profile and
     * obtains the Minecraft Bedrock certificate chain before saving the account.
     */
    public static BedrockAuthManager loginWithDeviceCode(
            Context context,
            Consumer<MsaDeviceCode> codeCallback,
            Consumer<String> statusCallback,
            BooleanSupplier cancelled
    ) throws Exception {
        Context appContext = context.getApplicationContext();
        HttpClient httpClient = MinecraftAuth.createHttpClient("IceClient-Android");
        MsaApplicationConfig config = new MsaApplicationConfig(
                MsaConstants.BEDROCK_ANDROID_TITLE_ID,
                MsaConstants.SCOPE_TITLE_AUTH,
                null,
                MsaEnvironment.LIVE.getNativeClientUrl(),
                MsaEnvironment.LIVE
        );

        MsaDeviceCode deviceCode = httpClient.executeAndHandle(new MsaDeviceCodeRequest(config));
        if (codeCallback != null) codeCallback.accept(deviceCode);
        emit(statusCallback, "Waiting for Microsoft approval…");

        long intervalMs = Math.max(1000L, deviceCode.getIntervalMs());
        MsaToken msaToken = null;
        while (!deviceCode.isExpired()) {
            ensureNotCancelled(cancelled);
            sleepWithCancellation(intervalMs, cancelled);
            ensureNotCancelled(cancelled);

            try {
                msaToken = httpClient.executeAndHandle(new MsaDeviceCodeTokenRequest(config, deviceCode));
                break;
            } catch (MsaRequestException error) {
                String code = error.getError() == null
                        ? "" : error.getError().trim().toLowerCase(Locale.ROOT);
                int status = error.getResponse() == null ? 0 : error.getResponse().getStatusCode();

                if ("authorization_pending".equals(code) || (status == 400 && code.isEmpty())) {
                    emit(statusCallback, "Waiting for Microsoft approval…");
                    continue;
                }
                if ("slow_down".equals(code)) {
                    intervalMs += 5000L;
                    emit(statusCallback, "Microsoft asked Ice to slow down sign-in checks…");
                    continue;
                }
                if ("temporarily_unavailable".equals(code)) {
                    emit(statusCallback, "Microsoft is temporarily unavailable. Retrying…");
                    continue;
                }
                if ("authorization_declined".equals(code) || "access_denied".equals(code)) {
                    throw new IOException("Microsoft sign-in was declined.");
                }
                if ("expired_token".equals(code)) {
                    throw new TimeoutException("The Microsoft sign-in code expired. Start again.");
                }
                if ("bad_verification_code".equals(code)) {
                    throw new IOException("Microsoft rejected the sign-in code. Start again.");
                }
                throw error;
            }
        }

        ensureNotCancelled(cancelled);
        if (msaToken == null) {
            throw new TimeoutException("The Microsoft sign-in code expired. Start again.");
        }

        emit(statusCallback, "Connecting to Xbox Live…");
        BedrockAuthManager authManager = BedrockAuthManager.create(httpClient, GAME_VERSION)
                .msaApplicationConfig(config)
                .login(msaToken);

        emit(statusCallback, "Checking your Xbox profile…");
        XblUserProfile xboxProfile = authManager.getXboxUserProfile().getUpToDate();

        emit(statusCallback, "Getting your Minecraft Bedrock session…");
        MinecraftCertificateChain certificateChain = authManager.getMinecraftCertificateChain().getUpToDate();

        String minecraftName = certificateChain.getIdentityDisplayName();
        String xuid = certificateChain.getIdentityXuid();
        Map<String, String> settings = xboxProfile.getSettings();
        String gamertag = settings == null ? "" : settings.get("Gamertag");

        saveSession(appContext, authManager, minecraftName, gamertag, xuid);
        authManager.getChangeListeners().add(() -> {
            try {
                saveAuthManagerJson(appContext, BedrockAuthManager.toJson(authManager).toString());
            } catch (Exception ignored) {
                // Keep the last successful encrypted token snapshot.
            }
        });

        emit(statusCallback, "Minecraft Bedrock account connected.");
        return authManager;
    }

    /** Restores the encrypted Bedrock auth manager for the future in-app runtime bridge. */
    public static BedrockAuthManager loadSavedAuthManager(Context context) throws Exception {
        String json = decryptSavedAuthManager(context);
        if (json.isEmpty()) throw new IOException("No saved Minecraft Bedrock account is available.");
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        HttpClient httpClient = MinecraftAuth.createHttpClient("IceClient-Android");
        BedrockAuthManager manager = BedrockAuthManager.fromJson(httpClient, GAME_VERSION, object);
        manager.getChangeListeners().add(() -> {
            try {
                saveAuthManagerJson(context.getApplicationContext(), BedrockAuthManager.toJson(manager).toString());
            } catch (Exception ignored) {
                // Keep the last successful encrypted token snapshot.
            }
        });
        return manager;
    }

    private static synchronized void saveSession(
            Context context,
            BedrockAuthManager authManager,
            String minecraftName,
            String gamertag,
            String xuid
    ) throws GeneralSecurityException, IOException {
        String json = BedrockAuthManager.toJson(authManager).toString();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] encrypted = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_AUTH_ENCRYPTED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_AUTH_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putString(KEY_MINECRAFT_NAME, minecraftName == null ? "" : minecraftName)
                .putString(KEY_GAMERTAG, gamertag == null ? "" : gamertag)
                .putString(KEY_XUID, xuid == null ? "" : xuid)
                .putBoolean(KEY_CONNECTED, true)
                .apply();
    }

    private static synchronized void saveAuthManagerJson(Context context, String json)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] encrypted = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_AUTH_ENCRYPTED, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_AUTH_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
                .putBoolean(KEY_CONNECTED, true)
                .apply();
    }

    private static String decryptSavedAuthManager(Context context)
            throws GeneralSecurityException, IOException {
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String encrypted = prefs.getString(KEY_AUTH_ENCRYPTED, "");
        String iv = prefs.getString(KEY_AUTH_IV, "");
        if (encrypted.isEmpty() || iv.isEmpty()) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(),
                new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        byte[] plaintext = cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP));
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    public static boolean clearSession(Context context) {
        boolean preferencesCleared = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().clear().commit();
        boolean keyCleared = false;
        try {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias(KEYSTORE_ALIAS)) store.deleteEntry(KEYSTORE_ALIAS);
            keyCleared = !store.containsAlias(KEYSTORE_ALIAS);
        } catch (Exception error) {
            keyCleared = false;
        }
        return preferencesCleared && keyCleared;
    }

    public static String describeError(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && !message.trim().isEmpty() && !"{}".equals(message.trim())) {
                return message.length() > 360 ? message.substring(0, 360) : message;
            }
            if (current.getCause() == current) break;
            current = current.getCause();
        }
        return "Microsoft, Xbox or Minecraft authentication failed. Check the account and try again.";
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
        if (!(key instanceof SecretKey)) {
            throw new GeneralSecurityException("Could not access Ice's Android Keystore key.");
        }
        return (SecretKey) key;
    }

    private static void emit(Consumer<String> callback, String status) {
        if (callback != null) callback.accept(status);
    }

    private static void ensureNotCancelled(BooleanSupplier cancelled) throws InterruptedException {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) {
            throw new InterruptedException("Microsoft sign-in was cancelled.");
        }
    }

    private static void sleepWithCancellation(long delayMs, BooleanSupplier cancelled) throws InterruptedException {
        long target = SystemClock.elapsedRealtime() + Math.max(0L, delayMs);
        while (true) {
            ensureNotCancelled(cancelled);
            long remaining = target - SystemClock.elapsedRealtime();
            if (remaining <= 0L) return;
            Thread.sleep(Math.min(remaining, 250L));
        }
    }
}
