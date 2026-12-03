package org.telegram.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Self-contained NN offline demo. It does not initialize Telegram or imitate
 * a signed-in account; all controls and preview data stay on this device.
 */
public final class NNOfflineDemoActivity extends Activity {
    private static final String PREFS = "nn_offline_demo";
    private static final int BLUE = 0xFF2767C8;
    private static final int DARK = 0xFF172033;
    private static final int MUTED = 0xFF586174;

    @Override
    protected void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFFF3F5F9);
        getWindow().setNavigationBarColor(0xFFF3F5F9);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );
        setContentView(createHome());
    }

    private View createHome() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFFF3F5F9);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(28), dp(20), dp(28));
        scroll.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView logo = text("NN", Color.WHITE, 34, Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF5C8DF5, 0xFF875FE7});
        logoBg.setShape(GradientDrawable.OVAL);
        logo.setBackground(logoBg);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(88), dp(88));
        logoParams.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(logo, logoParams);

        TextView title = text("Nova Network", DARK, 26, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(16), 0, dp(6));
        page.addView(title);

        TextView badge = text("ОФЛАЙН-ДЕМО · БЕЗ ВХОДА В TELEGRAM", 0xFF98520B, 12, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(0xFFFFF0D8);
        badgeBg.setCornerRadius(dp(14));
        badge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeParams.topMargin = dp(12);
        page.addView(badge, badgeParams);

        TextView note = text(
                "Приложение работает локально. Здесь можно посмотреть оформление NN, настройки плавности и демонстрационные макеты. Настоящие чаты и отправка сообщений не подключены.",
                MUTED, 14, Typeface.NORMAL);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(4), dp(18), dp(4), dp(18));
        page.addView(note);

        LinearLayout numberCard = card();
        TextView numberTitle = text("ВИРТУАЛЬНАЯ МЕТКА · ДЕМО", MUTED, 11, Typeface.BOLD);
        numberTitle.setGravity(Gravity.CENTER);
        numberCard.addView(numberTitle);
        TextView number = text("+888 666999", BLUE, 28, Typeface.BOLD);
        number.setGravity(Gravity.CENTER);
        number.setPadding(0, dp(8), 0, dp(4));
        numberCard.addView(number);
        TextView numberNote = text("Это только декоративный пример, не телефонный номер и не данные аккаунта.", MUTED, 12, Typeface.NORMAL);
        numberNote.setGravity(Gravity.CENTER);
        numberCard.addView(numberNote);
        addCard(page, numberCard);

        addButton(page, "Настройки NN", this::showSettings);
        addButton(page, "Профиль · ДЕМО", this::showProfile);
        addButton(page, "Подарок · ДЕМО", this::showGift);

        TextView footer = text(
                "Чтобы использовать реальный Telegram, нужен официальный клиент или отдельная сборка NN с собственными API-данными. Офлайн-режим не обходит авторизацию.",
                MUTED, 12, Typeface.NORMAL);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(6), dp(18), dp(6), 0);
        page.addView(footer);
        return scroll;
    }

    private void showSettings() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(10), dp(22), dp(8));

        Switch smooth = new Switch(this);
        smooth.setText("Плавные переходы");
        smooth.setTextColor(DARK);
        smooth.setChecked(getPreferences(0).getBoolean("smooth", true));
        content.addView(smooth);

        TextView durationText = text("Длительность: "
                + getPreferences(0).getInt("duration", 320) + " мс", MUTED, 13, Typeface.NORMAL);
        durationText.setPadding(0, dp(16), 0, dp(4));
        content.addView(durationText);

        SeekBar duration = new SeekBar(this);
        duration.setMax(20);
        duration.setProgress(Math.max(0, Math.min(20,
                (getPreferences(0).getInt("duration", 320) - 100) / 25)));
        duration.setEnabled(smooth.isChecked());
        content.addView(duration);

        smooth.setOnCheckedChangeListener((button, checked) -> {
            getPreferences(0).edit().putBoolean("smooth", checked).apply();
            duration.setEnabled(checked);
        });
        duration.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int ms = 100 + progress * 25;
                durationText.setText("Длительность: " + ms + " мс");
                getPreferences(0).edit().putInt("duration", ms).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });

        new AlertDialog.Builder(this)
                .setTitle("Настройки NN")
                .setView(content)
                .setPositiveButton("Готово", null)
                .show();
    }

    private void showProfile() {
        new AlertDialog.Builder(this)
                .setTitle("Профиль · ДЕМО")
                .setMessage("NN Demo User\n@nn_demo\n\nЭто вымышленный локальный профиль для просмотра оформления. Он не связан с человеком или аккаунтом Telegram.")
                .setPositiveButton("Закрыть", null)
                .show();
    }

    private void showGift() {
        new AlertDialog.Builder(this)
                .setTitle("Подарок NN · ДЕМО")
                .setMessage("✦ Визуальный макет подарка. Он не отправляется, не покупается и не списывает деньги.")
                .setPositiveButton("Понятно", null)
                .show();
    }

    private void addButton(LinearLayout parent, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        params.topMargin = dp(10);
        parent.addView(button, params);
    }

    private LinearLayout card() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        result.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFFE2E7EF);
        result.setBackground(bg);
        return result;
    }

    private void addCard(LinearLayout parent, View child) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        parent.addView(child, params);
    }

    private TextView text(String value, int color, int size, int style) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setTypeface(Typeface.DEFAULT, style);
        return view;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
