package com.nn.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Supabase Auth and PostgREST client for NN.
 * Only anon/publishable keys are allowed in the Android app.
 */
public final class SupabaseAuthClient {
    public interface Callback {
        void onSuccess(JSONObject response);
        void onError(String message);
    }

    public interface SessionCallback {
        void onSuccess(String accessToken, String userId);
        void onError(String message);
    }

    private static final String CONFIG_STORE = "nn_api_config";
    private static final String URL_ENTRY = "project_url";
    private static final String KEY_ENTRY = "public_key";
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static final String UUID_PATTERN =
            "(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";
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

    public static String saveConfig(Context context, String projectUrl, String publicKey) {
        String error = validateConfig(projectUrl, publicKey);
        if (error != null) return error;
        String cleanUrl = projectUrl.trim().replaceAll("/+$", "");
        String cleanKey = publicKey.trim();
        context.getSharedPreferences(CONFIG_STORE, Context.MODE_PRIVATE).edit()
                .putString(URL_ENTRY, cleanUrl).putString(KEY_ENTRY, cleanKey).apply();
        runtimeUrl = cleanUrl;
        runtimePublicKey = cleanKey;
        return null;
    }

    public static void clearConfig(Context context) {
        context.getSharedPreferences(CONFIG_STORE, Context.MODE_PRIVATE).edit().clear().apply();
        runtimeUrl = "";
        runtimePublicKey = "";
    }

    public static boolean hasSavedSession(Context context) {
        JSONObject session = SecureSessionStore.read(context);
        return session != null && !session.optString("refresh_token", "").isEmpty()
                && !session.optString("user_id", "").isEmpty();
    }

    /** Returns an access token, refreshing the encrypted local session when it is close to expiry. */
    public static void getValidSession(Context context, SessionCallback callback) {
        JSONObject current = SecureSessionStore.read(context);
        if (current == null) {
            sessionError(callback, "Войди в аккаунт NN, чтобы открыть облачные чаты.");
            return;
        }
        String access = current.optString("access_token", "");
        String refresh = current.optString("refresh_token", "");
        String userId = current.optString("user_id", "");
        if (userId.matches(UUID_PATTERN) && !access.isEmpty()
                && current.optLong("expires_at", 0L) > (System.currentTimeMillis() / 1000L) + 60L) {
            sessionSuccess(callback, access, userId);
            return;
        }
        if (refresh.isEmpty() || !userId.matches(UUID_PATTERN)) {
            sessionError(callback, "Сессия NN истекла. Войди по номеру телефона ещё раз.");
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("refresh_token", refresh);
        } catch (JSONException error) {
            sessionError(callback, "Не удалось обновить сессию NN.");
            return;
        }
        execute("POST", "/auth/v1/token?grant_type=refresh_token", null, payload,
                new Callback() {
                    @Override public void onSuccess(JSONObject response) {
                        String newAccess = response.optString("access_token", "");
                        String newRefresh = response.optString("refresh_token", refresh);
                        if (newAccess.isEmpty()) {
                            sessionError(callback, "Supabase не вернул новый токен входа.");
                            return;
                        }
                        JSONObject updated = new JSONObject();
                        try {
                            updated.put("access_token", newAccess);
                            updated.put("refresh_token", newRefresh);
                            updated.put("user_id", userId);
                            updated.put("expires_at", (System.currentTimeMillis() / 1000L)
                                    + Math.max(60L, response.optLong("expires_in", 3600L)));
                            SecureSessionStore.save(context, updated);
                        } catch (Exception error) {
                            sessionError(callback, "Не удалось сохранить обновлённую сессию.");
                            return;
                        }
                        sessionSuccess(callback, newAccess, userId);
                    }
                    @Override public void onError(String message) {
                        sessionError(callback, "Не удалось обновить вход NN. Войди снова. " + message);
                    }
                });
    }

