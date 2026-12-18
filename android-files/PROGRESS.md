# Progress (progress-9) - all files written, NOT built or run yet

## Done
- Fs.kt, Tools.kt (incl. Viewers.formatJson), FilesViewModel.kt, MainActivity.kt, manifest, strings (en + ar), unit tests
- Screens.kt: browser, selection and every dialog (permissions, info, text viewer, diff, tour)
- Editor.kt: save through diff, discard confirmation, JSON format, XML / floating_feature check, encoding picker,
  go to line, find / replace, syntax colouring
- ToolScreens.kt: SubScreen + hub, terminal, storage analysis, search in files, recent, trash, audit log, mounts,
  system files, device info, apps, logcat, modules / boot scripts, snapshots + partition dumps, settings, image viewer
- README.md
- progress-9: Quick.kt (QuickSys helpers + parsers + CommandGuard), QuickScreens.kt (9 new tool screens), hub tiles, terminal guard,
  QuickToolsTest.kt. Shared helpers in ToolScreens.kt (toolOp, ToolFrame, Confirm, Note, NeedRoot, Mono) changed from private to internal.

## Next step
- Run `gradle :app:assembleDebug` and `gradle :app:testDebugUnitTest` and fix whatever the compiler reports
  (nothing has been compiled yet, so expect a few small errors).
- Then try each new tool on the A23 once: Display tools (countdown revert), Reboot menu (Download mode), Processes, Crash logs.

## progress-10 (roadmap ideas 39, 49, 58, 74 - the "easy" ones) - NOT compiled yet
- Easy.kt (FreezeGroups, FsCheck, Integrity, ConfigShare), EasyScreens.kt (FreezeScreen, FsckScreen), EasyToolsTest.kt
- Hub tiles Sub.FREEZE / Sub.FSCK, Widevine rows inside Security status, config share buttons in Settings
- Check on the A23: fsck.f2fs / e2fsck exist in the ROM and `--dry-run` is accepted by its fsck.f2fs; blkid exists (otherwise fs type shows ?)

## progress-11 (roadmap ideas 69, 71, 11, 19, 12) - NOT compiled yet
- Easy2.kt (Organize, Privacy, Selinux, BatteryInfo, BatchBackup), Easy2Screens.kt, Easy2ToolsTest.kt; Sub.ORGANIZE / PRIVACY / SELINUX / BATTERY / BATCH + hub tiles
- Check on the A23: which charge-limit node exists (charge_control_end_threshold or batt_full_capacity) and that it is kept; avc lines appear in `logcat -b all`


## progress-12 (roadmap ideas 24, 34, 50, 22, 42 - the quickest remaining ones) - NOT compiled yet
- Easy3.kt (SysHash, RomAudit, ZipBuild, WriteStats), Easy3Screens.kt, Easy3ToolsTest.kt; Sub.HASHCHECK / ROMAUDIT / ZIPBUILD / WRITERS + hub tiles; baseline + watched paths saved in FilesViewModel
- Check on the A23: Magisk app installs the generated module zip (module.prop + system/...); toybox `find` accepts `-perm -4000` / `-0002`; /proc/PID/io is readable as root
- The recovery zip uses a shell-script update-binary: test it in TWRP on a spare device before trusting it

## progress-13 (roadmap ideas 23, 70, 33, 1, 75 part) - NOT compiled yet
- Easy4.kt (RomCompare, Vault, BootTime, Debloat, ChargeMon), Easy4Screens.kt, Easy4ToolsTest.kt; Sub.ROMCMP / VAULT / BOOTTIME / DEBLOAT / CHARGEMON + hub tiles; saved boot runs in FilesViewModel
- Check on the A23: dmesg still has the early `init:` lines (else Boot time shows "no init lines"); the debloat package names exist on One UI; current_now units on the charging monitor
- Idea 75 is only half done: live current / voltage is in, the SurfaceFlinger saturation control is still open

## progress-14 (roadmap ideas 20, 2, 5, 44, 53 - the quickest remaining ones) - NOT compiled yet
- Easy5.kt (GameSaves, HostsTool, AppOpsTool, BindMounts, ApkTools), Easy5Screens.kt, Easy5ToolsTest.kt; Sub.GAMESAVES / HOSTS / APPOPS / BINDS / APKTOOLS + hub tiles; hostsOff / hostsAllow / binds saved in FilesViewModel
- Not built: zipalign (needs a bundled binary); game saves cover /data/data only, not Android/data
- Check on the A23: `appops get` output format (WAKE_LOCK: allow); bind-mounting /system/etc/hosts works (and survives reboot through service.d); `cmd deviceidle whitelist +pkg`; pm path is readable without root for APK extraction
- Hosts and bind mounts write boot scripts to /data/adb/service.d: test in a way that you can still boot (remove the script from recovery if a bad bind breaks boot)

## progress-14 (roadmap ideas 20, 2, 5, 44, 53 - the quickest remaining ones) - NOT compiled yet
- Easy5.kt (GameSaves, HostsTool, AppOpsTool, BindMounts, ApkTools), Easy5Screens.kt, Easy5ToolsTest.kt; Sub.GAMESAVES / HOSTS / APPOPS / BINDS / APKTOOLS + hub tiles; hostsOff / hostsAllow / binds saved in FilesViewModel
- Not built: zipalign (needs a bundled binary); game saves cover /data/data only, not Android/data
- Check on the A23: `appops get` output format (WAKE_LOCK: allow); bind-mounting /system/etc/hosts works and survives reboot through service.d; `cmd deviceidle whitelist +pkg`; pm path is readable without root for APK extraction
- Hosts and bind mounts write boot scripts to /data/adb/service.d: if a bad bind breaks boot, remove the script from recovery

