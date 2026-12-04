package com.nn.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal Supabase Auth and REST client.
 * Only anon/publishable keys are accepted; service_role keys must never be bundled in an APK.
 */
public final class SupabaseAuthClient {
    public interface Callback {
        void onSuccess(JSONObject response);
        void onError(String message);
    }

    private static final String CONFIG_STORE = "nn_api_config";
    private static final String URL_ENTRY = "project_url";
    private static final String KEY_ENTRY = "public_key";
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static volatile String runtimeUrl = "";
    private static volatile String runtimePublicKey = "";

    private SupabaseAuthClient() {}

    public static void loadConfig(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(CONFIG_STORE, Context.MODE_PRIVATE);
        runtimeUrl = preferences.getString(URL_ENTRY, "");
        runtimePublicKey = preferences.getString(KEY_ENTRY, "");
    }

    public static String getConfiguredUrl() {
        return runtimeUrl.isEmpty() ? safe(BuildConfig.SUPABASE_URL) : runtimeUrl;
    }

    public static String getConfiguredPublicKey() {
        return runtimePublicKey.isEmpty() ? safe(BuildConfig.SUPABASE_ANON_KEY) : runtimePublicKey;
    }

    public static boolean isConfigured() {
        return !getConfiguredUrl().isEmpty() && !getConfiguredPublicKey().isEmpty();
    }

    /** Returns null after saving, or a user-readable validation error. */
    public static String saveConfig(Context context, String projectUrl, String publicKey) {
        String error = validateConfig(projectUrl, publicKey);
        if (error != null) return error;
        String cleanUrl = projectUrl.trim().replaceAll("/+$", "");
        String cleanKey = publicKey.trim();
        context.getSharedPreferences(CONFIG_STORE, Context.MODE_PRIVATE).edit()
                .putString(URL_ENTRY, cleanUrl)
                .putString(KEY_ENTRY, cleanKey)
                .apply();
        runtimeUrl = cleanUrl;
        runtimePublicKey = cleanKey;
        return null;
    }

    public static void clearConfig(Context context) {
        context.getSharedPreferences(CONFIG_STORE, Context.MODE_PRIVATE).edit()
                .clear().apply();
        runtimeUrl = "";
        runtimePublicKey = "";
    }

