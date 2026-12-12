🌐 [Tiếng Việt](how_to_install.vi.md) | **English (US)** | [简体中文](how_to_install.zhcn.md)

# 🛠️ How to Install & Build

## Portable builds and app updates

Both `debug` and `release` use the same signing configuration and application ID
(`com.witherboymcw.superbattery`). Android can update an already installed app
without losing its data when the new APK has the same signing certificate and
an acceptable version code (normally equal to or greater than the installed version).

**Initial setup on each build computer:**

1. Install Android Studio, the Android SDK (API 36), and a compatible JDK
   (the Gradle wrapper is configured to use Java 21).
2. Make a private backup of the **existing** keystore used to sign the app you
   want to update. Do not generate a replacement key on another computer.
3. Copy that keystore into `app/` and copy `signing.properties.example` to
   `signing.properties` in the project root. Fill in the existing key's filename,
   store password, alias and, if different, key password. Paths are relative to
   `app/` unless absolute; use forward slashes on all operating systems.
   Alternatively, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
   optionally `KEY_PASSWORD` as environment variables or Gradle properties.
4. Open the project in Android Studio so it can configure the SDK for this computer.
   For CLI builds, set `ANDROID_HOME` to the local SDK and remove or correct
   any stale `local.properties` copied from another computer.

The keystore and `signing.properties` are deliberately excluded from Git.
Copy them privately once to a fresh clone; subsequent Git pulls preserve them.
A full folder copy includes those files, so the same signing identity travels
with the project. Back them up securely, and never commit them or their passwords.
The build fails if signing credentials are missing rather than silently choosing
a different key or producing an unsigned release.

**Selecting the signing identity:** older debug builds used Android Studio's
machine-specific debug key, while older release builds used `app/superbattery.jks`.
Those are different identities. To update an existing debug installation, use the
original debug keystore (alias `androiddebugkey`, standard debug credentials);
to update an existing release installation, use the original release keystore
and its credentials. Select one identity for all builds going forward. APKs
signed with the debug key are for personal testing, not public distribution.
An installation signed with a different certificate cannot be updated by this
configuration without an appropriate signing-key migration.

**Build commands:**

```sh
# macOS / Linux (if needed, restore execute permission: chmod +x gradlew)
./gradlew :app:assembleDebug :app:assembleRelease :app:signingReport
```

```bat
:: Windows
gradlew.bat :app:assembleDebug :app:assembleRelease :app:signingReport
```

Confirm that both variants report the same SHA-256 signing certificate before
installing. Keep the application ID unchanged and avoid lowering the version code.

To verify future builds against a known-good APK, run
`apksigner verify --print-certs path/to/known-good.apk` using Android SDK Build
Tools and copy its certificate SHA-256 digest to `KEY_CERT_SHA256` in
`signing.properties`. Builds then fail if the configured key has a different
certificate. Copy that property with your other signing settings to each machine.

To update the installed app, use Android Studio's Run action for debug or run
`adb install -r path/to/app-debug.apk` or
`adb install -r path/to/app-release.apk` for either built APK.