## progress-15 (roadmap ideas 28, 10, 72, 9, 27 - the quickest remaining ones) - NOT compiled yet
- Easy6.kt (DeepClean, AutoSnap, FlashWizard, BootGuard, QuickTiles), Easy6Screens.kt, Easy6Tiles.kt (3 TileService classes), Easy6ToolsTest.kt; Sub.CLEAN / WIZARD / BOOTGUARD / TILES + hub tiles; res/drawable/ic_tile.xml; 3 <service> entries in the manifest
- Idea 10 is hooked into the editor save and the permanent delete (FilesViewModel); undo button + on/off switch live in the Audit log screen. Only editor saves and permanent deletes snapshot: chmod, rename and terminal commands do not
- Not built: nothing skipped, but the deep cleaner is best effort (files in use are ignored) and big-file / duplicate cleaning just links to Storage analysis
- Check on the A23: tiles appear in the Quick Settings edit list and a risky command shows the confirm dialog; `ls -1td /data/adb/modules/*/` order; post-fs-data.d scripts run on this Magisk / KernelSU; /data/anr and /data/tombstones are readable as root; fstrim exists
- Boot guard writes to post-fs-data.d (runs early and blocks boot): test with limit 2 and a harmless dummy module before trusting it

## progress-16 (roadmap ideas 4, 64, 48, 21, 17) - Android screens NOT compiled yet
- Easy7.kt (PerfProfile, BootImg, SysApp, BootAnim, FontMod, AppData: pure logic), Easy7Db.kt (SQLite session), Easy7Screens.kt, Easy7ToolsTest.kt (34 tests, passed on a plain JVM with a stub JUnit)
- Sub.PERF / BOOTIMG / SYSAPP / BOOTANIM / APPDATA + hub tiles
- Not built: 18 and 68 (need NanoHTTPD / jcifs-ng, no network here), 55 floating monitor, 75 saturation part
- Check on the A23: scaling_available_frequencies exists (else any value in the hw range is accepted); /proc/sys/vm writes; boot.img of the A23 (header v4? ramdisk may be in vendor_boot, then "no ramdisk" is shown); the Magisk module installs; Write back on a test app's database first
- Boot-time profile writes /data/adb/service.d/zest-perf.sh: remove it from recovery if a profile misbehaves

## progress-17 (roadmap ideas 75 rest, 55) - Android screens NOT compiled yet
- Easy8.kt (Saturation, FloatMon: pure logic, compiled and 13 tests passed on a plain JVM), FloatMonService.kt (overlay + foreground service), Easy8Screens.kt, Easy8ToolsTest.kt; Sub.SATURATION / FLOATMON + hub tiles
- Manifest: SYSTEM_ALERT_WINDOW, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, POST_NOTIFICATIONS, <service FloatMonService specialUse>
- Not built: 18 and 68 (need NanoHTTPD / jcifs-ng, no network here)
- Check on the A23: `service call SurfaceFlinger 1022 f 1.5` changes colours on One UI (some ROMs ignore it); the overlay shows after allowing "Display over other apps"; FPS shows a number for a game (layer name from `dumpsys SurfaceFlinger --list`); CPU needs root because /proc/stat is blocked for apps
- Saturation boot script writes /data/adb/service.d/zest-saturation.sh: remove it from the screen or recovery if colours look wrong after reboot

## progress-18 - rename + remembered root
- App name is now Zile (app_name en/ar, welcome, title, README, module author). Package id stays com.projectzest.files so it still updates over the old install. Boot-script comment markers keep "Zest Files" on purpose (code parses them, old scripts stay readable).
- Root mode is remembered ("rootOn" in the state prefs): it comes back by itself at app start, silently. Turning it off with the switch stays off. If "protect root" is on, it still asks for authentication and is not restored automatically.
- Android side not compiled yet. Check: Magisk/KernelSU grants once with "Remember" ticked; the first su call after install shows the grant prompt once.

## progress-19 - speed: slow menus and folders (3 changes) - Android side NOT compiled yet
- Why it was slow: every root command started its own `su` process (the superuser daemon checks the app each time), and a root folder listing ran one `stat` process per file. App size has nothing to do with it.
- 1. Folder listing (`Fs.list`, root mode): one `find ... -exec stat {} +` (a few batched calls) instead of one process per file; symlinks to folders are found by a second small `find`. If this ROM's find / stat cannot do it, the old per-file script runs once and is used from then on (`fastList` flag). Parser: `Fs.parseFastList` (FastListTest).
- 2. Persistent su: `Shell.run(cmd, root = true)` now goes through up to 3 long-lived `su` shells (`RootSession` in Fs.kt). Each command is wrapped in `sh -c '...' </dev/null` and ends with a marker line that carries the exit code, so `cd`, `exit` or a command that reads stdin cannot hurt the session. Until the first root answer only 1 session is started (one superuser prompt). `Shell.cancel()` kills the running sessions (the next call starts a fresh one). Plain `sh` commands are unchanged. Tests: ShellSessionTest runs the same protocol against `sh`.
- 3. Parallel and cached: `Shell.runAll(...)` and `Shell.both(a, b)` run independent reads at the same time (Display tools: `wm density` + `wm size`; Security status: getprop + getenforce, and Widevine at the same time; Device info). `PropCache` keeps the `getprop` output for 30 s (refresh button and a successful `setprop` drop it). Device info no longer runs one `getprop` per key.
- Check on the A23: Magisk / KernelSU shows the grant prompt once and the app then keeps a `su` child (`ps -A | grep su`) instead of starting new ones; a root folder with 500+ files (/system/app, /data/app) opens fast; Cancel on a long command (Storage analysis) still stops it and the next command works; Reboot menu and Soft reboot still work (the shell dies with the phone, that is normal); toybox `find -exec ... +` exists (otherwise the slow listing is used and nothing is lost).
- Not done on purpose: Temperatures still reads each zone with `cat` in a loop (small, runs once per 3 s) and Privacy audit still queries PackageManager app by app.

## progress-20 - designs E, F, G added (Settings > Design now has 7 looks) - NOT compiled yet
- ZileStyles.kt: PASTEL (E, light + dark, rounded), BRUTAL (F, light only, square corners, black outlines, heavy type), FOREST (G, dark only, rounded). New `lightOnly` flag on ZileStyle; MainActivity ignores the theme choice for light-only looks; the Settings note covers both cases; the design chips row scrolls sideways.
- Colours come from the HTML mockups in Zile-designs.zip (E-Pastel / F-Brutal / G-Forest). Fonts are not bundled, so Brutal / Forest / Pastel use system sans + monospace instead of Cairo / Almarai / Readex Pro.
- Check on the A23: Brutal shows black outlines on cards (StorageCard uses outlineVariant); dialogs and chips look right with 0dp corners; Forest status-bar icons are light.

