Zile Companion (Magisk / KernelSU module)

What it does, at every boot and when you press Action:
  pm grant      READ_LOGS, WRITE_SECURE_SETTINGS, DUMP, PACKAGE_USAGE_STATS, POST_NOTIFICATIONS
  appops allow  all-files access, install apps, draw over apps, usage stats, background run
  battery       adds Zile to the Doze whitelist, standby bucket "active"
  restricted    Android 13+: allows "restricted settings" for Zile (no more blocked toggles)
  verified      every grant is checked afterwards; failed ones are named on screen (Action) and in the log
  folders       makes sure /data/adb/service.d and /data/adb/post-fs-data.d exist

What it does NOT do: touch /system, change SELinux, replace Zile, or run anything that can stop boot.
Log: /data/adb/zile-companion.log (starts each run with module version, Android version and device)
Safe to press Action at any time: runs never overlap, and it waits for the package manager instead of a fixed delay.
Update: Magisk / KernelSU can update it from the Modules list (updateJson). Remove: uninstall it in Magisk / KernelSU (also removes the Doze exemption). If anything ever goes wrong, create an empty file
  /data/adb/modules/zile-companion/disable  (from recovery or adb) and reboot.

Install: Magisk / KernelSU > Modules > Install from storage > zile-companion.zip, then reboot.
Also set Zile in the Superuser list to "Remember" and mount namespace "Global" (not in the DenyList).
