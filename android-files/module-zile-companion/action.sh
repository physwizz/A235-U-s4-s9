#!/system/bin/sh
# "Action" button in Magisk 28+ / KernelSU: run the grants again and show the result
# (including the names of any permission that failed).
MODDIR=${0%/*}
sh "$MODDIR/grant.sh"
