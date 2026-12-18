#!/system/bin/sh
SKIPUNZIP=0
ui_print "- Zile Companion"
ui_print "- Gives com.projectzest.files its permissions at every boot"
ui_print "- It changes nothing in /system and has no sepolicy rules"
if ! pm path com.projectzest.files >/dev/null 2>&1; then
  ui_print "! Zile is not installed yet. Install it, then reboot."
fi
set_perm_recursive "$MODPATH" 0 0 0755 0644
for f in grant.sh service.sh action.sh post-fs-data.sh uninstall.sh; do
  [ -f "$MODPATH/$f" ] && set_perm "$MODPATH/$f" 0 0 0755
done