## progress-21 - designs H..N added (14 looks in total) - NOT compiled yet
- ZileStyles.kt: OCEAN (H), SUNSET (I), MONO (J), ROSE (L) in light + dark; NEON (K) and AMOLED (M) dark only; RETRO (N) light only. Colour schemes are built by `softLight` / `softDark` helpers. These seven have no HTML mockups: the palettes are my own, tell me what to change.

## progress-22 - designs O..U added (21 looks in total) - NOT compiled yet
- ZileStyles.kt: MIDNIGHT (O), VOLCANO (T), GALAXY (U) dark only; MOCHA (P), LIME (Q), SLATE (R), CANDY (S) light + dark. Same helpers as progress-21, no mockups: palettes are my own.

## progress-23 - designs V..AJ added (36 looks in total) - NOT compiled yet
- ZileStyles.kt: CHERRY, PLUM, JADE, ROYAL, ICE, CORAL, OLIVE, STEEL, CHALK, HACKER, CITRUS, ARCTIC, DENIM, WINE, MINT. Royal and Ice are light only; Chalk, Hacker, Arctic and Wine dark only; the rest light + dark. Palettes were generated from one hue plus one accent hue per design (no mockups), so tweak the hex values if any look off.

## progress-24 - designs AK..AX added (50 looks in total) - NOT compiled yet
- ZileStyles.kt: SAND, LILAC, LAGOON, INDIGO, ORCHID, HONEY (light + dark); CRIMSON, GRAPHITE, MOSS, COBALT, AURORA (dark only); CLOUD, SAKURA, DUNE (light only). Graphite and Cloud use a very low surface saturation (near neutral grey). Generated from one hue + one accent per design, no mockups.
- Settings > Design: the chips now wrap into rows of 3 (was one scrolling row) because 50 chips in a row is unusable. Check that 3 chips fit the width of the A23 at 100% font size; lower to 2 per row if not.

## progress-25 - design picker screen - NOT compiled yet
- DesignPicker.kt: `StylePreview` (a mini drawing of a design in its own colours and corner shapes), `DesignPickerScreen` (2-column grid, filters All / Light / Dark / Rounded / Sharp, chosen design first with a check mark, dark / light tag, tapping applies it at once) and `DesignEntryRow` (the single row in Settings that shows the current design and opens the picker).
- New `Sub.DESIGNS`; its back arrow and the system back go to Settings, not the tools hub. The chip rows in Settings > Design are gone.
- Check on the A23: the grid scrolls smoothly with 50 previews; previews of dark-only designs look right while the app is in a light design; the Brutal preview shows its black outline.

## progress-26 - Zile Companion Magisk module (module-zile-companion/, zile-companion.zip) - NOT tested on a device
- Module: grant.sh (pm grant READ_LOGS / WRITE_SECURE_SETTINGS / DUMP / PACKAGE_USAGE_STATS / POST_NOTIFICATIONS; appops MANAGE_EXTERNAL_STORAGE, REQUEST_INSTALL_PACKAGES, SYSTEM_ALERT_WINDOW, GET_USAGE_STATS, RUN_IN_BACKGROUND, WAKE_LOCK, START_FOREGROUND; Doze whitelist; standby bucket active), service.sh (waits for boot, runs grant.sh), action.sh (Action button runs it again), post-fs-data.sh (only creates the /data/adb script folders), uninstall.sh (removes the log). No /system changes, no sepolicy.rule.
- Manifest now declares READ_LOGS, WRITE_SECURE_SETTINGS, DUMP, PACKAGE_USAGE_STATS (pm grant only works for permissions the app declares). Needs a rebuild of the APK.
- Check on the A23: pm grant of READ_LOGS survives a reboot; log shows "0 failed" (if some appop name fails on One UI, the log says which); Zile still has no Doze limits after a reboot.

## progress-18 (root centre: status, module manager, superuser, DenyList, logs, emergency, live SELinux) - NOT compiled yet
- Easy9.kt (pure logic: RootEnv, ModMgr, SuMgr, DenyList, RootLogs, Panic, SePolicy), Easy9Screens.kt (7 screens), Easy9ToolsTest.kt (~50 tests, not run: no Kotlin compiler where this was written)
- Sub.ROOTSTATUS / MODMGR / SUMGR / DENYLIST / ROOTLOGS / PANIC / SEPOLICY + hub tiles; `app/src/main/assets/zile-companion.zip` is a copy of module-zile-companion (re-zip it when the module changes)
- The shell scripts of module list, emergency, restore, rescue and live SELinux were run on a fake /data/adb tree with a fake magiskpolicy (apply, keep, timer revert, rejected rule, manual revert, missing binary all behave)
- Check on the phone: `magisk --sqlite` output is `col=val|col=val`; `magisk --denylist ls` prints `pkg|process`; `magisk --install-module` / `ksud module install` / `apd module install` work from the app's su; the `logs` table columns (from_uid, package_name, command, action, time); `magiskpolicy --load FILE --live` really reloads the snapshot (this is what the auto-undo relies on, so test it with a harmless rule first); /cache/.disable_magisk is honoured by your Magisk
- Not built on purpose: editing the KernelSU / APatch root list and umount list (kernel interface, no shell command), per-module log of installs beyond the saved text in ZestFiles/modlogs

