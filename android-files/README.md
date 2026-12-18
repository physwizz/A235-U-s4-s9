# Zile

A small file manager for Android written in Kotlin + Jetpack Compose (Material 3), with an optional **root mode**.

## Features
**Browsing**
- Tabs, list or grid view with image / video thumbnails, search, sort, filter by type, show/hide hidden files
- Swipe gestures, colour tags, notes, favourites, locked folders, recent files
- Remembers the last folder, sort order and view settings

**File operations**
- Copy, cut, paste, rename, bulk rename with a template preview, new folder / file, symlinks
- Safe delete: items go to an in-app trash with an **Undo** button; double confirmation inside system paths
- Zip / tar.gz compress and extract, browse archive contents
- Share and open-with, compare two files (line diff) or two folders

**Properties and permissions**
- Extended info: size (folders measured with `du`), SHA-256, MD5, timestamps / inode, SELinux context, EXIF, personal note
- Permissions dialog: `chmod` grid (read / write / execute, setuid / setgid / sticky, octal field), `chown` user:group, SELinux context with `chcon` / `restorecon`, optional recursive apply

**Viewers and editor**
- Hex, strings, APK info and a filterable text viewer
- Text editor for config files (`build.prop`, `.xml`, `.sh`, `.conf`, `.json` ...) up to 1 MB
- Every save shows a **diff first** and only writes after you confirm; a `name.bak` copy is kept
- JSON formatting keeps numbers, escapes and key order exactly as written
- XML check, with extra checks for Samsung `floating_feature` files (duplicate, empty or oddly named keys)

