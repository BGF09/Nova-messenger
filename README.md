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

Create a Firebase Android app with package name `com.bgf09.nn.web`, download its `google-services.json`, and encode it locally with `base64 google-services.json | tr -d '\n'`. Save the output as the `NN_GOOGLE_SERVICES_JSON_B64` secret. Add all three secrets in **Settings → Secrets and variables → Actions**. Do not commit the config or paste it into chat. The workflow checks that the Firebase file matches NN's separate package name and stops if a required secret is missing.

Then open **Actions → Build NN Android → Run workflow**. The resulting debug APK is uploaded as the `NN-debug-apk` artifact. It is a test build, not a Play Store release.

The upstream project currently documents Android Studio 2025.1.4, Android SDK 36, NDK 27.2.12479018 and CMake 3.22.1. Its source is licensed under GNU GPL v2 or later; keep the corresponding upstream license and notices when redistributing a modified build. See the upstream README for the full requirements and its instructions for unofficial clients.

## NN Owner Console and shared visual IDs

The cloud layer is optional until Firebase is configured and deployed. It uses Firebase Authentication (anonymous sign-in), Cloud Firestore and callable Cloud Functions.

1. In Firebase Console, enable **Authentication → Sign-in method → Anonymous**, and create a Cloud Firestore database.
2. Add the Android app with package name `com.bgf09.nn.web`, download its `google-services.json`, and store its Base64 value as the `NN_GOOGLE_SERVICES_JSON_B64` GitHub Actions secret.
3. Build and install NN. Open **Settings → Настройки NN → Открыть NN Owner Console** and copy your Firebase UID. The same screen shows your own numeric Telegram user ID for the owner setup script. These IDs are identifiers, not passwords.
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
