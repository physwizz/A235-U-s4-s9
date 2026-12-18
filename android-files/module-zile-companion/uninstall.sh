#!/system/bin/sh
# Magisk runs this when the module is removed. Zile keeps working, it just stops getting the grants.
PKG=com.projectzest.files
cmd deviceidle whitelist -"$PKG" >/dev/null 2>&1 || dumpsys deviceidle whitelist -"$PKG" >/dev/null 2>&1
rm -rf /data/adb/zile-companion.lock
rm -f /data/adb/zile-companion.log /data/adb/zile-companion.log.tmp
