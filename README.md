# Expenses

A simple Android expense tracker (Kotlin + Jetpack Compose), amounts in Thai baht.

- Add expenses from screenshots (one or many), camera photos, shared pictures, or by hand
- Receipts are read on the phone (ML Kit) to pre-fill amount, date and category
- Duplicate check: same picture is skipped; same amount on the same day is flagged
- Payment notifications from K PLUS, TrueMoney and Krungsri become expenses to confirm
- Day and month views with tappable charts
- Updates itself from this repo (`updates/latest.json`)

## Publish an update

    scripts/unlock-key.sh          # once per machine; needs the key passphrase
    # bump versionCode / versionName in app/build.gradle.kts
    scripts/publish.sh "What changed" "Something else"
    git add -A && git commit -m "Release x.y" && git push

Phones pick it up the next time the app opens.
