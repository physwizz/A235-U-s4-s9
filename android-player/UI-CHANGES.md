# ZPlayer UI — every design change so far

Copy these paths over your android-player module and rebuild.

## Kotlin
- Theme.kt — Aurora, light theme, Material You dynamic color, AMOLED glass
- Screens.kt — now playing, mini player, queue, library
- Art.kt — cover crossfade
- UiPolish.kt — waveform, spectrum, haptics, empty states
- Lyrics.kt — .lrc parser next to the audio file
- Store.kt — new settings
- MainActivity.kt — applies light + dynamic color on start

## Resources
- res/drawable/widget_bg.xml
- res/layout/widget_player.xml — larger art
- res/xml/player_widget_info.xml — taller widget
- res/values/strings.xml and values-ar/strings.xml — fuller gesture guide

## Included from earlier rounds
Theme polish, album-tint glow, larger play, tinted seek, mini progress + long-press menu + swipe up, queue swipe colors and index, pill tabs, skeleton, empty states, cover crossfade, title animation, waveform seek, spectrum, EQ chips, grouped search, haptics.

## This round
- Lyrics dialog when a matching .lrc sits beside the file
- Soft blur behind the cover on Android 12+
- Light theme and Dynamic color switches
- Car mode (larger controls)
- Album grid (toggle back to a list)
- Song filters: length and MP3 / lossless
- Home shortcuts: Favorites, Recently added, Most played
- Sleep countdown on the library header and on now playing
- Crossfade overlap + gapless switches
- Current queue row highlight animation
- Larger home-screen widget
- Gesture guide text covers the new gestures

Not included: a full Android Auto module (needs a separate automotive app) and extra notification actions (the system media notification already has play/skip).

## Navigation + menus round (bottom nav, sheets, settings search)
- NavLogic.kt (+ test/NavLogicTest.kt) — pure logic: which bottom item is selected, where each tap goes, swipe between library tabs
- BottomNav.kt — bottom bar: Home / Library / Playlists / Search (Aurora glass, RTL-safe, Role.Tab for TalkBack)
- HomeScreen.kt — new Home tab: shuffle all, Favorites / Recently played / Recently added / Most played tiles, cover shelves (tap = play from there)
- ActionSheet.kt — one bottom-sheet component for every menu (song menu, mini-player menu, Artists/Albums sort), filters sheet with pills
- Screens.kt — LibTab.HOME, LibState.libraryTab, mini-player long-press menu is a sheet now
- TrackLists.kt — song ⋮ menu is a sheet with cover + title header and icons
- LibraryScreen.kt — Folders is a pill inside Library (no more "More" dropdown); Playlists tab split into Smart lists / My playlists;
  Duplicates moved to Settings → Advanced; filters/sort sheet; settings search + Advanced card
- SettingsUi.kt — ToolRow + settings search helpers (Arabic-aware, same matcher as library search)
- MainActivity.kt — restores the last library tab for the bottom nav
- strings (en + ar): nav_*, tab_home, section_smart_lists, section_my_playlists, section_advanced, duplicates_sub, settings_search_hint,
  settings_no_results, see_all, filters_reset (tab_more removed)

Not built or run here (no Gradle/Kotlin in the sandbox): run `gradle :app:testDebugUnitTest :app:assembleDebug` before trusting it.

## Now Playing round (pages, gesture coach, shared cover, predictive back, contrast floor)
- NowPlayingPages.kt — pages beside the cover (Cover | Lyrics | Queue) with tappable page tabs, lyrics page (current line highlighted, tap a timed line to seek),
  queue page (tap = jump, "See all" opens the full queue), the one-time gesture coach card, `swipeToSkip` modifier
- NowPlayingScreen.kt — HorizontalPager for the pages; the lyrics dialog is gone (the Lyrics chip scrolls to the lyrics page);
  TalkBack custom actions on the cover (previous, next, ±10 s, volume up/down, favorite); volume −/+ buttons in Tools