## progress-19 (drag and drop out of the app) - NOT compiled yet
- Drag.kt (DragOut: pure `plan()` + `clipOf()` that builds a content:// ClipData with FileProvider), DragScreens.kt (`Modifier.fileDragOut`, on top of Compose `dragAndDropSource`), DragOutTest.kt (10 tests, not run: no Kotlin compiler where this was written)
- Gesture: long press still selects; the drag starts only when the finger then moves past the touch slop. Dragging a selected row takes the whole selection, an unselected row goes alone. Flags `DRAG_FLAG_GLOBAL | DRAG_FLAG_GLOBAL_URI_READ`, API 24+ only (the modifier is not applied below that)
- Screens.kt: `SwipeRow` is no longer taken out of the tree while selecting, only switched off (`enabled = !selecting`); otherwise the row is recreated under the finger on the first long press and the gesture is lost
- Root mode: files are copied to `cache/drag/<n>/<name>` on the touch thread, so the total is capped at 32 MB (and 30 files)
- Check on the phone: `dragAndDropSource` / `DragAndDropTransferData` signatures for Compose BOM 2024.10.01 (the opt-in is there in case they are still experimental); that the drop lands in WhatsApp / Chrome in split screen; that a first long press with swipe gestures turned on still starts the drag; that the other app can read the dropped file

## progress-27 - Root prep (device check + backup) and boot image patching - NOT compiled, NOT tested on a device
- Easy10.kt: `RootPrep` (facts via getprop/uname, partitions via root, init_boot vs boot, GKI check, bootloader, Samsung/Odin, flash steps, image check, backup with SHA-256 compare, single-file tar for Odin) and `MagiskPatch` (plan from the user's Magisk APK, extract, run Magisk's own boot_patch.sh from /data/local/tmp as root, validate result, kit export for a PC with adb).
- Easy10Screens.kt: Sub.ROOTPREP, Sub.BOOTPATCH + hub tiles. Easy10ToolsTest.kt (9 tests, not run: no Kotlin compiler where this was written). The tar header logic was checked against GNU tar.
- Nothing of Magisk is bundled. Zile never flashes. Without root, Android 10+ cannot run magiskboot from the app folder: use "Export kit" and run it from a PC with adb.
- Check on the phone: boot_patch.sh finds its files with `sh ./boot_patch.sh ./stock.img` from /data/local/tmp/zile-patch for your Magisk version (v27/v28 layouts); output is new-boot.img; /dev/block/by-name path and `sha256sum` exist under su; Odin accepts the .tar with boot.img / init_boot.img inside.

## progress-28 - layouts, grouped Tools hub with search, root health check - NOT compiled, NOT tested on a device
- ZileLayouts.kt: 4 layout families (GRID / LIST / DENSE / BENTO) chosen per design by `layoutOf()`. Used by the Tools hub, the file rows and the top bar of every tool screen (`ToolFrame`).
- Tools hub: search box + 5 groups (Basics, Files and cleanup, System and device, Root centre, Logs). Group is decided in `hubCat()`; unknown tools fall into System.
- RootHealth.kt (+ RootHealthTest.kt, 6 tests): Sub.HEALTH tile "Root health check". One root script, pure `evaluate()` turns it into OK / WARN / BAD / INFO rows: uid 0, KernelSU / Magisk / APatch, boot finished, SELinux, verified boot, Zile Companion (installed, disabled, last log line), all-files, READ_LOGS, WRITE_SECURE_SETTINGS, Doze whitelist. "Copy report" included.
- Check on the phone: the `dumpsys package ... grep -c 'READ_LOGS: granted=true'` lines match your Android version; the Bento top bar looks right under the status bar; the hub grid headers span the full width in all 4 layouts.

## progress-29 - 10 home-screen widgets - NOT compiled, NOT tested on a device
- ZileWidgets.kt (plain RemoteViews, no new library): Storage, Battery, Memory, Device (uptime), Root health (shows the last result of the in-app Root health check, never runs root itself), Quick tools (6 buttons), and 1x1 shortcuts Terminal / Root health / Trash / Reboot menu (opens the in-app menu, does not reboot).
- Tap opens Zile on the matching tool: MainActivity.handleIntent reads the "tool" extra (a `Sub` name). Layouts in res/layout/widget_*.xml, provider files in res/xml/widget_*.xml, colours widget_* in values and values-night (follow the system dark mode, not the in-app design).
- Android refreshes widgets about every 30 minutes at most. WidgetTextTest.kt (4 tests, not run).
- Check on the phone: all 10 appear in the widget picker with their descriptions; the stat card looks right at 2x1 and 4x2; emoji glyphs render on One UI; a tap while the app is already open switches to the tool; the Root widget updates right after running Root health check.

## progress-30 - eleventh batch (17 ideas) - PARTLY WRITTEN, NOT WIRED, NOT COMPILED
- Written: Easy11.kt (pure logic: RenameGuard, FileCmds, LogTail, PrivacyInfo, GameMode, NetUsage, WakeLocks, PrivateDns, Firewall, HiddenSettings, LowSpace, MigrationPack + QR text, ExtStorage, Adaptive), Easy11Android.kt (NetworkStatsManager, Private DNS IO + Quick Settings tile, 15-minute JobService for low-space and data-limit alerts, QR bitmap via zxing), Easy11Screens.kt (Game mode, Data usage, Wake locks, Private DNS, Firewall screens).
- NOT done yet: screens for Hidden settings editor, Migration (+QR), USB/SD, Live tail, Privacy page; Sub enum entries (GAMEMODE, NETUSAGE, WAKELOCKS, PRIVDNS, FIREWALL, HIDDENSET, MIGRATE, EXTSTORAGE, LOGTAIL, PRIVACYPAGE) + toolTitle / SubScreen / hub tiles / hubCat; rename extension warning and "copy as commands" / "follow live" menu items in Screens.kt; low-space switch in Settings; adaptive grid columns; manifest (RECEIVE_BOOT_COMPLETED, ZileWatchJob with BIND_JOB_SERVICE, PrivateDnsTile); build.gradle dependency com.google.zxing:core:3.5.3; Watch.schedule() call at app start; Easy11ToolsTest.kt.
- The project will NOT build until the enum entries and the missing pieces are added (Easy11Screens references Sub.GAMEMODE etc.). FPS in the floating monitor already existed (FloatMon).

## progress-31 - eleventh batch finished and wired - NOT compiled, NOT tested on a device
- Screens written in Easy11Screens.kt: Hidden settings editor, Move to a new phone (file + QR), USB OTG and SD cards, Follow a file live, Privacy page, low-space switch (in Settings).
- Wired: 10 Sub entries (GAMEMODE, NETUSAGE, WAKELOCKS, PRIVDNS, FIREWALL, HIDDENSET, MIGRATE, EXTSTORAGE, LOGTAIL, PRIVACYPAGE), toolTitle, SubScreen, hub tiles, hubCat.
- File menu: "Copy as commands" and "Follow live"; rename asks before changing the extension.
- Adaptive hub / bento columns (hubCols) for landscape and tablets.
- Manifest: RECEIVE_BOOT_COMPLETED, ZileWatchJob, PrivateDnsTile. build.gradle: com.google.zxing:core:3.5.3. MainActivity arms Watch.schedule() at start.
- Easy11ToolsTest.kt added (not run). Fixed two compile errors in Easy11Screens (Mono call, missing import).
- Imported firewall rules are re-matched by package name (app ids differ between phones). Imported packs are cleaned part by part (MigrationPack.cleanExtras).
- Next: `gradle :app:assembleDebug :app:testDebugUnitTest` and fix what the compiler reports.

## progress-32 - 12 top bar designs with a switch in Settings - NOT compiled, NOT tested on a device
- HeaderStyles.kt: `HeaderStyle` (CLASSIC = the old bar, A-L = the 12 mockups: compact, big title, floating pill, search in the bar, breadcrumb, card with storage, centered round buttons, side stripe, no bar, icons in a pill, two bars, folder card), `HeaderData`, `ZileHeader()`, and the picker (`HeaderStyleDialog` with a small live drawing of each bar, `HeaderStyleRow`).
- Settings > Design > "Top bar" (under Tools layout). Remembered in the "header" preference; included in the config export / import. Default is CLASSIC, so nothing changes until you pick one.
- Screens.kt: the real menu was moved into `menuBox` so the classic TopAppBar and all new bars share it. Search / root / back / menu behave exactly as before; styles D, G, L only change how they look. L's chips cycle sort (name, size, date) and switch list / grid.
- Check on the phone: each style under the status bar (insets), root mode colours (red tint) on every style, long folder names are cut with an ellipsis, the Breadcrumb in style E scrolls to the end, tapping the search field in D opens the normal search box.

## progress-33 - 12 chip row designs with a switch in Settings - NOT compiled, NOT tested on a device
- ChipStyles.kt: `ChipStyle` (CLASSIC = the old Material filter chips, 1-12 = the mockups: thin outline, filled, underline tabs, connected segmented bar, squared with check, icons, active grows with a dot, colour dot per type, bright outline, text only with separators, tiles with icon on top, file counts), `ChipItem`, `ChipsRow()`, and the picker (`ChipStyleDialog` with sample chips, `ChipStyleRow`).
- Settings > Design > "Chips" (under Top bar). Remembered in the "chips" preference and included in the config export / import. Default is CLASSIC.
- Screens.kt: the places row (Storage / Downloads / favorites / root paths) and the file-type row both use `ChipsRow`. Clicking, selection and root paths work as before.
- FilesViewModel.catCount(c): number of files of a type in the current folder, used by style 12 (hidden files follow the "show hidden" switch).
- Check on the phone: style 4 scrolls inside its border, style 3 underline lines up with the text, style 11 tiles height is the same in both rows, counts update after changing folder, long favorite names do not stretch a chip.

## progress-34 - twelfth batch wired (transfers queue, name clashes, junk finder, Shizuku, CBZ / PDF / font viewer) - NOT compiled, NOT tested on a device
- Easy12Android.kt: `ShizukuBridge` (status, permission, uid, shell line through Shizuku via the private `newProcess`, kept by proguard), `Transfers` (one-at-a-time queue: COPY / MOVE / ZIP; plain jobs use CopyEngine with .zile-part files and SHA-256 check from 8 MB; root / Shizuku jobs run one shell command per item, replace = copy to .zile-part then swap), `TransferService` (dataSync foreground service, progress notification with Pause / Resume / Cancel, tap opens Sub.QUEUE, summary when the queue ends, stops cleanly on the Android 15 time limit).
- Easy12Screens.kt: Transfers screen, name clash dialog (Replace / Skip / Keep both / Merge folders + "Apply to all"), Junk finder (empty folders, broken links, zero-byte files, leftovers of removed apps in Android/data|obb|media with sizes; permanent delete after a confirm, audit logged), Shizuku page (status + Allow / Open Shizuku + small Android/data browser with "copy to Download/Zile" and paste), full-screen viewer for CBZ (pager), PDF (PdfRenderer) and TTF/OTF (names, glyph count, samples in Latin and Arabic).
- FilesViewModel: paste() -> pasteInto() asks clashes first, then queues; root mode = ROOT, Android/data|obb on 11+ with Shizuku ready = SHIZUKU. Zip (not root) is queued too; tar.gz and root compress keep the old path. openItem opens .cbz/.pdf/.ttf/.otf in the viewer.
- Wired: Sub.QUEUE / JUNK / SHIZUKU (title, SubScreen, hub tiles, hubCat), ConflictDialog + ReaderOverlay in FilesScreen, manifest (FOREGROUND_SERVICE_DATA_SYNC, TransferService, ShizukuProvider enabled only on API 24+ via @bool/shizuku_on, overrideLibrary for minSdk 23), gradle dev.rikka.shizuku:api + provider 13.1.5.
- Check on the phone: Shizuku `newProcess` still answers on your Shizuku version; notification buttons pause / cancel a big copy; a cancelled copy leaves no .zile-part; the hash check catches a bad SD card; a PDF with a password shows the error text instead of crashing; Arabic sample shapes correctly in an Arabic font.
- Next: `gradle :app:assembleDebug :app:testDebugUnitTest` (GitHub Actions "Build Admin APK") and fix what the compiler reports.

## progress-35 - 4 quick extras - NOT compiled, NOT tested on a device
- Transfers badge: `TransfersBadge` sits before the ⋮ menu in every top bar style while jobs run (count, 99+), tap opens Sub.QUEUE.
- Viewer remembers the last page per file (prefs "reader", key = original path, so root-mode cache copies keep it too) and has a "page / total" button that opens "Go to page" (CBZ pager and PDF list).
- Settings: "Check copies with a hash" switch under the low-space alert (TransferPrefs.K_VERIFY in the Watch prefs, on by default). Off = CopyEngine runs with verify = false.
- Viewer rotation lock button (SCREEN_ORIENTATION_LOCKED); the activity's previous orientation comes back when the viewer closes.
- Check on the phone: badge does not squeeze the round menu button of top bar style G; last page survives closing the app; rotation lock holds in landscape.

## progress-36 - confirm before cancelling a big transfer - NOT compiled
- Transfers screen: Cancel on a running / paused job that is 50% or more asks first (Confirm dialog with the percent). Below 50%, waiting jobs and the notification button cancel at once.

## progress-37 - design pass (no language / RTL work) - NOT compiled, NOT tested on a device
- DesignKit.kt (new): `Semantic` (one danger colour for every theme, applied in `ZestFilesTheme`), `Accent` (11 accent colours that re-colour primary / secondary on top of ANY non-dynamic theme) + `AccentRow` (dots in Settings > Design), `FileKind` / `kindColor` (same colour per file type in every theme), `EmptyState` / `EmptyScreen`, `DisplayFont`.
- Themes: the picker now opens on **12 main designs** (Paper, Clean, Bento, Pastel, Terminal, Amoled, Midnight, Forest, Ocean, Mocha, Slate, Mono). The other 38 are still there behind "All (incl. old)", so saved choices keep working. Paper stays the default. Accent is saved as pref `accent` (also in the settings export / import).
- File icons: coloured by kind (image, video, audio, document, archive, APK, code); folders stay in the theme's primary; on a selected tile the icon uses onPrimary. Tab close "x" has a bigger hit area.
- Tools hub: first group "Pinned and recent" (pinned tools, then the last opened) in the grid / list / dense / bento / compact layouts; long-press to pin now works in those layouts too; press-down scale + a tick on pin; one `RootPill` everywhere instead of mixed "root" texts; a one-time tip ("long-press to pin") stored as pref `hubtip`.
- Empty states with an icon and a hint: empty folder, trash, recent, search results, content search, no matching tool.
- Tour is 3 steps with a dot indicator (was 6). `Confirm` gives a tick when you press OK.
- Launcher icon: adaptive icon (cream folder + teal Z) with a monochrome layer for themed icons (Android 13+); the old PNGs stay as the fallback for API 23-25.
- Titles in Paper use `DisplayFont.family`: system serif by default. To use a real font put `res/font/display_serif.ttf` (Newsreader or Fraunces, both OFL) in the project; it is found by name at start-up, the build works without it.
- DesignKitTest.kt: WCAG contrast for accents, file-kind colours and the danger colour (same numbers as the checks done when the palette was made).
- Already there and left alone: predictive back (`enableOnBackInvokedCallback`), cross-fade between screens, press-scale on file tiles, selection haptics, 48dp header buttons, Tools hub categories / search / layouts.
- Not done: screenshot tests (Paparazzi needs a build and network), a bundled font file (no network here), RTL / Arabic fonts / line height (left out on purpose).
- Check on the phone: Paper titles still look right with the serif from `DisplayFont`; accent dots in every main theme (light + dark); the pinned group does not push the first category too far down; adaptive icon in round and squircle masks; themed icon colour.

## progress-38 - calmer design - NOT compiled, NOT tested
- 3 designs, 2 top bars, 2 chip rows (old saved choices fall back).
- Corners 8/14/22, spacing snapped to 4/8/12/16/24 where matched.
- Tools hub: Logs before Root / Boot / System.
- Optional UI font: res/font/arabic_ui.ttf.

## progress-39 - interaction polish - NOT compiled, NOT tested
- Selection bar (copy, cut, share, delete, more) + bottom sheet; paste in New menu.
- Storage card opens analysis; no row dividers; folder slide; rounded icons; category icons; undo line on 4 root confirmations.

## progress-40 - identity and comfort - NOT compiled, NOT tested
- PaperFolder, brand mark on empty states, Android 12+ splash, transfer strip, image preview on thumbnail tap, equal bar buttons, 48dp tab close, smaller meta text.

## progress-41 - small elegance fixes - NOT compiled, NOT tested
- Check circle on the icon, middle-cut names (list rows), verb buttons on 4 confirmations, tabular digits.
- Not done: settings cards, alignment pass.

## progress-42 - comfort settings - NOT compiled, NOT tested
- Focus mode switch, compact spacing, timed dark, transfer haptics (Android 11+).
- Not done: onboarding, alternate icons, folder covers, new properties sheet.

## progress-43 - alternate app icons - NOT compiled, NOT tested on a device
- Settings > Design group has a new row "App icon" (AppIconEntryRow) that opens `Sub.APPICON` (AppIconScreen): 20 launcher icons in a 2-column grid with a check on the current one.
- Icons: Classic (the old blue Z, default), Paper, Midnight, Sunset, Forest, Terminal, Folder, Minimal, Neon, Ocean.
- How: AndroidManifest.xml has activity-aliases (.IconClassic ... .IconDusk) with the LAUNCHER filter; MainActivity no longer has it. Only IconClassic is `enabled="true"`. `AppIcons.set()` enables the chosen alias first, then disables the other 19 (DONT_KILL_APP). `AppIcons.current()` reads the state from PackageManager, so nothing extra is saved in prefs.
- Resources per new icon: `drawable/ic_a_<name>_fg.xml` + `_mono.xml` (themed icon, Android 13+), `mipmap-anydpi-v26/ic_launcher_a_<name>.xml`, `mipmap-nodpi/ic_launcher_a_<name>.png` (API 23-25), colour `ic_a_<name>_bg` in values/colors.xml.
- AppIconsTest.kt: keys/aliases unique, manifest has all 10 aliases, only Classic enabled, MainActivity is not a launcher entry.
- Known Android behaviour: some launchers close the app for a moment when the icon changes; a shortcut pinned to the old icon disappears (the old alias is disabled); App info in system Settings keeps showing the Classic icon (application-level icon).
- Check on the phone: each of the 10 icons shows in the drawer and on the home screen; switching back to Classic works; themed icon in Android 13+; legacy PNG on API 23-25.

- Update: 10 more icons, all blue: Royal, Sky, Navy, Cobalt, Diamond, Stripes, Orbit, Shield, Bolt, Dusk (20 icons in total, 20 `<activity-alias>` in the manifest).

## progress-44 - archives in root mode - NOT compiled, NOT tested on a device
- Problem: with root mode on, zip / 7z (and other archives) would not open. `Fs.prepareForOpen` copied the file into the app cache with a root `cp`, so the copy belonged to root with a root SELinux label and Zile itself could not read it (EACCES in `ZipFile` / `SevenZFile`).
- Fix: the copy now goes to its own folder `cache/open/<hash of path>/<name>`, is `chown`ed to the app uid, `chmod 600`, and `restorecon`ed. A stale copy can no longer be picked up; the file name keeps its extension.
- Extract in root mode: `Fs.copyOutCmd` copies with `cp -r` and gives the new files the owner of the destination folder (was `cp -a`, which left the app's uid on everything), then `restorecon`.
- `ArcReader.sevenZ`: the `RandomAccessFile` is closed if `SevenZFile` fails to open.
- Check on the phone (root mode on): open a .zip, a .7z and a .tar.gz from /sdcard and from a protected folder; extract all and extract selected into /sdcard and into a folder under /data/local/tmp; owner of the extracted files matches the folder.

## progress-45 - smaller storage tiles, hide the chip rows - NOT compiled, NOT tested on a device
- StoragePanel: when there are two or more tiles (internal + SD / USB) the text is one line, "56 GB of 109 GB" (used 18sp, total 12sp), with less padding, so the tiles are shorter. A single tile looks as before.
- Two new switches in Settings > Home page: "Hide the quick places row" (`hidePlaceChips`) and "Hide the file type row" (`hideTypeChips`). Both are saved with the other settings and included in settings export / import. The older switches (unpin storage & download, unpin root folders) are still there; the new one hides the whole row.
- Check on the phone: two tiles with long numbers ("109 GB", "1000 GB") do not cut off the text; both switches hide / show their row at once; a hidden file-type row means no category filter, so turn it back on to filter.

## progress-46 - /data/data empty in root mode - NOT compiled, NOT tested on a device
- Cause being fixed: since Android 11 an app's mount namespace shows only its own folder in /data/data. `startRootSession` accepted the first `su` launcher that answered `uid=0`, so a su that ignored `--mount-master` still won and root looked like it worked while /data/data showed one or two entries.
- Now a launcher only wins when its shell is in init's mount namespace (`readlink /proc/self/ns/mnt` equals `/proc/1/ns/mnt`). Added `su -M` after `su --mount-master`. If none reaches the global namespace the first launcher that gives root is used, as before, and `Shell.globalNs` is false (true when checked and global, null before the first root command).
- Check on the phone: root mode on, open /data/data: many package folders. If it is still nearly empty, note which su (Magisk / KernelSU / APatch) and its "mount namespace mode" setting.

## progress-47 - small UI-thread savings - NOT compiled, NOT tested on a device
- `ZestFilesTheme`: colour scheme and typography are `remember`ed (keys: design, dark, dynamic colour, accent), so they are not rebuilt on every recomposition of the root. The bar-style / full-screen code moved from `SideEffect` to `DisposableEffect(dark, fullScreen, fullNav)`: it no longer re-runs `enableEdgeToEdge` and a window-attributes relayout each time anything above recomposes.
- `relDate` (file rows): the day edges (today / yesterday / tomorrow / start of year) are computed once a minute instead of three `Calendar.getInstance()` per row.
- Check on the phone: switching theme / accent / dynamic colour / full screen still updates the bars at once; "Today / Yesterday / date" labels unchanged around midnight and for files dated in the future.
- `selItems` in the file screen: not recomputed on every recomposition any more (`remember(rows, selection)`, empty list when nothing is selected).
- `ZileStyle.of(key)`: hash lookup instead of scanning every design with string compares; it runs for each visible file row on every recomposition.
- Apps list (tools): the search / system filter is `remember`ed instead of re-filtering every app on each recomposition.
- ZileStyleLookupTest.kt: `ZileStyle.of` returns the first design with a key (as before the map) and PAPER for unknown keys.

## progress-48 - floating dock with no band behind it - NOT compiled, NOT tested on a device
- Before: the dock lived in the Scaffold's `bottomBar`, so the Scaffold reserved a strip for it and the list was cut above a dark band.
- Now (`Screens.kt`): for the floating dock styles (everything except `FULL`), when nothing is selected and the clipboard is empty, the dock is drawn in a `Box` over the content (`floatDock`). The content column no longer takes the bottom inset, so the list runs to the bottom of the screen and scrolls under the dock; there is no background behind the dock.
- The last rows are not hidden: `dockPad` (96dp + navigation bar) is the bottom `contentPadding` of the list, the grid and the bento grid.
- The transfer strip moves into the same overlay, just above the dock; the snackbar is lifted by `dockPad`.
- Unchanged: the selection bar, the paste bar and the `FULL` dock style still use the bottom bar.
- Check on the phone: each dock style in Settings (Classic, Labels, Indicator, Glass, Outline, Mini, gradient one in the screenshot); last file in list / grid / bento is reachable; a running copy shows above the dock; snackbar (e.g. "Copied") is not behind the dock; selecting files swaps the dock for the selection bar and back; gesture navigation and 3-button navigation.
- Floating dock hides while you scroll down and comes back when you scroll up (`AnimatedVisibility` on `headerVisible`, the same signal that hides the header; it stays while the + menu is open, and a new folder shows it again). The transfer strip stays visible. Check on the phone: scroll down / up, open the + menu, open another folder.

## progress-49 - speed, safety and CI round - NOT compiled, NOT tested on a device
- Speed: `catCount` is one pass for all chips (`catCounts` derived state); `Shell.runAll` / `both` use one shared daemon pool; thumbnails decode on `Dispatchers.IO.limitedParallelism(3..6)`; `ZileApp` warms the `state` / `comfort` preference files on a background thread.
- Build: no `abiFilters` (no native code), `resourceConfigurations` en + ar, configuration cache, `-PzileReports` writes the Compose compiler reports, baseline profile run also visits a second folder and scrolls the home list.
- Safety: `ExtractBudget` limits every extraction (zip, 7z, tar) to 200 000 entries and to the free space of the destination (at most 32 GB); listings stop at 200 000 entries. `commons-compress` 1.21 -> 1.26.2 with core library desugaring (java.nio.file on Android below 8). Check on the phone: open and extract a .zip, .7z, .tar.gz, .tar.xz; on a very old phone that 7z still opens (it needs API 24).
- Root commands: `Shell.run(cmd, root, timeoutMs)` and `runStream(cmd, timeoutMs, ...)` stop a command that runs too long (its `su` shell is killed, the pool starts another) and return code `Shell.TIMED_OUT`. Folder listings use 90 s, the folder time check 15 s; copy, tar, backups and the terminal have no limit.
- Language: `tr()` reads `LangState.tick`, which `MainActivity.onConfigurationChanged` bumps, so texts follow a language change without recreating the screen.
- Shortcuts: long-press on the launcher icon shows "last folder" and "last tool" (`HomeShortcuts.refreshDynamic`).
- Tests: `DirDiskCacheTest`, `ArchiveLimitsTest`, two more `FastListTest` cases, two timeout cases in `ShellSessionTest`; `src/androidTest/LaunchSmokeTest` starts the app and cycles through every design.
- CI: `files-ci.yml` (unit tests, lint, release build with Compose reports, APK size limit `ZILE_APK_LIMIT`, default 30 MB). Dependabot also watches `android-files` (Gradle).
- Not done: splitting `FilesViewModel`, a `:core` Gradle module, renaming the `EasyN` files (see CODE_MAP.md for what each holds).

## progress-50 - the 13-point list: what was already there, what was finished - NOT compiled, NOT tested on a device
Checked one by one against the code. Only pure JVM code could be run here (no Android SDK, no network): `UpdateVerifyTest` (11 tests) and `AuditChainTest` (12 tests) pass with the Kotlin 2.0.21 compiler; the signing script and the Kotlin check were run against each other on the real `zile-companion.zip`; `check-benchmark.py` was run on made-up results (pass, limit exceeded, renamed test).
- 1 StrictMode: already in `ZileApp.enableStrictMode()` (debug builds only, disk + network on the main thread, leaked closeables / activities).
- 2 Macrobenchmark in CI: NEW. `baselineprofile/.../ZileBenchmarks.kt` (`startupCold` with `StartupTimingMetric`, `scrollFolder` with `FrameTimingMetric`, `CompilationMode.Partial`), `benchmark-limits.json`, `tools/check-benchmark.py` (fails on a limit or on a missing metric), `.github/workflows/files-benchmark.yml` (every PR that touches android-files). `files-baseline-profile.yml` now runs only `ZileProfile`. The limits are first guesses for a shared emulator: tune them after 3-4 runs on main.
- 3 LeakCanary: already there (`debugImplementation`, `app/build.gradle.kts`).
- 4 Name index: already there (`NameIndex.kt`, search screen in `ToolScreens.kt`).
- 5 Duplicates: already there (`Dupes.kt`, used by the junk finder in `Tools.kt`).
- 6 Network storage: still foundation only (`WebDav.kt`, `NetCreds.kt`, no UI, no INTERNET permission, no SFTP / SMB library). `docs/NETWORK_STORAGE.md` NEW: it was referenced from both files but did not exist; it lists what is missing and the security rules.
- 7 Scheduled clean: already there (`ScheduledClean.kt`, `ScheduleCard` on the Organize and Deep clean screens).
- 8 Two panes: already there (`Panes.kt`, from 840 dp wide, used by `Screens.kt`).
- 9 Mouse and keyboard: already there (`Desktop.kt`, `KeyMap`, right click on all four row types).
- 10 Audit chain: already there (`AuditChain.kt`, `AuditKey.kt`, verdict shown in the audit screen).
- 11 Update check: NEW `UpdateVerify.kt`. A zip that claims to be the Companion and does not come from inside the APK must carry `META-INF/zile.sig` (ECDSA P-256 over the names and SHA-256 of every other entry); checked in `ModMgrScreen.stage()` before the root manager sees it, refusals go to the audit log. Fails closed: `PUBLIC_KEY_B64` is empty, so until you run `tools/make-update-key.sh` and paste the public key in, only the button "Update Zile Companion" (zip inside the APK) works. Sign a release with `tools/sign-companion.py IN.zip KEY.pem OUT.zip --update-json zile-companion-update.json` (also writes `sha256` and `size` into the json). LIMIT: the Magisk app that follows `updateJson` downloads and installs by itself and cannot be made to check this signature. For full protection remove `updateJson` from `module.prop` and update through Zile.
- 12 Reproducible build: `dependencyLocking` was already in `build.gradle.kts`, but no `gradle.lockfile` exists yet (needs a machine with the SDK and network). NEW `.github/workflows/files-locks.yml` (manual) writes them as an artifact; commit them next to each module. Not done here: `pluginManagement` plugin versions are pinned in the file but not locked.
- 13 Permissions and privacy: already there (`PrivacyPageScreen`: why each permission is there, "no internet access" computed from the manifest). A Play Store declaration text for QUERY_ALL_PACKAGES / MANAGE_EXTERNAL_STORAGE / REQUEST_INSTALL_PACKAGES is not written.
- Also: `CODE_MAP.md` has rows for the files that were missing from it.
- Check first on the phone / in Android Studio: `gradle :app:testDebugUnitTest` (UpdateVerifyTest, the rest of the suite), then `gradle :app:assembleDebug`. Companion: with a key set, a signed zip picked from storage installs; the same zip with one byte changed is refused with "signature does not match".

## progress-51 - follow-up round (renames, TalkBack, store files) - NOT compiled, NOT tested on a device
- Renamed the `EasyN` files (and their tests) to what they hold: see the rename table at the end of CODE_MAP.md. 40 files; references in kdoc and CODE_MAP updated. Facade class names changed (`Easy6ScreensKt` -> `DeepCleanScreensKt`, ...): nothing in baseline-prof.txt or proguard-rules.pro used them. Older PROGRESS entries keep the old names.
- TalkBack: 16 icon-only buttons had no content description (clear, refresh, copy, back, previous / next, previous / next match, more options, open folder). They now read a text in English / Arabic through `tr()`.
- Store files: `fastlane/metadata/android/{en-US,ar}` (title, short and full description) and `docs/STORE_LISTING.md` (what to upload, answers for the Play permission forms, the privacy-policy gap, the Play-build question for READ_LOGS / WRITE_SECURE_SETTINGS / DUMP / PACKAGE_USAGE_STATS).
- NOT done: first real build and test run, committing the lockfiles, the signing key (it must be made on your machine), benchmark limits (need real runs), splitting FilesViewModel / the `:core` module (too risky to do without a compiler; see CODE_MAP.md).
