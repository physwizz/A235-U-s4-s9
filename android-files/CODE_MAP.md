# Code map

Where things live in `app/src/main/java/com/projectzest/files/`. The old `EasyN.kt` names were replaced by what each file holds (see the rename table at the end;
older PROGRESS entries still use the old names). A file `Area.kt` holds the logic (no UI, testable on a plain JVM), `AreaScreens.kt` the screens,
`AreaToolsTest.kt` (in `src/test`) the tests.

| File | Features (objects / classes) |
|---|---|
| `Fs.kt` | `Shell` (su pool, timeouts), `RootSession`, `Fs` (list, stat, read, write, permissions) |
| `Tools.kt` | `Archive` (zip / tar), `ExtractBudget` (archive-bomb limits), `Thumbs`, storage analysis, `tr()` |
| `FilesViewModel.kt` | all app state: folder, tabs, selection, settings, tool state |
| `Screens.kt`, `ToolScreens.kt`, `Editor.kt`, `ArchiveBrowser.kt` | browser, tools hub and tool screens, text editor, archive browser |
| `Speed.kt`, `Drag.kt`, `DragScreens.kt` | `DirDiskCache`, warm-on-touch, `Perf` timing, drag out |
| `Quick.kt` / `QuickScreens.kt` | reboot menu, props, ART, processes, kernel, thermal, display, security, crash logs, terminal guard |
| `Freeze.kt` | FreezeGroups, FsCheck, Integrity, ConfigShare |
| `Organize.kt` | Organize, Privacy audit, Selinux, BatteryInfo, BatchBackup |
| `RomTools.kt` | SysHash, RomAudit, ZipBuild, WriteStats |
| `RomVault.kt` | RomCompare, Vault, BootTime, Debloat, ChargeMon |
| `AppTools.kt` | GameSaves, HostsTool, AppOpsTool, BindMounts, ApkTools |
| `DeepClean.kt`, `QuickTiles.kt` | DeepClean, AutoSnap, FlashWizard, BootGuard, QuickTiles (TileServices) |
| `BootTweaks.kt`, `AppDataDb.kt` | PerfProfile, BootImg, SysApp, BootAnim, FontMod, AppData (SQLite) |
| `FloatMon.kt`, `FloatMonService.kt` | Saturation, FloatMon (overlay + foreground service) |
| `RootCenter.kt` | RootEnv, ModMgr, SuMgr, DenyList, RootLogs, Panic, SePolicy |
| `RootPrep.kt` | RootPrep, MagiskPatch |
| `SystemTools.kt`, `SystemToolsAndroid.kt` | RenameGuard, FileCmds, LogTail, PrivacyInfo, GameMode, NetUsage, WakeLocks, PrivateDns, Firewall, HiddenSettings, LowSpace, MigrationPack, ExtStorage, Adaptive |
| `CopyTools.kt`, `CopyToolsAndroid.kt` | ShizukuLogic, Names, Hash, JobControl, ConflictPlan, CopyEngine, JunkFinder, Reader, FontInfo |
| `Dupes.kt` | duplicate finder: size, then hash of the first 64 KB, then full hash only for what still matches |
| `NameIndex.kt` | SQLite name index for instant search, kept fresh by a file observer (screen in `ToolScreens.kt`) |
| `AuditChain.kt`, `AuditKey.kt` | hash-chained audit log (each line seals the previous one), HMAC key in the Keystore; `Audit` in `Tools.kt` writes and verifies |
| `ScheduledClean.kt` | WorkManager job for Organize / Deep clean every day or week, plus the `ScheduleCard` switch |
| `Panes.kt`, `Desktop.kt` | list + details side by side from 840 dp wide; keyboard shortcuts (`KeyMap`) and mouse right click |
| `UpdateVerify.kt` | signature check (ECDSA P-256) of a Companion zip that does not come from inside the APK; signing side: `tools/sign-companion.py` |
| `WebDav.kt`, `NetCreds.kt` | network storage foundation (not reachable yet): WebDAV client + parser, Keystore-sealed passwords. See `docs/NETWORK_STORAGE.md` |
| `ZileStyles.kt`, `DesignKit.kt`, `DesignPicker.kt`, `PaperTheme.kt`, `*Styles.kt` | the designs and the style pickers (header, chips, dock, menu, storage) |
| `HomeShortcuts.kt`, `ZileWidgets.kt`, `AppIcons.kt`, `ZileApp.kt`, `MainActivity.kt` | launcher shortcuts, home widgets, icon aliases, application start, activity |

Tests: `src/test` (plain JVM: `gradle :app:testDebugUnitTest`), `src/androidTest` (device: `gradle :app:connectedDebugAndroidTest`).
CI: `.github/workflows/files-ci.yml`. Baseline profile: `.github/workflows/files-baseline-profile.yml` (manual). Benchmarks on every PR: `files-benchmark.yml` (`ZileBenchmarks.kt`, limits in `benchmark-limits.json`). Lockfiles: `files-locks.yml` (manual).

## Why the big files are not split yet
`FilesViewModel` (about 100 state fields), the tool files and a second Gradle module (`:core` for `Fs` / `Shell` / `Tools`, `:app` for the UI)
are worth splitting, but a split touches almost every file and nothing here was built, so it should be done where `gradle assembleDebug`
can run after every step.

## Rename table (EasyN -> now)
Easy -> Freeze, Easy2 -> Organize, Easy3 -> RomTools, Easy4 -> RomVault, Easy5 -> AppTools, Easy6 -> DeepClean (Easy6Tiles -> QuickTiles),
Easy7 -> BootTweaks (Easy7Db -> AppDataDb), Easy8 -> FloatMon, Easy9 -> RootCenter, Easy10 -> RootPrep, Easy11 -> SystemTools, Easy12 -> CopyTools.
`*Screens`, `*Android` and `*ToolsTest` follow their base name.