**Quick tools** (Tools hub)
- **Reboot menu**: reboot, soft reboot (Android only), restart System UI, recovery, bootloader, Samsung Download mode, power off
- **System properties**: searchable `getprop` list; `setprop` with a read-back check (read-only `ro.*` is blocked with a clear message)
- **ART and cache**: optimize all apps (`speed-profile` / `speed`), reset compiled code, background dexopt, clear every app cache
- **Processes**: sorted by memory, stop / force stop / lower priority (PID 0 and 1 are never touched)
- **Kernel**: filterable `dmesg` and `lsmod`
- **Temperatures**: every thermal zone plus the battery, refreshed every 3 s, hot values in red
- **Display tools**: density, resolution and animation speed with a 15 s "keep this setting?" countdown that reverts on its own
- **Security status**: verified boot, bootloader lock, dm-verity, SELinux, build keys, Knox warranty bit, encryption, patch level (read-only)
- **Crash logs**: ANR, tombstones and dropbox crashes with a short summary on top of the full text
- **Auto-organize rules**: "every pdf / docx in Download goes to Documents"; each rule shows a preview of the files first, and name clashes become `name (1).ext`
- **Privacy audit**: apps that hold background location, microphone, camera, SMS, call log or contacts, with a risk score and a *Revoke* button (root)
- **SELinux viewer**: groups avc denials from logcat / dmesg, explains each one, copies the matching `allow` line, and switches enforcing / permissive (root)
- **Battery health**: level, cycles, voltage, current, temperature and capacity vs design; a charge-limit field appears when the kernel has a known limit node (root, may reset on reboot)
- **Batch app backup**: tick many apps, back up their data and base APK into `Download/ZestBackups/<time>`, restore a whole set later (root)
- **App freeze groups**: save a group of apps (games, banking...) and freeze / unfreeze all of it with one tap (`pm disable-user` / `pm enable`); critical system apps and Zile itself are never frozen
- **Filesystem check**: lists partitions with their type, mount state and mount options; read-only `e2fsck` / `fsck.f2fs` / `fsck.fat` check, and repair only for partitions that are not in use (re-checked right before running)
- **Security and integrity**: Widevine level (L1 / L3), version and HDCP on top of the existing boot, bootloader and SELinux status
- **Share config**: share, copy or save your aliases, saved scripts and freeze groups as one JSON file; the other person imports it with *Merge* or *Replace* (scripts are saved, never run)
- **System integrity check**: saves a SHA-256 baseline of build.prop, hosts, init.rc, sepolicy and your own paths, then shows what changed, is new or went missing (optional root)
- **ROM security auditor**: setuid / setgid files, world-writable files and folders, `ro.debuggable`, `ro.secure`, test-keys, unlocked bootloader and permissive SELinux, ranked high / warning / info, copyable report
- **Flashable zip and Magisk module**: pick files (or `source -> target`), get a systemless Magisk module or a recovery zip with a self-contained installer script; names and paths are checked before the zip is created; saved in `ZestFiles`
- **Top storage writers** (root): bytes written per app from `/proc/PID/io`, either since each process started or measured over 60 s with a "per day at this speed" estimate
- **ROM version compare**: makes a hash manifest of a folder (this ROM's `/system`, or an unpacked ROM) and compares two manifests: changed, added and removed files, copyable report
- **Encrypted vault**: AES-256-GCM with a PBKDF2 key from your password (never stored); files, or folders zipped first; wrong password or tampering is detected, the original is never deleted
- **Boot time analyzer** (root): when boot finished and the slowest init commands from the kernel log; save a run and compare the next boot against it
- **Samsung debloater** (root): known One UI packages grouped safe / caution / do-not-touch, disable selected ones (`pm disable-user`), restore each one, and a note of what was disabled is saved in `ZestFiles`
- **Charging monitor**: live current, voltage and watts every second with peak and average (the display-colour part of the idea is not built)
- **Terminal guard**: warns (and asks to confirm) before `rm -rf` on a system or storage root, `dd` to a partition, `mkfs`, `setenforce 0`, `remount,rw`, writes into system partitions, reboot and fork bombs
- **Performance profiles** (root): CPU governor and min / max frequency per cluster, swappiness, vfs_cache_pressure and I/O scheduler; every value is checked against the lists the kernel offers; three presets built from your phone, your own profiles, apply now or at every boot (`service.d`); ZRAM is shown only
- **boot.img viewer**: header v0 to v4, kernel / ramdisk sizes, cmdline, then the ramdisk (gzip, lz4 or plain cpio) unpacked in memory: browse `init*.rc`, `fstab*`, props; save a copy to compare. Read only; xz / bzip2 ramdisks are not supported yet
- **App to system app** (root to flash): pick an app, get a systemless Magisk module with `priv-app` (or `app`) plus a generated `privapp-permissions` file so Android 9+ still boots
- **Boot animation and fonts**: checks `desc.txt` and the frames, fixes a zip that is compressed (must be stored), animated preview, systemless module to `/product/media` or `/system/media`; font module replaces one installed Roboto / GoogleSans file (Samsung warned)
- **App data browser** (root): `/data/data/<pkg>` databases open from a copy, tables paged 100 rows, edit a cell, then *Write back* stops the app, keeps a backup in `ZestFiles/AppDataBackups`, drops stale WAL files and restores owner / SELinux; shared_prefs open in the XML editor

- **Root centre** (Magisk / KernelSU / APatch)
  - **Root status**: which manager and version, whether `su` is in PATH, SELinux mode, Zygisk and DenyList state, module counts, and a list of what looks wrong with the fix for each (Zygisk off but a module needs it, DenyList on without Zygisk, Zile itself in the DenyList, permissive SELinux, old Magisk ...)
  - **Module manager**: switch on / off, delete (sets the `remove` flag, so uninstall.sh runs at the next boot; undo until you reboot), install a zip from inside Zile with the manager's own installer (zip checked first: needs `module.prop` with a valid id, no `..` paths), browse a module's files (tap a text file to open the editor), module log, run `action.sh`, install / update the bundled **Zile Companion** module
  - **Superuser manager** (Magisk): apps that asked for root, allow / deny / forget, give root to an app (always confirmed); Zile's own entry is locked. KernelSU and APatch keep this list in the kernel, so only their own manager app can change it
  - **DenyList** (Magisk): list, add, remove, turn enforcing on / off, warns when Zygisk is off or Zile itself is listed
  - **Root logs**: Magisk su log (who asked for root, command, allowed or denied) and the manager's own log (Magisk logcat tag; `dmesg` lines for KernelSU / APatch)
  - **Emergency button**: turns off every module (and optionally the boot scripts) in one press, remembers exactly what was on and can turn back only that; writes `zile-rescue.sh` to `ZestFiles` and `/data/adb` to run from recovery or adb if the phone will not boot (`hard` as an argument also creates Magisk's disable file)
  - **Live SELinux rules** (dangerous): `magiskpolicy --live` for one rule (or an audit2allow line), behind a confirm dialog that names risky permissions; a snapshot of the running policy is taken first and loaded back by a timer in root's shell after 30 / 60 / 120 s unless you press *Keep*. No wildcards. Nothing survives a reboot

**Root mode** (shield icon): browse `/`, `/data`, `/system`; every operation runs through `su`, edits keep the file's owner / permissions, and every change is written to the audit log.

**Look**
- 12 main designs (Paper is the default) with an **accent colour** on top of any of them; 38 older designs under "All"
- One colour per kind of file, one fixed danger colour, pinned and recent tools at the top of the Tools hub
- Adaptive launcher icon with a themed (monochrome) layer on Android 13+

English and Arabic (RTL). A first-run tour explains the main features.
- **Drag and drop out of Zile** (Android 7+): press and hold a file (it gets selected as always), keep holding and move your finger: the file, or every selected file, lifts off and can be dropped into WhatsApp, a browser upload box, a mail app... The other app must be on screen at the same time (split screen, pop-up window, desktop mode). Folders can't be dragged. In root mode the files are copied to the app cache first (max 32 MB in total); up to 30 files at once

## How root mode works
No library is used. When root mode is on, each command runs as `su -c "<command>"`
(see `Shell` / `Fs` in `app/src/main/java/com/projectzest/files/Fs.kt`). Paths are single-quoted, so names with spaces or quotes are safe.
Grant the superuser request from Magisk / KernelSU the first time you switch it on.
Note: `/system` is usually read-only, so you must remount it read-write before changing anything there.

## Build
GitHub: push, then run **Actions -> Build Files APK** and download the `zest-files-apk` artifact.
It uses the same `KEYSTORE_*` secrets as the other apps.

Local: `cd android-files && gradle :app:assembleDebug`

Package: `com.projectzest.files`, min Android 6.0 (API 23).

## Developer
Developer page (Tools hub → Developer, or Settings → About the developer): **BODA** — Telegram [@A_BODA_0](https://t.me/A_BODA_0).

## Archives
Tapping a `.zip`, `.tar`, `.tar.gz/.tgz`, `.tar.bz2`, `.tar.xz` or `.7z` opens it inside Zile (browse folders, tick files, extract all or only the selected ones) instead of asking for another app. 7z needs Android 7.0+. `.rar` is not supported yet.
