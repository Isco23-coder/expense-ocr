# SlipSnap

Snap the slip. Done. An Android expense tracker for everyday spending in Thailand. Amounts are in Thai baht.

Expenses come from screenshots and photos: a payment slip, a receipt, or a whole transaction
list from a wallet app. Text recognition runs on the phone, and nothing leaves the device
except the update check.

| Day | Month | Importing a transaction list |
|:---:|:---:|:---:|
| ![Day view](app/src/test/snapshots/images/app.expensetracker.ui_ScreenshotTest_day.png) | ![Month view](app/src/test/snapshots/images/app.expensetracker.ui_ScreenshotTest_month.png) | ![Transaction list](app/src/test/snapshots/images/app.expensetracker.ui_ScreenshotTest_transactionList.png) |

<sub>The screenshots are rendered from the real composables by `ScreenshotTest`, using sample data.</sub>

## Features

- **Adding expenses**
  - Pick screenshots (up to 30 at a time), take a photo, share pictures from the gallery or
    another app, or type an expense in.
- **Single receipts and slips**
  - The picture is read on the phone, and the amount, date and category are filled in for you to confirm.
- **Transaction lists**
  - Lists such as TrueMoney's *Transaction* screen are read line by line: date header,
    name, time and signed amount.
  - Incoming money is skipped.
  - A line whose amount is already saved on that day starts unticked and is marked *Already saved*.
  - Everything else is added with one tap.
- **Duplicate checks**
  - The same picture twice is caught by a hash of its original bytes.
  - Another expense with the same amount on the same day shows a warning.
  - Pictures with no payment in them are refused and not stored.
- **Day view**
  - A week strip, the day's total with its change against the day before (for example "↑ 38% vs yesterday"), a category donut, and a swipe-to-delete list with undo.
- **Backup and restore** (Settings)
  - Back up makes one zip with every expense of both wallets and all receipt pictures, and opens the share sheet. Restore reads such a zip and adds only what is missing; nothing is deleted or changed, so restoring twice is safe.
- **This week** on the Day screen: the week from Monday, against the same days of the week before.
- **Two wallets**
  - Baht and Kyat are separate books: each has its own expenses, totals, heatmap and exports, and nothing is converted.
  - The first launch asks which wallet to start with; a chip above the header switches. The app takes the wallet's colour (lime for Baht, amber for Kyat).
  - Receipts, transaction lists and payment notifications are read with the current wallet's currency (Baht, or Ks/MMK).
- **Month view**
  - A heat calendar, where the darker the day, the more was spent.
  - A weekly rhythm card that shows which weekday costs the most.
  - Category totals and a list by day.
  - A share button that makes the month into a printable PDF report (total, spending by category, every expense) or a CSV spreadsheet, and hands it to the share sheet.
- **In-app updates**
  - New versions are published to this repository.
  - The app finds them, downloads the APK, checks its SHA-256 and hands it to the installer.

## Architecture

A single-activity app. There is one `ViewModel`. Compose screens read its state and call its
methods. Below it sit small, single-purpose layers. Only `data` and `update` do I/O, and
`ocr` and `importer` are plain Kotlin that the unit tests cover.

```mermaid
flowchart TD
    subgraph Android
        Share[Share intent / photo picker / camera]
    end

    Share --> MA[MainActivity]
    MA --> VM[ExpenseViewModel]
    UI[ui · Compose screens and sheets] <-->|state / events| VM

    VM --> IMP[importer.PictureImporter]
    VM --> MATCH[importer.StatementMatcher]
    VM --> UPD[update.Updater]

    IMP --> STORE[data.ImageStore]
    IMP --> OCR[ocr.ReceiptReader]
    IMP --> SP[ocr.StatementParser]
    OCR --> MLKIT[(ML Kit text recognition)]

    VM --> DB[(Room · AppDb)]
    MATCH -->|amounts saved that day| DB
    STORE --> FILES[(filesDir/receipts)]
    UPD -->|latest.json + APK| GH[(GitHub · updates/)]
```

### What happens to a picture

```mermaid
flowchart LR
    P[Picture] --> H{Same bytes as a<br/>saved picture?}
    H -- yes --> D1[Dropped: duplicate]
    H -- no --> R[Read text<br/>with positions]
    R --> L{Transaction list?}
    L -- yes --> S[One row per line] --> M[StatementMatcher:<br/>mark lines already saved] --> SHEET[Review list, add ticked]
    L -- no --> PAY{Looks like a payment?}
    PAY -- yes --> K[Keep a small WebP copy] --> ADD[Add sheet, fields filled in]
    PAY -- no --> D2[Dropped: not a receipt]
```

- **Recognising a list:** `StatementParser` works from where each piece of text sits on the
  screen. The recogniser returns the name column and the amount column separately. Each amount
  is matched to the name on its line, to the time just below that name, and to the nearest
  date header above.
- **Matching against saved expenses:** `StatementMatcher` counts one to one. If a day has one
  saved ฿26 expense and the list shows two ฿26 rides, one ride is marked saved and the other
  is new.

### Storage

