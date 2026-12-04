# Signing key

`release.jks.enc` is the app's signing key, encrypted (AES-256, PBKDF2). Every update must be
signed with this exact key, otherwise Android refuses to install it over the existing app and
the only way out is uninstalling — which deletes all saved expenses.

The passphrase is NOT in this repo; the owner keeps it. To build: `scripts/unlock-key.sh`.
The decrypted `release.jks` is git-ignored — never commit it.
