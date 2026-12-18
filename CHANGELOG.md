## Android site app: shared states, pull-to-refresh, load more, bigger touch targets (NOT built or run here)

- New `UiKit.kt`: `ZDim` (sizes), `ZEmpty`, `ZErrorRetry`, `SkeletonCards`, `LoadMore`, `a11yButton`. `Previews.kt` shows them in light, dark, Arabic RTL and a 1.6x font.
- `Page` now takes `refreshing` / `onRefresh` (pull-to-refresh) and keeps its content centred and at most 720dp wide on tablets and foldables.
- Builds list: retry on failure, pull-to-refresh, skeleton while loading, first 10 then "Load more". Community list: the same states.
- Touch targets raised to 48dp: chat colour swatches, accent colour dots, the menu buttons and the chat nudge close button.
- Expand/collapse arrows and the back-to-top button now have spoken labels (new strings `expand`, `collapse`, `back_to_top`, `load_more`, `cl_error`, English and Arabic).

## v289 — Admin panel: phone layout, empty states, skeletons, "load more", sample data

- New `admin-polish.css` (bundled into `admin-bundle.css`): shared tokens (`--adm-*`), a 480px phone layout, 44px touch targets on touch screens, wide tables scroll inside their own box, one red for danger actions (darker in the light theme).
- `window.admUI` in `admin-ux.js`: `empty()` (one sentence + hint + optional button), `skeleton()` (loading rows), `paginate()` (first 20, then "Load more"; the search box shows everything).
- Suggestions list uses a skeleton while loading, an empty state, and "Load more"; the empty trash message uses the same empty state.
- `?demo=1` on the admin URL (after signing in) adds a "Sample data" card on Home with 45 fake rows and an empty-state example. Client-side only: no API calls, nothing stored.

## Downloader: logic for chapter picking, speed-based quality, tags, channel groups, transcript search, local share (NOT wired yet)

`MoreIdeasLogic.kt` + `MoreIdeasLogicTest` (6 tests; all new test classes, 29 tests, pass on the JVM). Not called from the UI/engine yet.

- `ChapterPickLogic`: chosen chapters -> merged `--download-sections "*start-end"` args.
- `SpeedQualityLogic`: suggests 1080/720/480/360 from measured speed and duration (max download time 10 min by default).
- `TagsLogic`: up to 8 tags per item, AND-filter, counts. `ChannelGroupLogic`: count and size per channel, unknown last.
- `TranscriptLogic`: WebVTT/SRT -> cues (auto-caption repeats removed), word search returns timestamps.
- `LocalShareLogic`: random 24-hex token URL on a private IPv4 + high port; only the exact `/<token>` path is authorised (no path traversal). The HTTP server itself (NanoHTTPD or `ServerSocket`) and a QR encoder are not included; serve one file only and stop the server after the transfer or a timeout.

## Downloader: trash bin on delete + per-file playback speed (wired, NOT built or run here)

- Delete to trash: new setting "Delete to trash" (`trashBin`, off by default, added to `BackupLogic.ALLOW`). When on, "delete file" in the downloads list first tries `MediaSaver.trash()` (`IS_TRASHED=1`, Android 11+, files this app saved); the system empties its trash after 30 days and the file can be restored from the Gallery / Files trash. If trash is off, unsupported (Android 10 and older) or the update fails, it deletes as before. There is no restore screen inside the app. `Downloads.removeWithFile`, `MediaSaver`, `MainViewModel`, `SettingsScreen`, strings (ar/en).
- Per-file speed: cycling the speed in the player now saves it for that file only (`speeds` preferences file, 1x is not stored); each file starts at its saved speed, or 1x if none (before, the last speed carried over to the next file). `Playback.kt`.
- Not compiled or run: the Android parts need `gradle :app:assembleDebug` and `:app:testDebugUnitTest` (the `BackupLogicTest` guards check the new key). Try: delete with the setting on and off, and a long file at 1.5x followed by a song.
- Already in the app, so nothing added: wait-for-network without using retries (`blocked()` + `tries`), resume position, sleep timer.

## Downloader: logic layer for 14 new ideas (NOT wired into the UI/engine yet)

New pure-Kotlin objects, no Android imports, 27 JUnit tests (`IdeasLogicTest`) compiled and passing on the JVM with Kotlin 2.0.21. **None of them is called from `MainViewModel`, `Engine`, `Downloads` or the screens yet**, so the app behaves exactly as before; each needs a setting/button, a string (ar/en) and a call site.

- `AutoRules.kt` - `AutoRulesLogic`: per-channel / per-site rules (audio or video, quality, folder); channel beats site, fields merge; tab-separated storage; folder names sanitized.
- `FeedLogic.kt` - `FeedLogic`: RSS/Atom podcast parsing (DOCTYPE/ENTITY rejected, http(s) only, size cap), new-episode detection (first run takes only the latest). `ReadLaterLogic`: "download later" list with conditions (any / Wi-Fi / Wi-Fi + charging).
- `MediaIdeasLogic.kt` - `TagLogic` (artist/title split, MusicBrainz URL, square cover filter), `ReplayGainLogic` (ebur128 measure + REPLAYGAIN tag instead of loudnorm re-encode), `DupSongLogic` (same song by title + duration), `CompressLogic` (HEVC args, saving estimate, accept only if >=5% smaller), `ClipLogic` (GIF / 9:16 reel args), `SubTranslateLogic` (pick Arabic subs or auto-translate source).
- `StorageIdeasLogic.kt` - `CleanerLogic` (old / big / played), `UsageLogic` (monthly metered vs Wi-Fi), `VaultLogic` (hidden items shown only when unlocked), `SafLogic` (tree-URI check, SD-card detection).
- `BackupCrypto.kt` - optional password encryption for backups: AES-256-GCM, PBKDF2-HMAC-SHA256 (200k), header authenticated, hostile iteration counts rejected, wrong password and tampering both return null.
- Must be checked on a device before wiring: `libx265` may be missing from the bundled FFmpeg (`ffmpeg -encoders`); the `ar-en` auto-translate code form in yt-dlp (`--list-subs`); MusicBrainz needs a clear User-Agent and 1 request/s; SAF writes need `takePersistableUriPermission`.

## Downloader: private browser mode + safe history writes

- `PrivateWeb.kt` (new): private mode in the in-app browser uses a separate WebView profile (`androidx.webkit` 1.12.1, `WebViewFeature.MULTI_PROFILE`), so its cookies and storage are wiped on close and never mix with normal browsing. Devices without multi-profile support fall back to disabling cookies and site storage for the whole private session; nothing is cleared from the normal profile. Switching mode recreates the WebView, so the page reloads.
- `SafeFile.kt` (new): `history.json` and `subs.json` are written to a temp file, renamed into place, with a valid `.bak` kept; reads fall back through the copies to the first valid one. If all are corrupt the file is kept as `history.json.corrupt`.
- Changed: `Browser`, `MainActivity`, `Downloads`, `Subscriptions`, `Backup`, `DownloadService`, strings (ar/en).
- Tests: `PrivateModeLogicTest`, `SafeFileTest` (new), `BackupLogicTest` (updated). Merged from the "changed files" bundle; **not built here** (no network for Gradle). Run `gradle :app:testDebugUnitTest`, then try private mode on a real device.
- Docs: the downloader README feature list moved to `android-downloader/FEATURES.md`.

## Downloader: hardening pass (Android 15 service limit, backup, PIN, per-download config)

- Android 15 (`targetSdk 35`): `DownloadService` implements `onTimeout` (both overloads). When the system ends the `dataSync` foreground-service window, active downloads are paused (partial files kept), a "Downloads paused" notification explains it, and the service stops instead of crashing the app. Resume from the app.
- The wake lock is no longer a fixed 3 h: it is non-reference-counted with a 15 min timeout, renewed every 10 min while the service runs, so a long download cannot lose it.
- Backup (`BackupLogic`): `proxy` (may contain `user:pass@`) is no longer written to manual or automatic backups (the automatic one lands in `Documents/`, readable by other apps) and is ignored when restoring. `pinV2` is skipped too.
- Restore no longer trusts the file: items and subscriptions whose `url` is not `http(s)` are dropped (a `file:` item is run with `--enable-file-urls`), `savedUri` must be `content://media/...`, and the device-local `cover` path is cleared.
- App lock: the PIN hash is now also signed with an HMAC-SHA256 key in Android Keystore (`PinVault`, `LockLogic.hashV2/verifyV2`), so a copy of the settings file cannot be brute-forced off the device. Existing PINs migrate on the next successful unlock; if Keystore is unavailable the old hash is used. Disabling the lock deletes the key.
- `EngineConfig` (new, immutable): every download takes `Engine.config.copy(...)` from the current settings and passes it to `Engine.download`, instead of writing ~25 shared globals before each run. A local file conversion (no size limit) can no longer overwrite the size limit of a download running at the same time. The old `Engine.xxx` properties still work (they read and write `Engine.config`) for analysis and preview.
- `Logic.kt` (1,731 lines) split by feature: `Links.kt`, `Naming.kt`, `FormatLogic.kt`, `NetworkLogic.kt`, `QueueLogic.kt`, `ListLogic.kt`. Declarations are unchanged (same package, same names); checked by comparing the non-blank lines before and after.
- Turning on the Nightly engine now asks for confirmation (it downloads and runs unreviewed yt-dlp builds).
- Build: R8 is available behind `ZEST_MINIFY=true` (workflow input `minify`, uploads `mapping.txt`); default is still off until it is tried on a device. The lint baseline path is always configured; the new `Generate baselines` workflow produces `lint-baseline.xml` and `package-lock.json` (both need a network and the Android SDK) as artifacts to commit.
- `LaunchSmokeTest` (androidTest) + a manual emulator job: the app starts, survives recreation, and the engine leaves `LOADING` (the "engine is ready" check runs on ARM devices only, because the APK has no x86 libraries).
- Tests: `BackupLogicTest` (proxy, non-http items, local paths, subscriptions), `LockLogicTest` (v2 binding, fail-closed). 235 pure-logic tests pass on the JVM with Kotlin 2.0.21 (the Android-bound files could not be compiled in this environment: no Android SDK or network here).

## Downloader: faster start of a download ("Preparing… (reading the link)")

- Cause: tapping Download from the quick preview left two yt-dlp processes in the way. The link analysis (`-J`) was already running, then the download opened a second yt-dlp process (Python + yt-dlp start from zero every time, a few seconds on a phone) and, depending on the mode, either waited for the whole analysis first or threw a nearly finished analysis away and read the link again.
- `Engine.probe` now runs in the engine's own scope (`ProbeRun`, shared per link), so cancelling the screen's job (which `startDownload()` does) no longer kills it, and every yt-dlp process of an analysis has an id so it can be stopped on purpose.
- `Engine.download` decides (`ProbeJoinLogic`): analysis younger than 2 s -> stop it and let one yt-dlp process read the link and download (on YouTube it uses the preferred solo client when the race has a stable winner, so it does not fall back to the slower default client); older -> wait for it (max 45 s) and download from its result with `--load-info-json`, with no second read of the link.
- Safety net: if the single process fails on YouTube with a retryable error, the download runs the full client race right away (no 5 s backoff first) and downloads from its result. A cancel during that is honoured within 300 ms. Non-YouTube links and non-retryable errors (private, removed, unsupported) behave as before.
- Not changed: the cached path (`--load-info-json`) still pays one yt-dlp start; the first start after opening the app still waits for the engine to unpack (`awaitReady`).
- Tests: `ProbeJoinLogicTest` (new). `Engine.kt`, `Logic.kt` and `Model.kt` were type-checked with Kotlin 2.0.21 against stubs of the Android and youtubedl-android APIs, and the new engine flow was run against a fake yt-dlp (9 scenarios: quick-preview start, late tap, single-process failure, cancel, solo client, non-YouTube, cache hit). The Android parts and the unit tests were **not** built here (no Android SDK / network): run `gradle :app:testDebugUnitTest` and time a real YouTube link on a device.

## Downloader: FLAC / Opus, preferred video codec, data-saver cap, start gap, duration limit

- Audio formats (`AudioFormatLogic`): Opus and FLAC next to MP3 / M4A. Opus is remuxed from YouTube's own Opus stream (no re-encode); FLAC is lossless from the source, so it is large and no better than the source. No embedded cover (MP3 only) and no size estimate for FLAC. Volume normalisation is skipped for Opus (ffmpeg rejects a filter together with stream copy). Subscriptions can use both formats too.
- Preferred video codec (`VideoCodecLogic`): H.264 (default) / VP9 / AV1 / Auto. The preferred codec is the first link of the selector chain, so a video without it still downloads with the normal chain. VP9 / AV1 / Auto merge to `mp4/mkv`. A format picked by hand in "Advanced formats" wins.
- Data-saver cap (`DataCapLogic`): 360 / 480 / 720 (default 480) instead of a fixed 480p on mobile data. Only applies while "Data saver" is on.
- Gap between downloads (`StartGapLogic`): none / 5 / 15 / 30 s between the *starts* of downloads, reserved under a lock so simultaneous starts line up one gap apart. Helps against HTTP 429 on big playlists. Running downloads are not affected; local-file conversions have no gap.
- Duration limit (`DurationCapLogic`): none / 30 / 60 / 120 min for any download. A known duration is rejected before touching the network; an unknown one is filtered by yt-dlp (`--match-filter "duration<=?N"`, so live streams pass). Fails with its own hint and is not retried.
- Tests: `V25FeaturesLogicTest` (new); `V16FeaturesLogicTest.subFormatGoesAround` no longer hard-codes the number of formats. Written without a Kotlin compiler or Android SDK here, so the tests and the Android parts (settings chips, service, queue) were **not** compiled or run. Run `gradle :app:testDebugUnitTest` first.

## Downloader: audio language, separate .srt, speed graph, video screenshot, channel import