- Gesture change: swipe next/previous moved from the cover to the SONG TITLE row (the cover now swipes between pages)
- Store.kt — `gestureHintSeen` (coach shows once, dismissed by tap or after 7 s)
- SharedCover.kt — shared-element transition of the cover between the mini player and Now Playing (SharedTransitionLayout)
- MainActivity.kt — PredictiveBackHandler on Now Playing (screen shrinks while you swipe back), `android:enableOnBackInvokedCallback`
  in the manifest, snackbar offset now accounts for the bottom nav, `onJump` wired to the queue page
- ColorContrast.kt (+ test/ColorContrastTest.kt) — WCAG contrast math; cover tints get a 3:1 floor against the current background
  (Art.kt) and the cover-colored background wash is toned down when it would drop text below 4.5:1 (Theme.kt)
- strings (en + ar): coach_*, np_page_cover, lyrics_none(_hint), a11y_rewind/forward/volume_up/volume_down; gestures_hint rewritten

Not built or run here (no Gradle/Kotlin in the sandbox): `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Polish round (RTL transport, back, filters, long-press, marquee, hint reset, queue search)
- NowPlayingScreen.kt — shuffle / previous / play / next / repeat row wrapped in `LayoutDirection.Ltr`, so the buttons keep their places in the Arabic UI
- MainActivity.kt — `BackHandler` for search: back closes the search and clears the text before leaving the library
- LibraryScreen.kt — playlist-name filter field is back on the Playlists tab (shows with 4+ playlists or while filtering); the filter never leaks into the song search;
  Settings → Advanced has "Show gesture hint again"
- BottomNav.kt — `snackBottomPad()` puts the Snackbar above the mini player and the bottom bar in every case (MainActivity uses it)
- TrackLists.kt — long-press on a song row opens the same bottom sheet as the ⋮ button (with haptic)
- UiPolish.kt / Screens.kt — marquee for long titles on Now Playing and the mini player, `TextDirection.Content` for mixed Arabic/English titles (`ContentDirStyle`, `titleMarquee()`)
- NowPlayingPages.kt — small search field on the queue page when the queue has 12+ songs; jumping from filtered results goes to the right queue index
- strings (en + ar): playlists_filter_hint, queue_search_hint, queue_search_none, gesture_hint_reset_title/sub/done

Not built or run here (no Gradle/Kotlin in the sandbox): `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Quick wins round
- Settings → Advanced: "Clear play history and counts" (with confirm) resets Recently played + Most played (`PlayCounts.clear()`)
- LibraryScreen.kt — pull-to-refresh (`PullToRefreshBox`) re-scans the library; empty search states (`NoResults`) with a Clear-search button on Songs / Artists / Albums / Folders;
  search shows "N songs · N artists · N albums" (n_artists / n_albums)
- TrackLists.kt — swipe a song row: toward the start = Play next, toward the end = Add to queue (row snaps back, haptic); the current song's title uses marquee, others stay ellipsized
- Screens.kt — `LibStateSaver`: tab, search text, filters and open detail survive rotation / Activity re-creation; `IconBtn(stateDesc = …)` for TalkBack
- NowPlayingScreen.kt — haptic on shuffle / previous / next / repeat; shuffle and repeat expose their state via `stateDescription` (on/off, repeat all/one) instead of changing the label
- QueueScreen.kt — haptic when a drag-reorder drops
- strings (en + ar): clear_play_data_*, no_results_for, clear_search, n_artists, n_albums, repeat, state_on, state_off

Not built or run here (no Gradle/Kotlin in the sandbox): `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Round 4 (12 quick wins)
- Undo (Snackbar) after deleting a playlist and after hiding a folder — `LibActions.showUndo`
- Playlists tab: sort chip (Name / Newest / Most songs, saved), swipe a playlist row: start = shuffle play, end = delete (with undo) — `SwipeActionRow`
- Fast-scroll bar from 25+ songs; section letters unify Arabic hamza/diacritics (`sectionLetter`)
- Song details: play count + last played (`PlayCounts.count/lastPlayed`)
- Long-press the title on Now Playing copies "title — artist"
- Haptic when swiping between library tabs
- Duration/format filters are remembered (`Settings.durFilter/fmtFilter`)
- Welcome card for the empty library / missing permission, with steps and an "Open app settings" button
- Marquee stops after 3 loops
- Theme: 4th option "System" (follows light/dark; `AuroraMode.followSystem`)

Not built or run here (no Gradle/Kotlin in the sandbox): `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Settings hub round (design A)
- LibraryScreen.kt — Settings opens on 4 category rows (with current-value summaries), Quick access switches (car mode, headset autoplay, mono)
  and Restore defaults; each category opens its own page; back returns to the hub first; search still shows matches from every section
