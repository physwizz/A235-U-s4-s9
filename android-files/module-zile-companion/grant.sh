#!/system/bin/sh
# Zile Companion: give Zile every permission root can hand out. Safe to run many times.
# Used by service.sh (every boot) and action.sh (button in Magisk / KernelSU).
PKG=com.projectzest.files
MODDIR=${0%/*}
LOG=/data/adb/zile-companion.log
LOCK=/data/adb/zile-companion.lock

log() { echo "$(date '+%F %T') $*" >> "$LOG"; }

# keep the log small
[ -f "$LOG" ] && [ "$(wc -c < "$LOG")" -gt 65536 ] && tail -n 100 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"

# --- lock: never run twice at the same time (boot + Action button). A lock older than 2 minutes is stale.
if ! mkdir "$LOCK" 2>/dev/null; then
  age=$(( $(date +%s) - $(stat -c %Y "$LOCK" 2>/dev/null || echo 0) ))
  if [ "$age" -gt 120 ]; then
    rm -rf "$LOCK"; mkdir "$LOCK" 2>/dev/null || { echo "Zile Companion is already running"; exit 0; }
  else
    log "skipped: another run is in progress"
    echo "Zile Companion is already running, try again in a moment"
    exit 0
  fi
fi
trap 'rm -rf "$LOCK"' EXIT INT TERM

SDK=$(getprop ro.build.version.sdk); SDK=${SDK:-0}
VER=$(grep '^version=' "$MODDIR/module.prop" 2>/dev/null | cut -d= -f2)
log "---- run: module ${VER:-?}, Android $(getprop ro.build.version.release) (SDK $SDK), $(getprop ro.product.model)"

# --- wait (up to 60 s) until the package manager answers, instead of a fixed sleep
i=0
until pm path "$PKG" >/dev/null 2>&1; do
  i=$((i+2)); [ "$i" -ge 60 ] && break; sleep 2
done
if ! pm path "$PKG" >/dev/null 2>&1; then
  log "Zile ($PKG) is not installed: nothing to do"
  echo "Zile is not installed"
  exit 0
fi

ok=0; fail=0; skipped=0; FAILED=""
mark_fail() { fail=$((fail+1)); FAILED="$FAILED $1"; log "FAILED: $1 ($2)"; }

# one dumpsys for all permission checks
dump() { dumpsys package "$PKG" 2>/dev/null; }

# grant, then verify with dumpsys (pm grant can return 0 and still not apply)
grant() {
  pm grant "$PKG" "$1" >/dev/null 2>&1
  if dump | grep -q "$1: granted=true"; then ok=$((ok+1)); else mark_fail "${1##*.}" "pm grant"; fi
}

# appop: set, then read it back. $2 = minimum SDK (skipped on older Android where the op does not exist)
appop() {
  if [ "$SDK" -lt "${2:-0}" ]; then skipped=$((skipped+1)); return; fi
  cmd appops set "$PKG" "$1" allow >/dev/null 2>&1
  if cmd appops get "$PKG" "$1" 2>/dev/null | grep -q "allow"; then ok=$((ok+1)); else mark_fail "$1" "appops"; fi
}

# development-level permissions (must also be declared in Zile's manifest)
grant android.permission.READ_LOGS
grant android.permission.WRITE_SECURE_SETTINGS
grant android.permission.DUMP
# usage stats is app-op based: checked below through GET_USAGE_STATS, so no dumpsys check here
pm grant "$PKG" android.permission.PACKAGE_USAGE_STATS >/dev/null 2>&1
# runtime permission (Android 13+)
[ "$SDK" -ge 33 ] && grant android.permission.POST_NOTIFICATIONS || skipped=$((skipped+1))

# app-ops: all files, install apps, overlay, usage stats, run in background
appop MANAGE_EXTERNAL_STORAGE 30
appop REQUEST_INSTALL_PACKAGES 26
appop SYSTEM_ALERT_WINDOW 23
appop GET_USAGE_STATS 23
appop RUN_IN_BACKGROUND 24
appop RUN_ANY_IN_BACKGROUND 28
appop WAKE_LOCK 23
appop START_FOREGROUND 26
# Android 13+: removes the "Restricted setting" block on apps installed outside the store
appop ACCESS_RESTRICTED_SETTINGS 33

# battery: never put Zile to sleep (the floating monitor and boot checks need it)
cmd deviceidle whitelist +"$PKG" >/dev/null 2>&1 || dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1
if dumpsys deviceidle whitelist 2>/dev/null | grep -q "$PKG"; then ok=$((ok+1)); else mark_fail "battery-whitelist" "deviceidle"; fi
cmd package set-standby-bucket "$PKG" active >/dev/null 2>&1

# folders that Zile's own boot scripts use
for d in /data/adb/service.d /data/adb/post-fs-data.d; do
  [ -d "$d" ] || mkdir -p "$d"
  chmod 755 "$d"
done

log "done: $ok ok, $fail failed, $skipped skipped"
echo "Zile: $ok ok, $fail failed ($skipped skipped on this Android)"
if [ "$fail" -gt 0 ]; then
  echo "Failed:$FAILED"
  echo "Log: $LOG"
fi
