#!/usr/bin/env python3
"""Apply the NN-only overlay to a fresh Telegram Android source checkout."""

from __future__ import annotations

import os
import re
import sys
from pathlib import Path


def replace_once(path: Path, old: str, new: str) -> None:
    text = path.read_text(encoding="utf-8")
    if new in text:
        return
    count = text.count(old)
    if count != 1:
        raise RuntimeError(
            f"{path}: expected exactly one patch point, found {count}: {old[:90]!r}"
        )
    path.write_text(text.replace(old, new, 1), encoding="utf-8")


def replace_regex_once(path: Path, pattern: str, replacement: str) -> None:
    text = path.read_text(encoding="utf-8")
    updated, count = re.subn(pattern, replacement, text, count=1, flags=re.MULTILINE)
    if count == 0:
        if re.search(replacement, text, flags=re.MULTILINE):
            return
        raise RuntimeError(f"{path}: patch point not found for {pattern!r}")
    path.write_text(updated, encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python3 nn/patch.py <telegram-source-directory>")

    root = Path(sys.argv[1]).resolve()
    gradle_properties = root / "gradle.properties"
    build_vars = root / "TMessagesProj/src/main/java/org/telegram/messenger/BuildVars.java"
    settings_activity = root / "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java"
    profile_activity = root / "TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java"
    standalone_manifest = root / "TMessagesProj/config/release/AndroidManifest_standalone.xml"
    app_gradle = root / "TMessagesProj_AppStandalone/build.gradle"
    module_gradle = root / "TMessagesProj/build.gradle"

    for required in (gradle_properties, build_vars, settings_activity, profile_activity, standalone_manifest, app_gradle, module_gradle):
        if not required.is_file():
            raise RuntimeError(f"Expected upstream source file is missing: {required}")

    api_id = os.environ.get("NN_API_ID", "").strip()
    api_hash = os.environ.get("NN_API_HASH", "").strip()
    if api_id or api_hash:
        if not api_id.isdigit() or int(api_id) <= 0:
            raise RuntimeError("NN_API_ID must be a positive numeric Telegram API ID.")
        if not re.fullmatch(r"[0-9a-fA-F]{32}", api_hash):
            raise RuntimeError("NN_API_HASH must be a 32-character hexadecimal API hash.")
    else:
        # Build-only mode: never copy credentials from the official Telegram app.
        # Telegram sign-in will remain unavailable until the user supplies their own API credentials.
        api_id = "0"
        api_hash = ""
        print("WARNING: building without Telegram API credentials; Telegram sign-in will not work.")

    # Separate Android package: installing NN will not replace org.telegram.messenger.
    replace_regex_once(
        gradle_properties,
        r"^APP_PACKAGE=.*$",
        "APP_PACKAGE=com.bgf09.nn",
    )

    # Do not reuse the official app's API credentials or enable official-only capabilities.
    replace_regex_once(build_vars, r"public static int APP_ID = \d+;", f"public static int APP_ID = {int(api_id)};")
    replace_regex_once(build_vars, r'public static String APP_HASH = "[^"]*";', f'public static String APP_HASH = "{api_hash}";')
    replace_once(
        build_vars,
        'public static String PLAYSTORE_APP_URL = "https://play.google.com/store/apps/details?id=org.telegram.messenger";',
        'public static String PLAYSTORE_APP_URL = "https://github.com/BGF09/Nova-messenger/releases";',
    )
    replace_regex_once(build_vars, r'public static String SAFETYNET_KEY = "[^"]*";', 'public static String SAFETYNET_KEY = "";')
    replace_once(build_vars, "public static boolean CHECK_UPDATES = true;", "public static boolean CHECK_UPDATES = false;")
    replace_once(build_vars, "public static boolean IS_BILLING_UNAVAILABLE = false;", "public static boolean IS_BILLING_UNAVAILABLE = true;")
    replace_once(build_vars, "public static boolean SUPPORTS_PASSKEYS = true;", "public static boolean SUPPORTS_PASSKEYS = false;")
    replace_once(build_vars, "public static boolean SUPPORTS_FPNV = true;", "public static boolean SUPPORTS_FPNV = false;")

    # Firebase is already configured through the upstream BoM; add only the
    # NN cloud services needed for roles and public visual profile labels.
    replace_once(
        module_gradle,
        "    implementation 'com.google.firebase:firebase-messaging'\n",
        "    implementation 'com.google.firebase:firebase-messaging'\n"
        "    implementation 'com.google.firebase:firebase-auth'\n"
        "    implementation 'com.google.firebase:firebase-firestore'\n"
        "    implementation 'com.google.firebase:firebase-functions'\n",
    )

    # Brand the unofficial standalone app as NN in every bundled translation.
    resource_files = sorted((root / "TMessagesProj/src/main/res").glob("values*/strings.xml"))
    changed_app_names = 0
    for resource_file in resource_files:
        text = resource_file.read_text(encoding="utf-8")
        updated, count = re.subn(
            r'(<string\s+name="AppName">)[^<]*(</string>)',
            r"\1NN\2",
            text,
            count=1,
        )
        updated, beta_count = re.subn(
            r'(<string\s+name="AppNameBeta">)[^<]*(</string>)',
            r"\1NN Beta\2",
            updated,
            count=1,
        )
        if count or beta_count:
            resource_file.write_text(updated, encoding="utf-8")
            changed_app_names += count
    if changed_app_names == 0:
        raise RuntimeError("Could not find AppName in bundled Telegram string resources.")

    # Use an NN icon, not Telegram's standard paper-plane icon.
    replace_once(standalone_manifest, 'android:icon="@mipmap/ic_launcher_sa"', 'android:icon="@drawable/nn_launcher"')
    replace_once(standalone_manifest, 'android:roundIcon="@mipmap/ic_launcher_sa"', 'android:roundIcon="@drawable/nn_launcher"')

    # Add NN settings before Telegram account settings in the main Settings list.
    replace_once(
        settings_activity,
        "        items.add(SettingCell.Factory.of(1, IconBackgroundColors.BLUE.top,",
        '        items.add(SettingCell.Factory.of(28, IconBackgroundColors.PURPLE.top, IconBackgroundColors.PURPLE.bottom, R.drawable.settings_account, "Настройки NN", "Плавность и локальные макеты"));\n'
        "        items.add(SettingCell.Factory.of(1, IconBackgroundColors.BLUE.top,",
    )
    replace_once(
        settings_activity,
        "            case 1:\n                presentSettingFragment(new UserInfoActivity());",
        "            case 28:\n                presentSettingFragment(new NNSettingsActivity());\n                break;\n            case 1:\n                presentSettingFragment(new UserInfoActivity());",
    )

    # Add a clearly-labelled local preview action on other users' profile pages.
    profile_button = """        if (userId != 0 && !isBot && userId != getUserConfig().getClientUserId()) {
            TextView nnPreviewButton = new TextView(context);
            nnPreviewButton.setText("Примерить профиль · ДЕМО");
            nnPreviewButton.setTextColor(Color.WHITE);
            nnPreviewButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            nnPreviewButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            nnPreviewButton.setGravity(Gravity.CENTER);
            GradientDrawable nnPreviewBackground = new GradientDrawable();
            nnPreviewBackground.setColor(0xFF356FD8);
            nnPreviewBackground.setCornerRadius(dp(14));
            nnPreviewButton.setBackground(nnPreviewBackground);
            nnPreviewButton.setElevation(dp(6));
            nnPreviewButton.setOnClickListener(v -> presentFragment(new NNProfilePreviewActivity(userId)));
            frameLayout.addView(nnPreviewButton, LayoutHelper.createFrame(
                    176, 46, Gravity.BOTTOM | Gravity.LEFT, 16, 0, 0,
                    AndroidUtilities.navigationBarHeight + dp(20)));
        }
"""
    profile_number = """        if (userId != 0) {
            TextView nnVirtualNumberView = new TextView(context);
            nnVirtualNumberView.setTextColor(Color.WHITE);
            nnVirtualNumberView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            nnVirtualNumberView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            nnVirtualNumberView.setGravity(Gravity.CENTER);
            nnVirtualNumberView.setPadding(dp(12), 0, dp(12), 0);
            GradientDrawable nnNumberBackground = new GradientDrawable();
            nnNumberBackground.setColor(0xFF202C43);
            nnNumberBackground.setCornerRadius(dp(18));
            nnVirtualNumberView.setBackground(nnNumberBackground);
            nnVirtualNumberView.setVisibility(View.GONE);
            frameLayout.addView(nnVirtualNumberView, LayoutHelper.createFrame(
                    LayoutHelper.WRAP_CONTENT, 34, Gravity.BOTTOM | Gravity.LEFT, 16, 0, 0,
                    AndroidUtilities.navigationBarHeight + dp(74)));
            NNCloudDirectory.getPublicProfile(context, userId).addOnSuccessListener(snapshot -> {
                if (snapshot != null && snapshot.exists() && nnVirtualNumberView.getParent() != null) {
                    String number = snapshot.getString("virtualNumber");
                    String label = snapshot.getString("label");
                    if (number != null && !number.isEmpty()) {
                        nnVirtualNumberView.setText((label == null ? "NN ID" : label) + " · " + number);
                        nnVirtualNumberView.setVisibility(View.VISIBLE);
                    }
                }
            });
        }
"""
    replace_once(
        profile_activity,
        "        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));\n",
        "        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));\n"
        + profile_number
        + profile_button,
    )

    # Make the profile-list transition setting affect real list animations.
    replace_once(
        profile_activity,
        "        defaultItemAnimator.setMoveDuration(320);\n"
        "        defaultItemAnimator.setRemoveDuration(320);\n"
        "        defaultItemAnimator.setAddDuration(320);",
        "        int nnAnimationDuration = NNVisualSettings.getProfileAnimationDuration(context);\n"
        "        defaultItemAnimator.setMoveDuration(nnAnimationDuration);\n"
        "        defaultItemAnimator.setRemoveDuration(nnAnimationDuration);\n"
        "        defaultItemAnimator.setAddDuration(nnAnimationDuration);",
    )

    print("NN patch applied successfully.")
    print(f"Android application ID base: com.bgf09.nn (debug suffix: .web)")
    print(f"AppName updated in {changed_app_names} localized resource file(s).")
    print("Profile preview is local-only; profile/account data is not changed.")


if __name__ == "__main__":
    main()
