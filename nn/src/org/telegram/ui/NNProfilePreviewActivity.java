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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * A local-only profile mockup. It never logs in as, edits, or copies another account.
 */
public class NNProfilePreviewActivity extends BaseFragment {

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }
    private final long previewUserId;

    public NNProfilePreviewActivity(long userId) {
        previewUserId = userId;
    }

    @Override
    public View createView(Context context) {
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle("Макет профиля NN");
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        TLRPC.User user = getMessagesController().getUser(previewUserId);
        String displayName = user == null ? "Профиль" : UserObject.getUserName(user);
        String username = user == null ? "" : UserObject.getPublicUsername(user);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(0xFFF3F5F9);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(20), dp(28), dp(20), dp(28));
        scrollView.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));

        TextView warning = makeText(context,
                "ДЕМО · ВИЗУАЛЬНЫЙ МАКЕТ · ТОЛЬКО НА ЭТОМ УСТРОЙСТВЕ",
                0xFF98520B, 12, Typeface.BOLD);
        warning.setGravity(Gravity.CENTER);
        warning.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable warningBackground = new GradientDrawable();
        warningBackground.setColor(0xFFFFF0D8);
        warningBackground.setCornerRadius(dp(14));
        warning.setBackground(warningBackground);
        content.addView(warning, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.WHITE);
        cardBackground.setCornerRadius(dp(22));
        cardBackground.setStroke(dp(1), 0xFFE2E7EF);
        card.setBackground(cardBackground);

        TextView initials = makeText(context, "NN", Color.WHITE, 23, Typeface.BOLD);
        initials.setGravity(Gravity.CENTER);
        GradientDrawable initialsBackground = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF5C8DF5, 0xFF875FE7});
        initialsBackground.setShape(GradientDrawable.OVAL);
        initials.setBackground(initialsBackground);
        card.addView(initials, new LinearLayout.LayoutParams(dp(76), dp(76)));

        TextView name = makeText(context, displayName, 0xFF172033, 22, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(18), 0, dp(5));
        card.addView(name);

        if (username != null && !username.isEmpty()) {
            TextView publicUsername = makeText(context, "@" + username, 0xFF6D7482, 14, Typeface.NORMAL);
            publicUsername.setGravity(Gravity.CENTER);
            card.addView(publicUsername);
        }

        TextView previewLabel = makeText(context, "ПРЕДПРОСМОТР", 0xFF2767C8, 11, Typeface.BOLD);
        previewLabel.setGravity(Gravity.CENTER);
        previewLabel.setPadding(0, dp(18), 0, 0);
        card.addView(previewLabel);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = dp(18);
        content.addView(card, cardParams);

        TextView explanation = makeText(context,
                "Это отдельный визуальный экран. Он показывает только общедоступное имя и username профиля. Вы не становитесь этим человеком: аккаунт, номер, переписки, контакты и данные Telegram не меняются и не копируются.",
                0xFF586174, 14, Typeface.NORMAL);
        explanation.setPadding(dp(4), dp(18), dp(4), dp(18));
        content.addView(explanation);

        Button closeButton = new Button(context);
        closeButton.setText("Закрыть макет");
        closeButton.setOnClickListener(v -> finishFragment());
        content.addView(closeButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));

        fragmentView = scrollView;
        return fragmentView;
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
}