| What | Where | Notes |
|---|---|---|
| Expenses | Room table `expenses` | Money is kept in satang (`Long`), so sums are exact |
| Receipt pictures | `filesDir/receipts/*.webp` | Read at 1920 px, then kept at 1200 px WebP, quality 45 (about 15–25 KB for a screenshot). The database stores only the path |
| Pending payments | Room table `pending` | For notification reading, which is switched off (see below) |
| Last crash | `filesDir/last-crash.txt` | Shown once on the next launch, with a Copy button |

Schema changes go through explicit Room migrations (`AppDb`). An update never wipes data.

### Updates

```mermaid
sequenceDiagram
    participant App
    participant Repo as GitHub (raw)
    App->>Repo: GET updates/latest.json
    Repo-->>App: versionCode, apk URL, sha256, notes
    alt newer than installed
        App->>Repo: GET updates/SlipSnap-x.y.apk
        App->>App: verify SHA-256
        App->>App: open the system installer (FileProvider)
    end
```

Every release must be signed with the same key, or Android refuses to install it over the
existing app. See [signing/README.md](signing/README.md).

## Code structure

```
app/src/main/java/app/expensetracker/
├── MainActivity.kt          Entry point; takes in shared pictures
├── ExpenseViewModel.kt      Screen state, the review queue, saving, updates
├── CrashLog.kt              Keeps the last crash for the crash dialog
├── model/
│   └── Category.kt          Expense categories (stored by name)
├── data/
│   ├── Expense.kt           Entity + DAO
│   ├── Pending.kt           Entity + DAO for caught notification payments
│   ├── AppDb.kt             Room database and migrations
│   └── ImageStore.kt        Copying, compressing and cleaning up receipt pictures
├── ocr/
│   ├── ReceiptReader.kt     ML Kit wrapper; amount, date and category from a receipt
│   └── StatementParser.kt   Rebuilds the rows of a transaction-list screenshot
├── importer/
│   ├── PictureImporter.kt   Sorts each picture: duplicate, list, receipt or unrelated
│   ├── StatementMatcher.kt  Decides which list lines are new
│   └── Drafts.kt            Draft, Prefill, StatementItem
├── notify/
│   ├── PaymentListener.kt   NotificationListenerService (not registered, see below)
│   └── PaymentParser.kt     Reads K PLUS / TrueMoney / Krungsri payment notifications
├── update/
│   ├── Updater.kt           Checks, downloads, verifies and installs updates
│   └── UpdateState.kt
└── ui/
    ├── HomeScreen.kt        Header, tabs, action buttons, sheets, snackbars
    ├── DayScreen.kt         Day view
    ├── MonthScreen.kt       Month view
    ├── Heatmap.kt           Heat calendar and weekly rhythm
    ├── AddExpenseSheet.kt   Review / edit one expense
    ├── StatementSheet.kt    Review the lines of a transaction list
    ├── Panels.kt            Update banner, settings sheet
    ├── Components.kt        Donut, rows, cards, shared pieces
    ├── Motion.kt            Entrance animations and the save celebration
    ├── CrashDialog.kt
    ├── Format.kt            Baht and date formatting
    └── Theme.kt             Colours; category colours and icons
```

Tests live in `app/src/test`. The parsers and the matcher have plain JUnit tests, and
`ScreenshotTest` renders the screens with [Paparazzi](https://github.com/cashapp/paparazzi).

## Building

Requirements: JDK 17 or newer, and the Android SDK (platform 35).

```sh
./gradlew testReleaseUnitTest      # unit tests and screenshot rendering
./gradlew recordPaparazziRelease   # refresh the screenshots above
./gradlew assembleDebug            # debug build, signed with your own debug key
```

A release build needs the signing key: run `scripts/unlock-key.sh` once.

## Releasing an update

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run `scripts/publish.sh "What changed" "Something else"`. This builds the release APK,
   copies it to `updates/`, and writes `updates/latest.json` with its size and SHA-256.
3. Commit and push. Phones see the update the next time the app opens. GitHub's raw cache
   can take a few minutes.

## Known limitations

- **Payment notifications are off.**
  - Reading them needs a `NotificationListenerService`, and Google Play Protect blocks
    sideloaded apps that declare one.
  - The code is kept. To turn it on, add the service back to the manifest and set
    `PAYMENT_NOTIFICATIONS` to `true` in `app/build.gradle.kts`.
- **Only Latin text is read.** Thai text in a picture is not read. Amounts, dates and English
  labels are enough for the supported apps.
- **The list parser follows the TrueMoney layout.** It has been tested against that layout
  only. Other banks' lists may need adjustments in `StatementParser`.

## Tech

- Kotlin 2.1 and Jetpack Compose (Material 3)
- Room
- ML Kit text recognition
- Coil
- Paparazzi for screenshots
- Minimum Android 8.0 (API 26), target API 35

## Fonts

Amounts use [Geist Mono](https://github.com/vercel/geist-font) (SIL Open Font License 1.1), cut down to digits and currency signs (about 3 KB per weight) in `app/src/main/res/font`.
