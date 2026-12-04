#!/usr/bin/env bash
# Decrypts the signing key. Every update must be signed with this same key, or phones
# refuse it. Asks for the passphrase (or reads KEY_PASSPHRASE).
set -euo pipefail
cd "$(dirname "$0")/.."
pass="${KEY_PASSPHRASE:-}"
[ -n "$pass" ] || read -rsp "Signing key passphrase: " pass
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in signing/release.jks.enc -out signing/release.jks -pass "pass:$pass"
echo; echo "signing/release.jks ready"