- Preferred audio language (original / Arabic / English) for videos with several audio tracks; falls back when missing.
- Optional .srt file (full videos only) saved in Documents/<root>/Subtitles.
- Small speed graph on the downloading row.
- Video player: save the current frame to Pictures/<root>.
- Subscriptions: import channels from a YouTube Takeout CSV or an OPML file (up to 50). The first check only marks existing videos as seen.
- Tests: `V20FeaturesLogicTest` (run here). The Android parts were not built or run: no Android SDK here.

## Downloader: save thumbnail / description, multi-select, browser home page, per-subscription interval, weekly backup

- Single link screen: save the thumbnail (Pictures/<root>) or the description as .txt (Documents/<root>/Descriptions).
- Downloads: selection mode (share, favorite, remove from list, delete files).
- Browser: set the current page as home page, open it, reset it.
- Subscriptions: each one can have its own check interval (6h to weekly).
- Weekly auto backup (off by default), checked when the app starts, saved in Documents/<root>/Backups; keeps one file.
- Tests: `V19FeaturesLogicTest` (run here). The Android parts were not built or run: no Android SDK here.

## Downloader: file name before download, swipe brightness/volume, intro, error log, problem report, self check

- Optional file name field before downloading a single link.
- Video player: vertical swipe on the left half changes brightness, on the right half media volume.
- One-time intro dialog.
- Settings: Self check, Error log (download failures and crashes, links removed) and Report a problem (share sheet; nothing is sent on its own).
- Tests: `V18FeaturesLogicTest` (run here). The Android parts were not built or run: no Android SDK here.

## Downloader: rename, favorites, browser bookmarks and history, notify-only and keep-last subscriptions

- Rename a finished download (file and list entry; Android 10+, not for split-by-chapter items).
- Favorites: pinned to the top, ★ filter, kept by "clear finished" and history cleanup.
- Browser menu: add/remove bookmark, Bookmarks, History (200 entries, not included in backups).
- Subscriptions: "Notify only" (tapping the notification sends the newest link to the app) and "Keep last N" (off by default; deletes older files downloaded by that subscription from now on, favorites excluded).
- Tests: `V17FeaturesLogicTest` (run here). The Android parts were not built or run: no Android SDK here.

## Downloader: A-B repeat, find in page, subscription filter and format, clean file names, cache, nightly engine

- A-B repeat in the player: first tap sets A, second sets B, third clears. Cleared when the track changes.
- Find in page in the browser (menu → Find in page).
- Subscriptions: a keyword filter per subscription (title must contain all words) and a chip that cycles its format.
- Clean file names (off by default): drops "(Official Video)", "[Lyrics]" and similar from the file name.
- Settings: Clear cache (keeps partial files of paused / interrupted downloads) and a Nightly engine switch.
- Tests: `V16FeaturesLogicTest` (run here). The Android parts were not built or run: no Android SDK here.

## Downloader: split by chapters, lyrics, speed limits, quick access, advanced formats and live

- Split by chapters (`SplitLogic`): a long video or mix with chapters becomes one numbered file per chapter, saved in a folder named after the title (audio files get artist / album = title / track number). A video without chapters downloads as one normal file. Off with a clip.
- Lyrics (`LyricsLogic`): audio only; takes the uploader's captions (not auto captions), converts them to `.lrc` and saves them as `<song name>.lrc` in `Documents/<root folder>/Lyrics` (Android 10+ does not allow non-audio files in Music). In Zplayer, pick `Documents/<root folder>` as the lyrics folder. Off with a clip, sponsor skip or split.
- Speed limit (`SpeedLogic`): steps are now 500K / 1M / 3M / 5M / none, plus a separate mobile-data limit (300K / 500K / 1M). On a metered network the slower of the two applies.
- Quick access (`QuickAccess.kt`): home-screen widget, Quick Settings tile and a long-press app shortcut. All open the app, read the clipboard in the foreground and start with the last format. Not started while the app is PIN-locked.
- Advanced formats (`FormatPickLogic`): lists every format of a link (height, fps, codec, container, estimated size) and downloads the chosen one (video-only formats are merged with the best audio; MP4, falling back to MKV).
- Live streams (`LiveLogic`): a live link shows "record from the start" (`--live-from-start`, YouTube).
- Tests: `V15FeaturesLogicTest`. The logic and tests were compiled and run here with a Kotlin compiler (115 tests passing, including the older ones). The Android parts (UI, service, widget, tile, MediaStore) were not built or run: no Android SDK here.

## Launcher: One UI home edit mode

- With One UI Classic, a long press on empty home space opens an edit screen (new `OneUiEdit.kt`, `vm.editOpen`): the home page shrunk into a translucent card (tap = reorder favorites), home-page marker, and four actions: Wallpaper and style (system wallpaper picker), Reorder favorites, Reorder dock, Settings. Tap empty space or Back to leave. Other designs still open Settings on long press.
- Not included on purpose: the trash target, page strip with +, Widgets and Themes buttons, because the launcher has no drag-to-remove, no extra pages and no widget host. Not built or run (no Android SDK here).

## Launcher: One UI app drawer

- With the One UI Classic design the app drawer is now paged: apps in horizontal pages (rows fit the screen height) with page dots, a dark pill search bar at the bottom with a mic button (voice search), a ⋮ menu on top (sort A–Z / by use, Settings), device wallpaper under a light dim, swipe down to close. Typing switches to the usual results list (apps, calculator, contacts, settings, web search). Recent-search chips show above the bar while it is focused and empty.
- New `OneUiDrawer.kt` (`OneUiPages`, `oneUiRows`, `oneUiPageCount`, `startVoiceSearch`); `DrawerScreen.kt` only changes behaviour when the design layout is `LAYOUT_ONEUI`. Other themes keep the old drawer (search on top, letter index, recents).
- Tests: `OneUiDrawerTest`. Not built or run (no Android SDK here).

## Launcher: first new design, One UI Classic

- New design `oneui` (Settings → Appearance → Designs): device wallpaper with no dim, 4-column grid of rounded icons with white labels, no clock/search/Zest card, a home-page indicator above a background-less dock (up to 4 apps). New layout `LAYOUT_ONEUI` (`OneUiHome`, `OneUiDock` in `HomeLayouts.kt`), wired in `HomeScreen.kt`.
- `ZestDesign` / `d(...)` gained `wallpaper`, `dim` and `columns` (defaults keep the old behaviour); `applyDesign` now uses them instead of always turning the wallpaper off.
- App labels get a light shadow whenever the device wallpaper is on, so they stay readable on any picture.
- Tests: `DesignsTest` covers the new design. Not built or run (no Android SDK here).

## Launcher: removed the 42 designs, kept every capability

- `Designs.kt`: `DESIGNS` is now empty; the old designs are gone so new ones can be built from scratch. The `ZestDesign` class and the `d(...)` builder stay, so a new design can still pick any layout, scene, effect, glass style and icon shape.
- Kept untouched: all home layouts (`HomeLayouts.kt`, `SpecialHomes.kt`), scenes (`Scenes.kt`), blur/motion effects (`Effects.kt`), Liquid and frosted glass, presets, icon packs and every setting.
- `SettingsSheet.kt`: the Designs group is hidden while the list is empty. `LauncherViewModel.kt`: a saved design id that no longer exists is ignored, so existing users fall back to their theme and accent.
- Removed `docs/designs/` (the 42 HTML previews). `DesignsTest.kt` now tests the builder and the engine helpers instead of the old design list. Not built or run (no Android SDK here).

## Launcher: designs now look like their previews (glow background + frosted cards)

- `Theme.kt`, `MainActivity.kt`: a chosen design (except Light) used to be drawn on a flat background with solid Zest Sky cards, so Glass, Crystal, Depth and the others looked nothing like `docs/designs/preview-*.html` and the design's glass level was ignored. Now `Look.frosted` is on for those designs: the background gets the design's accent and glow colours, and every `glass()` surface is a frosted translucent card whose strength follows the glass level (light designs get white frosted cards with a thin dark edge). Scene backgrounds, Liquid and device wallpaper are unchanged, and Light keeps the Sky cards.
- Also fixes the missing `dp` import in `Effects.kt` that broke the build.
- Test: `DesignsTest.frostedIsOffUnlessADesignTurnsItOn`. Not built or run (no Android SDK here); only the Kotlin syntax was checked.

## Launcher: 42 designs, 17 home layouts, scenes and effects

- Launcher (`android-launcher`): Settings → Appearance → Designs now has 42 designs, each with a small colour preview. Home layouts: grid (default), text (Paper, Silk), orbit (Orbit, Wheel), Pro (adjustable columns, bottom search), Island (dock on top), iOS (widgets), Stack (stacked cards), Day (timeline). The text and orbit layouts keep the long-press menu, search, Zest card and folders; Orbit shows more than 8 apps in a grid under the circle.
- Also: Fold, Flip, Lock, Control, Live (special screens) and Jar, Stars, Fanous, Aqua (drawn / animated layouts).
- Scene backgrounds (`Scenes.kt`): sunset, dusk, mountains, aurora, dunes, stars, water on 12 designs; slow 60 s animation, stopped by battery saver or when motion is off.
- Blur/motion effects (`Effects.kt`): Depth (hold = blur), Pull (blur grows with the drag), Edge (frosted top/bottom edges), Steam (fog you wipe with a finger), Motion (blur by horizontal drag), Fluted (ribbed glass panel under the finger), Bokeh and Focus (lens follows the finger). Real blur needs Android 12+; older versions get a dim instead. Touch is observed without consuming it, so all home gestures still work.
- Liquid glass is back for the Liquid design only (not as a global setting).
- Nothing here is built or run yet.

## v288 — Assistant worker uses OpenRouter

- `worker.js`: `/api/assistant` now calls OpenRouter (secret `OPENROUTER_API_KEY`, optional `OPENROUTER_MODEL`).

## v287 — Build: version bump for `worker.js`, lint treats `worker.js` as an ES module

