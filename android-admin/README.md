# Zest Admin (Android)

A fully native admin app (Kotlin + Jetpack Compose + OkHttp). **No WebView.** It talks to the Zest Worker API
(`API_URL`) with the same admin password / team code and 2FA as the web panel, and has every tab of `admin.html`:

- **Content:** Home, Releases, Publish & push, Suggestions, Community projects
- **Management:** Site settings, Team, Appearance, Backup & logs, Smart operations, **GitPush**
- **Security & system:** Security center, System intelligence, Alerts, Permissions
- **Reports & quality:** Analytics, Performance, Integrations, Accessibility, Release readiness

Looks like the ProjectZesT app: Aurora Glass cards, glass header with a menu that drops from the top, light / dark / AMOLED / auto themes, the same 7 accent colours, Material You dynamic colour (Android 12+) and a scroll-to-top button. Everything is in Appearance.

**Remember password:** tick it at sign-in and the password is stored encrypted with an Android Keystore key; next time it is released only after fingerprint / face / the phone's PIN, pattern or password. Needs a screen lock on the phone; 2FA codes are never saved. "Forget the saved password" is on the sign-in screen.

Arabic (RTL) and English (or follow the phone). Screenshots and the recent-apps preview are blocked (FLAG_SECURE). Idle sign-out after 15 minutes.

Differences from the web panel:
- **Performance, Accessibility, Release readiness** measure this app and the phone (response times, memory, network, system accessibility settings) instead of the browser.
- **GitPush** works like the web tab (unpack a zip, make a branch an exact copy of it in one commit, via api.github.com) with one difference:
  the zip is read into memory, so it is limited to 120 MB. The GitHub token is never saved. Keep the app open while it runs.

## Get the APK
- **GitHub:** push, then open Actions > "Build Admin APK" > latest run > Artifacts > `zest-admin-apk`. The workflow also runs on manual start
  and runs the GitPush unit tests (`app/src/test`) first (a failing test does not block the APK).
- **Locally:** open this folder in Android Studio and choose Build > Build APK(s), or run `gradle :app:assembleDebug` with an Android SDK installed.

The APK is signed with the fixed key from the GitHub secrets when they exist (so it updates over the previous install),
otherwise with the Android debug key. It uses the same application id as the old WebView admin app and installs over it.
To change the site / Worker addresses, edit `SITE_URL` / `API_URL` in `app/build.gradle.kts`.
