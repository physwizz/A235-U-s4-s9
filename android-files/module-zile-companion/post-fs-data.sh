#!/system/bin/sh
# Runs early and blocks boot, so it only prepares folders and does nothing else.
for d in /data/adb/service.d /data/adb/post-fs-data.d; do
  [ -d "$d" ] || mkdir -p "$d"
  chmod 755 "$d"
done
