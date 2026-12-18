# Store listing and permission declarations

Texts for F-Droid / IzzyOnDroid (`fastlane/metadata/android/{en-US,ar}`, picked up automatically) and the answers to the Google Play permission forms.
Keep them in step with `AndroidManifest.xml` and `PrivacyInfo.reason()`; the in-app Privacy page is built from the same list.

## Before you upload
- A **privacy policy URL** is required on Play. The `privacy.html` in the repository root belongs to the Zest website, not to Zile: write or adapt one for Zile. The honest core is short: no INTERNET permission, nothing leaves the device, the audit log and settings stay in app storage.
- If you ever ship the `network` flavour (docs/NETWORK_STORAGE.md), the policy and the in-app claim must change for that flavour.
- F-Droid needs the dependency lockfiles (`files-locks.yml`) and an app that builds from source with no binary blobs. Shizuku API, Compose, commons-compress, xz, zxing and WorkManager are all open source; check each against the F-Droid inclusion policy when you apply.

## Play: restricted permissions (declaration form answers)
| Permission | Core purpose | Why a narrower API is not enough |
|---|---|---|
| `MANAGE_EXTERNAL_STORAGE` | The app is a file manager: browse, copy, move, edit and delete files in all shared storage. This is the "file manager" use case Google lists for the permission. | The Storage Access Framework picks single files or trees one at a time; a file manager needs the whole tree, hidden files and other apps' folders. |
| `QUERY_ALL_PACKAGES` | App manager tools: list every installed app with size, install source and data folder, freeze / uninstall candidates. | `<queries>` can only name known packages; the feature is to show *all* of them. |
| `REQUEST_INSTALL_PACKAGES` | Install an APK the user taps in the file list (the system asks once for "Install unknown apps"). | No alternative: only the package installer session can install. Nothing is downloaded by Zile. |
| `SYSTEM_ALERT_WINDOW` | Floating monitor (CPU / memory / FPS) that the user turns on by hand. | Needs to draw over other apps by definition. |
| `FOREGROUND_SERVICE_SPECIAL_USE` | The floating monitor service. Subtype text is in the manifest property. | No fitting predefined type. |
| `FOREGROUND_SERVICE_DATA_SYNC` | Long copy / move / zip jobs keep running with the screen off (`TransferService`). | Must not be killed in the middle of a copy. |
| `READ_LOGS`, `WRITE_SECURE_SETTINGS`, `DUMP`, `PACKAGE_USAGE_STATS` | Not granted by Play installs. They are only granted by the optional Zile Companion Magisk module (`pm grant` as root). | Declare them only in the F-Droid / GitHub build, or remove them from the Play build with a flavour: Play may reject protected permissions the user cannot grant. |

## Short texts for the in-app "why" lines
They live in `PrivacyInfo.reason()` (English and Arabic). Change them there, not here.
