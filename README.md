# MuseDuo for Android

[English](README.md) | [简体中文](README.zh-CN.md)

<p align="center"><img src="https://github.com/ni9259258/muse-duo-android/releases/latest/download/logo.png" alt="MuseDuo logo" width="180"></p>

A multi-account Muse shell for Android phones: sign in to multiple Muse
accounts at once, each fully isolated, and switch between them with one tap
on the bottom avatar bar. Single screen, built for fast switching — no
split-screen.

> **Unofficial**: MuseDuo is a third-party open-source shell and is not
> affiliated with Meta or Muse. It loads the muse.ai web app into
> isolated WebViews; your accounts, subscriptions, and conversations live on
> Muse's official servers. Use it in accordance with Muse's terms of
> service. The logo is this project's own artwork; no official Muse logo or
> trademark assets are used.

## Features

- **Account isolation**: each account gets its own AndroidX WebKit WebView
  profile (separate cookies and web storage), so accounts never bleed into
  each other. If a phone's WebView does not support multi-profile, the app
  shows a clear warning instead of pretending isolation exists.
- **One-tap switching**: full-screen single account; tap an avatar in the
  bottom bar to switch instantly without refresh or re-login. Recently used
  accounts stay alive in the background; older ones restore their signed-in
  state when you return.
- **Add your own accounts**: nothing is preconfigured. First launch is an
  empty guide; you add and name accounts yourself. Long-press an avatar to
  rename, change its color, reorder, or delete it (deleting clears that
  account's sign-in data on the phone).
- **Voice, uploads, downloads**: microphone permission is requested only
  when a page asks for it; file uploads (gallery/camera) and downloads to
  the system Downloads folder work through the WebView.
- **External links** open in your system browser; muse.ai and official
  sign-in pages stay inside the account's isolated space.
- **No telemetry, no password handling**: sign-in happens only on muse.ai /
  official provider pages inside the app. The app never sees or stores
  passwords and makes no network requests of its own.

## Install (sideload APK)

1. Download `MuseDuo-Android-1.0.0.apk` and `SHA256SUMS.txt` from the
   release page, and verify the checksum (e.g. `sha256sum -c SHA256SUMS.txt`
   or compare manually).
2. Open the APK on your phone. Android will warn about installing from an
   unknown source — allow it for your browser/file manager only if the
   checksum matches a file you downloaded from this project.
3. Google Play Protect may also warn because the APK is not distributed via
   Google Play. This first build is signed with a debug key (see
   [SECURITY.md](SECURITY.md)); only install builds whose checksum you
   verified.
4. First launch: tap **Add account**, name it, and sign in on the official
   Muse page. Add a second account with the **＋** button in the bottom bar.

Requires Android 8.0 (API 26) or newer. Per-account isolation additionally
requires a reasonably recent Android System WebView with multi-profile
support; the app warns in-app when it is missing.

## Upgrade / uninstall / data

- **Upgrade**: install the newer APK over the old one; accounts and sign-in
  state are kept (same package name and signing key required — if a future
  release switches to a proper release key, Android will require an
  uninstall first, which clears sign-in data; that will be called out in
  the release notes).
- **Uninstall**: removes the app and all account sign-in data on the phone.
  Your Muse accounts themselves are unaffected.
- **Data location**: account names/colors and WebView profiles live in the
  app's private storage. Nothing is backed up to the cloud by this app
  (`allowBackup=false`).

## Known limits

- **Push notifications** are not guaranteed like the official app — this is
  a WebView shell, not a native client.
- **Isolation depends on the device WebView** (see above).
- **Google sign-in** inside WebViews can be restricted by Google's policies
  for some accounts; the app uses an honest WebView user agent and does not
  spoof Chrome to bypass checks. If Google sign-in is blocked on your
  device, sign in with email/other providers offered by Muse.
- `blob:`/`data:` downloads from web pages cannot go through Android's
  DownloadManager and will report a failure.
- This is not a computer-control tool: it cannot operate your PC or phone
  beyond displaying muse.ai. Pairing/control features belong to the
  official Muse apps and are unaffected by using MuseDuo alongside them.

## Build from source

Binary assets (icons/logo/Gradle wrapper jar) are stored as base64 text
(`*.b64`); decode them first (`scripts\decode-assets.ps1` on Windows):

```bash
sh scripts/decode-assets.sh
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

JDK 17 and Android SDK 34 required. Release signing: set `KEYSTORE_FILE`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` environment variables and
run `./gradlew assembleRelease`; without them the release build is unsigned
and the debug build (debug-signed) is the sideloadable artifact. Never
commit a keystore or its passwords.

## License

MIT — see [LICENSE](LICENSE). Security/privacy notes: [SECURITY.md](SECURITY.md).