- SettingsUi.kt — SettingsPage, HubRow, QuickRow; SettingsCard can hide its header
- strings (en + ar): settings_quick

Not built or run: `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Now Playing carousel (design G)
- Cover shows the edges of the previous/next covers; horizontal swipe on it skips tracks (lyrics/queue pages now open from the tabs)
- Centered title; Favorite / Next / Tools chips under the controls
- prevUpIndex (+ test), Playback.prevItem

Not built or run.

## Unified dock (mini player design B)
- Mini player and bottom nav share one floating rounded card; progress line sits between them; accent circle play button
- Detail pages (no bottom nav) keep the floating mini player

Not built or run.

## Home carousel (design A)
- HomeScreen.kt — Home tab rebuilt as design A: "Continue from here" carousel (centered cover, dimmed neighbors; tap = play/pause or play from that cover),
  title + artist under it, four round shortcuts (Favorites / Last played / Recently added / Most played), "Recently added" shelf with 112dp covers.
  The Shuffle-all chip and the Most-played / Recently-played shelves moved out of Home (shortcuts open the same lists; Shuffle all stays in the Songs header).
- `carouselIds` (+ test/HomeCarouselTest.kt) — pure logic: current song first, then history without duplicates, capped
- strings (en + ar): continue_here, home_last_played

Not built or run: `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Library design A (capsules + list)
From the design board "تصاميم ZPlayer - المكتبة والطابور", design A.
- LibraryDesignA.kt (new): `LibPill` (44dp capsule tabs), `DockSurface`, `songSortLabelRes`
- LibraryScreen.kt: header "المكتبة" with search + filters + a ⋮ menu (shuffle all / refresh / settings); capsule tabs; info row with the song count and a tappable "ترتيب: الاسم" that opens the filter sheet; dock surface #171A2C
- TrackLists.kt (`TrackRow`): 64dp rows, 48dp cover, "artist · duration" under the title, current song = tinted row + animated equalizer next to ⋮ (no divider lines, no cover overlay)
- The favorites / recent / most-played chip row on the Songs tab is gone (still in the Playlists tab)
- Test: LibraryDesignATest.kt
Not compiled in the sandbox (no Gradle / network): run `gradle :app:testDebugUnitTest` and `:app:assembleDebug` before release.

## Queue design A (now + next)
From the design board, design A "الآن + التالي".
- QueueDesignA.kt (new): `QueueNowCard` (72dp cover, play/pause, 4dp progress + times), `QueueNextHeader` ("التالي" + time left), `queueUpcomingStart`
- QueueScreen.kt: now card on top; list below shows only the upcoming songs (with shuffle on it still shows the whole queue, since queue order is not play order); 64dp rows, 44dp cover, duration, drag handle; save / shuffle rest / remove played moved to a ⋮ menu, clear stays visible; new `onToggle` parameter (wired in MainActivity)
- Removed from rows: the index number, the ✕ button (swipe left still removes) and the glass background
- Test: QueueDesignATest.kt
Not compiled in the sandbox: run `gradle :app:testDebugUnitTest` and `:app:assembleDebug`.

## Library / Settings polish
- Mini player fading marquee, themed queue menu, no progress-bar gap or stop dot
- Two-line titles, duplicate hints, jump to current song, multi-select, collapsing header and bottom nav
- List bottom padding measured from the dock
- Settings: one category card with short summaries, solid surfaces, aligned back arrow, edge-to-edge dialog window
- Styled (math / fullwidth) letters in tags shown as plain text
- Note: the overlapping crossfade listed in an earlier section is hidden in Settings (no CrossfadeEngine yet)