    private static String validateConfig(String projectUrl, String publicKey) {
        if (projectUrl == null || projectUrl.trim().isEmpty()) {
            return "Укажи Project URL из Supabase.";
        }
        try {
            URL parsed = new URL(projectUrl.trim());
            if (!"https".equalsIgnoreCase(parsed.getProtocol()) || parsed.getHost().isEmpty()
                    || (parsed.getPath() != null && !parsed.getPath().isEmpty() && !"/".equals(parsed.getPath()))
                    || parsed.getQuery() != null || parsed.getRef() != null) {
                return "Project URL должен быть HTTPS-адресом проекта Supabase без дополнительных путей.";
            }
        } catch (Exception error) {
            return "Project URL выглядит неверно. Пример: https://xxxxx.supabase.co";
        }
        if (publicKey == null || publicKey.trim().length() < 24) {
            return "Вставь публичный anon / publishable key из настроек API проекта.";
        }
        String candidate = publicKey.trim();
        if (candidate.startsWith("sb_secret_")) {
            return "Это secret key. Используй только публичный sb_publishable_ ключ или anon key.";
        }
        String[] jwtParts = candidate.split("\\.");
        if (jwtParts.length == 3) {
            try {
                byte[] decoded = Base64.decode(jwtParts[1],
                        Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
                JSONObject claims = new JSONObject(new String(decoded, StandardCharsets.UTF_8));
                if ("service_role".equals(claims.optString("role"))) {
                    return "Это service_role key. Он не должен попадать в мобильное приложение. Возьми публичный anon key.";
                }
            } catch (Exception ignored) {
                // The connection check will provide a precise error for an invalid public key.
            }
        }
        return null;
    }

    public static void checkConnection(Callback callback) {
        if (!isConfigured()) {
            postError(callback, "Сначала укажи Project URL и публичный ключ Supabase.");
            return;
        }
        execute("GET", "/auth/v1/settings", null, null, new Callback() {
            @Override public void onSuccess(JSONObject authSettings) {
                execute("GET", "/rest/v1/nn_profiles?select=nn_id&limit=1", null, null,
                        new Callback() {
                            @Override public void onSuccess(JSONObject profiles) {
                                if (callback != null) {
                                    JSONObject result = new JSONObject();
                                    try {
                                        result.put("auth_api", "ok");
                                        result.put("nn_profiles", "ok");
                                    } catch (JSONException ignored) {}
                                    callback.onSuccess(result);
                                }
                            }
                            @Override public void onError(String message) {
                                postError(callback, "Supabase доступен, но таблица nn_profiles не найдена или недоступна. Примени SQL-миграцию NN. Детали: " + message);
                            }
                        });
            }
            @Override public void onError(String message) {
                postError(callback, "Не удалось связаться с Supabase Auth. Проверь URL и публичный ключ. Детали: " + message);
            }
        });
    }

    public static void requestPhoneOtp(String phoneE164, String displayName, String username, Callback callback) {
        if (phoneE164 == null || !phoneE164.matches("^\\+[1-9][0-9]{6,14}$")) {
            postError(callback, "Укажи номер в международном формате.");
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            JSONObject metadata = new JSONObject();
            metadata.put("display_name", displayName == null ? "" : displayName.trim());
            metadata.put("username", username == null ? "" : username.trim().replace("@", ""));
            payload.put("phone", phoneE164);
            payload.put("create_user", true);
            payload.put("data", metadata);
        } catch (JSONException error) {
            postError(callback, "Не удалось подготовить запрос.");
            return;
        }
        execute("POST", "/auth/v1/otp", null, payload, callback);
    }

    public static void getProfile(String accessToken, String userId, Callback callback) {
        if (accessToken == null || accessToken.trim().isEmpty() || userId == null
                || !userId.matches("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")) {
            postError(callback, "Не удалось проверить профиль аккаунта.");
            return;
        }
        execute("GET", "/rest/v1/nn_profiles?id=eq." + userId + "&select=nn_id,username,display_name,role",
                accessToken, null, callback);
    }

    public static void verifyPhoneOtp(String phoneE164, String smsCode, Callback callback) {
        if (phoneE164 == null || !phoneE164.matches("^\\+[1-9][0-9]{6,14}$")) {
            postError(callback, "Номер телефона указан неверно.");
            return;
        }
        if (smsCode == null || !smsCode.matches("^[0-9]{4,10}$")) {
            postError(callback, "Проверь код из SMS.");
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("phone", phoneE164);
            payload.put("token", smsCode);
            payload.put("type", "sms");
        } catch (JSONException error) {
            postError(callback, "Не удалось подготовить запрос.");
            return;
        }
        execute("POST", "/auth/v1/verify", null, payload, callback);
    }

    private static void execute(String method, String path, String accessToken,
                                JSONObject payload, Callback callback) {
        execute(method, path, accessToken, payload, getConfiguredUrl(),
                getConfiguredPublicKey(), callback);
    }

    private static void execute(String method, String path, String accessToken,
                                JSONObject payload, String projectUrl, String publicKey,
                                Callback callback) {
        if (projectUrl == null || projectUrl.trim().isEmpty()
                || publicKey == null || publicKey.trim().isEmpty()) {
            postError(callback, "Supabase ещё не подключён. Открой настройки API NN.");
            return;
        }
        IO.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String base = projectUrl.trim().replaceAll("/+$", "");
                String key = publicKey.trim();
                connection = (HttpURLConnection) new URL(base + path).openConnection();
                connection.setRequestMethod(method);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setRequestProperty("apikey", key);
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                if (accessToken != null && !accessToken.trim().isEmpty()) {
                    connection.setRequestProperty("Authorization", "Bearer " + accessToken.trim());
                } else {
                    connection.setRequestProperty("Authorization", "Bearer " + key);
                }
                if (payload != null) {
                    connection.setDoOutput(true);
                    byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body);
                    }
                }

                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                String responseText = readAll(stream);
                JSONObject response;
                if (responseText.isEmpty()) {
                    response = new JSONObject();
                } else if (responseText.trim().startsWith("[")) {
                    response = new JSONObject().put("rows", new org.json.JSONArray(responseText));
                } else {
                    response = new JSONObject(responseText);
                }

                if (status >= 200 && status < 300) {
                    JSONObject successResponse = response;
                    MAIN.post(() -> {
                        if (callback != null) callback.onSuccess(successResponse);
                    });
                } else {
                    String message = response.optString("msg",
                            response.optString("message",
                                    response.optString("error_description",
                                            response.optString("error", "Supabase вернул HTTP " + status))));
                    postError(callback, message);
                }
            } catch (Exception error) {
                postError(callback, "Не удалось связаться с сервером NN: " +
                        (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage()));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) text.append(line);
        }
        return text.toString();
    }

    private static void postError(Callback callback, String message) {
        MAIN.post(() -> {
            if (callback != null) callback.onError(message);
        });
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