    private static String validateConfig(String projectUrl, String publicKey) {
        if (projectUrl == null || projectUrl.trim().isEmpty()) {
            return "Укажи Project URL из Supabase.";
        }
        try {
            URL parsed = new URL(projectUrl.trim());
            if (!"https".equalsIgnoreCase(parsed.getProtocol()) || parsed.getHost().isEmpty()
                    || (parsed.getPath() != null && !parsed.getPath().isEmpty()
                    && !"/".equals(parsed.getPath())) || parsed.getQuery() != null
                    || parsed.getRef() != null) {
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
                // Supabase will return the precise reason when the connection is tested.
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
                execute("GET", "/rest/v1/nn_gifts_catalog?select=id&limit=1", null, null,
                        new Callback() {
                            @Override public void onSuccess(JSONObject profiles) {
                                JSONObject result = new JSONObject();
                                try {
                                    result.put("auth_api", "ok");
                                    result.put("nn_core", "ok");
                                } catch (JSONException ignored) {}
                                if (callback != null) callback.onSuccess(result);
                            }
                            @Override public void onError(String message) {
                                postError(callback, "Supabase доступен, но таблица каталога NN не найдена или недоступна. Примени SQL-миграцию NN. Детали: " + message);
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

    public static void getProfile(String accessToken, String userId, Callback callback) {
        if (userId == null || !userId.matches(UUID_PATTERN)) {
            postError(callback, "Не удалось проверить профиль аккаунта.");
            return;
        }
        execute("GET", "/rest/v1/nn_profiles?id=eq." + encode(userId)
                + "&select=nn_id,username,display_name,role", accessToken, null, callback);
    }

    /** Finds another account by exact NN username or virtual NN ID. */
    public static void findProfile(String accessToken, String lookup, Callback callback) {
        String value = lookup == null ? "" : lookup.trim();
        if (value.startsWith("@")) value = value.substring(1);
        String filter;
        if (value.matches("(?i)^\\+888 888 [0-9]{3} [0-9]{3}$")) {
            filter = "nn_id=eq." + encode(value);
        } else if (value.matches("(?i)^[a-z0-9_]{3,24}$")) {
            filter = "username=eq." + encode(value.toLowerCase(java.util.Locale.ROOT));
        } else {
            postError(callback, "Введи точный username или NN ID вида +888 888 000 002.");
            return;
        }
        execute("GET", "/rest/v1/nn_profiles?select=id,nn_id,username,display_name&"
                + filter + "&limit=1", accessToken, null, callback);
    }

    public static void getMyChats(String accessToken, String userId, Callback callback) {
        if (userId == null || !userId.matches(UUID_PATTERN)) {
            postError(callback, "Не удалось определить аккаунт для загрузки чатов.");
            return;
        }
        String path = "/rest/v1/nn_chat_members?select=chat_id,member_role,joined_at,"
                + "nn_chats(id,title,chat_type,created_at)&user_id=eq." + encode(userId)
                + "&order=joined_at.desc";
        execute("GET", path, accessToken, null, callback);
    }

    public static void createDirectChat(String accessToken, String title,
                                        String recipientId, Callback callback) {
        if (recipientId == null || !recipientId.matches(UUID_PATTERN)) {
            postError(callback, "Не удалось проверить аккаунт собеседника.");
            return;
        }
        JSONObject payload = new JSONObject();
        JSONArray members = new JSONArray();
        members.put(recipientId);
        try {
            payload.put("p_title", title == null ? "" : title.trim());
            payload.put("p_chat_type", "direct");
            payload.put("p_member_ids", members);
        } catch (JSONException error) {
            postError(callback, "Не удалось подготовить создание диалога.");
            return;
        }
        execute("POST", "/rest/v1/rpc/nn_create_chat", accessToken, payload, callback);
    }

    public static void createGroupChat(String accessToken, String title,
                                       JSONArray memberIds, Callback callback) {
        String cleanTitle = title == null ? "" : title.trim();
        if (cleanTitle.isEmpty() || cleanTitle.length() > 80) {
            postError(callback, "Название группы должно содержать от 1 до 80 символов.");
            return;
        }
        if (memberIds == null || memberIds.length() < 1 || memberIds.length() > 199) {
            postError(callback, "Добавь от 1 до 199 участников группы.");
            return;
        }
        for (int i = 0; i < memberIds.length(); i++) {
            String id = memberIds.optString(i, "");
            if (!id.matches(UUID_PATTERN)) {
                postError(callback, "Один из участников имеет неверный NN ID.");
                return;
            }
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("p_title", cleanTitle);
            payload.put("p_chat_type", "group");
            payload.put("p_member_ids", memberIds);
        } catch (JSONException error) {
            postError(callback, "Не удалось подготовить создание группы.");
            return;
        }
        execute("POST", "/rest/v1/rpc/nn_create_chat", accessToken, payload, callback);
    }

    public static void getMessages(String accessToken, String chatId, Callback callback) {
        if (chatId == null || !chatId.matches(UUID_PATTERN)) {
            postError(callback, "Идентификатор чата неверен.");
            return;
        }
        String path = "/rest/v1/nn_messages?select=id,chat_id,sender_id,body,created_at"
                + "&chat_id=eq." + encode(chatId) + "&order=created_at.asc&limit=200";
        execute("GET", path, accessToken, null, callback);
    }

    public static void sendMessage(String accessToken, String chatId, String userId,
                                   String body, Callback callback) {
        String value = body == null ? "" : body.trim();
        if (chatId == null || !chatId.matches(UUID_PATTERN)
                || userId == null || !userId.matches(UUID_PATTERN)) {
            postError(callback, "Не удалось определить чат или отправителя.");
            return;
        }
        if (value.isEmpty() || value.length() > 4000) {
            postError(callback, "Сообщение должно содержать от 1 до 4000 символов.");
            return;
        }
        JSONObject payload = new JSONObject();
        try {
            payload.put("chat_id", chatId);
            payload.put("sender_id", userId);
            payload.put("body", value);
        } catch (JSONException error) {
            postError(callback, "Не удалось подготовить сообщение.");
            return;
        }
        execute("POST", "/rest/v1/nn_messages", accessToken, payload, callback);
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
            postError(callback, "Supabase ещё не подключён. Открой настройки сервера NN.");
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
                String trimmed = responseText.trim();
                if (trimmed.isEmpty()) {
                    response = new JSONObject();
                } else if (trimmed.startsWith("[")) {
                    response = new JSONObject().put("rows", new JSONArray(trimmed));
                } else if (trimmed.startsWith("{")) {
                    response = new JSONObject(trimmed);
                } else {
                    response = new JSONObject().put("value", new JSONArray("[" + trimmed + "]").opt(0));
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
                postError(callback, "Не удалось связаться с сервером NN: "
                        + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage()));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception error) {
            return value;
        }
    }

    private static void sessionSuccess(SessionCallback callback, String accessToken, String userId) {
        MAIN.post(() -> {
            if (callback != null) callback.onSuccess(accessToken, userId);
        });
    }

    private static void sessionError(SessionCallback callback, String message) {
        MAIN.post(() -> {
            if (callback != null) callback.onError(message);
        });
    }

    private static void postError(Callback callback, String message) {
        MAIN.post(() -> {
            if (callback != null) callback.onError(message);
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

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
