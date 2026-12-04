# NN — Android client

NN is an unofficial Android client project built from the public Telegram Android source. The upstream source is fetched by the manual GitHub Actions build; this repository stores only NN's small patch layer.

## Important behavior

- NN uses its own Android application ID: `com.bgf09.nn.web` for the debug APK. The regular Telegram app keeps `org.telegram.messenger`, so both can be installed side by side.
- The launcher label is `NN` and the icon is NN-specific. NN is unofficial and is not endorsed by Telegram.
- The cosmetic number `888` is shown only inside NN. It does not change the Telegram account, phone number, username, or server data.
- The profile button opens a local preview using only public display name/username fields available in the profile. It does not become another person, copy their chats, or grant access to private data.
- Gift examples are local mockups only; they do not create or purchase Telegram gifts.
- Animation settings are stored locally on the device. The current patch applies the duration setting to profile-list item animations.

## Build

The build follows the upstream compilation guide and checks out the official source at build time:
https://github.com/TelegramMessenger/Telegram-Android

When `NN_API_ID` and `NN_API_HASH` are absent, the workflow builds NN in **offline demo mode** without requiring Telegram API registration or secrets. The launcher opens a separate local NN demo screen; it does not open the Telegram phone-login flow. Settings, a sample profile and gift mockups work locally. Telegram chats, contacts, messages, calls, cloud roles and real account login are not available in this mode. It is not a way to log in to Telegram without authorization. If valid personal Telegram API credentials are later supplied as GitHub Actions secrets with those names, the patch keeps the normal Telegram client entry point instead. Never copy credentials from another app or developer.

The standalone Afat APK is built as a universal package for four native CPU architectures: `armeabi-v7a`, `arm64-v8a`, `x86`, and `x86_64`. The app and native library modules use minimum API 23 (Android 6.0). Android 10 (API 29), including HONOR 30S, is inside this supported OS range. Android 5.x and older, and very old ARMv5/ARMv6 processors, are not supported by the current upstream source/dependency stack. The workflow inspects the finished APK and fails if the package ID, minimum SDK or any of the four ABI libraries is wrong. It also launches the APK for a 20-second startup smoke test on an Android 10 (API 29) emulator and uploads the emulator log. This is not a test of sending a real phone-login request and does not replace testing on a physical HONOR/Kirin device. Vendor-specific firmware, available memory, and Google Play Services availability can still affect individual features; no build can guarantee zero crashes on literally every phone.

Firebase is optional. If you add `NN_GOOGLE_SERVICES_JSON_B64` for Android package `com.bgf09.nn.web`, the workflow includes that Firebase configuration. Without it, the build skips Firebase configuration; cloud roles, shared visual IDs, and Owner Console are unavailable. Local appearance settings and demo profile previews are intended to remain available.

Open **Actions → Build NN Android → Run workflow**. The resulting debug APK, if compilation succeeds, is uploaded as the `NN-debug-apk` artifact. It is a test build, not a Play Store release.

## Windows PC build

The repository also has a separate **Build NN Desktop for Windows** workflow. It fetches the public Telegram Desktop source, applies a small NN branding layer (the output is `NN.exe`, and the local application identity is separated from Telegram Desktop), and builds a Windows x64 test package. The `NN_API_ID` and `NN_API_HASH` repository secrets are required and are shared with the Android build. After a successful run, download the `NN-PC-Windows-x64` artifact from GitHub Actions; keep the entire artifact folder together because the executable may need its runtime files. This is an unofficial test build and has not been tested on every Windows computer.

Telegram Desktop's current upstream Windows build instructions require its own dependency-preparation process and a Visual Studio C++ toolchain; this is a separate native desktop build, not an Android APK wrapped for PC. See the [official Windows build instructions](https://github.com/telegramdesktop/tdesktop/blob/dev/docs/building-win.md) and [API credentials guide](https://github.com/telegramdesktop/tdesktop/blob/dev/docs/api_credentials.md).

The upstream project currently documents Android Studio 2025.1.4, Android SDK 36, NDK 27.2.12479018 and CMake 3.22.1. Its source is licensed under GNU GPL v2 or later; keep the corresponding upstream license and notices when redistributing a modified build. See the upstream README for the full requirements and its instructions for unofficial clients.

## NN Owner Console and shared visual IDs

The cloud layer is optional until Firebase is configured and deployed. It uses Firebase Authentication (anonymous sign-in), Cloud Firestore and callable Cloud Functions.

1. In Firebase Console, enable **Authentication → Sign-in method → Anonymous**, and create a Cloud Firestore database.
2. Add the Android app with package name `com.bgf09.nn.web`, download its `google-services.json`, and store its Base64 value as the `NN_GOOGLE_SERVICES_JSON_B64` GitHub Actions secret.
3. Build and install NN with the Firebase secret configured. Open **Settings → Настройки NN → Открыть NN Owner Console** and copy your Firebase UID. The console button appears only in builds that include the Firebase configuration. The same screen shows your own numeric Telegram user ID for the owner setup script. These IDs are identifiers, not passwords.
4. On a computer, install Node.js 22. In this repository run `npm install` and `npm --prefix functions install`. Then run `npx firebase login` and `npx firebase use --add` to select your Firebase project.
5. Deploy the rules and role functions with `npm run deploy:nn`.
6. In Firebase Console → Project settings → Service accounts, create a private key for the Firebase Admin SDK. Keep that JSON file outside this repository. Do not upload it to GitHub or send it in chat.
7. Set the local environment variable `GOOGLE_APPLICATION_CREDENTIALS` to the service-account JSON file path. Then run:
   ```bash
   node scripts/bootstrap-owner.mjs <firebase-uid> <your-telegram-user-id>
   ```
   Use the Firebase UID copied from NN Owner Console and your own numeric Telegram user ID. The script assigns the Owner role and publishes the local-only profile label `+888 666999` for that Telegram profile.
8. Close and reopen NN. The console should show `OWNER`. Other NN users who use the same Firebase project can see the visual number on your profile once their Firebase setup is active.

The Owner Console grants roles by Firebase UID. The server prevents clients from self-promoting, protects the Owner role, and writes an audit entry for role/profile changes. Only Owner/Admin callable requests may publish visual IDs; ordinary clients can read public NN profile labels but cannot write them.

**Billing note:** Firebase Cloud Functions deployment may require the Firebase Blaze (pay-as-you-go) plan and a billing account. Check the current Firebase pricing and have a parent/guardian review any billing setup before enabling it. The Android app's Firebase Authentication/Firestore reads are separate from deploying Cloud Functions. See the [Firebase Functions setup guide](https://firebase.google.com/docs/functions/get-started) and [runtime settings](https://firebase.google.com/docs/functions/manage-functions).

The `+888 666999` value is a community-only visual label, not a real phone number or a change to Telegram account data. NN role badges and mockups do not grant access to another person's account, chats, contacts or private information.
