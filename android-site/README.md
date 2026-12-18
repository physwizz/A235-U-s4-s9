# Project Zest (Android, website) — native app

A fully native app (Kotlin + Jetpack Compose + OkHttp). **No WebView.** Every screen of the website is a native screen:
Home, Download (live `/roms` list, device filter, New/Beta badges, SHA256, changelog, report), Features, Screenshots,
ProjectZesT Settings, Supported phones, Install + FAQ, About, Add-ons, Privacy, Suggestions, Settings,
and the Live Chat (OkHttp WebSocket to the Worker: replies, reactions, edit/delete, report, search, who's online, photos).
Arabic (RTL) and English, dark / light / AMOLED themes, accent colors, background new-version notifications (WorkManager).

Not in this version of the chat: profile pages/posts, group editing, sticker packs, push notifications for chat messages. (Polls: the app already reads and votes on them.)

## Get the APK
- **GitHub:** push, then open Actions > "Build Site APK" > latest run > Artifacts > `zest-site-apk`. It also runs on manual start.
- **Locally:** open this folder in Android Studio and choose Build > Build APK(s), or run `gradle :app:assembleDebug` with an Android SDK installed.

The APK is signed with the Android debug key, fine for installing on your own phone (allow "install unknown apps").
To change the site/API/WebSocket addresses, edit `SITE_URL`, `API_URL`, `WS_URL` in `app/build.gradle.kts`.

## Also in the app
- **Download inside the app** (Android DownloadManager): progress, cancel, and the finished file is checked against the build's SHA256 (a damaged file is deleted). Android 10+ saves to the Downloads folder; older versions use the app's own folder. If the DownloadManager cannot start, the link opens in the browser.
- **Share** button on every build (name, link, SHA256).
- **Phone detection**: on the first run the phone's own model (e.g. SM-A235F) picks the Download filter; a phone that is in no build's list gets a note and a button to show every build.
- **Offline**: the build list, and the banner / maintenance flag on Home, are kept from the last successful load; the Download screen says when the list is from the saved copy.
- **Links and shortcuts**: links to the site's pages (`/download`, `/features`, `/chat` ...) open the matching screen (the host comes from `SITE_URL`; to open them without a chooser the site needs `/.well-known/assetlinks.json` with the app's signing-key fingerprint). Long-press the launcher icon for Latest build / Live Chat / Send a suggestion. Tapping the new-version notification opens Download.
- **Widget**: "Latest build" for the phone's device (saved list, refreshed in the background).
- **Tests and CI**: `gradle :app:testDebugUnitTest` runs `app/src/test`; the workflow also runs on pull requests and runs Android lint (advisory).

## Chat additions (client-only)
- **Swipe to reply**: drag a message to the right.
- **Save photo**: long-press a photo or open it, then Save (Pictures/ProjectZest; Android 9 and older ask for storage permission).
- **Drafts**: the unsent text is kept across leaving the chat or closing the app.
- **Offline cache**: the last 60 messages are stored and shown instantly while the socket connects (photos reload once online).
- **Search filters**: sender, type (photos / links) and date; with no search text the filters run on the messages already loaded.

## Chat additions (need the Worker in `zestest/`, deploy it first: `npm run deploy:api`)
- **Voice messages**: tap the microphone (shown when the box is empty), tap send to post, X to cancel. AAC/MP4, mono 16 kHz, 25 s maximum so it fits the Worker's 80 KB message limit. The audio is downloaded when you first press play.
- **GIF**: pick a GIF from the photo picker. It is sent as it is (no re-encoding), so it must be under about 58 KB; it animates on Android 9+ (a still picture before that).
- **Seen**: your own messages show `👁 n`, how many members have read up to them. Members who hide their last seen leave no marker.
- **Link preview**: the Worker fetches the first https link (title, description, site name) and sends the card with the message; the app never opens the page. No picture in the card on purpose (it would need a proxy).
- **Threads**: a message that has replies shows `💬 n replies`; tap it to read the replies and answer inside. Only replies already loaded in the chat are listed.
- **Share**: long-press a message, Share, to send its text to any other app.
