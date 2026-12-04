package com.nn.messenger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;

/**
 * NN standalone messenger prototype.
 * Native product logic is implemented in C++17; Android views are a thin platform UI layer.
 * Phone signup, cloud chat lists and message exchange use Supabase when a verified session is active; gifts remain demo data.
 */
public final class MainActivity extends Activity {
    private static final int BG = 0xFF0B1020;
    private static final int PANEL = 0xFF151D33;
    private static final int PANEL_ALT = 0xFF1D2944;
    private static final int TEXT = 0xFFF3F5FF;
    private static final int MUTED = 0xFF91A0BC;
    private static final int PURPLE = 0xFF9277FF;
    private static final int CYAN = 0xFF58D9D0;
    private static final int GOLD = 0xFFFFCF70;
    private static final int GREEN = 0xFF6DDAA7;

    private SharedPreferences prefs;
    private LinearLayout root;
    private LinearLayout content;
    private String displayName = "";
    private String selectedAvatar = "🌙";
    private String currentChat = "Избранное";
    private String currentTab = "chats";
    private String selectedCountryRegion = Locale.getDefault().getCountry();
    private String pendingPhoneE164 = "";
    private String pendingDisplayName = "";
    private String pendingUsername = "";
    private final Map<String, ArrayList<String>> localMessages = new HashMap<>();
    private final ArrayList<JSONObject> cloudChats = new ArrayList<>();
    private final Handler chatHandler = new Handler(Looper.getMainLooper());
    private Runnable chatPollTask;
    private LinearLayout activeCloudMessages;
    private String activeCloudChatId = "";
    private String activeCloudUserId = "";
    private String cloudChatError = "";
    private boolean cloudChatsLoaded = false;
    private final ArrayList<String> chatNames = new ArrayList<>(Arrays.asList("Избранное", "Команда NN", "Идеи и заметки"));
    private final String[] chatAvatars = {"⭐", "🪐", "💬", "🦊", "🌿", "🎨"};
    private final String[] contactNames = {"Алекс", "Мира", "Сэм", "Лина", "Рэй", "Тим"};
    private final String[] contactAvatars = {"🦊", "🌷", "🐼", "🦋", "🐻", "🌙"};

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("nn_local", MODE_PRIVATE);
        SupabaseAuthClient.loadConfig(this);
        displayName = prefs.getString("name", "");
        selectedAvatar = prefs.getString("avatar", "🌙");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        if (displayName.isEmpty()) showWelcome();
        else showHome();
    }

    @Override protected void onStart() {
        super.onStart();
        if ("chat".equals(currentTab) && !activeCloudChatId.isEmpty()) startCloudChatPolling();
    }

    @Override protected void onStop() {
        stopCloudChatPolling();
        super.onStop();
    }

    @Override public void onBackPressed() {
        if ("chat".equals(currentTab)) showChats();
        else if ("gift_detail".equals(currentTab) || "inventory".equals(currentTab)) showGifts();
        else if ("edit_profile".equals(currentTab) || "privacy".equals(currentTab)) showSettings();
        else if ("otp".equals(currentTab)) showRegistration();
        else if ("api".equals(currentTab)) showSettings();
        else showHome();
    }

    private LinearLayout screen(String title, String subtitle, boolean navigation) {
        stopCloudChatPolling();
        if (!"chat".equals(currentTab)) {
            activeCloudChatId = "";
            activeCloudUserId = "";
            activeCloudMessages = null;
        }
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(18), dp(18), dp(8));
        setContentView(root);

        LinearLayout brandLine = row();
        TextView brand = text("NN", PURPLE, 13, true);
        brand.setGravity(Gravity.CENTER);
        brand.setBackground(round(PANEL_ALT, 12));
        brandLine.addView(brand, new LinearLayout.LayoutParams(dp(34), dp(30)));
        TextView brandCaption = text("  M E S S E N G E R", MUTED, 10, true);
        brandCaption.setGravity(Gravity.CENTER_VERTICAL);
        brandLine.addView(brandCaption, new LinearLayout.LayoutParams(0, dp(30), 1));
        TextView core = text(NativeCore.isLoaded() ? "C++" : "DEMO", CYAN, 10, true);
        core.setGravity(Gravity.CENTER);
        core.setBackground(round(PANEL, 10));
        brandLine.addView(core, new LinearLayout.LayoutParams(dp(48), dp(28)));
        root.addView(brandLine);

        TextView heading = text(title, TEXT, 27, true);
        heading.setPadding(0, dp(18), 0, dp(3));
        root.addView(heading);
        TextView description = text(subtitle, MUTED, 13, false);
        description.setPadding(0, 0, 0, dp(16));
        root.addView(description);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        content = column();
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (navigation) addNavigation(root);
        return content;
    }

    private void addNavigation(LinearLayout parent) {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(4), dp(8), dp(4), dp(4));
        bar.setBackground(round(PANEL, 20));
        String[][] items = {
            {"chats", "✉", "Чаты"},
            {"contacts", "♙", "Люди"},
            {"gifts", "🎁", "Подарки"},
            {"profile", "◉", "Профиль"},
            {"settings", "⚙", "Ещё"}
        };
        for (String[] item : items) {
            final String key = item[0];
            boolean active = currentTab.equals(key) || ("chat".equals(currentTab) && "chats".equals(key))
                    || ("gift_detail".equals(currentTab) || "inventory".equals(currentTab)) && "gifts".equals(key)
                    || ("edit_profile".equals(currentTab) && "profile".equals(key))
                    || ("privacy".equals(currentTab) && "settings".equals(key));
            LinearLayout cell = column();
            cell.setGravity(Gravity.CENTER);
            TextView glyph = text(item[1], active ? PURPLE : MUTED, 19, true);
            glyph.setGravity(Gravity.CENTER);
            TextView label = text(item[2], active ? TEXT : MUTED, 10, active);
            label.setGravity(Gravity.CENTER);
            cell.addView(glyph);
            cell.addView(label);
            cell.setPadding(0, dp(3), 0, dp(3));
            cell.setOnClickListener(v -> navigate(key));
            bar.addView(cell, new LinearLayout.LayoutParams(0, dp(49), 1));
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        p.bottomMargin = dp(5);
        parent.addView(bar, p);
    }

    private void navigate(String key) {
        switch (key) {
            case "chats": showChats(); break;
            case "contacts": showContacts(); break;
            case "gifts": showGifts(); break;
            case "profile": showProfile(); break;
            default: showSettings(); break;
        }
    }

    private void showWelcome() {
        currentTab = "welcome";
        screen("Общение в твоём ритме", "Знакомься с NN — самостоятельным мессенджером с собственным стилем.", false);
        LinearLayout hero = panel();
        TextView logo = text("NN", Color.WHITE, 54, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(gradient(PURPLE, 0xFF4F9BEE, 34));
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(116), dp(116));
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        hero.addView(logo, logoParams);
        TextView line = text("ТВОИ ЛЮДИ. ТВОИ МОМЕНТЫ.", TEXT, 13, true);
        line.setGravity(Gravity.CENTER);
        line.setPadding(0, dp(22), 0, dp(8));
        hero.addView(line);
        TextView desc = text("Личные диалоги, группы, профили и коллекционные подарки NN. Создай свой профиль и исследуй приложение.", MUTED, 14, false);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(4), 1f);
        hero.addView(desc);
        content.addView(hero);
        spacer(content, 16);
        actionCard(content, "✦", "Создать аккаунт", "Выбери имя, username и аватар", this::showRegistration, PURPLE);
        actionCard(content, "↗", "У меня уже есть профиль", "Открыть локальный профиль на этом устройстве", () -> {
            String name = prefs.getString("name", "");
            if (name.isEmpty()) showRegistration();
            else { displayName = name; showHome(); }
        }, CYAN);
        actionCard(content, "⌁", "Подключить сервер", "Подключить сервер NN и проверить регистрацию", this::showApiConnection, PURPLE);
        TextView note = text(SupabaseAuthClient.isConfigured()
                ? "Сервер NN настроен. Для регистрации необходимы включённые Phone Auth и SMS-провайдер."
                : "Для облачной регистрации сначала подключи сервер NN.", MUTED, 11, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(8), dp(16), dp(8), dp(8));
        content.addView(note);
    }

    private void showRegistration() {
        currentTab = "registration";
        screen("Создать аккаунт", "Зарегистрируйся по номеру телефона — твой NN ID появится автоматически.", false);

        LinearLayout hero = panel();
        TextView avatarPreview = text(selectedAvatar, TEXT, 46, true);
        avatarPreview.setGravity(Gravity.CENTER);
        hero.addView(avatarPreview, new LinearLayout.LayoutParams(-1, dp(70)));
        TextView avatarLabel = text("ВЫБЕРИ АВАТАР", MUTED, 10, true);
        avatarLabel.setGravity(Gravity.CENTER);
        hero.addView(avatarLabel);
        LinearLayout choices = row();
        String[] avatars = {"🌙", "🦊", "🐸", "⭐", "🪐", "🐼"};
        for (String value : avatars) {
            TextView option = text(value, TEXT, 23, true);
            option.setGravity(Gravity.CENTER);
            option.setBackground(round(value.equals(selectedAvatar) ? PANEL_ALT : BG, 14));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            p.setMargins(dp(2), dp(8), dp(2), 0);
            choices.addView(option, p);
            option.setOnClickListener(v -> { selectedAvatar = value; showRegistration(); });
        }
        hero.addView(choices);
        content.addView(hero);
        spacer(content, 13);

        EditText name = field("Твоё имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText username = field("@username", InputType.TYPE_CLASS_TEXT);
        name.setText(prefs.getString("name", ""));
        username.setText(prefs.getString("username", ""));
        content.addView(name);
        spacer(content, 8);
        content.addView(username);
        spacer(content, 12);

        CountryOption initial = findCountry(selectedCountryRegion);
        if (initial == null) {
            selectedCountryRegion = "US";
            initial = findCountry(selectedCountryRegion);
        }
        TextView country = text(countryButtonLabel(initial), TEXT, 14, true);
        country.setGravity(Gravity.CENTER_VERTICAL);
        country.setPadding(dp(15), 0, dp(15), 0);
        country.setMinHeight(dp(52));
        country.setBackground(round(PANEL, 14));
        content.addView(country);
        country.setOnClickListener(v -> showCountryPicker(() -> {
            CountryOption selected = findCountry(selectedCountryRegion);
            country.setText(countryButtonLabel(selected));
        }));
        spacer(content, 8);

        EditText phone = field("Номер телефона без кода страны", InputType.TYPE_CLASS_PHONE);
        phone.setText(prefs.getString("phone_local_draft", ""));
        content.addView(phone);
        spacer(content, 8);
        TextView helper = text("Мы отправим SMS-код для подтверждения номера. Номер +888 — твой будущий ID в NN, а не телефон.", MUTED, 11, false);
        helper.setPadding(dp(4), dp(2), dp(4), dp(8));
        content.addView(helper);

        actionButton(content, "Получить SMS-код", "Подтвердить номер и создать NN ID", PURPLE, () -> {
            String n = name.getText().toString().trim();
            String u = NativeCore.normalizeUsername(username.getText().toString());
            if (n.length() < 2 || n.length() > 48) {
                name.setError("Имя должно содержать от 2 до 48 символов");
                return;
            }
            if (!NativeCore.isUsernameValid(u)) {
                username.setError("Username: 3–24 символа, латиница, цифры или _");
                return;
            }
            String e164 = normalizePhone(phone.getText().toString(), selectedCountryRegion);
            if (e164 == null) {
                phone.setError("Проверь номер и выбранную страну");
                return;
            }
            if (!SupabaseAuthClient.isConfigured()) {
                new AlertDialog.Builder(this)
                        .setTitle("Сервер NN ещё не подключён")
                        .setMessage("Экран регистрации готов, но SMS пока не отправляются. Сначала создай Supabase-проект, примени SQL-миграцию и добавь Project URL с публичным ключом в настройки сборки.")
                        .setNegativeButton("Понятно", null)
                        .setPositiveButton("Открыть демо", (d, w) -> createLocalDemoProfile(n, u))
                        .show();
                return;
            }
            pendingPhoneE164 = e164;
            pendingDisplayName = n;
            pendingUsername = u;
            prefs.edit().putString("phone_local_draft", phone.getText().toString().trim()).apply();
            actionButtonLoadingNotice();
            SupabaseAuthClient.requestPhoneOtp(e164, n, u, new SupabaseAuthClient.Callback() {
                @Override public void onSuccess(JSONObject response) {
                    showOtpVerification();
                    toast("Код отправлен. Проверь SMS.");
                }
                @Override public void onError(String message) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Не удалось отправить SMS")
                            .setMessage(message).setPositiveButton("OK", null).show();
                }
            });
        });

        textAction(content, "← Назад", MUTED, this::showWelcome);
        if (!SupabaseAuthClient.isConfigured()) {
            actionCard(content, "⌁", "Подключить сервер", "Настроить подключение к серверу NN", this::showApiConnection, CYAN);
            TextView setup = text("Можно продолжить в демо-режиме, пока сервер не настроен.", MUTED, 10, false);
            setup.setGravity(Gravity.CENTER);
            setup.setPadding(0, dp(4), 0, dp(4));
            content.addView(setup);
        }
    }

    private void createLocalDemoProfile(String name, String username) {
        displayName = name;
        prefs.edit().putString("name", name).putString("username", username)
                .putString("avatar", selectedAvatar).apply();
        showHome();
    }

    private void actionButtonLoadingNotice() {
        toast("Запрашиваем SMS-код…");
    }

    private static final class CountryOption {
        final String region;
        final String name;
        final int callingCode;

        CountryOption(String region, String name, int callingCode) {
            this.region = region;
            this.name = name;
            this.callingCode = callingCode;
        }

        String label() {
            return flagEmoji(region) + "  " + name + "  (+" + callingCode + ")";
        }
    }

    private CountryOption findCountry(String region) {
        if (region == null || region.length() != 2) return null;
        try {
            PhoneNumberUtil util = PhoneNumberUtil.getInstance();
            if (!util.getSupportedRegions().contains(region.toUpperCase(Locale.ROOT))) return null;
            Locale countryLocale = new Locale("", region.toUpperCase(Locale.ROOT));
            return new CountryOption(region.toUpperCase(Locale.ROOT),
                    countryLocale.getDisplayCountry(Locale.getDefault()),
                    util.getCountryCodeForRegion(region.toUpperCase(Locale.ROOT)));
        } catch (Exception error) {
            return null;
        }
    }

    private String countryButtonLabel(CountryOption option) {
        return option == null ? "🌐  Выбрать страну" : option.label() + "  ▾";
    }

    private void showCountryPicker(Runnable onSelected) {
        PhoneNumberUtil util = PhoneNumberUtil.getInstance();
        ArrayList<CountryOption> countries = new ArrayList<>();
        for (String region : util.getSupportedRegions()) {
            CountryOption option = findCountry(region);
            if (option != null && option.callingCode > 0 && !option.name.isEmpty()) countries.add(option);
        }
        Collections.sort(countries, Comparator.comparing(
                option -> option.name.toLowerCase(Locale.getDefault())));
        String[] labels = new String[countries.size()];
        int selectedIndex = 0;
        for (int i = 0; i < countries.size(); i++) {
            labels[i] = countries.get(i).label();
            if (countries.get(i).region.equalsIgnoreCase(selectedCountryRegion)) selectedIndex = i;
        }
        new AlertDialog.Builder(this).setTitle("Выбери страну")
                .setSingleChoiceItems(labels, selectedIndex, (dialog, which) -> {
                    selectedCountryRegion = countries.get(which).region;
                    dialog.dismiss();
                    onSelected.run();
                }).setNegativeButton("Закрыть", null).show();
    }

    private String normalizePhone(String nationalNumber, String region) {
        try {
            PhoneNumberUtil util = PhoneNumberUtil.getInstance();
            Phonenumber.PhoneNumber parsed = util.parse(nationalNumber.trim(), region);
            if (!util.isValidNumber(parsed)) return null;
            return util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException | RuntimeException error) {
            return null;
        }
    }

    private static String flagEmoji(String region) {
        if (region == null || region.length() != 2) return "🌐";
        int first = Character.toUpperCase(region.charAt(0)) - 'A' + 0x1F1E6;
        int second = Character.toUpperCase(region.charAt(1)) - 'A' + 0x1F1E6;
        if (first < 0x1F1E6 || first > 0x1F1FF || second < 0x1F1E6 || second > 0x1F1FF) return "🌐";
        return new String(Character.toChars(first)) + new String(Character.toChars(second));
    }

    private void showOtpVerification() {
        currentTab = "otp";
        screen("Подтверди номер", "Мы отправили одноразовый код на " + pendingPhoneE164 + ".", false);
        LinearLayout panel = panel();
        TextView icon = text("✉", PURPLE, 38, true);
        icon.setGravity(Gravity.CENTER);
        panel.addView(icon, new LinearLayout.LayoutParams(-1, dp(68)));
        TextView message = text("Введи код из SMS", TEXT, 16, true);
        message.setGravity(Gravity.CENTER);
        panel.addView(message);
        TextView number = text(pendingPhoneE164, CYAN, 13, true);
        number.setGravity(Gravity.CENTER);
        number.setPadding(0, dp(6), 0, dp(4));
        panel.addView(number);
        content.addView(panel);
        spacer(content, 14);
        EditText code = field("Код подтверждения", InputType.TYPE_CLASS_NUMBER);
        code.setGravity(Gravity.CENTER);
        code.setTextSize(22);
        content.addView(code);
        spacer(content, 12);
        actionButton(content, "Подтвердить и войти", "После проверки выдадим твой NN ID", PURPLE, () -> {
            String value = code.getText().toString().trim();
            if (!value.matches("[0-9]{4,10}")) {
                code.setError("Введи код из SMS");
                return;
            }
            toast("Проверяем код…");
            SupabaseAuthClient.verifyPhoneOtp(pendingPhoneE164, value, new SupabaseAuthClient.Callback() {
                @Override public void onSuccess(JSONObject response) {
                    String accessToken = response.optString("access_token", "");
                    String refreshToken = response.optString("refresh_token", "");
                    JSONObject user = response.optJSONObject("user");
                    String userId = user == null ? "" : user.optString("id", "");
                    if (accessToken.isEmpty() || userId.isEmpty()) {
                        toast("Сервер не вернул активную сессию. Проверь настройки Phone Auth.");
                        return;
                    }
                    JSONObject session = new JSONObject();
                    try {
                        session.put("access_token", accessToken);
                        session.put("refresh_token", refreshToken);
                        session.put("user_id", userId);
                        session.put("expires_at", (System.currentTimeMillis() / 1000L) + Math.max(60L, response.optLong("expires_in", 3600L)));
                        SecureSessionStore.save(MainActivity.this, session);
                    } catch (Exception error) {
                        toast("Не удалось безопасно сохранить вход на устройстве.");
                        return;
                    }
                    loadVerifiedProfile(accessToken, userId);
                }
                @Override public void onError(String message) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Код не подошёл")
                            .setMessage(message).setPositiveButton("Повторить", null).show();
                }
            });
        });
        textAction(content, "Изменить номер", MUTED, this::showRegistration);
    }

    private void loadVerifiedProfile(String accessToken, String userId) {
        SupabaseAuthClient.getProfile(accessToken, userId, new SupabaseAuthClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                org.json.JSONArray rows = response.optJSONArray("rows");
                JSONObject profile = rows == null ? null : rows.optJSONObject(0);
                if (profile == null) {
                    toast("Профиль NN не найден. Проверь, применена ли SQL-миграция.");
                    return;
                }
                displayName = profile.optString("display_name", pendingDisplayName);
                String username = profile.optString("username", pendingUsername);
                String nnId = profile.optString("nn_id", "");
                String role = profile.optString("role", "user");
                prefs.edit().putString("name", displayName)
                        .putString("username", username)
                        .putString("avatar", selectedAvatar)
                        .putString("nn_id", nnId)
                        .putString("role", role)
                        .putBoolean("server_account", true)
                        .apply();
                showHome();
                toast("Добро пожаловать в NN · " + nnId);
            }
            @Override public void onError(String message) {
                toast("Вход подтверждён, но профиль не загрузился: " + message);
            }
        });
    }

    private void showHome() {
        currentTab = "chats";
        screen("Привет, " + (displayName.isEmpty() ? "друг" : displayName) + " ✨", "Твоё пространство для общения и маленьких радостей.", true);
        LinearLayout hero = panel();
        hero.setBackground(gradient(0xFF483C94, 0xFF245B80, 24));
        TextView kicker = text("NN MESSENGER", 0xFFD8D0FF, 10, true);
        hero.addView(kicker);
        TextView title = text("Будь на связи.\nОставайся собой.", Color.WHITE, 25, true);
        title.setPadding(0, dp(10), 0, dp(8));
        hero.addView(title);
        TextView sub = text("Личные сообщения, сообщества и подарки — в одном месте.", 0xFFE0E7FF, 13, false);
        hero.addView(sub);
        LinearLayout stats = row();
        stats.setPadding(0, dp(18), 0, 0);
        addHeroStat(stats, "0", "новых");
        addHeroStat(stats, "6", "подарков");
        addHeroStat(stats, "∞", "идей");
        hero.addView(stats);
        content.addView(hero);

        spacer(content, 15);
        section("БЫСТРЫЙ ДОСТУП");
        actionCard(content, "✉", "Мои сообщения", "Открыть диалоги и избранное", this::showChats, PURPLE);
        actionCard(content, "🎁", "Коллекция подарков", "Смотри оригинальные подарки NN", this::showGifts, GOLD);
        actionCard(content, "♙", "Люди и контакты", "Твои знакомые в NN", this::showContacts, CYAN);

        spacer(content, 12);
        section("ТВОЙ АККАУНТ");
        LinearLayout profile = row();
        profile.setGravity(Gravity.CENTER_VERTICAL);
        profile.setPadding(dp(15), dp(14), dp(15), dp(14));
        profile.setBackground(round(PANEL, 18));
        TextView avatar = text(prefs.getString("avatar", "🌙"), TEXT, 31, true);
        avatar.setGravity(Gravity.CENTER);
        profile.addView(avatar, new LinearLayout.LayoutParams(dp(54), dp(54)));
        LinearLayout info = column();
        info.setPadding(dp(12), 0, 0, 0);
        info.addView(text(displayName, TEXT, 16, true));
        info.addView(text("@" + prefs.getString("username", "nn_user"), MUTED, 12, false));
        String virtualId = prefs.getString("nn_id", "");
        if (!virtualId.isEmpty()) info.addView(text(virtualId, CYAN, 11, true));
        profile.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        TextView arrow = text("›", MUTED, 28, false);
        profile.addView(arrow);
        profile.setOnClickListener(v -> showProfile());
        content.addView(profile);
        spacer(content, 12);
        boolean cloudAccount = isCloudAccount();
        TextView demo = text(cloudAccount ? "АККАУНТ ПОДКЛЮЧЁН К СЕРВЕРУ NN" : "РЕЖИМ ДЕМО  ·  ДАННЫЕ ЛОКАЛЬНЫЕ", MUTED, 9, true);
        demo.setGravity(Gravity.CENTER);
        demo.setPadding(0, dp(5), 0, dp(10));
        content.addView(demo);
    }

    private void showChats() {
        currentTab = "chats";
        screen("Сообщения", "Твои диалоги и группы NN.", true);
        actionCard(content, "＋", "Новый диалог или группа", isCloudAccount()
                ? "Найти собеседника или создать облачную группу"
                : "Создать локальный диалог для демонстрации", this::showNewChatDialog, PURPLE);
        spacer(content, 10);
        EditText search = field("⌕   Поиск по чатам", InputType.TYPE_CLASS_TEXT);
        content.addView(search);
        spacer(content, 12);
        section("ВСЕ ДИАЛОГИ");
        LinearLayout results = column();
        content.addView(results);
        if (isCloudAccount()) {
            cloudChats.clear();
            cloudChatsLoaded = false;
            cloudChatError = "";
            renderCloudChats(results, "");
            loadCloudChats(results);
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    renderCloudChats(results, s.toString());
                }
                @Override public void afterTextChanged(Editable e) {}
            });
            TextView hint = text("Облачные диалоги загружаются с сервера NN. Новые сообщения обновляются автоматически.", MUTED, 11, false);
            hint.setPadding(0, dp(8), 0, 0);
            content.addView(hint);
        } else {
            renderChats(results, "");
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderChats(results, s.toString()); }
                @Override public void afterTextChanged(Editable e) {}
            });
            TextView hint = text("Это локальный демо-режим. Войди через подтверждённый аккаунт NN, чтобы использовать облачные чаты.", MUTED, 11, false);
            hint.setPadding(0, dp(8), 0, 0);
            content.addView(hint);
        }
    }

    private boolean isCloudAccount() {
        return SupabaseAuthClient.isConfigured()
                && prefs.getBoolean("server_account", false)
                && SupabaseAuthClient.hasSavedSession(this);
    }

    private void loadCloudChats(LinearLayout target) {
        SupabaseAuthClient.getValidSession(this, new SupabaseAuthClient.SessionCallback() {
            @Override public void onSuccess(String accessToken, String userId) {
                if (!"chats".equals(currentTab)) return;
                SupabaseAuthClient.getMyChats(accessToken, userId, new SupabaseAuthClient.Callback() {
                    @Override public void onSuccess(JSONObject response) {
                        if (!"chats".equals(currentTab)) return;
                        cloudChats.clear();
                        JSONArray rows = response.optJSONArray("rows");
                        if (rows != null) {
                            for (int i = 0; i < rows.length(); i++) {
                                JSONObject row = rows.optJSONObject(i);
                                JSONObject chat = row == null ? null : row.optJSONObject("nn_chats");
                                if (chat != null && !chat.optString("id", "").isEmpty()) {
                                    cloudChats.add(chat);
                                }
                            }
                        }
                        cloudChatError = "";
                        cloudChatsLoaded = true;
                        renderCloudChats(target, "");
                    }
                    @Override public void onError(String message) {
                        if (!"chats".equals(currentTab)) return;
                        cloudChatError = message;
                        cloudChatsLoaded = true;
                        renderCloudChats(target, "");
                    }
                });
            }
            @Override public void onError(String message) {
                if (!"chats".equals(currentTab)) return;
                cloudChatError = message;
                cloudChatsLoaded = true;
                renderCloudChats(target, "");
            }
        });
    }

    private void renderCloudChats(LinearLayout target, String query) {
        target.removeAllViews();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        boolean any = false;
        for (JSONObject chat : cloudChats) {
            String title = chat.optString("title", "Диалог NN");
            if (!title.toLowerCase(Locale.ROOT).contains(q)) continue;
            any = true;
            String id = chat.optString("id", "");
            LinearLayout item = row();
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(11), dp(12), dp(11));
            item.setBackground(round(PANEL, 17));
            TextView avatar = text("NN", TEXT, 16, true);
            avatar.setGravity(Gravity.CENTER);
            avatar.setBackground(round(PANEL_ALT, 17));
            item.addView(avatar, new LinearLayout.LayoutParams(dp(52), dp(52)));
            LinearLayout info = column();
            info.setPadding(dp(12), 0, 0, 0);
            info.addView(text(title, TEXT, 15, true));
            info.addView(text("Облачный диалог · " + chat.optString("chat_type", "direct"), MUTED, 11, false));
            item.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(text("Сервер", CYAN, 9, true));
            item.setOnClickListener(v -> showCloudChat(id, title));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(8);
            target.addView(item, params);
        }
        if (!any) {
            String label = !cloudChatError.isEmpty() ? "Не удалось загрузить чаты: " + cloudChatError
                    : !cloudChatsLoaded ? "Загружаем чаты с сервера NN..."
                    : q.isEmpty() ? "Пока нет диалогов. Нажми «Новый диалог», чтобы найти собеседника."
                    : "Ничего не найдено. Попробуй другое имя.";
            TextView empty = text(label, MUTED, 12, false);
            empty.setPadding(dp(8), dp(24), dp(8), dp(24));
            target.addView(empty);
        }
    }

    private void renderChats(LinearLayout target, String query) {
        target.removeAllViews();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        boolean any = false;
        for (int i = 0; i < chatNames.size(); i++) {
            String name = chatNames.get(i);
            if (!name.toLowerCase(Locale.ROOT).contains(q)) continue;
            any = true;
            addChatRow(target, name, chatAvatars[i % chatAvatars.length], i == 0 ? "Личные заметки и ссылки" : "Демонстрационный чат NN", i == 0 ? "Закреплено" : "Демо");
        }
        if (!any) {
            TextView empty = text("Ничего не найдено. Попробуй другое название.", MUTED, 13, false);
            empty.setPadding(dp(8), dp(24), dp(8), dp(24));
            target.addView(empty);
        }
    }

    private void addChatRow(LinearLayout parent, String name, String avatar, String preview, String state) {
        LinearLayout item = row();
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), dp(11), dp(12), dp(11));
        item.setBackground(round(PANEL, 17));
        TextView av = text(avatar, TEXT, 25, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(round(PANEL_ALT, 17));
        item.addView(av, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout details = column();
        details.setPadding(dp(12), 0, 0, 0);
        details.addView(text(name, TEXT, 15, true));
        details.addView(text(preview, MUTED, 11, false));
        item.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
        TextView marker = text(state, state.equals("Закреплено") ? GOLD : CYAN, 9, true);
        item.addView(marker);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(8);
        parent.addView(item, p);
        item.setOnClickListener(v -> { currentChat = name; showChat(); });
    }

    private void showNewChatDialog() {
        if (isCloudAccount()) {
            showCloudChatTypeDialog();
            return;
        }
        EditText input = field("Название чата или группы", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this).setTitle("Новый локальный диалог").setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Создать", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { toast("Введи название"); return; }
                    if (!chatNames.contains(name)) chatNames.add(name);
                    currentChat = name;
                    showChat();
                }).show();
    }

    private void showCloudChatTypeDialog() {
        new AlertDialog.Builder(this).setTitle("Создать на сервере NN")
                .setItems(new String[]{"Личный диалог", "Группу"}, (dialog, which) -> {
                    if (which == 0) showCloudNewChatDialog();
                    else showCloudNewGroupDialog();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showCloudNewGroupDialog() {
        LinearLayout form = column();
        EditText title = field("Название группы", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText members = field("Участники: user_one, user_two", InputType.TYPE_CLASS_TEXT);
        form.addView(title);
        spacer(form, 8);
        form.addView(members);
        TextView hint = text("Укажи username или NN ID участников через запятую. Создатель добавится автоматически.", MUTED, 11, false);
        hint.setPadding(dp(3), dp(8), dp(3), 0);
        form.addView(hint);
        new AlertDialog.Builder(this).setTitle("Новая облачная группа")
                .setView(form)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Создать", (dialog, which) -> {
                    String groupTitle = title.getText().toString().trim();
                    String memberText = members.getText().toString().trim();
                    if (groupTitle.isEmpty() || groupTitle.length() > 80) {
                        title.setError("Название: от 1 до 80 символов");
                        return;
                    }
                    if (memberText.isEmpty()) {
                        members.setError("Добавь хотя бы одного участника");
                        return;
                    }
                    String[] lookups = memberText.split("[,;\\s]+");
                    toast("Проверяем участников...");
                    SupabaseAuthClient.getValidSession(this, new SupabaseAuthClient.SessionCallback() {
                        @Override public void onSuccess(String accessToken, String userId) {
                            resolveCloudGroupMembers(accessToken, userId, groupTitle, lookups,
                                    0, new JSONArray(), new HashSet<String>());
                        }
                        @Override public void onError(String message) { toast(message); }
                    });
                }).show();
    }

    private void resolveCloudGroupMembers(String accessToken, String currentUserId,
                                          String groupTitle, String[] lookups, int index,
                                          JSONArray resolvedIds, Set<String> seenIds) {
        if (index >= lookups.length) {
            if (resolvedIds.length() == 0) {
                toast("Добавь хотя бы одного другого пользователя.");
                return;
            }
            SupabaseAuthClient.createGroupChat(accessToken, groupTitle, resolvedIds,
                    new SupabaseAuthClient.Callback() {
                @Override public void onSuccess(JSONObject created) {
                    String chatId = created.optString("value", "");
                    if (chatId.isEmpty()) {
                        toast("Сервер создал группу. Обнови список диалогов.");
                        showChats();
                        return;
                    }
                    showCloudChat(chatId, groupTitle);
                }
                @Override public void onError(String message) {
                    new AlertDialog.Builder(MainActivity.this).setTitle("Не удалось создать группу")
                            .setMessage(message).setPositiveButton("OK", null).show();
                }
            });
            return;
        }

        String lookup = lookups[index].trim();
        if (lookup.isEmpty()) {
            resolveCloudGroupMembers(accessToken, currentUserId, groupTitle, lookups,
                    index + 1, resolvedIds, seenIds);
            return;
        }
        SupabaseAuthClient.findProfile(accessToken, lookup, new SupabaseAuthClient.Callback() {
            @Override public void onSuccess(JSONObject response) {
                JSONArray rows = response.optJSONArray("rows");
                JSONObject profile = rows == null ? null : rows.optJSONObject(0);
                if (profile == null) {
                    toast("Участник не найден: " + lookup);
                    return;
                }
                String id = profile.optString("id", "");
                if (!id.equals(currentUserId) && !id.isEmpty() && seenIds.add(id)) {
                    resolvedIds.put(id);
                }
                resolveCloudGroupMembers(accessToken, currentUserId, groupTitle, lookups,
                        index + 1, resolvedIds, seenIds);
            }
            @Override public void onError(String message) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Ошибка поиска участника")
                        .setMessage(lookup + ": " + message).setPositiveButton("OK", null).show();
            }
        });
    }

    private void showCloudNewChatDialog() {
        EditText input = field("username или +888 888 000 002", InputType.TYPE_CLASS_TEXT);
        new AlertDialog.Builder(this).setTitle("Новый облачный диалог")
                .setMessage("Введи точный username собеседника или его виртуальный NN ID.")
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Найти", (dialog, which) -> {
                    String lookup = input.getText().toString().trim();
                    if (lookup.isEmpty()) { toast("Введи username или NN ID"); return; }
                    toast("Ищем пользователя NN...");
                    SupabaseAuthClient.getValidSession(this, new SupabaseAuthClient.SessionCallback() {
                        @Override public void onSuccess(String accessToken, String userId) {
                            SupabaseAuthClient.findProfile(accessToken, lookup, new SupabaseAuthClient.Callback() {
                                @Override public void onSuccess(JSONObject response) {
                                    JSONArray rows = response.optJSONArray("rows");
                                    JSONObject profile = rows == null ? null : rows.optJSONObject(0);
                                    if (profile == null) {
                                        toast("Пользователь не найден.");
                                        return;
                                    }
                                    String recipientId = profile.optString("id", "");
                                    if (recipientId.equals(userId)) {
                                        toast("Это твой собственный аккаунт.");
                                        return;
                                    }
                                    String title = profile.optString("display_name",
                                            profile.optString("username", "Диалог NN"));
                                    SupabaseAuthClient.createDirectChat(accessToken, title, recipientId,
                                            new SupabaseAuthClient.Callback() {
                                        @Override public void onSuccess(JSONObject created) {
                                            String chatId = created.optString("value", "");
                                            if (chatId.isEmpty()) {
                                                toast("Сервер создал диалог, но не вернул его ID. Обнови список чатов.");
                                                showChats();
                                                return;
                                            }
                                            showCloudChat(chatId, title);
                                        }
                                        @Override public void onError(String message) {
                                            new AlertDialog.Builder(MainActivity.this)
                                                    .setTitle("Не удалось создать диалог")
                                                    .setMessage(message).setPositiveButton("OK", null).show();
                                        }
                                    });
                                }
                                @Override public void onError(String message) {
                                    new AlertDialog.Builder(MainActivity.this).setTitle("Ошибка поиска")
                                            .setMessage(message).setPositiveButton("OK", null).show();
                                }
                            });
                        }
                        @Override public void onError(String message) { toast(message); }
                    });
                }).show();
    }

    private void showChat() {
        currentTab = "chat";
        activeCloudChatId = "";
        activeCloudUserId = "";
        activeCloudMessages = null;
        stopCloudChatPolling();
        screen(currentChat, "Локальный диалог · NN demo", true);
        LinearLayout intro = panel();
        intro.setGravity(Gravity.CENTER);
        TextView av = text("💬", TEXT, 36, true);
        av.setGravity(Gravity.CENTER);
        intro.addView(av);
        TextView introTitle = text(currentChat, TEXT, 17, true);
        introTitle.setGravity(Gravity.CENTER);
        introTitle.setPadding(0, dp(8), 0, dp(3));
        intro.addView(introTitle);
        TextView introSub = text("История этого диалога хранится только в этой демо-сессии.", MUTED, 11, false);
        introSub.setGravity(Gravity.CENTER);
        intro.addView(introSub);
        content.addView(intro);
        spacer(content, 14);
        LinearLayout messages = column();
        content.addView(messages);
        ArrayList<String> history = localMessages.get(currentChat);
        if (history == null) {
            history = new ArrayList<>();
            history.add("Добро пожаловать в NN! Это пример локального чата.");
            localMessages.put(currentChat, history);
        }
        for (String message : history) addBubble(messages, message, true);
        spacer(content, 12);
        LinearLayout composer = row();
        composer.setGravity(Gravity.CENTER_VERTICAL);
        EditText message = field("Написать сообщение…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.addView(message, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView send = text("➤", Color.WHITE, 19, true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(gradient(PURPLE, 0xFF5C91F2, 16));
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(52), dp(52));
        sendParams.leftMargin = dp(8);
        composer.addView(send, sendParams);
        content.addView(composer);
        send.setOnClickListener(v -> {
            String value = message.getText().toString().trim();
            if (value.isEmpty()) return;
            localMessages.get(currentChat).add(value);
            showChat();
        });
        spacer(content, 8);
        textAction(content, "＋  Вложения  ·  фото, видео и файлы появятся после подключения хранилища", MUTED,
                () -> toast("Загрузка файлов появится на следующем этапе с сервером NN."));
    }

    private void showCloudChat(String chatId, String title) {
        if (chatId == null || !chatId.matches("(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")) {
            toast("Сервер вернул неверный ID чата.");
            return;
        }
        currentTab = "chat";
        currentChat = title;
        activeCloudChatId = "";
        activeCloudUserId = "";
        activeCloudMessages = null;
        stopCloudChatPolling();
        screen(title, "Облачный диалог NN · сообщения хранятся на сервере", true);

        LinearLayout intro = panel();
        intro.setGravity(Gravity.CENTER);
        TextView introTitle = text(title, TEXT, 17, true);
        introTitle.setGravity(Gravity.CENTER);
        intro.addView(introTitle);
        TextView introSub = text("Облачный диалог. Новые сообщения проверяются автоматически.", MUTED, 11, false);
        introSub.setGravity(Gravity.CENTER);
        introSub.setPadding(0, dp(6), 0, 0);
        intro.addView(introSub);
        content.addView(intro);
        spacer(content, 12);

        LinearLayout messages = column();
        content.addView(messages);
        activeCloudChatId = chatId;
        activeCloudMessages = messages;
        loadCloudMessages(true);

        spacer(content, 12);
        LinearLayout composer = row();
        composer.setGravity(Gravity.CENTER_VERTICAL);
        EditText message = field("Написать сообщение…", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.addView(message, new LinearLayout.LayoutParams(0, dp(52), 1));
        TextView send = text("➤", Color.WHITE, 19, true);
        send.setGravity(Gravity.CENTER);
        send.setBackground(gradient(PURPLE, 0xFF5C91F2, 16));
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(dp(52), dp(52));
        sendParams.leftMargin = dp(8);
        composer.addView(send, sendParams);
        content.addView(composer);
        send.setOnClickListener(v -> {
            final String sendingChatId = activeCloudChatId;
            String value = message.getText().toString().trim();
            if (value.isEmpty()) return;
            send.setEnabled(false);
            SupabaseAuthClient.getValidSession(this, new SupabaseAuthClient.SessionCallback() {
                @Override public void onSuccess(String accessToken, String userId) {
                    SupabaseAuthClient.sendMessage(accessToken, sendingChatId, userId, value,
                            new SupabaseAuthClient.Callback() {
                        @Override public void onSuccess(JSONObject response) {
                            message.setText("");
                            send.setEnabled(true);
                            if (sendingChatId.equals(activeCloudChatId)) loadCloudMessages(false);
                        }
                        @Override public void onError(String error) {
                            send.setEnabled(true);
                            new AlertDialog.Builder(MainActivity.this).setTitle("Сообщение не отправлено")
                                    .setMessage(error).setPositiveButton("OK", null).show();
                        }
                    });
                }
                @Override public void onError(String error) {
                    send.setEnabled(true);
                    toast(error);
                }
            });
        });
        textAction(content, "Обновить сообщения", MUTED, () -> loadCloudMessages(true));
        startCloudChatPolling();
    }

    private void loadCloudMessages(boolean showError) {
        final String chatId = activeCloudChatId;
        final LinearLayout target = activeCloudMessages;
        if (chatId.isEmpty() || target == null || !"chat".equals(currentTab)) return;
        SupabaseAuthClient.getValidSession(this, new SupabaseAuthClient.SessionCallback() {
            @Override public void onSuccess(String accessToken, String userId) {
                activeCloudUserId = userId;
                SupabaseAuthClient.getMessages(accessToken, chatId, new SupabaseAuthClient.Callback() {
                    @Override public void onSuccess(JSONObject response) {
                        if (!chatId.equals(activeCloudChatId) || target != activeCloudMessages) return;
                        target.removeAllViews();
                        JSONArray rows = response.optJSONArray("rows");
                        if (rows != null) {
                            for (int i = 0; i < rows.length(); i++) {
                                JSONObject item = rows.optJSONObject(i);
                                if (item == null) continue;
                                boolean outgoing = userId.equals(item.optString("sender_id", ""));
                                addBubble(target, item.optString("body", ""), !outgoing);
                            }
                        }
                        if (target.getChildCount() == 0) {
                            TextView empty = text("Пока нет сообщений. Напиши первым.", MUTED, 12, false);
                            empty.setGravity(Gravity.CENTER);
                            empty.setPadding(dp(8), dp(18), dp(8), dp(18));
                            target.addView(empty);
                        }
                    }
                    @Override public void onError(String message) {
                        if (showError && chatId.equals(activeCloudChatId)) {
                            TextView error = text("Не удалось загрузить сообщения: " + message, GOLD, 11, false);
                            target.addView(error);
                        }
                    }
                });
            }
            @Override public void onError(String message) {
                if (showError && chatId.equals(activeCloudChatId)) {
                    target.addView(text(message, GOLD, 11, false));
                }
            }
        });
    }

    private void startCloudChatPolling() {
        stopCloudChatPolling();
        if (activeCloudChatId.isEmpty() || activeCloudMessages == null || !"chat".equals(currentTab)) return;
        chatPollTask = new Runnable() {
            @Override public void run() {
                if (!"chat".equals(currentTab) || activeCloudChatId.isEmpty()) return;
                loadCloudMessages(false);
                chatHandler.postDelayed(this, 5000L);
            }
        };
        chatHandler.postDelayed(chatPollTask, 5000L);
    }

    private void stopCloudChatPolling() {
        if (chatPollTask != null) {
            chatHandler.removeCallbacks(chatPollTask);
            chatPollTask = null;
        }
    }

    private void addBubble(LinearLayout parent, String value, boolean incoming) {
        TextView bubble = text(value, TEXT, 14, false);
        bubble.setPadding(dp(14), dp(11), dp(14), dp(11));
        bubble.setBackground(round(incoming ? PANEL_ALT : 0xFF51448D, 17));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        p.gravity = incoming ? Gravity.START : Gravity.END;
        p.bottomMargin = dp(7);
        p.leftMargin = incoming ? 0 : dp(34);
        p.rightMargin = incoming ? dp(34) : 0;
        parent.addView(bubble, p);
    }

    private void showContacts() {
        currentTab = "contacts";
        screen("Люди", "Контакты и новые знакомства в NN.", true);
        actionCard(content, "＋", "Пригласить друга", "Ссылки-приглашения подключим с аккаунтами NN", () -> toast("Приглашения появятся после запуска серверной части."), CYAN);
        spacer(content, 12);
        section("ДЕМО-КОНТАКТЫ");
        for (int i = 0; i < contactNames.length; i++) {
            final String name = contactNames[i];
            LinearLayout row = row();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(round(PANEL, 16));
            TextView avatar = text(contactAvatars[i], TEXT, 24, true);
            avatar.setGravity(Gravity.CENTER);
            row.addView(avatar, new LinearLayout.LayoutParams(dp(46), dp(46)));
            LinearLayout info = column();
            info.setPadding(dp(12), 0, 0, 0);
            info.addView(text(name, TEXT, 14, true));
            info.addView(text("Профиль-пример · пока не в сети", MUTED, 10, false));
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            TextView start = text("Написать", CYAN, 11, true);
            row.addView(start);
            row.setOnClickListener(v -> { currentChat = name; if (!chatNames.contains(name)) chatNames.add(name); showChat(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.bottomMargin = dp(7);
            content.addView(row, p);
        }
    }

    private void showGifts() {
        currentTab = "gifts";
        screen("Подарки NN", "Собирай коллекции и делись символами внимания.", true);
        LinearLayout balance = panel();
        balance.setBackground(gradient(0xFF59469B, 0xFF263F6D, 22));
        TextView label = text("ТВОЙ ДЕМО-БАЛАНС", 0xFFDCD4FF, 10, true);
        balance.addView(label);
        LinearLayout amounts = row();
        amounts.setPadding(0, dp(10), 0, dp(6));
        addBalance(amounts, "✦  " + prefs.getLong("stars", 0), "NN Stars");
        addBalance(amounts, "◆  " + prefs.getLong("grams", 0), "NN Grams");
        balance.addView(amounts);
        content.addView(balance);
        spacer(content, 12);
        actionCard(content, "▣", "Моя коллекция", "Посмотреть подарки, которые ты сохранил", this::showInventory, GOLD);
        spacer(content, 8);
        section("КАТАЛОГ ПОДАРКОВ");
        TextView note = text("Оригинальные дизайны NN. Цены и редкость демонстрационные; покупок и реальных платежей нет.", MUTED, 11, false);
        note.setPadding(0, 0, 0, dp(10));
        content.addView(note);
        JSONArray gifts = giftCatalog();
        for (int i = 0; i < gifts.length(); i += 2) {
            LinearLayout gridRow = row();
            JSONObject left = gifts.optJSONObject(i);
            JSONObject right = i + 1 < gifts.length() ? gifts.optJSONObject(i + 1) : null;
            if (left != null) gridRow.addView(giftTile(left), new LinearLayout.LayoutParams(0, -2, 1));
            if (right != null) {
                View gap = new View(this);
                gridRow.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
                gridRow.addView(giftTile(right), new LinearLayout.LayoutParams(0, -2, 1));
            } else {
                gridRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.bottomMargin = dp(8);
            content.addView(gridRow, p);
        }
        spacer(content, 6);
        TextView safety = text("NN Stars и NN Grams пока являются только тестовыми счётчиками внутри приложения и не имеют денежной стоимости.", MUTED, 10, false);
        content.addView(safety);
    }

    private JSONArray giftCatalog() {
        try { return new JSONArray(NativeCore.giftCatalogJson()); }
        catch (Exception error) { return new JSONArray(); }
    }

    private View giftTile(JSONObject gift) {
        LinearLayout tile = column();
        tile.setPadding(dp(12), dp(13), dp(12), dp(13));
        tile.setBackground(round(PANEL, 18));
        TextView emoji = text(gift.optString("emoji", "🎁"), TEXT, 38, true);
        emoji.setGravity(Gravity.CENTER);
        tile.addView(emoji, new LinearLayout.LayoutParams(-1, dp(70)));
        TextView name = text(gift.optString("name", "Подарок NN"), TEXT, 13, true);
        name.setGravity(Gravity.CENTER);
        tile.addView(name);
        TextView rarity = text(gift.optString("rarity", "Коллекционный"), PURPLE, 10, true);
        rarity.setGravity(Gravity.CENTER);
        rarity.setPadding(0, dp(5), 0, dp(3));
        tile.addView(rarity);
        TextView price = text("✦  " + gift.optInt("price", 0) + " Stars", GOLD, 11, true);
        price.setGravity(Gravity.CENTER);
        tile.addView(price);
        tile.setOnClickListener(v -> showGiftDetail(gift));
        return tile;
    }

    private void showGiftDetail(JSONObject gift) {
        currentTab = "gift_detail";
        String id = gift.optString("id");
        screen(gift.optString("name", "Подарок"), "Коллекционный предмет NN.", true);
        LinearLayout hero = panel();
        TextView emoji = text(gift.optString("emoji", "🎁"), TEXT, 76, true);
        emoji.setGravity(Gravity.CENTER);
        hero.addView(emoji, new LinearLayout.LayoutParams(-1, dp(150)));
        TextView rarity = text(gift.optString("rarity", "Коллекционный").toUpperCase(Locale.ROOT), GOLD, 10, true);
        rarity.setGravity(Gravity.CENTER);
        hero.addView(rarity);
        TextView description = text(gift.optString("description", "Оригинальный подарок из коллекции NN."), MUTED, 13, false);
        description.setGravity(Gravity.CENTER);
        description.setPadding(dp(8), dp(10), dp(8), dp(12));
        hero.addView(description);
        content.addView(hero);
        spacer(content, 12);
        actionCard(content, "✦", "Цена: " + gift.optInt("price", 0) + " NN Stars", "Демонстрационная стоимость каталога", () -> toast("Это тестовая цена, реальные покупки не подключены."), GOLD);
        spacer(content, 8);
        actionButton(content, "Добавить в мою коллекцию", "Локальное демо-действие", PURPLE, () -> {
            Set<String> owned = new HashSet<>(prefs.getStringSet("owned_gifts", new HashSet<>()));
            if (owned.add(id)) prefs.edit().putStringSet("owned_gifts", owned).apply();
            toast("Подарок добавлен в локальную коллекцию NN.");
            showInventory();
        });
        textAction(content, "←  Назад к каталогу", MUTED, this::showGifts);
    }

    private void showInventory() {
        currentTab = "inventory";
        screen("Моя коллекция", "Твои сохранённые подарки NN.", true);
        Set<String> owned = prefs.getStringSet("owned_gifts", new HashSet<>());
        JSONArray gifts = giftCatalog();
        int count = 0;
        for (int i = 0; i < gifts.length(); i++) {
            JSONObject gift = gifts.optJSONObject(i);
            if (gift != null && owned.contains(gift.optString("id"))) {
                count++;
                content.addView(giftTile(gift));
                spacer(content, 8);
            }
        }
        if (count == 0) {
            LinearLayout empty = panel();
            TextView icon = text("🎁", TEXT, 52, true);
            icon.setGravity(Gravity.CENTER);
            empty.addView(icon, new LinearLayout.LayoutParams(-1, dp(86)));
            TextView title = text("Коллекция пока пуста", TEXT, 16, true);
            title.setGravity(Gravity.CENTER);
            empty.addView(title);
            TextView sub = text("Открой каталог и добавь первый подарок в демо-коллекцию.", MUTED, 12, false);
            sub.setGravity(Gravity.CENTER);
            sub.setPadding(0, dp(7), 0, dp(10));
            empty.addView(sub);
            content.addView(empty);
        }
        spacer(content, 8);
        textAction(content, "←  К подаркам", MUTED, this::showGifts);
    }

    private void showProfile() {
        currentTab = "profile";
        screen("Профиль", "Твоя карточка в пространстве NN.", true);
        LinearLayout profile = panel();
        TextView avatar = text(prefs.getString("avatar", "🌙"), TEXT, 58, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(round(PANEL_ALT, 30));
        LinearLayout.LayoutParams av = new LinearLayout.LayoutParams(dp(116), dp(116));
        av.gravity = Gravity.CENTER_HORIZONTAL;
        profile.addView(avatar, av);
        TextView name = text(displayName, TEXT, 23, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(13), 0, dp(3));
        profile.addView(name);
        TextView username = text("@" + prefs.getString("username", "nn_user"), CYAN, 13, true);
        username.setGravity(Gravity.CENTER);
        profile.addView(username);
        String virtualId = prefs.getString("nn_id", "");
        if (!virtualId.isEmpty()) {
            TextView nnNumber = text(virtualId, CYAN, 14, true);
            nnNumber.setGravity(Gravity.CENTER);
            nnNumber.setPadding(0, dp(8), 0, 0);
            profile.addView(nnNumber);
            TextView role = text(prefs.getString("role", "user").toUpperCase(Locale.ROOT), GOLD, 10, true);
            role.setGravity(Gravity.CENTER);
            profile.addView(role);
        }
        TextView about = text(prefs.getString("about", "Рад(а) быть частью NN ✨"), MUTED, 12, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(dp(5), dp(10), dp(5), dp(3));
        profile.addView(about);
        content.addView(profile);
        spacer(content, 12);
        LinearLayout stats = row();
        addMiniStat(stats, String.valueOf(chatNames.size()), "диалогов");
        addMiniStat(stats, String.valueOf(prefs.getStringSet("owned_gifts", new HashSet<>()).size()), "подарков");
        addMiniStat(stats, "NN", "community");
        content.addView(stats);
        spacer(content, 12);
        actionCard(content, "✎", "Редактировать профиль", "Имя, аватар и описание", this::showEditProfile, PURPLE);
        actionCard(content, "▣", "Мои подарки", "Твоя коллекция NN", this::showInventory, GOLD);
        actionCard(content, "⚙", "Настройки", "Приватность и внешний вид", this::showSettings, CYAN);
    }

    private void showEditProfile() {
        currentTab = "edit_profile";
        screen("Изменить профиль", "Обнови данные своей локальной карточки.", true);
        EditText name = field("Имя", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setText(displayName);
        EditText about = field("Пара слов о себе", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        about.setText(prefs.getString("about", ""));
        content.addView(name);
        spacer(content, 9);
        content.addView(about);
        spacer(content, 14);
        actionButton(content, "Сохранить", "Изменения будут храниться на устройстве", PURPLE, () -> {
            String newName = name.getText().toString().trim();
            if (newName.length() < 2) { name.setError("Имя слишком короткое"); return; }
            displayName = newName;
            prefs.edit().putString("name", newName).putString("about", about.getText().toString().trim()).apply();
            showProfile();
        });
        textAction(content, "Назад", MUTED, this::showProfile);
    }

    private void showSettings() {
        currentTab = "settings";
        screen("Настройки", "Настрой NN под себя.", true);
        section("ВНЕШНИЙ ВИД");
        actionCard(content, "◐", "Тёмная тема", "Ночная палитра NN включена", () -> toast("Другие темы добавим в отдельном обновлении."), PURPLE);
        section("ПЛАВНОСТЬ АНИМАЦИЙ");
        String[] modes = {"Обычная", "Плавная", "Очень плавная"};
        int selected = prefs.getInt("motion", 1);
        for (int i = 0; i < modes.length; i++) {
            final int mode = i;
            actionCard(content, selected == i ? "●" : "○", modes[i], selected == i ? "Выбрано сейчас" : "Нажми, чтобы выбрать", () -> {
                prefs.edit().putInt("motion", mode).apply();
                showSettings();
            }, selected == i ? CYAN : MUTED);
        }
        section("УВЕДОМЛЕНИЯ");
        addSettingToggle("Звуки", "sound_enabled", true, "Звук новых событий");
        addSettingToggle("Предпросмотр", "preview_enabled", true, "Показывать текст в уведомлении");
        section("ПРИВАТНОСТЬ");
        actionCard(content, "◉", "Кто видит мой профиль", prefs.getString("profile_visibility", "Все пользователи"), this::showPrivacy, CYAN);
        actionCard(content, "⌁", "Заблокированные", "Список пока пуст", () -> toast("Управление блокировками подключим с аккаунтами NN."), MUTED);
        section("СЕРВЕР И API");
        actionCard(content, SupabaseAuthClient.isConfigured() ? "✓" : "⌁",
                "Подключить сервер",
                SupabaseAuthClient.isConfigured() ? "Подключение сохранено на этом устройстве" : "Проверить и подключить сервер",
                this::showApiConnection, SupabaseAuthClient.isConfigured() ? CYAN : PURPLE);
        section("ПРИЛОЖЕНИЕ");
        actionCard(content, "⚙", "О NN Messenger", NativeCore.coreVersion(), () -> new AlertDialog.Builder(this)
                .setTitle("NN Messenger 0.2")
                .setMessage("Самостоятельный проект NN. Android-интерфейс работает вместе с C++17-ядром. Облачные личные чаты и сообщения доступны через Supabase после настройки сервера. Подарки и NN Stars/Grams пока тестовые.")
                .setPositiveButton("Понятно", null).show(), PURPLE);
        actionCard(content, "↪", "Выйти из профиля", "Очистить локальные данные аккаунта", () -> new AlertDialog.Builder(this)
                .setTitle("Выйти из NN?")
                .setMessage("Локальный профиль будет удалён с этого устройства.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Выйти", (d, w) -> { SecureSessionStore.clear(this); prefs.edit().clear().apply(); displayName = ""; selectedAvatar = "🌙"; showWelcome(); })
                .show(), MUTED);
    }

    private void addSettingToggle(String title, String key, boolean defaultValue, String subtitle) {
        boolean enabled = prefs.getBoolean(key, defaultValue);
        actionCard(content, enabled ? "✓" : "○", title, subtitle + (enabled ? " · Вкл." : " · Выкл."),
                () -> { prefs.edit().putBoolean(key, !prefs.getBoolean(key, defaultValue)).apply(); showSettings(); },
                enabled ? CYAN : MUTED);
    }

    private void showApiConnection() {
        currentTab = "api";
        screen("Подключить сервер", "Управляй подключением NN к серверу.", false);

        LinearLayout status = panel();
        boolean configured = SupabaseAuthClient.isConfigured();
        status.addView(text(configured ? "Сервер подключён" : "Сервер пока не подключён",
                configured ? GREEN : GOLD, 15, true));
        status.addView(text(configured
                ? "Проверь соединение кнопкой ниже. Для SMS также нужна включённая Phone Auth и настроенный SMS-провайдер в Supabase."
                : "Введи Project URL и публичный anon / publishable key из Supabase. Эти данные можно вводить только в самом приложении.",
                MUTED, 11, false));
        content.addView(status);
        spacer(content, 12);

        TextView urlLabel = text("PROJECT URL", MUTED, 10, true);
        urlLabel.setPadding(dp(3), 0, 0, dp(5));
        content.addView(urlLabel);
        EditText url = field("https://твой-проект.supabase.co",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(SupabaseAuthClient.getConfiguredUrl());
        content.addView(url);
        spacer(content, 10);

        TextView keyLabel = text("ПУБЛИЧНЫЙ ANON / PUBLISHABLE KEY", MUTED, 10, true);
        keyLabel.setPadding(dp(3), 0, 0, dp(5));
        content.addView(keyLabel);
        EditText key = field("Вставь публичный ключ Supabase",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(SupabaseAuthClient.getConfiguredPublicKey());
        content.addView(key);
        spacer(content, 7);

        TextView warning = text("Не вводи service_role или secret key. Они дают расширенные права и не должны храниться в Android-приложении.",
                GOLD, 11, false);
        warning.setPadding(dp(3), dp(4), dp(3), dp(10));
        content.addView(warning);

        actionButton(content, "Проверить соединение с сервером",
                "Сохранить адрес и проверить доступ к Supabase и таблице профилей",
                PURPLE, () -> {
                    String projectUrl = url.getText().toString().trim();
                    String publicKey = key.getText().toString().trim();
                    String validationError = SupabaseAuthClient.saveConfig(this, projectUrl, publicKey);
                    if (validationError != null) {
                        new AlertDialog.Builder(this).setTitle("Проверь настройки API")
                                .setMessage(validationError).setPositiveButton("OK", null).show();
                        return;
                    }
                    toast("Проверяем подключение к серверу NN...");
                    SupabaseAuthClient.checkConnection(new SupabaseAuthClient.Callback() {
                        @Override public void onSuccess(JSONObject response) {
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("API подключён")
                                    .setMessage("Supabase отвечает, базовая таблица NN найдена. Перед регистрацией проверь, что Phone Auth и SMS-провайдер включены в Supabase.")
                                    .setPositiveButton("Готово", (dialog, which) -> showSettings())
                                    .show();
                        }
                        @Override public void onError(String message) {
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("Не удалось подключить API")
                                    .setMessage(message + " Проверь Project URL, публичный ключ и применение SQL-миграции NN.")
                                    .setPositiveButton("Исправить", (dialog, which) -> showApiConnection())
                                    .show();
                        }
                    });
                });

        if (configured) {
            textAction(content, "Удалить настройки API с этого телефона", GOLD, () -> {
                new AlertDialog.Builder(this).setTitle("Отключить API?")
                        .setMessage("Адрес проекта и публичный ключ будут удалены с этого устройства.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Отключить", (dialog, which) -> {
                            SupabaseAuthClient.clearConfig(this);
                            showApiConnection();
                        }).show();
            });
        }
        textAction(content, "Назад", MUTED, this::showSettings);
    }

    private void showPrivacy() {
        currentTab = "privacy";
        screen("Приватность", "Управляй видимостью своего профиля.", true);
        String[] choices = {"Все пользователи", "Только контакты", "Никто"};
        String current = prefs.getString("profile_visibility", choices[0]);
        for (String choice : choices) {
            actionCard(content, current.equals(choice) ? "●" : "○", choice,
                    current.equals(choice) ? "Текущий выбор" : "Изменить видимость",
                    () -> { prefs.edit().putString("profile_visibility", choice).apply(); showPrivacy(); },
                    current.equals(choice) ? CYAN : MUTED);
        }
        TextView note = text("Это локальная настройка интерфейса. Реальная проверка доступа будет работать после подключения сервера.", MUTED, 11, false);
        note.setPadding(0, dp(12), 0, 0);
        content.addView(note);
    }

    private void addHeroStat(LinearLayout parent, String value, String label) {
        LinearLayout cell = column();
        cell.addView(text(value, Color.WHITE, 18, true));
        cell.addView(text(label, 0xFFD8D8F3, 10, false));
        parent.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void addBalance(LinearLayout parent, String amount, String label) {
        LinearLayout cell = column();
        cell.addView(text(amount, Color.WHITE, 17, true));
        cell.addView(text(label, 0xFFE3DFFF, 10, false));
        parent.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void addMiniStat(LinearLayout parent, String value, String label) {
        LinearLayout cell = panel();
        cell.setPadding(dp(10), dp(12), dp(10), dp(12));
        TextView number = text(value, TEXT, 18, true);
        number.setGravity(Gravity.CENTER);
        TextView caption = text(label, MUTED, 10, false);
        caption.setGravity(Gravity.CENTER);
        cell.addView(number);
        cell.addView(caption);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(cell, p);
    }

    private void section(String title) {
        TextView label = text(title, PURPLE, 10, true);
        label.setLetterSpacing(0.08f);
        label.setPadding(dp(3), dp(13), 0, dp(8));
        content.addView(label);
    }

    private void actionCard(LinearLayout parent, String icon, String title, String subtitle, Runnable action, int accent) {
        LinearLayout item = row();
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(13), dp(12), dp(13), dp(12));
        item.setBackground(round(PANEL, 17));
        TextView symbol = text(icon, accent, 23, true);
        symbol.setGravity(Gravity.CENTER);
        symbol.setBackground(round(PANEL_ALT, 13));
        item.addView(symbol, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout info = column();
        info.setPadding(dp(12), 0, dp(5), 0);
        info.addView(text(title, TEXT, 14, true));
        TextView detail = text(subtitle, MUTED, 10, false);
        detail.setPadding(0, dp(3), 0, 0);
        info.addView(detail);
        item.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        item.addView(text("›", MUTED, 25, false));
        item.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(8);
        parent.addView(item, p);
    }

    private void actionButton(LinearLayout parent, String title, String subtitle, int color, Runnable action) {
        LinearLayout item = column();
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(15), dp(14), dp(15), dp(14));
        item.setBackground(gradient(color, 0xFF536FE0, 16));
        item.addView(text(title, Color.WHITE, 15, true));
        TextView sub = text(subtitle, 0xFFE5E8FF, 10, false);
        sub.setPadding(0, dp(3), 0, 0);
        item.addView(sub);
        item.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(8);
        parent.addView(item, p);
    }

    private void textAction(LinearLayout parent, String label, int color, Runnable action) {
        TextView t = text(label, color, 12, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(14), dp(8), dp(14));
        t.setOnClickListener(v -> action.run());
        parent.addView(t);
    }

    private EditText field(String hint, int inputType) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setTextColor(TEXT);
        edit.setHintTextColor(MUTED);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setPadding(dp(15), 0, dp(15), 0);
        edit.setBackground(round(PANEL, 14));
        edit.setMinHeight(dp(52));
        return edit;
    }

    private LinearLayout panel() {
        LinearLayout p = column();
        p.setPadding(dp(17), dp(17), dp(17), dp(17));
        p.setBackground(round(PANEL, 21));
        return p;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private TextView text(String value, int color, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setIncludeFontPadding(true);
        return t;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable gradient(int start, int end, int radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private void spacer(LinearLayout parent, int height) {
        View view = new View(this);
        parent.addView(view, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
