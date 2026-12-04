package com.nn.messenger;

import android.os.Handler;
import android.os.Looper;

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
 * Minimal Supabase Auth REST client.
 *
 * Uses only the public anon/publishable key. Never put a service_role key in the APK.
 * Callbacks are posted to the main thread. A caller must still check isConfigured()
 * and must not treat a successful OTP request as a verified login.
 */
public final class SupabaseAuthClient {
    public interface Callback {
        void onSuccess(JSONObject response);
        void onError(String message);
    }

    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;

    private SupabaseAuthClient() {}

    public static boolean isConfigured() {
        return BuildConfig.SUPABASE_URL != null
                && !BuildConfig.SUPABASE_URL.trim().isEmpty()
                && BuildConfig.SUPABASE_ANON_KEY != null
                && !BuildConfig.SUPABASE_ANON_KEY.trim().isEmpty();
    }

    public static void requestPhoneOtp(String phoneE164, String displayName, String username, Callback callback) {
        if (phoneE164 == null || !phoneE164.matches("^\\\\+[1-9][0-9]{6,14}$")) {
            postError(callback, "Укажи номер в международном формате, например +33123456789.");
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
        if (!isConfigured()) {
            postError(callback, "Supabase ещё не подключён. Добавь Project URL и публичный ключ в Gradle.");
            return;
        }

        IO.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String base = BuildConfig.SUPABASE_URL.trim().replaceAll("/+$", "");
                connection = (HttpURLConnection) new URL(base + path).openConnection();
                connection.setRequestMethod(method);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY.trim());
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                if (accessToken != null && !accessToken.trim().isEmpty()) {
                    connection.setRequestProperty("Authorization", "Bearer " + accessToken.trim());
                } else {
                    connection.setRequestProperty("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY.trim());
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
                    MAIN.post(() -> {
                        if (callback != null) callback.onSuccess(response);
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
}
