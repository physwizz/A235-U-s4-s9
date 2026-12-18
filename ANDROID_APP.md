# Project Zest Android App (v218)

This is an Android Studio project wrapping the v218 web experience in a native Android WebView. The site files are bundled in `android/app/src/main/assets/public`, so the UI shell can load offline. API-backed features still require internet access.

## Build a debug APK

1. Install Android Studio (current stable), Android SDK Platform 35, and JDK 17.
2. Open this folder (`Project-Zest-v218-Android`) in Android Studio.
3. Allow Gradle sync and dependency downloads.
4. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. The debug APK will be at `android/app/build/outputs/apk/debug/app-debug.apk`.

Or, with Gradle installed and Android SDK configured, run from this folder:

```bash
gradle :app:assembleDebug
```

## Required API CORS deployment

The bundled UI is served from `https://appassets.androidplatform.net`. The Worker already supports the `EXTRA_ORIGINS` environment variable. Add `https://appassets.androidplatform.net` to `EXTRA_ORIGINS` in the Cloudflare Worker environment (preserving any existing origins), then deploy the Worker before expecting API-backed chat, suggestions, or other Worker calls to work in the Android app. Until that setting is deployed, local UI pages still open but cross-origin API requests may be rejected.

## Security and behavior

- JavaScript and DOM storage are enabled because the existing Zest web app requires them.
- Cleartext HTTP and mixed content are blocked.
- Local site files are served through AndroidX WebViewAssetLoader on an HTTPS-like origin, not `file://`.
- External HTTP(S), email, and telephone links open through Android apps/browser.
- File chooser support is included for web file inputs.
- No Android signing key is included. A release APK must be signed with a key you control.

## Current limitations

- This deliverable is an Android Studio source project, **not a compiled APK**. The build environment used to prepare it has no Android SDK/Gradle installation and cannot reach Maven Central to download Android dependencies.
- Push notifications, background sync, native share integration, and full PWA service-worker parity have not been validated in Android WebView.
- The APK has not been installed or tested on a physical phone.
