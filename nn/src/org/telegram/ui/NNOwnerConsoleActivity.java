package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

import com.google.firebase.functions.FirebaseFunctionsException;
import com.google.firebase.firestore.DocumentSnapshot;

public class NNOwnerConsoleActivity extends BaseFragment {
    private TextView roleValue;
    private TextView uidValue;
    private LinearLayout adminTools;
    private String currentRole = "user";

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("NN Owner Console");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFFF3F5F9);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout identityCard = card(context);
        TextView title = text(context, "Панель управления NN", 0xFF172033, 20, Typeface.BOLD);
        identityCard.addView(title);

        roleValue = text(context, "Роль: проверяем…", 0xFF2767C8, 15, Typeface.BOLD);
        roleValue.setPadding(0, dp(12), 0, dp(6));
        identityCard.addView(roleValue);

        uidValue = text(context, "Firebase UID: создаём…", 0xFF586174, 12, Typeface.NORMAL);
        identityCard.addView(uidValue);

        TextView telegramIdValue = text(context,
                "Telegram user ID: " + getUserConfig().getClientUserId(),
                0xFF586174, 12, Typeface.NORMAL);
        telegramIdValue.setPadding(0, dp(6), 0, dp(2));
        identityCard.addView(telegramIdValue);

        Button copyUid = new Button(context);
        copyUid.setText("Скопировать мой Firebase UID");
        copyUid.setOnClickListener(v -> copyUid(context));
        identityCard.addView(copyUid, matchHeight());

        TextView explanation = text(context,
                "Firebase UID — технический идентификатор NN для безопасной выдачи ролей. Это не пароль и не номер телефона.",
                0xFF586174, 12, Typeface.NORMAL);
        explanation.setPadding(0, dp(8), 0, 0);
        identityCard.addView(explanation);
        addCard(root, identityCard);

        LinearLayout setupCard = card(context);
        TextView setupTitle = text(context, "Первичная настройка Owner", 0xFF172033, 17, Typeface.BOLD);
        setupCard.addView(setupTitle);
        TextView setupText = text(context,
                "Первого владельца назначает серверный скрипт из репозитория. Скопируй свой Firebase UID, затем выполни шаги раздела «Настройка Owner» в README. Не публикуй service-account JSON и не добавляй его в GitHub.",
                0xFF586174, 13, Typeface.NORMAL);
        setupText.setPadding(0, dp(8), 0, 0);
        setupCard.addView(setupText);
        addCard(root, setupCard);

        adminTools = new LinearLayout(context);
        adminTools.setOrientation(LinearLayout.VERTICAL);

        TextView toolsTitle = text(context, "Управление ролями", 0xFF172033, 17, Typeface.BOLD);
        adminTools.addView(toolsTitle);

        Button grantAdmin = new Button(context);
        grantAdmin.setText("Выдать администратора");
        grantAdmin.setOnClickListener(v -> prompt(context, "Firebase UID пользователя", uid -> changeRole(context, uid, "admin")));
        adminTools.addView(grantAdmin, matchHeight());

        Button removeAdmin = new Button(context);
        removeAdmin.setText("Снять права администратора");
        removeAdmin.setOnClickListener(v -> prompt(context, "Firebase UID администратора", uid -> changeRole(context, uid, "user")));
        adminTools.addView(removeAdmin, matchHeight());

        Button refreshAdmins = new Button(context);
        refreshAdmins.setText("Показать список администраторов");
        TextView adminsList = text(context, "Список администраторов ещё не загружен.", 0xFF586174, 12, Typeface.NORMAL);
        adminsList.setPadding(dp(4), dp(6), dp(4), dp(8));
        refreshAdmins.setOnClickListener(v -> NNCloudDirectory.getAdmins()
                .addOnSuccessListener(snapshot -> {
                    StringBuilder names = new StringBuilder("Администраторы NN:\n");
                    if (snapshot.isEmpty()) {
                        names.append("Пока никого нет.");
                    } else {
                        for (DocumentSnapshot admin : snapshot.getDocuments()) {
                            names.append("• ").append(admin.getId()).append(System.lineSeparator());
                        }
                    }
                    adminsList.setText(names.toString());
                })
                .addOnFailureListener(error -> adminsList.setText(messageFor(error))));
        adminTools.addView(refreshAdmins, matchHeight());
        adminTools.addView(adminsList);

        TextView numberTitle = text(context, "Визуальные номера NN", 0xFF172033, 17, Typeface.BOLD);
        numberTitle.setPadding(0, dp(16), 0, dp(5));
        adminTools.addView(numberTitle);

        Button publishOwnerNumber = new Button(context);
        publishOwnerNumber.setText("Опубликовать мой +888 666999");
        publishOwnerNumber.setOnClickListener(v -> publishNumber(
                context, String.valueOf(getUserConfig().getClientUserId()), "+888 666999"));
        adminTools.addView(publishOwnerNumber, matchHeight());

        Button assignNumber = new Button(context);
        assignNumber.setText("Назначить визуальный номер");
        assignNumber.setOnClickListener(v -> promptTwo(context,
                "Числовой Telegram user ID",
                "Визуальный номер, например +888 123456",
                (telegramId, number) -> publishNumber(context, telegramId, number)));
        adminTools.addView(assignNumber, matchHeight());

        addCard(root, adminTools);
        adminTools.setVisibility(View.GONE);

        TextView footnote = text(context,
                "Роли и номера проверяются сервером. Изменения не затрагивают реальные аккаунты Telegram, телефонные номера или переписки.",
                0xFF6D7482, 12, Typeface.NORMAL);
        footnote.setPadding(dp(4), dp(12), dp(4), 0);
        root.addView(footnote);

        fragmentView = scroll;
        refreshIdentity(context);
        return fragmentView;
    }

    private void refreshIdentity(Context context) {
        NNCloudDirectory.ensureSignedIn(context)
                .addOnSuccessListener(result -> {
                    String uid = NNCloudDirectory.getCurrentUid();
                    uidValue.setText("Firebase UID: " + (uid.isEmpty() ? "недоступен" : uid));
                    NNCloudDirectory.getCurrentRole(context)
                            .addOnSuccessListener(role -> {
                                currentRole = role == null ? "user" : role;
                                String title = "owner".equals(currentRole) ? "OWNER"
                                        : "admin".equals(currentRole) ? "ADMIN" : "USER";
                                roleValue.setText("Роль: " + title);
                                adminTools.setVisibility(
                                        "owner".equals(currentRole) || "admin".equals(currentRole)
                                                ? View.VISIBLE : View.GONE);
                            })
                            .addOnFailureListener(error -> {
                                currentRole = "user";
                                roleValue.setText("Роль: не удалось проверить");
                                Toast.makeText(context, messageFor(error), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(error -> {
                    uidValue.setText("Firebase UID: авторизация не выполнена");
                    roleValue.setText("Роль: нет подключения");
                    Toast.makeText(context, messageFor(error), Toast.LENGTH_LONG).show();
                });
    }

    private void copyUid(Context context) {
        String uid = NNCloudDirectory.getCurrentUid();
        if (uid.isEmpty()) {
            Toast.makeText(context, "Firebase UID пока не создан", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("NN Firebase UID", uid));
            Toast.makeText(context, "Firebase UID скопирован", Toast.LENGTH_SHORT).show();
        }
    }

    private void changeRole(Context context, String uid, String role) {
        if (uid.trim().isEmpty()) return;
        NNCloudDirectory.setRole(uid.trim(), role)
                .addOnSuccessListener(result -> {
                    Toast.makeText(context,
                            "Роль обновлена. Пользователю нужно перезапустить NN или обновить токен.",
                            Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(error ->
                        Toast.makeText(context, messageFor(error), Toast.LENGTH_LONG).show());
    }

    private void publishNumber(Context context, String telegramId, String number) {
        if (!telegramId.matches("\\d{1,20}")) {
            Toast.makeText(context, "Telegram user ID должен содержать только цифры", Toast.LENGTH_LONG).show();
            return;
        }
        NNCloudDirectory.setPublicProfile(telegramId, number.trim())
                .addOnSuccessListener(result ->
                        Toast.makeText(context, "Визуальный номер опубликован в NN", Toast.LENGTH_LONG).show())
                .addOnFailureListener(error ->
                        Toast.makeText(context, messageFor(error), Toast.LENGTH_LONG).show());
    }

    private void prompt(Context context, String title, ValueHandler handler) {
        EditText input = input(context, "Введите значение");
        new android.app.AlertDialog.Builder(context)
                .setTitle(title)
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Продолжить", (dialog, which) -> handler.accept(input.getText().toString().trim()))
                .show();
    }

    private void promptTwo(Context context, String firstTitle, String secondTitle, TwoValueHandler handler) {
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        EditText first = input(context, firstTitle);
        EditText second = input(context, secondTitle);
        form.addView(first, matchHeight());
        form.addView(second, matchHeight());
        new android.app.AlertDialog.Builder(context)
                .setTitle("Новый визуальный ID")
                .setView(form)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Опубликовать", (dialog, which) ->
                        handler.accept(first.getText().toString().trim(), second.getText().toString().trim()))
                .show();
    }

    private static EditText input(Context context, String hint) {
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return input;
    }

    private static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0xFFE2E7EF);
        card.setBackground(bg);
        return card;
    }

    private static TextView text(Context context, String value, int color, int sizeSp, int style) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTypeface(Typeface.DEFAULT, style);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private static LinearLayout.LayoutParams matchHeight() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
    }

    private static void addCard(LinearLayout root, View card) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(14);
        root.addView(card, params);
    }


    private static String messageFor(Exception error) {
        if (error instanceof FirebaseFunctionsException) {
            FirebaseFunctionsException functionsError = (FirebaseFunctionsException) error;
            if (functionsError.getCode() == FirebaseFunctionsException.Code.PERMISSION_DENIED) {
                return "Недостаточно прав. Сначала назначь себе роль Owner на сервере.";
            }
        }
        String message = error.getLocalizedMessage();
        return message == null || message.isEmpty() ? "Ошибка соединения с NN Cloud" : message;
    }

    private interface ValueHandler {
        void accept(String value);
    }

    private interface TwoValueHandler {
        void accept(String first, String second);
    }
}
