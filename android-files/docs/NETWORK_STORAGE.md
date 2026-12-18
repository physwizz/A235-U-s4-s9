# Network storage (SFTP / SMB / WebDAV)

Status: **foundation only**. Nothing here is reachable from the UI yet, on purpose.

## What exists
| Piece | File | State |
|---|---|---|
| WebDAV client (list, download, upload, mkdir, delete) over `HttpURLConnection`, no library | `WebDav.kt` (`WebDavClient`) | written, `https://` only unless `allowCleartext` is set, redirects not followed |
| PROPFIND parser (no DOCTYPE / entities, `..` paths dropped) | `WebDav.kt` (`DavParse`) | written, tested on a JVM (`WebDavTest`) |
| Password / key-passphrase storage: AES-256-GCM, key in the Android Keystore, only the sealed text in SharedPreferences, account id bound as AAD | `NetCreds.kt` (`Seal`, `NetCreds`) | written, `Seal` tested on a JVM (`NetCredsTest`); the Keystore half needs a device |

## What is missing
1. **The INTERNET permission.** Zile does not declare it, so Android blocks every connection. This is deliberate: the privacy page
   (`PrivacyPageScreen`) says "Zile has no internet access", and that sentence is computed from the manifest (`PrivacyInfo.sendsNothing`),
   so adding the permission flips the page to "This build can use the internet" by itself. Decide that first; ideally ship network storage as a
   separate build flavour (`network`) so the default build keeps its claim.
2. **Accounts screen**: name, protocol, host, port, user, password (stored with `NetCreds.put`, never in the settings export, never in the audit log),
   "test connection", delete (also `NetCreds.delete`).
3. **A way to show remote folders in the file list.** The list works on `File` paths and root shell commands. Two routes:
   - a `DocumentsProvider` that maps remote folders to documents (other apps can then pick files from it too), or
   - a small `RemoteFs` layer next to `Fs` that `FilesViewModel.load` calls for paths starting with `net://<account>/`.
4. **SFTP and SMB.** Both need a library: `sshj` (SFTP) and `smbj` (SMB2/3). Check the APK size limit (`ZILE_APK_LIMIT`, 30 MB in `files-ci.yml`) and
   that they work with core library desugaring and minSdk 23 before committing to them. NFS is not worth it on a phone.
5. **Transfers.** Reuse the copy queue (`CopyEngine` / `TransferService`): download to cache then move, upload from a local file, with the same
   name-clash plan as local copies.

## Rules that must hold
- TLS certificate checks stay on. A self-signed server is handled by pinning its certificate fingerprint per account (shown to the user, stored with the account), never by trusting everything.
- SFTP: store the server's host key on first use and refuse a changed key until the user removes the account's pin.
- No password in logs, in `vm.message`, in crash reports, in exported settings, or in the shortcut / widget extras.
- A remote path is data: it is never passed to `Shell.run` without `Shell.q`, and `..` segments are refused before they reach the server.
- Background work (scheduled clean, index) never touches `net://` paths.
