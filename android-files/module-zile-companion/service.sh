#!/system/bin/sh
# Runs late in boot. Wait until Android is fully up, then give Zile its permissions.
# (grant.sh itself waits for the package manager, so there is no fixed sleep here.)
MODDIR=${0%/*}
i=0
until [ "$(getprop sys.boot_completed)" = "1" ]; do
  i=$((i+2)); [ "$i" -ge 300 ] && exit 0; sleep 2
done
sh "$MODDIR/grant.sh"
