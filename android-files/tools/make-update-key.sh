#!/bin/sh
# Makes the signing key for Zile Companion updates (ECDSA P-256).
#   ./make-update-key.sh [private-key-file]      default: zile-update-key.pem (next to where you run it)
# The PRIVATE key stays with you (password manager / CI secret ZILE_UPDATE_KEY). Never commit it.
# Paste the printed line into UpdateVerify.PUBLIC_KEY_B64 (app/src/main/java/com/projectzest/files/UpdateVerify.kt).
set -eu
key="${1:-zile-update-key.pem}"
[ -e "$key" ] && { echo "$key already exists, not overwriting" >&2; exit 1; }
umask 077
openssl ecparam -name prime256v1 -genkey -noout -out "$key"
echo "private key written to $key (keep it secret, do not commit it)" >&2
echo "PUBLIC_KEY_B64 = \"$(openssl ec -in "$key" -pubout -outform DER 2>/dev/null | base64 | tr -d '\n')\""