- Version bump (`python3 tools/build.py --bump`) after `worker.js` changed, so the `build.py --check` CI step passes.
- `eslint.config.mjs`: `worker.js` (the site's Cloudflare Worker, written with `export default`) is linted as a module instead of a script, which fixes the `Parsing error: 'import' and 'export' may appear only with 'sourceType: module'` in `npm run lint:strict`.

## v286 — Owner field in the release post (clickable), no password to delete a release

- Worker: a release can carry `owner` (optional text, max 200). The Telegram release post shows `👤 Owner:-` as a link: default `[ZesT](https://t.me/velytz)`, so the name opens @velytz. Accepted forms: `[Name](https://…)`, `Name | https://…`, `Name @username`, or plain text; an empty owner leaves the line out. `/roms` returns `owner` when set. Tests: `tests/release-post.test.mjs`.
- Admin app (`android-admin`): new **Owner** box in the release form (default ZesT), saved with the draft, copied/edited with the release. The post template text uses the linked owner too (`admin-more.js` as well).
- Deleting a release no longer asks for the admin password: the Worker no longer requires `X-Reauth` for `DELETE /admin/releases/:id`, and the admin app and web admin stop asking. The name-typing and confirm steps in the app stay. "Log out everywhere" still asks for the password.
- Deployment order: Worker (`npm run deploy:api`) first, then rebuild the admin app. No deployment performed.

## v285 — Fix: real server error shown when publishing a release (admin app + web admin)

- Admin app (`android-admin`, `Core.kt`) and web admin (`admin.js`): the Worker's validation messages carry details (for example `name required (max 80 characters)`), so they are now matched by prefix. Any other server error (for example `info too long`, `changelog too long`, `bad size`) shows the server's own text instead of the generic "Something went wrong, try again".
- Admin app: if an older Worker rejects the release with `unknown release field` (it does not know the Telegram post blocks yet), the app retries without Notes, Bugs, Downloads, Credit and Support links so the release still publishes. Deploy the Worker (`npm run deploy:api`) to use the post blocks.
- The Worker is unchanged. No deployment performed.

## v284 — Release post blocks, /warn with a rule number, Settings tab (Worker + admin app)

- Worker: a release can carry `notes`, `bugs`, `downloads`, `credit` and `support` (optional text). The Telegram release post (groups, channel, bot preview) is built by `buildPost()` in `zestest/parts/bot/telegram.js` from them. A block that was never set keeps the old text; an empty one is left out (Bugs falls back to "none"). Links are one per line: `Label | https://…` (`{link}` = the release download link, only https is used). The post ends with "Don't forget to support us:" and the links stacked in one quote (default: Updates, Discussion, Website). `/roms` returns these fields when a release has them. The web admin form is unchanged and keeps working.
- Worker (bot): `/warn 3` — a number from 1 to 100 right after `/warn` is the rule number from `/rules`. The warning shows `📜 Rule 3: <the rule's text>` so the member knows what they broke; the rest of the message is still an optional extra reason (`/warn 3 posted a link`). If `/rules` has numbered lines but not that number, nobody is warned and the admin is told. Plain `/warn reason` works as before. Tests: `tests/warn-rule.test.mjs`.
- Worker (bot): warnings now escalate. Warning 1 = mute for 1 hour, warning 2 = mute for 12 hours, warning 3 = ban (the limit and its action are still the ones set in the bot panel; the new `steps` setting holds the mute minutes for the warnings before the limit, default `[60, 720]`). The warning message shows the mute and what the next warning does; the panel shows the ladder. Tests: `tests/warn-ladder.test.mjs`.
- Admin app (`android-admin`): the release form has Notes, Bugs, Downloads, Credit and Support links boxes (filled with the defaults), and the "Appearance" tab is now called **Settings** (⚙️), first in the Management group. Tests: `tests/release-post.test.mjs`.
- Deployment order: Worker (`npm run deploy:api`) first, then rebuild the admin app. No deployment performed.

## v283 — Fix: ROM tags on the About page no longer break into tall pieces

- `about.css`: the tags under "About the ROM" (One UI Experience, UN1CA Build System, Snapdragon SoC) were squeezed on a narrow phone until the last one broke every two letters and became very tall. A tag is now `nowrap` and keeps its width; when a row is full the tags go to the next line.
- Also applied to the Android snapshot copy (`about.css`, `about.html`, `ASSET_SNAPSHOT.json` refreshed). The Worker is unchanged. No deployment performed.

## v282 — Site updates apply themselves (service worker)

- `sw-register.js`: when a new version is ready right after the page opens (within 8 s, tab visible) and the visitor has not touched the page yet (no tap, key, scroll or typing), it is applied automatically with one reload. If the visitor is already using the page, the "Update" toast is shown as before, so nobody is interrupted. `sw.js` is unchanged apart from its comment.
- Site only. The Worker and the Android snapshot are unchanged. No deployment performed.

## v280 — Community Projects (app menu + admin panel + Worker)

- New menu item **Community Projects** in the Android app (`Community.kt`, `nav_community` in EN/AR). It lists projects from `GET /projects`, with cover, tag, author, description, Open and Share buttons. The last list is kept for offline use. Deep link: `/community`.
- Admin panel: new tab **Community Projects** (`admin-projects.js`, owner only). Add, edit and delete projects (name, description, https link, cover image link, author, tag).
- Worker: public `GET /projects` (30 s cache like `/roms`) and admin `GET/POST /admin/projects`, `PUT/DELETE /admin/projects/:id`. Stored in KV as `proj:<id>`, links must be https, max 200 projects. Tests: `tests/projects.test.mjs`.
- Deployment order: Worker first, then the site. Rebuild the Android app to get the new menu item. No deployment performed.

## v278 — Fix: chat.js wrapper and lint

- Fix: the v175–v179 additions in `chat.js` (font size, connection toasts, reduce motion, shortcuts, ↑ to edit, reading mode) sat outside the main wrapper and could not see its variables. The closing `})();` is now at the end of the file.
- Lint: removed unused declarations in `tests/v176`–`v178`.
- Client only (`chat.js`). The Worker is unchanged. No deployment performed.

## v277 — Chat: alert words and reading mode

- New chat-menu item "Alert words": up to 10 words (for example a phone model). A new message from someone else that contains one gets the same ping as a mention (highlight, vibration, tab counter, browser notification when allowed). Respects muted people and do-not-disturb. Kept on the device.
- New "Reading mode": hides the message box and the typing line and makes the text a little bigger. Same menu item turns it off.
- Client only (`chat.js`, `chat.css`). The Worker is unchanged. No deployment performed.

## v276 — Chat: @admins (Worker + site)

- Worker: a message with `@admins` (or `@المشرفين`, `@الادمن`, `@الإدارة`, `@mods`) sends the normal mention ping to every online owner and moderator. One ping per person every 5 minutes (the message itself is always posted). Words that only start with the tag (`@adminsfoo`, an email address) do not ping.
- Site: `@admins` / `@المشرفين` appears in the @ suggestions.
- No new tables. Tests: `tests/v178.test.mjs`.
- Deployment order: Worker first, then the site. No deployment performed.

## v275 — Chat: «Did this solve it?» (Worker + site)

- On a message marked solved, the person who asked sees 👍 / 👎. 👍 shows "the asker confirmed it" to everyone; 👎 re-opens the question (the solved mark and the solver's weekly credit are removed).
- Worker: new `srate` message (only the asker, only for a solved question) and `srated` broadcast. The ratings come with the solved list when someone joins. Marking a message solved again starts without the old rating.
- New table `srates` (created automatically). Tests: `tests/v177.test.mjs`.
- Deployment order: Worker first, then the site. No deployment performed.

## v274 — Chat: topic tags

- New chat-menu item "Topics": start a message with #باج / #اقتراح / #سؤال / #دعم, insert a bug-report template (device, ROM version, problem, steps), or browse messages by tag (opens the search with that tag).
- Known tags are colored in messages (bug red, idea yellow, question blue, support green; Arabic or English spelling).
- Client only (`chat.js`, `chat.css`). The Worker is unchanged. No deployment performed.

## v273 — Chat: warnings and repeated-message guard (Worker + site)

- Worker: new `warn` message for the owner and moderators. The third warning within 30 days is an automatic 60-minute mute (person and IP, same as a manual mute); the counter resets after that. Every warning is written to the moderation log. The warned person gets a notice with their count. Nobody can warn themselves or someone of the same or higher rank.
- Worker: the same text sent a third time within a minute by the same person is dropped (`dupe`). Photos, texts under 4 characters, moderators and the owner are exempt.
- Site: "Warn" button in the message menu for the owner and moderators; notices for warnings and for the repeated-message guard.
- New table `warns` (created automatically). Tests: `tests/v176.test.mjs`.
- Deployment order: Worker first, then the site. No deployment performed.

## v272 — Chat: hashtags, shared links, gallery, shortcuts

- `#hashtags` in messages are tappable and open the search box with that tag.
- Search results highlight the matched text.
- Code blocks longer than 8 lines are collapsed with a Show all / Collapse button.
- New chat-menu items: Shared links (all links in the loaded messages, with an external-link prompt), Photo gallery, Mention someone (inserts @ and opens the member suggestions), Reduce motion, Export saved (downloads `zest-saved.txt`).
- Keyboard: `?` shows the shortcut list; ArrowUp in an empty box edits your last message (within the 2-minute window).
- Client only (`chat.js`, `chat.css`). The Worker is unchanged. No deployment performed.

## v271 — Chat: small composer and message upgrades

- Character counter appears near the 500-character limit (turns red at 480).
- `s/old/new` edits your last message (within the 2-minute edit window); falls back to a normal message if nothing matches.
- Emoji shortcodes: `:fire:`, `:heart:`, `:lemon:`, `:tada:`, `:+1:` and more turn into emoji when you send.
- Local commands: `/rules`, `/faq`, `/help`.
- Esc cancels a reply or an edit in progress.
- Opening an external link from a message asks first and shows the real domain.
- New "Font size" item in the chat menu (100% / 112% / 125%), remembered on the device.
- Light haptic tick on send, an empty-chat message, and offline/online notices.
- Client only (`chat.js`, `chat.css`). The Worker is unchanged. No deployment performed.

## v269 — Top bar from the v252 file, faster and full-screen APKs

- Top bar (site and admin): back to the v252 look — rounded bottom curve with a 1px blue line (`hsl(222 58% 44%)`), exactly as in that file's `style.css` / `admin.css`. The v253 "no line" override is gone. The blur slider in the admin (Site tab) is still there but no longer changes the bar.
- Site APK is now full screen like the admin APK (edge to edge, status and navigation bars hidden, swipe from an edge to show them).
- Both APKs: the site's versioned `.js`/`.css` files are bundled in the APK (`assets/site/`, copied at build time) and served locally only while their `?v=` number equals the one baked into the build; anything else (newer site, missing file) comes from the network. `config.js` and `sw.js` are never bundled.
- Both APKs: the page is paused while the app is in the background; low-RAM phones are marked in the User-Agent (`ZestLowRam`) and Android memory warnings are forwarded to `ZestPerf`, so the site's adaptive mode switches to "lite". `perf-engine.js` reads that mark (its size budget in `tests/performance-v203.test.mjs` goes from 6144 to 6208 bytes for it).
- Release builds of both APKs are now minified (R8 + resource shrinking). CI still builds the debug APK. Not generated yet: a baseline profile (needs a real device).
- Deployment order: site first, then rebuild the APKs. No deployment performed.

## v256 — One blue look, top bar blur from the admin, site APK, no launch icon

- Top bar: the line under it is gone (the rounded bottom curve stays). It is now a translucent bar with a blur (`--nav-blur`).
- Blur strength (0–40 px, default 6) is set in the admin panel (Site tab > "Top bar blur"). Worker: `/site` returns `navBlur`, `PUT /admin/site` accepts it (and keeps it when only the banner is saved). New `nav-blur.js` applies it on every page and remembers the last value.
- Themes removed everywhere: always dark + blue. The light/dark/auto buttons, the site colour dots (and the secret gold colour) are gone from Settings and the admin, and the chat "Themes" menu and button are gone (the chat stays on the default blue).
- New `android-site/` project + `.github/workflows/site-apk.yml` ("Build Site APK", artifact `zest-site-apk`): same system as the admin APK, opens the live website.
- Android apps (admin, site, wrapper): the Android 12+ system splash no longer shows the launcher icon; the launch screen is a plain dark screen. Wrapper asset snapshot refreshed.
- Deployment order: Worker first, then the site. No deployment performed.

## v252 — Admin: GitPush (zip → GitHub)

- New owner-only "GitPush" tab (Management group): pick a zip and the chosen GitHub branch becomes an exact copy of it in one commit (files not in the zip are deleted; history keeps them). Options: branch, sub-folder, commit message, strip the single top-level folder.
- Runs entirely in the browser against `api.github.com`; the GitHub token lives only in the page (never stored, never sent to zestest) and is cleared on logout. Asks for confirmation before replacing the branch.
- Fast path: unchanged files and content already in the repo are reused by blob sha, text files go inline in the tree request, only binary files need a blob upload (8 in parallel, with rate-limit back-off).
- Dependency-free zip reader (`admin-gitpush-core.js`, uses `DecompressionStream`; supports deflate/stored, ZIP64, unix modes, executables and symlinks) because CSP allows no CDN scripts. Tests: `tests/admin-gitpush.test.mjs`.
- `_headers`: only `/admin.html` gets `https://api.github.com` in `connect-src` (full CSP repeated after `! Content-Security-Policy`); the global CSP is unchanged.
- No Worker or API change. Android WebView assets not touched. No deployment performed.

## v251 — Admin: Site Background Image

- New "Site background" card in the admin Site tab: upload a picture (shrunk in the browser to about 1 MB) or paste an https link; a button restores the default background. The look of the site is unchanged until a background is set.
- Worker: `/site` now also returns `bg`, new public `GET /site/bg` serves the uploaded image, `PUT /admin/site` accepts `bg` / `bgData` (https links or png/jpeg/webp only) and keeps the background when only the banner or maintenance fields are saved.
- Deployment order: Worker first, then the site. No deployment performed.

## v250 — Admin Sidebar Groups & Cleaner Dashboard

- Sidebar: the 18 tabs are now in 4 collapsible groups (Content, Management, Security & System, Reports & Quality). The active tab's group always opens, search opens every group that has a match, and on phones the tabs stay one scrolling row.
- Home: the totals line in "Overview" was a third copy of the Command Center numbers, so it is now visually hidden (still updated for screen readers). The downloads card shows only the most downloaded release plus a bar per release with its number and share.
- The "incoming suggestions" card shows 0 instead of an empty value when the API returns something that is not a list.
- No Worker or API change. No deployment performed.

## v249 — Admin CSS Bundle, Cleanup, Accessibility & Publishing Hygiene

- Combined the 12 small Admin stylesheets (`admin-mobile`, `-center`, `-ux`, `-team`, `-release-ops`, `-system`, `-notifications`, `-analytics`, `-backup-center`, `-security-audit`, `-automation`, `-quality-center`) into one generated `admin-bundle.css`; the admin page now loads 2 stylesheets (`admin.css` + bundle) instead of 13, in the original cascade order. Rules are unchanged.
- Source files remain the files to edit. `python3 tools/build-admin-css.py` regenerates the bundle; `tools/check.py` fails if it is stale; the bundle is version-tracked by `tools/build.py`.
- `admin.css` (protected base) and the Android asset snapshot were not touched. JS files were intentionally not merged (load order, ES modules and per-file tests). No deployment performed.
- Verified the Admin Panel in a real browser (light/dark × desktop/mobile, all 18 tabs, mocked API): no console errors. Fixed the one real WCAG contrast failure found (red `.danger` buttons on light cards, 2.6:1 → ≥ 4.5:1). Added `tools/admin-visual-audit.mjs` (Playwright screenshots + heuristic a11y checks) for repeat runs.
- Android: mirrored `admin.html`, `admin-bundle.css` and `admin-ux.css` into the bundled WebView assets and approved the new Android snapshot.
- Public pages audited in a real browser (12 pages × light/dark × desktop/mobile): no console errors, no horizontal overflow. Footer links got a larger tap area (17px → 25px high). `tools/site-visual-audit.mjs` and a manual `Visual audit` GitHub workflow added.
- Publishing hygiene: the whole repo root is the Workers Assets directory, so `android/`, `docs/`, Gradle files and the root docs (`FOUNDATION.md`, `SECURITY_AUDIT.md`, `ANDROID_APP.md`, `README-ANDROID.txt`) were being published with the site. All are now in `.assetsignore`. `_headers` and CSP were reviewed: no change needed.
- Added `.githooks/pre-commit` (stale `admin-bundle.css` / missing `--bump` blocks a commit) and `tests/docs-links.test.mjs` (relative Markdown links must resolve).
- Housekeeping: moved the 18 phase/audit report files from the repo root to `docs/reports/`; split the 47 KB `README.md` into a short root README plus `docs/configuration.md`, `docs/worker-and-bot.md` and `docs/features-and-updates.md` (text moved unchanged, with an index); `docs` added to `.assetsignore` so documentation is not published with the site; `__pycache__`/`*.pyc` added to `.gitignore`.

## v246 — Admin Panel Visual Alignment

- Refreshed the Admin-only stylesheet to follow the public site's live design tokens, accent colors, light/dark themes, typography, glass surfaces, gradients, borders, and button treatment.
- Improved the Admin navigation, cards, login surface, form controls, tables, focus states, and mobile spacing while keeping styles scoped to `body.adm`.
- Preserved the classic Admin structure, existing tabs, and behavior; synchronized `admin.css` and `admin.html` with the Android WebView assets.
- The protected original `admin.css` and v225 reference archive were not edited; no deployment was performed.

## v245 — Testing & Release Readiness Hardening

- Production deployment in GitHub Actions now requires an explicit manual workflow input and the protected `production` Environment; pushes to `main` only verify.
- Added a manual, GET-only staging smoke workflow using dedicated `STAGING_SITE_URL` and `STAGING_API_URL` repository variables.
- Added fail-closed staging URL validation to reject missing, non-HTTPS, credential-bearing, same-origin, or production-matching endpoints.
- Added regression tests for deployment gating and staging isolation.
- No deployment, Cloudflare migration, or remote data mutation was performed.

## v244 — Backup & Recovery Hardening
- Backup creation now fails closed on incomplete KV pagination, more than 20,000 persistent keys, or keys disappearing during capture instead of silently publishing a partial snapshot.
- Encrypted backup artifacts are decrypted and verified before upload; R2 retention deletion waits for a complete inventory.
- Restore validation now checks the versioned schema, timestamp, declared key count, key count cap, key syntax, and value size while preserving legacy compatibility.
- Added regression coverage for truncation, capture races, unsupported schemas, and count mismatches. No deployment or live restore was performed.

## v243 — Security & Audit Hardening
- Hardened admin audit metadata validation, route normalization, malformed-storage handling, and retention bounds while keeping the owner-only read boundary.
- Restricted audit country metadata to two-letter codes and kept request bodies, credentials, bearer tokens, and IP addresses out of the audit feed.
- Added regression tests for mutation eligibility, path normalization, metadata-only storage, retention, and malformed KV payloads.
- Preserved existing session, 2FA, rate-limit, role-boundary, and browser security-header behavior; no production secrets or configuration were changed.

## v242 — Scalability & Integrations Hardening
- Added an owner-only, read-only integration inventory for the actual Cloudflare KV, Durable Objects, optional R2, Workers AI, Telegram, and Web Push/VAPID configuration; secret values and private key material never leave the Worker.
- Distinguished configured, optional, fallback, uninitialized, missing, and misconfigured integrations, and added explicit scaling guardrail metadata for session caps, request-size limits, public cache, ETags, and bounded pagination.
- Extended the Admin Integrations center with the inventory and a five-second request timeout; clearly distinguishes configured bindings from live third-party availability.
- Added authorization, fallback-state, and secret-redaction tests; no production configuration or external integration was changed.

## v241 — Performance & Reliability Hardening
- Improved CLS calculation with session-window semantics and upgraded interaction latency to a bounded per-interaction p98 estimate.
- Added local runtime health signals for JavaScript errors, unhandled promise rejections, failed resources, slow resources, long-task duration, and browser-exposed JavaScript heap usage.
- Added an explicit pending/healthy/attention state so unavailable metrics are not silently presented as a complete pass.
- Added 5-second timeouts and settled-result handling to Admin API probes; the check no longer waits indefinitely on a stalled endpoint.
- Loaded the diagnostics engine in Admin, kept its bundle below the existing 6 KB budget, and synchronized the updated Admin/performance runtime assets with Android WebView.
- Kept diagnostics local and aggregate-only: no telemetry upload, resource URL retention, or automatic deployment.

## v240 — Admin Quality & Release Readiness (Phases 11–15)
- Added an owner-only Performance & Reliability view using the existing local `ZestPerf` measurements (LCP, INP, CLS, FCP, long tasks and navigation timing); diagnostics stay in the current browser tab.
- Added a read-only API integration check for the existing Worker `/health` and `/version` endpoints, including response timing; no credentials or integration secrets are exposed.
- Added a current-role permission overview that documents existing UI restrictions and server authorization boundaries without changing team roles or granting capabilities.
- Added a lightweight accessibility scan for unlabeled controls, images missing `alt`, duplicate IDs and unnamed links, plus keyboard-focus and reduced-motion styling.
- Added a read-only release readiness checklist. It does not deploy, mutate production configuration, or replace CI, security review, and staging smoke tests.
- Synchronized the new Admin quality modules with Android WebView assets; preserved the classic Admin theme and protected source files.

## v235 — Admin Automation & Smart Operations
- Added an owner-only Smart Operations center with configurable health, KV, cron, backup and admin-delete activity checks.
- Added manual scans, safe operational recommendations, optional 15-minute checks while the owner panel is open, and local run history with JSON report export.
- Kept automation advisory and read-only; no Worker routes, secrets, server schedules or automatic mutations were introduced.
- Added dedicated automation helpers/tests and synchronized the Admin page and assets with Android WebView.

## v233 — Admin Security & Audit Center
- Added a searchable and filterable owner-only audit view with method, country and date filters, activity counters, and CSV export.
- Reused the existing `/admin/audit` endpoint and its owner-session authorization; no new backend route or permission bypass was introduced.
- Kept the audit privacy boundary: no request bodies, credentials, tokens or IP addresses are exposed. The feed contains the last 200 successful admin changes only.
- Added audit filtering, summary and CSV helper tests; synchronized the new Admin assets with Android WebView.

## v232 — Advanced Backup & Recovery Center
- Added a browser-local IndexedDB backup vault with snapshot verification, side-by-side comparison, downloads, deletion and configurable retention.
- Kept local browser snapshots distinct from the encrypted R2/KV operational backup; no cloud restore control was added to the Admin UI.
- Added dedicated backup-center modules and tests while preserving the classic Admin Panel.

## v231 — Admin Backup & Recovery
- Upgraded browser Admin exports to a versioned JSON envelope with SHA-256 integrity verification while keeping legacy backup imports compatible.
- Added import size/schema/HTTPS validation and a pre-restore preview of new, updated, and unchanged releases.
- Kept the automatic pre-restore export and sequential restore progress reporting; suggestions remain export-only because no safe write endpoint exists.
- Mirrored the updated Admin Panel into Android WebView assets; the protected original `admin.css` was not changed.

## v230 — Admin Analytics & Reports
- Added an owner-only analytics section to the classic Admin Panel using the existing authenticated `/admin/dl-refs` and `/admin/releases` endpoints.
- Added selectable 3-, 6-, and 12-month download-source reporting, monthly visualization, source totals, and a most-downloaded releases list.
- Added CSV export with spreadsheet-formula injection protection; no new backend route or data collection was introduced.
- Mirrored the analytics page assets into the Android WebView bundle while preserving the protected classic admin stylesheet.

## v223 — Phase 3: Runtime Optimization
- Added a shared runtime policy for idle work and decorative-work eligibility, respecting hidden tabs, reduced motion, and adaptive Lite mode.
- Decorative pointer/glow/shine listeners now attach only while runtime conditions allow them and detach on backgrounding or performance-mode changes.
- Scroll-reveal motion now also respects the adaptive performance mode.

## v222 — Chat Performance Optimization
- Optimized batched chat rendering by reusing each newly created message node for reactions and observer registration, avoiding repeated full-list DOM queries.
- Replaced quadratic duplicate filtering when older history arrives with a Set-based merge while preserving the visible scroll anchor.
- Cached normalized message text and nicknames in the bounded search Worker index so each search avoids re-normalizing every stored message.
- Updated IndexedDB media-cache access timestamps on reads to make its eviction policy behave as a true LRU.
- Mirrored the updated chat runtime into the Android WebView assets.

## v220 — Admin Command Center & Chat Search UX
- Added an Admin Command Center with live release, download, subscriber and incoming-suggestion metrics.
- Added a privacy-safe Security Center for active admin sessions, recent sign-in activity and the owner-only admin audit log; session revocation is available from the panel.
- Improved chat search with accessible live status, loading feedback, empty-result messaging, offline local-search feedback, and `/` / Ctrl-or-Command+K shortcuts.
- Kept the existing chat backend and moderation permissions; the new UI uses existing authenticated endpoints and does not expose IP addresses, session tokens or private chat content.

## v218 — Zest Foundation
- Added a repeatable `npm run foundation` validation command for project structure, runtime requirements, build checks, and automated regression tests.
- Added `tools/foundation.py`; missing local tools and reproducibility gaps are reported explicitly instead of being counted as successful checks.
- Added `FOUNDATION.md` documenting the verified baseline, known gaps, and production-release checklist.
- Confirmed the baseline regression suite and recorded the remaining dependency-lockfile and local ESLint setup gaps.

## v217 — Zest Studio Platform Foundation
- Added a local-first Studio workspace with global tool search, workflow controls, usage insights, runtime error capture, quick notes, and customization.
- Added an explicit-consent AI proxy connection interface. No provider is preconfigured and no provider API key is stored in the browser.
- Added a permission-gated starter extension catalog and portable workspace/settings backups.
- Cloud sync and third-party marketplace publishing remain integration-dependent; current cross-device transfer is file-based.

## v211 — Zest Assistant
- Added a privacy-first guided help assistant with built-in answers for common Project Zest topics.
- Assistant questions stay in the browser; no external AI or server request is made.
- Added clear disclosure that this guided assistant is not a connected large language model.

## v210 — Universal Command Center
- Added a local searchable command center with keyboard shortcuts and direct links to existing tools.
- Added navigation from Settings to the Command Center and Zest Assistant.

## v209 — Resilience, Offline Safety & Accessibility

- Added a local IndexedDB task queue with explicit enqueue/review/remove/flush-handler APIs; generic queued data is never automatically transmitted.
- Added opt-in-by-integration draft recovery APIs and short local crash diagnostics for uncaught errors and rejected promises.
- Added a Resilience & Privacy Center with local diagnostics, accessibility preferences, settings export/import and selective preference clearing.
- Restricted backup contents to an allowlist of validated appearance/accessibility preferences; chat content, credentials and private forms are excluded.
- Added high-contrast, larger-text and reduced-motion preferences, plus a release quality-gate overview.
- Added the page and its dependencies to the offline precache and wired recovery diagnostics across site pages.
- Release rollback of deployed application code remains a CI/deployment operation; this release supports restoring local preferences, not downgrading production code.

## v208 — Performance Center & Adaptive Experience

- Added a dedicated Performance Center with live LCP, approximate interaction latency, CLS, FCP, long-task, network, memory and CPU diagnostics.
- Added an Adaptive Lite control that can be changed from the dashboard and immediately re-evaluates the local performance policy.
- Added explicit opt-in local performance history with export and clear controls; data remains in the browser and is not uploaded.
- Added a Settings link and responsive dashboard styling, with regression tests for controls and privacy behavior.

## v207 — Adaptive Controls & RUM Lifecycle

- Connected the adaptive-lite feature flag to the performance policy and removed the unused offline-suggestions flag.
- Corrected opt-in RUM lifecycle handling: enabling during a session now records once on page exit, and BFCache restoration resumes collection.
- Updated regression expectations to the current immutable asset version.

## v206 — Adaptive Experience & Release Safety

- Added opt-in, privacy-first local RUM snapshots for LCP, CLS, INP, FCP, navigation timing, long tasks, and runtime errors. Metrics remain on-device; no network beacon or automatic upload is used.
- Added local feature flags with conservative defaults and per-browser kill switches for predictive prefetch and chat virtualization.
- Improved chat history scroll anchoring by preserving the first visible message when older messages are prepended.
- Added blocking release-gate tests for privacy guarantees, feature switches, chat anchoring, and critical bundle budgets.
- Added feature flag and RUM scripts to site pages and service-worker precache through the build pipeline.

## v205 — Memory pressure controller
- أضفنا استجابة لضغط الذاكرة في المتصفح: التحول الفوري إلى وضع الأداء الخفيف، مع مهلة تمنع الرجوع السريع للوضع الكامل.
- عند وصول إشارة ضغط الذاكرة، الشات يحرر كاش الصور والطلبات المؤقتة، يقلّص كاش الملفات الشخصية وعلامات الحل، وينهي Search Worker؛ بيانات IndexedDB الدائمة لا تُمس.
- أضفنا اختبارات Regression للتأكد من تفعيل وضع Lite وتحرير الموارد المؤقتة.
- تحديث رقم الإصدار وروابط الأصول ونسخة Worker وService Worker إلى v205.

## v203
- مراقبة أداء محلية: تسجيل LCP وCLS وINP التقريبي وLong Tasks وNavigation Timing داخل `window.ZestPerf.snapshot()`، مع عرضها في Console عند `?perf=1`؛ لا يوجد إرسال Telemetry أو بصمة جهاز.
- تحميل استباقي حسب نية المستخدم: Prefetch لروابط الموقع عند hover/focus، بحد أقصى 3 صفحات، ويتوقف مع Save-Data أو اتصالات 2G/3G.
- إدارة ذاكرة الشات: إنهاء Search Worker وفصل Intersection/Mutation Observers وإيقاف مؤقت تنظيف الكتابة عند مغادرة الصفحة، وإعادة الاتصال عند العودة.
- SQLite: فهارس إضافية آمنة `IF NOT EXISTS` لاستعلامات الرسائل والملفات الشخصية والتقارير والمنشورات.
- Edge caching: إضافة `stale-if-error` لاستجابات GET العامة، وإضافة سياسة كاش AVIF.
- اختبارات تراجع جديدة `tests/performance-v203.test.mjs`.
- ملاحظة تشغيلية: CDN وCache API يعتمدان على إعدادات Cloudflare والنطاق الفعلي؛ التغييرات لا تنشئ مزود CDN أو تغير DNS تلقائيًا.


## v202
- الشات: تحويل صفوف الرسائل البعيدة إلى placeholders بقياسها الفعلي، مع استرجاع DOM الأصلي عند الاقتراب للحفاظ على معالجات الأحداث والتمرير.
- البحث: إرسال فهرس البحث إلى Web Worker على دفعات صغيرة وقت الخمول لتقليل ضغط structured-clone على الواجهة.
- Worker/API: تجميع جلب تفاعلات الرسائل في استعلام واحد للتاريخ والرسائل الأقدم بدل استعلام لكل رسالة.
- الصور: استعلام SQL واحد لكل دفعة صور، مع إبقاء رسائل WebSocket الفردية لتجنب تكوين payload ضخم.
- الصور في المتصفح: خفض أولوية تحميل صور الشات غير الحرجة مع lazy loading وasync decoding.
- الاختبارات: إضافة فحوصات regression للـ DOM virtualization وتجميع استعلامات التفاعلات والبحث المجزأ.

## v201 — Performance engine release
- Finalized the seven-part performance pass on top of v198 and synchronized all versioned assets, the service-worker cache and Worker version to v201.
- Avoided unnecessary chat-media network requests when IndexedDB already contains the item.

## v200 — Performance engine release
- Finalized the seven-part performance pass on top of v198 and synchronized all versioned assets, the service-worker cache and Worker version to v200.
- Added focused regression coverage for adaptive performance policy, bounded persistent media caching and connection-aware chat rendering.

## v199 — Adaptive performance and storage pipeline
- Added a local adaptive performance policy using Data Saver, connection hints, reduced-motion preference, device capability hints and repeated long tasks; it changes decorative work only and sends no telemetry.
- Added a bounded IndexedDB LRU for recently received chat media (20 entries / 12 MiB, with an in-memory fallback); cached media is restored asynchronously and the existing WebSocket path remains authoritative.
- Tuned chat virtualization distance and image request batch size for constrained connections while retaining bounded batches, lazy search Worker startup and server-authoritative full-history search.
- Added regression tests for adaptive mode, IndexedDB limits, async media hydration, and connection-aware batching.

## v198
- Memory management: cap in-memory chat image/profile/request caches and deduplicate pending image fetches; retry queued images after reconnect.
- Advanced chat rendering: reduce the virtualization warm-up range and unobserve message shells before replacing history DOM.
- Web Worker: lazily create a bounded local chat-search index on first search; server search remains authoritative for full-history results.
- Network/startup: batch image requests in bounded chunks and keep the search Worker off the initial page-load path.
- Automated performance regression checks cover Worker indexing, memory bounds, lazy initialization, virtualization and request batching.

## v197 — Chat message DOM virtualization
- Added viewport-based message-content virtualization in the live chat. Message shells retain their IDs and measured height for stable scrolling, reply anchors, and search navigation, while expensive inner message DOM is detached outside a 1200px viewport buffer and restored as it approaches.
- Keeps the existing message model, reaction state, and fallback behavior on browsers without IntersectionObserver.

## v193 — Performance follow-up
- Throttled Service Worker cache housekeeping to avoid repeated cache scans on asset-heavy visits.
- Added privacy-friendly, in-memory local performance diagnostics (`window.zPerf`) for LCP, CLS, worst observed interaction event duration, and long tasks; append `?perf=1` to log a snapshot on page exit. No telemetry is sent.
- Batched chat history and older-message DOM insertion through DocumentFragments, retained browser-native content-visibility rendering, and throttled chat scroll work to animation frames.
- Made the screenshot viewer decode large images asynchronously and at low fetch priority.

## v192
- تحميل JavaScript الاختياري للتنبيهات وقت خمول المتصفح بدل إدخاله في مسار التحميل الأولي.
- تحسين الصور: تحميل صور معرض اللقطات عند الاقتراب منها، وفك ترميز الصور بشكل غير متزامن، وتأجيل تحميل الصوت في الشات حتى تشغيله.
- تحسين رسم سجل الشات الطويل باستخدام `content-visibility: auto` مع حجم تخميني للعناصر خارج الشاشة؛ الرسائل تظل موجودة وقابلة للبحث والتفاعل.

## v191
- GPU/rendering optimization: keep visual motion on capable devices, disable pointer glow/shine on coarse pointers and low-power mode, and replace filter-based icon animation with transform/opacity.
- Synchronize low-power rendering class with the existing Lite-mode decision; fix the deferred FX low-power reference so pointer effects initialize safely.
- Reduce the About glass panel blur from 16px to 10px and disable it in low-power/reduced-motion modes.

# سجل التغيرات


## v190
- تحسينات إضافية لتحميل الترجمات: اعتماد قائمة لغات مدعومة واحدة، التحقق من الاختيار المحفوظ، منع تكرار جلب نفس القاموس، وتجاهل استجابة لغة قديمة عند التبديل السريع.

## v189
- تحسين تحميل اللغات: تحميل قاموس اللغة المختارة فقط عند الحاجة، حفظ الاختيار في `localStorage`، منع طلبات القاموس المكررة، وتجاهل نتائج تحميل اللغة القديمة عند التبديل السريع. تمت إضافة تحقق من اللغات المدعومة قبل استخدام الاختيار المحفوظ أو رابط `?lang=`.

## v188
- تحسينات أداء الواجهة: تخفيف JavaScript الأساسي، وتحسين أولوية تحميل CSS، وتقليل المؤثرات على الأجهزة الضعيفة ووضع توفير البيانات.

## v187 — Performance pass (2026-12-03)
- Added a small critical stylesheet for the initial shell and homepage hero; the full stylesheet is attached after HTML parsing.
- Deferred non-critical scripts while keeping their document order; kept boot.js synchronous to preserve theme and language initialization.
- Loaded visual effects during browser idle time rather than on the critical rendering path.
- Removed remote Google Fonts requests and use the existing system-font stack to avoid third-party font connections.
- Updated static asset cache keys and service-worker cache version to v187.


## v185
- أمان المتصفح: إضافة Security Headers لردود الـ Worker، مع CSP مقيد لواجهات الـ API، وتغطية اختبارات للهيدرز وسياسة الموقع وSRI للسكريبتات الخارجية.
- اختبارات اختراق انحدارية: توثيق وتوسيع فحوصات المصادقة و2FA والصلاحيات والجلسات وWebSocket والـ rate limiting والنسخ الاحتياطية. الاختبارات محلية وليست بديلًا عن اختبار اختراق خارجي على الإنتاج.

## v183
- لوحة الأدمن ترسل Idempotency-Key تلقائيًا عند نشر إصدار، وتعيد استخدامه عند إعادة المحاولة بنفس البيانات.

## v182
- تقوية API: صلاحيات فريق صريحة (viewer للقراءة فقط وeditor للنشر والتعديل)، والتحقق الصارم من أنواع وحقول بيانات الإصدارات وإعدادات الموقع والفريق لمنع mass assignment، وترقيم صفحات قوائم الإصدارات والاقتراحات والفريق، ومفتاح Idempotency اختياري لإنشاء الإصدار يمنع تكرار الإنشاء عند إعادة الطلب ويعيد نفس النتيجة خلال 24 ساعة.

الصيغة: أحدث إصدار فوق. رقم `?v=` (في `index.html`) بيتزود مع كل `tools/build.py --bump`.

## v180
- أمان الشات: وضع الإدارة لم يعد يقبل كلمة مرور الأدمن الخام عبر WebSocket أو يخزنها في `sessionStorage`؛ بقى يقبل جلسة الأدمن القابلة للإلغاء فقط، وبالتالي تسجيل دخول الشات يمر بنفس تحقق 2FA وسياسة انتهاء الجلسات. لازم تسجيل الدخول إلى لوحة الأدمن في نفس التبويب قبل استخدام `/admin` في الشات.

## v179
- صفحة التثبيت: صندوق «افعل ذلك على مسؤوليتك الخاصة» في أولها (عربي/إنجليزي) وقسم «كيف ترجع إلى النظام الأصلي» (Odin خطوة بخطوة) قبل الأسئلة الشائعة، من ملف جديد `install-extras.js` بيتحمّل بعد `install.js`. وفي `style.css`: سكرول بار بلون الثيم، وتنسيق الصندوق والقسم (فاتح/داكن). ومفيش حاجة اتشالت من الصفحة.

## v178
- ترجمة: 33 نص كانوا بيظهروا إنجليزي في كل اللغات اتضافوا في 8 لغات (ar, de, es, fa, hi, id, pt, vi) فبقت كل لغة 363 من 363 في `i18n/*.json`: نصوص الشات (الاسم والنبذة وادخل الشات وبيتصل وامبارح والنهارده وكلمة السر غلط وأنت محظور وردّ ونسخ وبروفايل وإبلاغ وغيرها)، و«القائمة» (`Menu`) اللي في كل الصفحات، و«خيارات إعادة التشغيل» و«المساهمون» و«خلفية الروم» و«ذهبي» و«الموديل SM-A235F».

## v177
- ترجمة لوحة الأدمن: 201 نص في 8 لغات (de, es, fa, hi, id, pt, vi, zh) في `i18n/admin/*.json`، واتسجّلت في `.build-hashes.json` عشان `npm run check` والـ CI يعدّوا، ومتكاشيش على النسخة القديمة.

## v176
- ترجمة: كمّلنا 204 نص ناقص في 7 لغات (de, es, fa, hi, id, pt, vi) فبقت كل لغة 330 من 330 في `i18n/*.json`، وحد `npm run check` (65% الشهر ده و63% الشهر الجاي) بقى مفيش خطر عليه.

## v175
- شات (الدفعة الأولى من الإضافات): **/version** (البوت يرد بالإصدار وتاريخه ورابط التحميل)، ورد تلقائي من البوت على «فين التحميل / ينفع على جهازي» برابط التحميل أو الأجهزة المدعومة (مرة كل 5 دقايق بالكتير)، وشارة **🛡️ مساعد معتمد** (الأدمن: `/helper add|rm الاسم` أو من كارت العضو) بتظهر جنب الاسم وفي قايمة الأعضاء، وترتيب **أعلى حلّالين الأسبوع** في «أنشط الأعضاء» (اللي رد على السؤال قبل ما يتعلّم «تم الحل»)، وعدّاد ✅ جنب اسمه في الأعضاء. على البروفايل: **متابعة** شخص (تنبيه خفيف لما يبعت)، و**كتم** شخص عندك إنت بس، و**حظر** بحيث ما يشوفش بروفايلك (بيشوف «غير متاح»)، وخيار **إخفاء «آخر ظهور»**، وخلفية صفحة البروفايل بقت من الثيم المختار. وتشديد فحص الأسماء: ما ينفعش اسم أو يوزر شبه اسم أدمن أو مشرف (حتى بحرف مغيّر أو رقم زي `B0ss`). السيرفر: `sethelper` و`block` و`pinfo.hs` و`top.week`.

## v174
- شات: علامة «✅ تم الحل» على السؤال (الأدمن أو المشرف أو صاحب الرسالة، وبتتحفظ على السيرفر)، زرار نسخ على كتل الكود، كروت روابط (التثبيت / الأجهزة المدعومة / التحميل) للأعضاء الجدد، عدّاد أحرف عند 400+، قلب طاير واهتزاز خفيف عند الضغطتين، و«ما تزعجنيش ساعة» (بيكتم الصوت والتنبيهات والاهتزاز). السيرفر: `solve`.

## v173
- شات: تصليح خانة الكتابة اللي كانت أعرض من شاشة الموبايل (زرار المايك كان بيتقص من اليمين)، وشريط الأزرار السريع بقى داخل الشاشة.

## v172
- شات: تنسيق الرسائل (`**غامق**` و`` `كود` `` وكتل ``` ```)، سرعة تشغيل الرسائل الصوتية (1× / 1.5× / 2×)، السحب لليسار على الرسالة = حفظ (لليمين = رد)، لصق صورة من الحافظة في خانة الكتابة، وإيموجي بالاسم (`:fire:` `:ok:` `:rocket:`…). واتشال خيار «حجم الشات».

## v171
- شات (الشكل والأماكن): قايمة ⋯ مقسّمة لأقسام (أنا / الشات / الإدارة)، زرار 📎 للصورة والتسجيل والاستطلاع، وزرار مايك مكان الإرسال لما الخانة فاضية، وشريط سريع تحت الهيدر (بحث، أعضاء، محفوظات، ثيم)، وقايمة الرسالة بقت صف أيقونات (رد، ترجم، تحويل، حفظ، نسخ) مع «⋯» للباقي، وضغطتين على الرسالة = ❤️، وزرار النزول للآخر أصغر وبيعدّ المنشنات (@) وبيوديك لأولها، وتحسينات في المسافات والرسالة المثبتة.

## v169
- شات: ستة إضافات. (1) زرار «ترجم» في قايمة الرسالة (عربي/إنجليزي حسب لغة الصفحة، بالـ AI من نفس الـ Worker، 8 في الدقيقة لكل IP). (2) «الوضع البطيء» للأدمن: `/slow 10` أو `/slow off`، بيتطبق على السيرفر لكل شخص ولكل IP، والأدمن والمشرفين مستثنين. (3) «المحفوظات»: حفظ رسالة من قايمتها وفتحها من القايمة الرئيسية، بتتخزن على الجهاز بس. (4) «تحويل»: بيحط الرسالة كاقتباس في خانة الكتابة وانت تبعتها. (5) ستيكرز: لوحة في زرار الإيموجي، وأي رسالة إيموجي واحد بتظهر كبيرة. (6) «الثيمات»: اختيار من قايمة (لون الخلفية + درجة اللون + لون رسايلك) بدل التبديل الأعمى.
- السيرفر: `slow` و`tr` في `zestest/parts/chat.js`.

## v168
- شات: رسائل صوتية، موافقة على الصور والصوت والبوستات، مشرفين مساعدين، لحد 5 رسائل مثبتة، ترتيب أنشط الأعضاء، مشاكل وحلول، وإعلانات مجدولة.

## v166
- شات: صور في الرسائل، السحب للرد، خلفيات، استطلاعات للأدمن، رسالة ترحيب، عارض صور ولايكات للبوستات، وترجمة عربي للشاشات اللي كانت إنجليزي. وتصليح اختبارين.

## v164
- شات: صفحة ملف شخصي زي تيليجرام: صورة كبيرة وحالة، تغيير الصورة وتعديل البيانات (يوزر وموبايل وتاريخ ميلاد، والموبايل والميلاد مخفيين إلا لو صاحبهم أظهرهم)، بوستات صور (9 بحد أقصى) وأرشيف، وشريط سفلي. السيرفر: `ppage` و`pinfo` و`post` و`postarch` و`postdel`.

## v161
- شات: الضغط على اسم الجروب بيفتح قايمة الشات (ملفي، الأعضاء، البحث، صوت الرسائل، القواعد، تعديل الجروب)، والأيقونات التلاتة اتشالت من الهيدر. شاشة «تعديل الجروب» لتغيير الاسم والصورة والوصف (بباسورد الأدمن). شريط الكتابة بقى بكيرف زي الهيدر.

## v157
- شات (واجهة المالك): بعد `/admin` تقدر تغيّر اسم الجروب ووصفه وصورته (`/group name ...` و`/group desc ...` و`/group photo` و`/group photo rm`)، والاسم والصورة بيظهروا في الهيدر لكل الناس والوصف بيظهر لما تضغط على الاسم. وزرار «👢 Kick» (طرد مؤقت بالدقايق) في كارت العضو وقايمة الرسالة جنب الكتم والحظر. وأوامر البوت بتتكتب من الشات: `/cmd add اسم الرد` و`/cmd rm اسم` و`/cmd list`، والبوت (ZestBot) شغال في نفس الشات. السيرفر كان جاهز من قبل، اللي اتضاف هو واجهة المتصفح بس.

## v156
- شات: صفحة الأعضاء بقت بحجم متوسط (لوجو 80px وصفوف أصغر) وبتاخد ألوان ثيم الموقع بدل الكحلي الثابت.

## v155
- شات: قايمة الأعضاء بقت صفحة كاملة على شكل تيليجرام: صورة وعنوان وعدد الأعضاء/الأونلاين، أزرار (الشات/بحث/مشاركة)، وصفوف فيها الصورة والاسم والحالة (أونلاين بالأزرق أو آخر ظهور) والرتبة على اليمين. بتفتح فورًا من آخر قايمة محفوظة (`zc_mem`) وتتحدّث لما الاتصال يتم.

## v154
- شات: الضغط على اسم «ZesT community» ماعادش بيودّي للرئيسية (أيقونة Z بس هي اللي بترجّع للهوم).

## v153
- شات: الضغط على سطر الحالة («5 online») كان بيودّي للصفحة الرئيسية لأنه جوه لينك اللوجو؛ دلوقتي بيفتح قايمة الأعضاء. ولو الاتصال لسه ماتمّش بتفتح وتتحمّل أول ما يتوصّل.

## v152
- قايمة الأعضاء (قايمة ⋯ ← الأعضاء): اسم وصورة ونقطة خضرا للأونلاين و«آخر ظهور» ورتبة (ADMIN للمالك، وبعدها أسطورة 500+ رسالة / قديم 100+ / نشيط 20+ / عضو / جديد)، مرتبين مشرفين ثم أونلاين ثم الباقي، مع بحث و20 في الصفحة؛ السيرفر: `members` و`whos`.

## v151
- شات (إضافات للمستخدمين): تعديل رسالتك وحذفها خلال دقيقتين (علامة «معدّلة»)، اقتراحات `@` للمنشن (Tab يختار الأول)، قايمة «مين أونلاين» (من القايمة أو بالضغط على عدّاد الأونلاين)، فاصل «رسائل جديدة» مع الانتقال له، رابط لرسالة معينة `chat.html#m123` (من قايمة الرسالة)، ومنتقي إيموجي. صوت الإشعار كان موجود أصلًا (زرار الجرس). السيرفر: `edit` و`delown` و`users`.

## v150
- معرض اللقطات: أول صورة كانت `fetchpriority="high"` و`loading="lazy"` مع بعض، شيلنا الـ lazy منها عشان تتحمّل بأولوية.
- شات (Worker): الروابط ممنوعة افتراضيًا (الأدمن يفتحها)، و`typing` محدود على السيرفر بمرة كل ثانيتين، وتنضيف `reacts`/`uip` كل 25 رسالة بدل كل رسالة، وقفل محاولات باسورد الأدمن بيتحفظ في التخزين فمايتصفّرش لما الـ Durable Object ينام، وسجل إجراءات الأدمن (`modlog`: حذف/بان/كتم/قفل) والأمر `{t:'modlog'}` للأدمن.

## v149
- شات: أيقونات البحث والقواعد وتنبيه المنشن والبلاغات اتنقلت لقايمة «⋯» (أزرار 44px). فاضل في الهيدر البروفايل والجرس والقايمة، والعنوان بقى واخد مساحة أكبر. للأدمن نقطة حمرا على «⋯» لما فيه بلاغات.
- قايمة الإصدارات (`roms.js`) بتعرض آخر قايمة محفوظة فورًا وبتحدّثها لما الرد يوصل لو اتغير.
- لون شريط المتصفح (`theme-color`) بيتبع الثيم فاتح/داكن، و`scrollbar-gutter:stable` عشان الصفحة ماتنطش على الكمبيوتر.

## v148
- نعومة: النافبار ثابت أثناء انتقال الصفحات (`view-transition-name`)، وإيزينج موحّد `--ease` على كل الـ transitions، وضغطة خفيفة (`scale .97`) على الأزرار والكروت، و`text-wrap: balance` للعناوين و`pretty` للفقرات، وما فيش hover لازق بعد اللمس على الموبايل.
- الشات: لو التبويب مخفي مابيحاولش يعيد الاتصال (بيوفّر بطارية)، وبيتوصّل فورًا لما ترجع له.

## v147
- هيدر الشات: أيقونات SVG خطية (بروفايل، بحث، معلومات، جرس، منشن، بلاغات) بدل الإيموجي، وزرار القايمة مابقاش بيركب فوق الجرس. العنوان بيتقصّ بـ «…» والأزرار حجمها ثابت 40px (36px على الشاشات الضيقة).
- مفيش وميض لغة: `boot.js` بيحمّل ملف الترجمة بدري (`preload`) والصفحة بتستنى الترجمة (حد أقصى 700ms) قبل ما تتعرض.
- الـ Service Worker: لو الصفحة محفوظة والنت بطيء (أكتر من 3 ثواني) بتفتح من الكاش، والنسخة الجديدة بتتحفظ للمرة الجاية.
- لون الموقع في معرض اللقطات بيتغير بعد ما السوايب يهدى (160ms) بدل ما يعيد تنسيق الصفحة كلها أثناء السكرول.
- لمعة الكروت بـ `transform` بدل `left` (من غير layout)، وبتتشال بعد ما تخلص. الـ hover على الكروت من غير `filter`.
- عدّاد الأرقام بيحجز عرضه النهائي (مفيش نط في النص)، وساعة الموبايل بتصحى مرة في الدقيقة وتكتب بس لو النص اتغير.

## v145
- توهج الكروت: العنصر `::after` بقى بيتعمل بس لما الكارت يتلمس (`.glow`)، بدل ما كل كارت يشيله طول الوقت. الظهور بـ fade سريع، والاختفاء فوري بعد اللمس.

## v144
- تنقل أسرع: `rules.json` + هيدر `Speculation-Rules` بيعملوا prefetch لصفحات الموقع (من غير الأدمن والشات)، والـ Service Worker بقى بيستخدم Navigation Preload فطلب الصفحة بيبدأ قبل ما الـ worker يشتغل.
- نافبار: الـ blur بقى 10px وعلى الأجهزة اللي بماوس بس (الموبايل بلون صلب). خلفية الصفحة بقت 3 طبقات gradient بدل 5.
- `content-visibility: auto` لأقسام الصفحة الرئيسية تحت أول شاشة والفوتر. زرار «لفوق» بقى بـ `IntersectionObserver` بدل scroll listener.

## v143
- أداء: عداد الأرقام بقى بـ `requestAnimationFrame` بدل `setInterval`، وبطارية الهاتف في الهيرو بتقيس الموضع مرة واحدة (مش مع كل scroll)، وقواعد لوحة الإدارة اتنقلت من `style.css` لـ `admin.css` (الصفحات العامة مبقتش بتحملها).
- CI: فحص Lighthouse بقى أشد (Performance 90) وبيراقب LCP وCLS وTBT.

## v142
- أداء الأنيميشن: تغيير لون الثيم بقى فوري (كان بيعيد حساب ألوان الصفحة كلها 0.8 ثانية)، ونقطة «ACTIVE» والـ skeleton بقوا بيتحركوا بـ `opacity`/`transform` بس، وتلاشي أطراف معرض اللقطات بقى بطبقتين ثابتتين بدل `mask-image` على العنصر اللي بيتسكرول.
- الانتقال بين الصفحات: بيستخدم View Transitions الأصلية في المتصفحات اللي بتدعمها، والبديل (JS) بقى 90ms بدل 180ms.
- تلميع: `transition` محدد على السويتش بدل `all`، السكرول السلس بقى لروابط `#` بس بدل الصفحة كلها، وتوهج اللمس بيتحدّث مرة في كل frame، وشيلنا `will-change` من خلفية الصفحة.

## v141
- `changelog.html`: صورة معاينة مخصوصة (`og-changelog.jpg`) لما اللينك يتنشر على تيليجرام وغيره. زرار «لفوق» بيظهر بعد التمرير. زرار «بلّغ عن مشكلة في الإصدار ده» تحت كل إصدار: بيفتح تيليجرام وينسخ رسالة فيها اسم الإصدار وموديل الجهاز المختار. (لينك RSS كان موجود في الصفحة من الأول.)
- `install.html`: ستايل طباعة (من غير القايمة والأزرار والبانر، خلفية فاتحة) والطباعة بتفتح كل أسئلة الـ FAQ وترجّعها بعدها. اتجرّب بتصدير PDF حقيقي.
- ترجمة المفتاحين الجداد لـ 8 لغات.

## v138
- `/ota/<موديل>`: قناتين. الافتراضي **stable بس**، و`?channel=beta` بيضيف الإصدارات التجريبية. الإصدار بيتحسب beta لو اسمه فيه كلمة كاملة `alpha` أو `beta` أو `rc` أو `test`/`testing` أو `canary`. حقل `romtype` بقى `stable` أو `beta` حسب الاسم. من غير حقل جديد في اللوحة: سمّي الإصدار التجريبي `ProjectZesT 1.1 Beta SM-A235F`.
- `changelog.html`: علامة «Beta» جنب اسم الإصدار التجريبي.

## v137
- `changelog.html`: ملاحظات الإصدار بقت عناوين (سطر بيخلص بـ `:`) وقوايم (`- بند`) وفقرات بدل نص خام، وكله `textContent`. تحت الـ SHA256 زرارين بينسخوا أمر الفحص جاهز بالاسم الحقيقي للملف (Windows: `certutil`، Linux/Mac: `sha256sum`). اسم ملف غريب بيرجع لـ `file.zip`. `/roms` بيرجّع حقل `file` جديد.
- لوحة الأدمن: خانة الـ changelog فيها نموذج جاهز (New / Fixed / Known issues / Firmware base).
- `privacy.html`: بقت بتذكر موديل الجهاز المرتبط بالاشتراك وعدّاد مصدر التحميل.
- `.github/workflows/smoke.yml`: بيشغّل `tools/smoke.py` كل يوم (5:30 UTC) وبيفشل لو الموقع أو الـ Worker فيه مشكلة، فيجيلك إيميل من GitHub. مش بيوقف أي deploy.

## v135
- **`ci.yml`**: حد الترجمة الشهري بيوقف الـ pull request لكن **مش بيوقف الـ deploy من main**. على الـ push الفحص الأول بيشتغل بـ `I18N_MAX_MISSING=100` وخطوة تانية بتطبع الحد الحقيقي بـ `continue-on-error`. لو بتنشر من جهازك: `I18N_MAX_MISSING=100 npm run deploy`.
- **`tools/smoke.py`**: فحص للموقع والـ Worker بعد النشر (GET بس): الصفحات الرئيسية، الـ headers الأمنية، صفحة 404، `/roms` وSHA256 وتحويل `/dl/`، `/latest?device=`، `/ota/<موديل>` وشكل الإدخال. شغّله `python3 tools/smoke.py` (العناوين من `config.js`) أو `--device SM-A235F`. بيرجّع 1 لو أي فحص فشل. متغطي باختبار على سيرفر محلي وهمي.

## v134
- صفحة التثبيت: سطر «Last updated» (بيتترجم ويتنسّق بلغة الزائر). التاريخ بيتكتب في `tools/build.py --bump` بس لما `install.html` تتغيّر فعلًا (بصمة في `.build-hashes.json`)، و`--check` بيفشل لو الصفحة اتعدّلت من غير bump.
- `manifest.webmanifest`: اختصار «Changelog».
- `404.html`: روابط الرئيسية والتحميل والتثبيت وChangelog وتيليجرام (عربي وإنجليزي).
- **الترجمة في الـ CI**: من غير `I18N_MAX_MISSING` الحد بقى جدول: 65% في 2026-12 وبينزل نقطتين كل شهر (الحد الأدنى 30%)، يعني حوالي 6 نصوص مترجمة لكل لغة في الشهر. الفحص بيطبع حد الشهر ده والجاي. اتشال `I18N_MAX_MISSING: "65"` من `ci.yml`. أول شهر هيفشل فيه الفحص من غير شغل ترجمة: 2027-03 (الحد 59% واللغات دلوقتي ناقصها حوالي 61%؛ في 2027-02 الحد 61% وعدّت بالعافية).
- **مصدر التحميلات**: `/dl/<id>?ref=telegram` بيتسجّل في عدّاد شهري لكل مصدر (قايمة ثابتة + `other` + `direct`، فمفيش عدّادات لا نهائية). الموقع وبوت تيليجرام بيضيفوا `ref` تلقائي. `GET /admin/dl-refs` وسطر 📊 في لوحة الويب. `rlGet` جديدة في `limiter.js`.
- `tests/v134.test.mjs`.

## v133
- وضع Lite التلقائي: كان بيتفعّل لوحده للموبايلات الضعيفة (رام/معالج) ولـ Data Saver ولـ 2G. دلوقتي كمان على اتصال **3G** أو سرعة مقاسة **أقل من 1.5 Mbps** (`navigator.connection`). اختيار الزائر (`zlite` في localStorage) لسه هو الأقوى. المتصفحات اللي مبتبلّغش عن الاتصال (Safari وFirefox) مبتتأثرش.
- `tests/v133.test.mjs`: موبايل كويس على 4G يفضل كامل، و3G/2G/بطيء/Data Saver بيفعّلوه، واختيار الزائر بيكسب.

## v132
- **إشعارات الإصدارات مفلترة بالجهاز**: الاشتراك بيخزّن الموديل (`device`، مثلًا `A235F`) من اختيار «Device» في قايمة الإصدارات، ولو غيّرته والتنبيهات شغالة بيتحدّث لوحده. `/admin/notify` بيبعت للي موبايله يخص الإصدار (أو اللي مختارش جهاز) بس، والباقي بيتعدّ في `skipped`. الإصدار بيتحدد من `release` (id) في الطلب، وإلا بيتاخد الأحدث. إصدار مش مكتوب فيه موديل بيروح للكل، وإشعارات `news` مش بتتفلتر. لوحة الويب بتبعت الـ id بتاع الإصدار اللي لسه منشور. بوت تيليجرام لسه بيبعت من غير id (فبياخد الأحدث).
- `/latest?device=A235F` و`/latest?sub=<hash>`: آخر إصدار لجهاز معيّن. الـ `sw.js` بيسأل بـ `sub` (هاش الـ endpoint بتاعه) فنص الإشعار يطلع لموبايله هو. الردود دي مش بتتكاش في الكاش المشترك.
- `zestest/devices.js`: قاعدة واحدة لقراءة الموديل من اسم الإصدار. حرف `V` في الأول مش موديل (`v130` رقم نسخة): اتصلّحت في `roms.js` كمان.
- **`GET /ota/<MODEL>`** (أو `.json`): قايمة تحديثات بصيغة LineageOS Updater (`datetime`, `filename`, `id`, `romtype`, `size`, `url`, `version`) للإصدارات اللي تخص الموديل ده. ده API بس: لسه محتاج تطبيق Updater جوّه الروم يشاور عليه.
- **`changelog.html`**: كل الإصدارات (ملاحظات، حجم، SHA256 مع نسخ، عدد التحميلات، فلتر الجهاز). كل إصدار ليه رابط ثابت `changelog.html#r-<id>`. اتضاف زرار «Full changelog» في صفحة التحميل وقايمة الإصدارات.
- `?lang=ar` (أو أي لغة موجودة) في أي رابط بيفتح الموقع بالغة دي ويفتكرها. ده مش بديل عن `hreflang` الحقيقي (محتاج صفحات مترجمة ثابتة لكل لغة).
- `tests/v132.test.mjs`: قاعدة الموديل، تخزين الجهاز، فلترة الإشعارات، `/latest` و`/ota`، وتشغيل `changelog.js` في DOM وهمي.

## v131
- صفحة التثبيت: اتكتب قسم «Troubleshooting» (Odin مش شايف الموبايل، «Only official released binaries»، الريكفري مش بيفتح، فشل الـ zip، bootloop) وإجابة «How do I update the ROM?». وأسئلة جديدة في الـ FAQ: فحص الـ SHA256 وهل الضمان بيضيع والرجوع للستوك. الـ FAQPage JSON-LD اتولّد من جديد. **راجع الخطوات دي على طريقة تحديثك الفعلية قبل النشر.**
- تحذير «Before you start» فوق الخطوات (Knox والضمان وSamsung Pay وSecure Folder) وسطر «غير تابع لسامسونج» في فوتر كل الصفحات.
- تصحيح الاسم «Zest Ekslusif Feature» لـ «Zest Exclusive Feature» (في `hub.js` و`hub.html` ومفتاح الترجمة العربي).
- ترجمة عربي لكل النصوص الجديدة، وجملة الفوتر في كل اللغات. باقي اللغات بتعرض الباقي بالإنجليزي (نسبة الناقص حوالي 62% تحت حد `I18N_MAX_MISSING`).

## v130
- إصلاح: لغة «中文» كانت معروضة للزائر في مكانين (شريحة اللغة في `ui.js` وزرار في `settings.html`) لكن مفيش `i18n/zh.json` (v122 ترجم الموقع لـ 8 لغات بس)، فاختيارها كان بيعرض الموقع كله بالإنجليزي وبيحفظها في `zlang`. اتشالت من المكانين لحد ما تترجم. لإرجاعها: ضيف `i18n/zh.json` ورجّعها في المكانين (التوست في `sw-register.js` جاهز لها). لوحة الأدمن (`admin-lang.js`) ماتلمستش.
- `tests/v130.test.mjs`: كل لغة معروضة للزائر لازم تكون `en` أو ليها ملف في `i18n/`، وشريحة اللغة وصفحة الإعدادات لازم يعرضوا نفس اللغات. بيفشل على الكود القديم.
- CI: `I18N_MAX_MISSING: "65"` اتحط صراحةً في خطوة `npm run check` في `ci.yml`.

## v129
- ترجمة: زرار «Live Chat» في الصفحة الرئيسية كان بيظهر بالإنجليزي في كل اللغات (مفيش مفتاح ليه). اتضاف في الـ 8 ملفات: ar «شات مباشر»، de «Live-Chat»، es «Chat en vivo»، fa «چت زنده»، hi «लाइव चैट»، id «Obrolan langsung»، pt «Chat ao vivo»، vi «Trò chuyện trực tiếp». الترجمات غير العربية محتاجة مراجعة من متحدث أصلي.
- `sw-register.js`: توست «فيه نسخة جديدة / تحديث / إغلاق» كان مترجم لـ en/ar/id/fa بس. اتضاف de و es و pt و hi و vi و zh.
- فحص (من غير تعديل كود): ما فيش `return` بدري تاني قبل تسجيل `addEventListener` في نفس الدالة. اتفحصت كل ملفات الجافاسكريبت بـ AST (acorn) فطلع 10 حالات، اتراجعت كلها يدويًا وكلها guards سليمة (الـ listener بعدها بيخص العنصر اللي الـ `return` بيتأكد منه). باج `offline.js` في v128 كان الوحيد من نوعه.
- `tests/v129.test.mjs`: التوست بيتشغّل في sandbox لكل لغة في `i18n/` + zh ويتأكد إنه مش إنجليزي (لو حد أضاف لغة ونسي التوست الاختبار يفشل)، و«Live Chat» مترجم في كل اللغات.

## v128
- إصلاح: `offline.js` كان بيسجّل مستمع `online` (إعادة تحميل الصفحة لوحدها لما النت يرجع) *بعد* سطر `return` بيطلع بدري لو مفيش «آخر إصدار» محفوظ. فأي زائر ماشافش قايمة الروم قبل كده كانت الصفحة بتفضل عالقة على «مفيش إنترنت» حتى بعد رجوع النت. اتنقل المستمع قبل الـ `return`. اتأكد بمتصفح حقيقي (Chromium) قبل وبعد.
- `tests/offline.test.mjs`: 4 اختبارات لـ `offline.js` (من غير متصفح): إعادة التحميل مع إصدار محفوظ وبدونه وببيانات تالفة، واللغة. وبيفشل على الكود القديم.
- اتفحصت بـ Chromium: كل الصفحات الـ 14 من غير أخطاء Console أو CSP، والـ precache كامل (21 من 21)، والأوفلاين بيفتح `offline.html` لصفحة عمرها ما اتزارت، والعربي والفارسي من غير overflow أفقي على شاشة 390px.

## v127
- `sw.js`: لو ملف من قايمة الـ precache فشل يتحمّل وقت التثبيت، بقى بيتسجّل في الـ console (`[sw] precache failed`) بدل ما يتبلع من غير أثر. السلوك نفسه ما اتغيّرش (الفشل لسه مبيوقفش التثبيت).
- `tools/check.py`: أي لغة ناقصها أكتر من `I18N_MAX_MISSING` في المية من النصوص (الافتراضي 65، والحالي حوالي 60) بيفشّل الفحص، بدل التحذير بس. قيمة غلط بترجع للافتراضي. مثال: `I18N_MAX_MISSING=100 python3 tools/check.py` بيقفله، و`=50` بيشدّده. نزّل الرقم كل ما الترجمة تكمل.
- CI: `.github/workflows/codeql.yml` (تحليل أمني ثابت للجافاسكريبت، مع كل push/PR وأسبوعيًا، للتقرير بس) و`.github/workflows/secrets-scan.yml` (gitleaks: بيفشل لو لقى مفتاح مسرّب في الكود أو التاريخ).

## v126
- الشات: تحميل رسائل أقدم بالسحب لفوق، بحث في الرسائل، رسالة مثبتة، قواعد قبل أول رسالة، فلتر كلمات وروابط، قفل مؤقت، كتم مؤقت، بلاغات في قسم منفصل عن الاقتراحات، تنبيه المنشن والرد، وجسر اختياري مع جروب تيليجرام. التفاصيل في README («أدوات الشات»).
- `tests/chat.test.mjs`: اختبارات لكل ما فوق (بتشتغل على `node:sqlite`).

## v125
- إشعارات الويب: إعادة محاولة تلقائية (مرتين) على 429 / 5xx / أخطاء الشبكة مع احترام `Retry-After`. `/admin/notify` بيرجّع كمان `failed`. (مسح الاشتراكات الميتة 404/410 كان موجود، والاختبارات بقت بتغطيه.)
- تقسيم `zestest/parts/core.js`: كود VAPID والإرسال وفحص عناوين الـ push اتنقل لـ `zestest/parts/push.js`.
- تقسيم `zestest/parts/bot/lang.js` (75KB): بقى ملف لكل لغة في `zestest/parts/bot/lang/`. اتقارنت نتيجة `t()` قبل وبعد لكل مفتاح ولكل لغة وطلعت متطابقة (الفرق الوحيد: مفتاح اسمه `constructor` كان بيرمي خطأ، دلوقتي بيرجّع اسمه).
- `/health` العام ماتغيّرش. تحذير `ALLOW_RAW_AUTH` بيوصل لتيليجرام الخاص (`configWarnings`).
- كاش الترجمة (`trc:`) لمنشورات القناة، 7 أيام، والفشل مبيتخزنش. والنسخة الاحتياطية بتتجاهله.
- شات الـ AI: حد يومي اختياري لكل شخص (`AI_USER_DAILY`). الافتراضي من غير حد زي ما كان.
- `POST /admin/cache/purge`: مسح يدوي لكاش الصفحات العامة (بيظهر في سجل الأدمن).
- سجل الأدمن: المسارات الكلمات العادية (`/admin/cache/purge`) بتفضل مقروءة، والـ ids بس بتتحوّل لـ `:id`.
- الصفحات: `fetchpriority="high"` لأول صورة ظاهرة في `about.html` و`screenshots.html`، و`preconnect` للـ API في `admin.html`.
- إصلاح: خطوتين في `ci.yml` (اللي اتضافوا في v124) كان اسمهم فيه `: ` من غير علامات تنصيص فالملف كله كان YAML غلط. اتصلّح، و`tools/check.py` بقى بيفحص كل YAML في `.github` (لو PyYAML متسطّب).
- CI: `lighthouse.yml` بيفشل تحت الحدود (وبيشتغل كل اثنين)، و`backup-restore-check.yml` الأسبوعي.
- اختبارات: `tests/v125.test.mjs` (إعادة محاولة الـ push وعدّاد `/admin/notify`، كاش الترجمة، الحد اليومي، مسح الكاش، ملفات اللغات، وتشغيل `restore-backup.mjs` كأمر حقيقي).
- اللي اتراجع ومتعملش: صور `width/height` و`loading=lazy` و`preconnect` كانت موجودة أصلًا في باقي الصفحات؛ ضغط الـ JPEG مبيوفرش (الملفات متظبطة)؛ تقسيم `style.css` وتصغير CSS/JS محتاج متصفح للتحقق البصري وأداة bundling.

## v124
- الجلسات: سقف لعدد الجلسات المفتوحة (الافتراضي 10، متغير `MAX_SESSIONS`)؛ تسجيل دخول جديد فوق الحد بيقفل أقدم جلسة بدل ما الجلسات تتراكم.
- 2FA: متغير `REQUIRE_2FA=1` اختياري. المالك يقدر يدخل لكن اللوحة بترد `403 2fa_setup_required` لحد ما يفعّل الـ 2FA (مسارات `/admin/2fa/*` شغّالة عشان يفعّله).
- سجل أفعال الأدمن: `zestest/admin-audit.js` بيسجّل آخر 200 تغيير ناجح (الوقت، method، المسار بدون ids، الدولة) من غير body ولا توكن ولا IP. القراءة `GET /admin/audit` (للمالك).
- Turnstile اختياري على نموذج الاقتراحات: `zestest/turnstile.js` + `TURNSTILE_SITEKEY` في `config.js` + `TURNSTILE_SECRET` في الـ Worker. مقفول افتراضيًا ومن غير أي تغيير في الـ CSP لحد ما تفعّله (الخطوات في README).
- README: قسم «تدوير الأسرار» (SESSION_SECRET / ADMIN_PASSWORD / TG_TOKEN / BACKUP_KEY / VAPID)، وقسم سجل الأدمن، وقسم Turnstile، وصفوف المتغيرات الجديدة.
- CI: `npm audit` بقى خطوتين: `high` للتقرير بس، و`critical` بتفشّل الـ pipeline (فمفيش نشر).
- اختبارات: `tests/v124.test.mjs` (سقف الجلسات، `REQUIRE_2FA`، سجل الأدمن، Turnstile، وحارس `innerHTML`: أي استخدام جديد لازم يتراجع ويتضاف للقايمة).
- مراجعة `innerHTML` (`fx.js` و`hub.js` و`suggest.js` و`ui.js`): كلها نصوص ثابتة من الكود، مفيهاش بيانات من الـ API ولا من الزائر، فمفيش تغيير مطلوب.
- ملاحظة: مع `suggest.js` لما Turnstile يكون شغّال بيتعمل reset للـ widget بعد كل إرسال.

## v123
- Worker: `GET /version` بيرجّع `{worker, version}`. الرقم بيتولّد في `zestest/version.js` من `build.py --bump`، و`build.py --check` بيفشل لو مش متطابق مع `?v=`.
- Worker: `/roms` و`/latest` و`/site` بقوا يرجعوا `ETag` ويردّوا `304` على `If-None-Match` (بما فيها `W/`). `roms.js` بقى يستخدم `cache:'no-cache'` عشان يستفيد منه.
- Worker: أي `429` من الـ rate limit بيرجع `Retry-After: 60` (والـ WebSocket كمان). قفل الدخول/2FA («too many attempts») من غير الهيدر لأن مدته مش معروفة.
- فحوصات: `tools/check.py` بيفشل لو `security.txt` فاضله أقل من 30 يوم على الانتهاء (وبيحذّر قبلها بـ 90 يوم).
- CI: خطوة `npm audit` للتقرير بس (`continue-on-error`)، فمبتوقفش النشر.
- `robots.txt`: اتشال `Disallow: /admin.html`. اللوحة محمية بـ noindex، وكان الـ Disallow بيمنع الزواحف من قراءة الـ noindex وبيعلن مكان اللوحة.
- README: قسم Rollback وقسم «نقاط عامة مفيدة» (`/version` والـ ETag والـ Retry-After).
- اختبارات: `tests/hardening.test.mjs` (`/version`، الـ ETag/304 وCORS، الـ Retry-After، وفحص Origin للشات: بدون Origin أو Origin غلط أو دومين مخصص).
- لينت: اتشالت 68 import غير مستخدمة وثلاث متغيرات ميتة (منهم ثابت `DEF_RULES` في `group.js`) فبقى `npm run lint` على **0 تحذيرات**، و`verify` والـ CI بقوا يستخدموا `lint:strict`.
- الشات: مقارنة الأسماء المحجوزة بقت تطوي الحروف المتشابهة (سيريلي/يوناني → لاتيني) والحروف المشكّلة وعريضة العرض، فـ «аdmin» (بحرف سيريلي) مبقاش يعدّي على إنه «admin». + اختبارات.
- صفحة `offline.html` بتعمل reload لوحدها لما النت يرجع.
- manifest: `prefer_related_applications: false` صريحة.
- الاقتراحات: حد يومي لكل IP (10 اقتراحات/يوم، `LIMITS.SUGGESTION_PER_IP_DAY`) بـ `429` و`Retry-After: 86400`. والنموذج بيعرض «اقتراحات كتير دلوقتي، جرّب بعد شوية» (مترجم للـ 8 لغات) وبيسيب النص زي ما هو.
- ترجمة: رسالة «Saved. It will be sent when you are back online.» كانت من غير ترجمة في كل اللغات، اتضافت.
- اختبارات: `tests/housekeeping.test.mjs` (آخر عنوان في CHANGELOG = `?v=`، ترجمة كل نص في `roms.js` و`suggest.js`، الـ ETag على `/site` و`/latest`، والحد اليومي).
- أدوات: `.github/pull_request_template.md`، وتجميع تحديثات Dependabot في PR أسبوعي واحد، وهوك `.githooks/pre-push` (بيشغّل `tools/check.py`).
- ملاحظة: أولوية «تفريغ طابور الاقتراحات لما النت يرجع» كانت موجودة أصلًا في `suggest.js` (مستمع `online`)، و`og:locale` موجود على كل الصفحات العامة.

## v122
- إصلاح: `roms.js` كان بيقرأ `size` قبل سطر `const size` (TDZ)، فكان بيرمي `ReferenceError` وقايمة إصدارات الروم تظهر دايمًا «Could not load the list». اتنقل سطر `size` فوق `meta`.
- اختبارات: `tests/roms.test.mjs` بيشغّل `roms.js` في DOM وهمي (من غير مكتبات): رسم القايمة، الـ badge، حالة الخطأ، الترجمة، وقايمة الأجهزة.
- لينت: قاعدة `no-use-before-define` (للقراءة في نفس الـ scope بس) بتمسك الباج ده. وكمان اتضافت globals ناقصة (`indexedDB` و`removeEventListener` و`ZQ`) كانت بتخلّي `npm run lint` يفشل بـ 5 أخطاء.
- ترجمة: نصوص نافذة الإصدارات اتنقلت من `roms.js` لملفات `i18n/*.json` (13 مفتاح لكل لغة)، فبقت متاحة بالـ 8 لغات (كانت en/ar/id/fa بس). `lang.js` بيوفّر `zt('English text')` للسكريبتات اللي بتبني DOM بنفسها.
- إعدادات: الجهاز الافتراضي في القايمة (`A235F`) بقى `DEVICE` في `config.js` بدل ما هو مكتوب جوّا `roms.js`.
- تنظيف: أنماط أزرار النسخ اتنقلت من `style.cssText` لكلاس `.rom-copy` في `style.css`.
- توثيق: README بيقول إن `REQUIRE_SECRETS` **متعلّق** في `wrangler.jsonc` (تصحيح لسطر v117 اللي قال إنه متفعّل، وv118 رجّعه متعلّق). فعّله بعد `SESSION_SECRET`.

## v121
- رقم النسخة اتزود (`--bump`) من غير تفاصيل متسجّلة في السجل ده.

## v120
- Quick-wins batch / دفعة تحسينات سريعة.
- SEO: `FAQPage` JSON-LD for the install FAQ, `max-image-preview:large` robots meta, `og:locale:alternate`, `humans.txt`.
- Accessibility: `aria-current="page"` on the active nav link, 44px touch targets on touch screens, `color-scheme` now `dark light`.
- PWA: manifest `dir` + screenshots, an "Install the app" hint from the second visit (dismissable, never when already installed), native Share button where the browser has one, offline page shows the last ROM version seen.
- ROM list: skeleton loader, "Try again" button, "New" badge (14 days), relative dates, copyable SHA256.
- Chat: links in messages are clickable (http/https only), optional sound, draft kept between visits, Report button (goes to the admin suggestions list).
- Admin: search box (press `/`) and CSV export for suggestions (cells starting with `=`, `+`, `-`, `@` are neutralised).
- Security: Telegram heads-up when the admin signs in from an IP not seen in the last 7 days (only a short hash + country is sent).
- Tooling: `tests/seo.test.mjs`, npm cache in CI, manual Lighthouse workflow, issue template for device bugs, `CONTRIBUTING.md`, `npm run release`.
- 404 page shows only the visitor's language. Manifest and `humans.txt` get their own cache rules in `_headers`.
- **After copying: run `python3 tools/build.py --bump` once.**

## v118
- إصلاح: `tools/build.py` مكانش بيتابع `i18n/admin/*.json` (رغم إن `.build-hashes.json` فيه الملفات دي)، فـ `npm run check` كان بيفشل. دلوقتي بيتابعها. **بعد ما تنسخ الملفات شغّل `python3 tools/build.py --bump` مرة واحدة وارفع `.build-hashes.json`.**
- أمان: كود 2FA المستخدم بقى بيتعلّم «مستخدم» بشكل atomic جوّا الـ Durable Object (`op: 'claim'` في `limiter.js` و`rlClaim`)، فطلبين متوازيين بنفس الكود مينفعش الاتنين ينجحوا. من غير الـ binding بيرجع للفحص القديم في KV.
- أمان: سطر `REQUIRE_SECRETS` اتضاف في `zestest/wrangler.jsonc` **متعلّق (commented)**. ضيف `SESSION_SECRET` الأول (`npx wrangler secret put SESSION_SECRET`، 32 حرف أو أكتر) وبعدها شيل الـ `//` وانشر.
- اختبارات: `tests/limiter.test.mjs` (claim)، `tests/auth.test.mjs` (نفس كود الـ 2FA مرتين في نفس اللحظة)، و`tests/html.test.mjs` (كل ملف لغة في `i18n/admin/` ليه نفس المفاتيح والـ `{placeholders}` زي `admin-lang.js`).

## v117
- إصلاح: مجلد الـ hook اسمه كان `.githook` والـ `package.json` و`.assetsignore` بيشاوروا على `.githooks`، فالـ pre-commit عمره ما اشتغل والمجلد كان بيتنشر علنًا. اتغيّر الاسم لـ `.githooks` والملف بقى executable.
- إصلاح: إضافة `.gitignore` (`node_modules` و`.wrangler` و`.dev.vars` و`.env`) و`.build-hashes.json` (متولّد من `build.py --bump`). من غيره `npm run check` كان بيفشل في الـ CI والنشر التلقائي مبيحصلش. **لازم تعمل commit للملفين.**
- أداء: `admin-lang.js` نزل من 67KB لـ 17KB. العربي والإنجليزي جوّاه، والـ 8 لغات التانية بتتحمّل عند الاختيار من `i18n/admin/<lang>.json` (لحد ما توصل بيظهر الإنجليزي). `build.py` بقى بيتابع الملفات دي برضه.
- `tests/html.test.mjs`: اختبار إن كل ملف لغة في `i18n/admin/` ليه نفس المفاتيح والـ `{placeholders}` زي الصفوف الأساسية.
- أمان: `REQUIRE_SECRETS=1` اتفعّل في `zestest/wrangler.jsonc`. **ضيف `SESSION_SECRET` الأول** (`npx wrangler secret put SESSION_SECRET`، 32 حرف أو أكتر) وإلا مش هتقدر تسجّل دخول للوحة. لو اتقفل عليك شيل السطر وانشر تاني.
- أمان: كود 2FA اللي اتستخدم بقى بيتعلّم «مستخدم» بشكل atomic جوّا الـ Durable Object (`op: 'claim'` في `limiter.js`)، فطلبين متوازيين بنفس الكود مينفعش الاتنين ينجحوا. من غير الـ binding بيرجع للفحص القديم في KV.
- اختبارات: 110 (كانت 105).

## v116
- أداء: ملفات `?v=N` بقت بتتقدم من كاش الـ service worker على طول من غير طلب شبكة للتحديث (محتواها مبيتغيرش من غير ما N يتغير). الملفات من غير `?v=` لسه بتتحدّث في الخلفية.
- أداء: كاش الـ runtime في `sw.js` بقى له حد أقصى 120 ملف، والأقدم بيتمسح، والملفات الأساسية (`PRE`) عمرها ما بتتمسح.
- `tests/sw.test.mjs`: اختبارات لمنطق الـ service worker في sandbox بكاش وهمي.
- `.githooks/pre-commit` (بيتفعّل من `npm install`): بيمنع الـ commit لو ملف js/css/i18n اتغيّر من غير `build.py --bump`.
- إضافة `.github/workflows/ci.yml`: فحص + lint + اختبارات على كل push وpull request، ونشر (الـ Worker ثم الموقع) على push لـ main لو `CLOUDFLARE_API_TOKEN` موجود في Secrets.
- إضافة `.gitignore` (`node_modules` و`.wrangler` و`.dev.vars` و`.env`).
- `.assetsignore`: ضفت `CHANGELOG.md` و`.githooks` و`.gitignore` و`eslint.config.mjs` عشان ماتتنشرش كملفات عامة على الموقع.
- أمان: الـ cron بيبعت تنبيه تيليجرام (مرة واحدة لكل مشكلة) لو `SESSION_SECRET` مش موجود أو أقصر من 32 حرف، أو `ADMIN_PASSWORD` أقصر من 12، أو فيه `BACKUP` من غير `BACKUP_KEY` (`monitor.js`). مفيش حاجة بتتوقف بسببه.
- أمان: متغير اختياري `REQUIRE_SECRETS=1` يمنع تسجيل الدخول لحد ما `SESSION_SECRET` يتضاف. مش مفعّل افتراضيًا عشان ما يقفلش عليك لو الـ secret مش موجود.
- `tests/config.test.mjs`: اختبارات للتنبيهات والوضع الصارم.
- إمكانية الوصول: رابط «تخطَّ إلى المحتوى» في `privacy` و`addons` و`offline` و`404`.
- تنظيف: حذف `og.png` و`logo.svg` (مفيش أي ملف بيشاور عليهم).
- PWA: الـ manifest بقى فيه `shortcuts` (الأجهزة المدعومة، التحميل، الشات) و`lang` و`categories`، واختبار بيتأكد إن كل مساراته موجودة.
- `tools/check.py` بقى بيطبع تحذير (من غير ما يفشل) لو لغة ناقصة ترجمات، و`python3 tools/check.py --i18n` بيطبع النصوص الناقصة. حاليًا العربي كامل (204) وباقي اللغات الـ 7 عندها 88 بس.
- أدوات: `.github/dependabot.yml` (تحديثات أسبوعية لحزم npm وإجراءات GitHub)، و`.nvmrc` (Node 20)، و`.editorconfig`، وأمر `npm run verify` (check + lint + test) و`deploy` بقى بيستخدمه.
- README: ملخص إنجليزي في أوله.
- `.assetsignore`: ضفت `.nvmrc` و`.editorconfig` عشان ماتتنشرش.

## v115
- إمكانية الوصول: حقلا الشات (الرسالة والاسم) بقى ليهم `aria-label`، وفيه ترجمة للـ 8 لغات.
- `lang.js` بقى يترجم `aria-label` زي ما بيترجم النص والـ placeholder (من نفس ملفات `i18n/`).
- اختبار جديد `tests/html.test.mjs`: بيفحص كل صفحات HTML (lang, title, h1 واحد, alt وأبعاد للصور, أسماء للأزرار والروابط والحقول, rel=noopener, الملفات الموجودة) وسلامة ملفات الترجمة.
- سكريبت `npm run lint:strict` (بيفشل حتى على التحذيرات) من غير ما يأثر على `deploy`.

## v114
- تنظيم: نقل صور المحتوى (لقطات الشاشة، صور المساهمين، `a23.webp`) من الجذر إلى `assets/img/` وتحديث الروابط في الصفحات و`fx.js` و`roms.js`.
- توثيق: قسم «شكل المجلدات» وشرح `config.js` و`.build-hashes.json` وقايمة `PRE` في README.
- إضافة `CHANGELOG.md`.

## v113
- آخر إصدار قبل بدء السجل ده.
