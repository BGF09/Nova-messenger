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

Before running the workflow, create your own Telegram API application and add these repository Actions secrets:

- `NN_API_ID` — your app's numeric API ID.
- `NN_API_HASH` — your app's API hash.
- `NN_GOOGLE_SERVICES_JSON_B64` — base64-encoded Firebase `google-services.json` for Android package `com.bgf09.nn.web`.

Create a Firebase Android app with package name `com.bgf09.nn.web`, download its `google-services.json`, and encode it locally with `base64 google-services.json | tr -d '\\n'`. Save the output as the `NN_GOOGLE_SERVICES_JSON_B64` secret. Add all three secrets in **Settings → Secrets and variables → Actions**. Do not commit the config or paste it into chat. The workflow checks that the Firebase file matches NN's separate package name and stops if a required secret is missing.

Then open **Actions → Build NN Android → Run workflow**. The resulting debug APK is uploaded as the `NN-debug-apk` artifact. It is a test build, not a Play Store release.

The upstream project currently documents Android Studio 2025.1.4, Android SDK 36, NDK 27.2.12479018 and CMake 3.22.1. Its source is licensed under GNU GPL v2 or later; keep the corresponding upstream license and notices when redistributing a modified build. See the upstream README for the full requirements and its instructions for unofficial clients.
