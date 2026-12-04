package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * NN visual preferences. All values are local to this installation.
 */
public class NNSettingsActivity extends BaseFragment {

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("Настройки NN");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(0xFFF3F5F9);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(18), dp(18), dp(28));
        scrollView.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));

        TextView intro = makeText(context,
                "Настрой внешний вид NN. Эти параметры сохраняются только на этом устройстве.",
                0xFF586174, 14, Typeface.NORMAL);
        intro.setPadding(dp(4), 0, dp(4), dp(16));
        content.addView(intro);

        String cloudStatus = BuildVars.NN_CLOUD_ENABLED
                ? "Firebase подключён. Для управления ролями и общими визуальными ID также должны быть развёрнуты Cloud Functions и правила Firestore."
                : "Firebase не подключён к этой сборке. Общие роли и визуальные ID недоступны; локальные настройки и макеты работают.";
        TextView cloudNote = makeText(context, cloudStatus, 0xFF586174, 13, Typeface.NORMAL);
        cloudNote.setPadding(dp(4), 0, dp(4), dp(10));
        content.addView(cloudNote);

        if (BuildVars.NN_CLOUD_ENABLED) {
            Button ownerConsoleButton = new Button(context);
            ownerConsoleButton.setText("Открыть NN Owner Console");
            ownerConsoleButton.setAllCaps(false);
            ownerConsoleButton.setOnClickListener(v -> presentFragment(new NNOwnerConsoleActivity()));
            content.addView(ownerConsoleButton, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        }

        LinearLayout animationCard = makeCard(context);
        TextView animationTitle = makeText(context, "Плавность интерфейса", 0xFF172033, 17, Typeface.BOLD);
        animationTitle.setPadding(0, 0, 0, dp(8));
        animationCard.addView(animationTitle);

        Switch smoothSwitch = new Switch(context);
        smoothSwitch.setText("Плавные переходы в списке профиля");
        smoothSwitch.setTextColor(0xFF172033);
        smoothSwitch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        smoothSwitch.setChecked(NNVisualSettings.smoothAnimationsEnabled(context));
        animationCard.addView(smoothSwitch);

        TextView durationTitle = makeText(context, "Длительность анимации", 0xFF586174, 13, Typeface.NORMAL);
        durationTitle.setPadding(0, dp(14), 0, dp(4));
        animationCard.addView(durationTitle);

        TextView durationValue = makeText(context, "", 0xFF2767C8, 13, Typeface.BOLD);
        animationCard.addView(durationValue);

        SeekBar durationBar = new SeekBar(context);
        durationBar.setMax(20);
        int currentDuration = NNVisualSettings.getSavedProfileAnimationDuration(context);
        durationBar.setProgress(Math.max(0, Math.min(20, Math.round((currentDuration - 100) / 25.0f))));
        durationBar.setEnabled(smoothSwitch.isChecked());
        animationCard.addView(durationBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42)));

        updateDurationLabel(durationValue, 100 + durationBar.getProgress() * 25);
        smoothSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            NNVisualSettings.setSmoothAnimationsEnabled(context, checked);
            durationBar.setEnabled(checked);
        });
        durationBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int duration = 100 + progress * 25;
                updateDurationLabel(durationValue, duration);
                NNVisualSettings.setProfileAnimationDuration(context, duration);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        addCardToContent(content, animationCard);

        LinearLayout visualCard = makeCard(context);
        TextView visualTitle = makeText(context, "Визуальный номер NN", 0xFF172033, 17, Typeface.BOLD);
        visualCard.addView(visualTitle);

        TextView visualNumber = makeText(context, "888", 0xFF2767C8, 30, Typeface.BOLD);
        visualNumber.setPadding(0, dp(8), 0, dp(4));
        visualCard.addView(visualNumber);

        TextView visualNote = makeText(context,
                "Это декоративная надпись, видимая только в NN. Она не меняет номер телефона или данные аккаунта Telegram.",
                0xFF586174, 13, Typeface.NORMAL);
        visualCard.addView(visualNote);
        addCardToContent(content, visualCard);

        LinearLayout giftsCard = makeCard(context);
        TextView giftsTitle = makeText(context, "Подарки-макеты", 0xFF172033, 17, Typeface.BOLD);
        giftsCard.addView(giftsTitle);

        TextView giftsNote = makeText(context,
                "Здесь можно посмотреть оформление подарков в демонстрационном режиме. Покупки и отправки не выполняются.",
                0xFF586174, 13, Typeface.NORMAL);
        giftsNote.setPadding(0, dp(6), 0, dp(12));
        giftsCard.addView(giftsNote);

        Button giftsButton = new Button(context);
        giftsButton.setText("Показать макет подарка");
        giftsButton.setOnClickListener(v -> new android.app.AlertDialog.Builder(context)
                .setTitle("Подарок NN · демонстрация")
                .setMessage("✦ Визуальный макет подарка\n\nЭто только пример оформления внутри NN. Он не отправляет подарок и не списывает деньги.")
                .setPositiveButton("Понятно", null)
                .show());
        giftsCard.addView(giftsButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        addCardToContent(content, giftsCard);

        TextView safetyNote = makeText(context,
                "NN — отдельный неофициальный клиент. Оригинальный Telegram остаётся отдельным приложением. Демонстрационные функции не меняют реальные аккаунты.",
                0xFF6D7482, 12, Typeface.NORMAL);
        safetyNote.setPadding(dp(4), dp(8), dp(4), 0);
        content.addView(safetyNote);

        fragmentView = scrollView;
        return fragmentView;
    }

    private static LinearLayout makeCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), 0xFFE2E7EF);
        card.setBackground(background);
        return card;
    }

    private static void addCardToContent(LinearLayout content, View card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.bottomMargin = dp(14);
        content.addView(card, params);
    }

    private static TextView makeText(Context context, String value, int color, int sizeSp, int style) {
        TextView text = new TextView(context);
        text.setText(value);
        text.setTextColor(color);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        text.setTypeface(Typeface.DEFAULT, style);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    private static void updateDurationLabel(TextView label, int duration) {
        label.setText(duration + " мс");
    }
}