Not built or run: `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Per-page polish (Home / Songs / Playlists)
- Page title follows the selected bottom-nav item (Home / Library / Playlists / Search) instead of always "Library"
- Songs: Shuffle and Sort are labelled chips; the search field collapses to a slim bar once the keyboard is closed with an empty query (tap to expand); the jump-to-current button is smaller and centered so it no longer covers the row's title and ⋮
- Home: content aligned with the page title (4dp), "Recently added" uses a FiberNew icon, the cover title scrolls (marquee) instead of "…", titles use content-based text direction (Arabic with brackets no longer flips)
- Playlists: Shuffle on all smart lists, icon colours match Home, "New playlist" + "Import M3U" are one compact chip row above the user's playlists, empty-state hint
- Mini player: wider fade next to the play button so the next loop of a marquee title never shows under it
Not built or run: `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Now Playing / Queue / Lyrics / EQ / Settings polish
- Now Playing: removed the duplicate ±10 and volume tools from the Tools sheet (gestures + TalkBack actions cover them); A–B labels moved to strings.xml; volume % while dragging is 20sp; the ±10 flash icon has a content description
- Lyrics: "Import lyrics file" button in the empty state (stored privately per song, checked first by `loadLyrics`); auto-scroll waits 4s after the user drags; lyric lines use content-based text direction
- Queue: one shared row (`QueueRowInfo`) for the Now Playing queue page and the full Queue screen; queue search is debounced (180ms) and single-pass
- EQ: band labels 12sp, band row can grow with font scale
- Settings: the Sleep / Gestures tips moved to the end of the Advanced card
Not built or run: `gradle :app:testDebugUnitTest :app:assembleDebug`.

## Review fixes round
- Store.kt — playlists keys moved to `pl_index` + `plx_<name>` (old `pl_names` format migrated once; a playlist called "names" no longer wipes the index). `LongFormPositions.save` scans prefs only for new files
- Art.kt — cover cache and `produceState` keys use the uri, not the id (external files all have id -1)
- CrossfadeLogic.kt (+ test) and `crossfadeOverlap` removed: nothing implemented them
- WaveformExtractor.kt — skipped in battery saver, 1.5 s delay before decoding, background thread priority; max length 15 min
- PlayerService.kt — custom commands (favorite / shuffle / repeat) only for trusted controllers
- LibraryScreen.kt — search is debounced (180 ms); artist/album/folder groupings computed once per library load

Not built or run (no Gradle/Kotlin in the sandbox): `gradle :app:testDebugUnitTest :app:assembleDebug`.

- Launcher icon: Z made of equalizer bars on the Aurora dark background (ic_launcher_background / foreground / monochrome)

## تشطيب (Dec 2026)

- **الخطوط:** `ZestType.kt` فيه `ZestSize` (caption 12 / body 14 / title 16 / section 18 / display 24) و`ZestSpace` و`ZestFontFamily`. كل `fontSize` مكتوب بإيد اتبدّل بالسلّم ده، والثيم بياخد الخط من `zestTypography`. لخط عربي مميز: حط ملفات في `res/font` وغيّر `ZestFontFamily`.
- **شاشة التشغيل العريضة (>= 720dp):** الغلاف جنب أدوات التحكم (`coverPart` / `controlsPart` في `NowPlayingScreen.kt`). المكتبة في العريض بتتوسّط بعرض أقصى ~880dp.
- **القوايم:** عناوين حروف ثابتة (`stickyHeader`) في تاب الأغاني لما الترتيب بالعنوان/الفنان، وشريط سحب سريع في الفنانين والألبومات، و`animateItem` في الأغاني والمفضّلة وقوايم التشغيل.
- **الرسائل:** `ZestMsg` (Snack.kt) بدل Toast، و"تراجع" عند الحذف من المفضّلة ومن القايمة (الطابور كان عنده تراجع قبل كده).
- **الحركة:** `rememberReduceMotion()` (Motion.kt): الطيف والـ equalizer والأسطوانة الدوّارة والثيم المتحرك بيقفوا مع "إزالة الأنيميشن" ووضع توفير الطاقة.
- **اللمس:** مقبض ترتيب الطابور وألوان الثيم 48dp، و× حذف الـ preset في الـ EQ بقى 32dp.
- **التباين:** `PalettesContrastTest` بيتأكد إن الـ 5 ثيمات مقروءة في الداكن/AMOLED/الفاتح وعلى زرار التشغيل.
