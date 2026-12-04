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
    main_manifest = root / "TMessagesProj/src/main/AndroidManifest.xml"
    app_gradle = root / "TMessagesProj_AppStandalone/build.gradle"
    module_gradle = root / "TMessagesProj/build.gradle"

    for required in (gradle_properties, build_vars, settings_activity, profile_activity, standalone_manifest, main_manifest, app_gradle, module_gradle):
        if not required.is_file():
            raise RuntimeError(f"Expected upstream source file is missing: {required}")

    api_id = os.environ.get("NN_API_ID", "").strip()
    api_hash = os.environ.get("NN_API_HASH", "").strip()
    firebase_configured = bool(os.environ.get("NN_GOOGLE_SERVICES_JSON_B64", "").strip())
    # Without credentials build an explicitly local demo instead of launching
    # Telegram's phone-login flow with invalid APP_ID/APP_HASH values.
    offline_demo = not api_id and not api_hash
    if not offline_demo:
        if not api_id.isdigit() or int(api_id) <= 0:
            raise RuntimeError("NN_API_ID must be a positive numeric Telegram API ID.")
        if not re.fullmatch(r"[0-9a-fA-F]{32}", api_hash):
            raise RuntimeError("NN_API_HASH must be a 32-character hexadecimal API hash.")
        print("Telegram API credentials validated; Telegram login is enabled.")
    else:
        api_id = "0"
        api_hash = ""
        print("Building NN in local offline demo mode; Telegram login and chats are disabled.")

    # Separate Android package: installing NN will not replace org.telegram.messenger.
    replace_regex_once(
        gradle_properties,
        r"^APP_PACKAGE=.*$",
        "APP_PACKAGE=com.bgf09.nn",
    )

    # Match the upstream Android 6.0 baseline in both app and native library modules.
    # The current Telegram dependency/native stack does not declare support below API 23.
    replace_regex_once(app_gradle, r"^\s*minSdk\s+\d+\s*$", "        minSdk 23")
    replace_regex_once(module_gradle, r"^\s*minSdk\s+\d+\s*$", "        minSdk 23")

    if offline_demo:
        # The enabled launcher alias opens an offline-only screen, not LoginActivity.
        replace_once(
            main_manifest,
            'android:name="org.telegram.messenger.DefaultIcon"\n            android:targetActivity="org.telegram.ui.LaunchActivity"',
            'android:name="org.telegram.messenger.DefaultIcon"\n            android:targetActivity="org.telegram.ui.NNOfflineDemoActivity"',
        )
        replace_once(
            standalone_manifest,
            '        <activity-alias\n            android:enabled="false"\n            android:name="org.telegram.messenger.VintageIcon"',
            '        <activity\n'
            '            android:name="org.telegram.ui.NNOfflineDemoActivity"\n'
            '            android:theme="@android:style/Theme.Material.Light.NoActionBar"\n'
            '            android:exported="false" />\n\n'
            '        <activity-alias\n'
            '            android:enabled="false"\n'
            '            android:name="org.telegram.messenger.VintageIcon"',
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
    replace_once(
        build_vars,
        "public static boolean SUPPORTS_FPNV = true;",
        "public static boolean SUPPORTS_FPNV = false;\\n"
        + "    public static boolean NN_CLOUD_ENABLED = " + ("true" if firebase_configured else "false") + ";",
    )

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
    replace_once(
        profile_activity,
        "        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));\n",
        "        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP | Gravity.LEFT));\n"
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
    print(f"NN cloud features enabled: {firebase_configured}")


if __name__ == "__main__":
    main()
