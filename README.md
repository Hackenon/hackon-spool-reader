# HackOn Spool Reader (Bambu Lab filament RFID, Android)

An Android app that reads the RFID tag on a Bambu Lab filament spool with the phone's
NFC and shows the filament type and color, plus temperatures, weight, length and the raw
tag blocks. It also keeps an inventory of your spools: scan a spool to add it as a new
full spool or a partial one (% left), check the inventory list, edit % left, add spools
without a tag by hand, and delete spools.

Based on the [Bambu Research Group RFID-Tag-Guide](https://github.com/Bambu-Research-Group/RFID-Tag-Guide):
- `BambuKeys.kt` is a port of `deriveKeys.py` (HKDF-SHA256 of the tag UID -> 16 sector keys).
- `BambuTag.kt` is a port of the field layout in `parse.py` / `BambuLabRfid.md`.

## Important: your phone must support MIFARE Classic

Bambu spools use **MIFARE Classic 1K** tags. Only phones with an **NXP** NFC controller can
read these. Many phones (most Samsung Galaxy and Google Pixel models, among others) have
non-NXP chips: they will detect the tag and its UID but cannot unlock or read it.
The app tells you which case you are in:

- "cannot read MIFARE Classic tags" -> the phone's NFC chip is the problem, not the app.
- "would not unlock with the Bambu Lab keys" -> the tag is probably not a Bambu tag.

The app also shows a warning at startup if the phone does not advertise MIFARE Classic support.

## Build and install

1. Install [Android Studio](https://developer.android.com/studio) (any recent version).
2. File > Open, and pick this `BambuSpoolReader` folder. Let Gradle sync
   (Studio may offer to upgrade the Android Gradle Plugin; accepting is fine).
3. On the phone, enable Developer options and USB debugging, then plug it in.
4. Press Run. The app is called **Spool Reader**.
5. Turn on NFC, open the app, and hold the back of the phone flat against the side of the spool
   where the tag is (the tags are on both sides of the spool hub). Hold it still for a second.

Command line alternative (needs the Android SDK; set `sdk.dir` in `local.properties` or `ANDROID_HOME`):

    gradlew assembleDebug        (APK ends up in app/build/outputs/apk/debug/)
    gradlew test                 (runs the key-derivation and parser unit tests)

## What is tested

Unit tests decode raw dumps of two real Bambu Lab PETG HF spools (white and lime) read by this
app, in `app/src/test/resources/dumps/`, and check key derivation regression values for their
UIDs. The key derivation was also checked against the RFID-Tag-Guide's example keyfile while
developing. Reading real spools has been confirmed on a Pixel 4a (5G) (Android 14). The
inventory storage has JVM unit tests.

## Guesses and limits in this version

- Color names are Bambu's official names ("Lime Green", "Jade White"), looked up from the
  material ID and variant ID on the tag (e.g. `GFG02` + `G02-G1`) in a table taken from
  Bambu Studio (`app/src/main/assets/bambu_colors.json`). The phone's language is used when
  Bambu has a translation, else English. A color the table does not know (newer spools, or
  manual entries) shows the nearest palette name marked with `≈`. Existing inventory entries
  are renamed the first time the inventory is opened. To refresh the table from a newer
  Bambu Studio install, run `python tools/update_bambu_colors.py` (optionally with the path
  to `filaments_color_codes.json`).
- Only sectors 0-4 are read; that is where all known filament data lives. The RSA signature
  in sectors 10-15 is not read or checked.
- Two-color (dual color silk) handling follows parse.py but has only been tested with made-up data.
- The app keeps the raw blocks of the last read of each spool in its private storage
  (`files/dumps/<tray UID>.bin`) for debugging and test data.
- Build: Gradle 9.1.0, AGP 8.13.0, Kotlin 2.2.20, compileSdk 35, minSdk 26 (Android 8).
  Gradle 9.1+ is needed when building with Android Studio's bundled Java 25.
- The inventory is stored only on the phone (`inventory.json` in the app's private storage).
  Uninstalling the app deletes it.

## Files

    app/src/main/java/com/hackonsystems/spoolreader/
      BambuKeys.kt       key derivation from UID
      BambuTag.kt        decodes the tag blocks
      BambuColors.kt     Bambu's official color names (table in assets/bambu_colors.json)
      ColorNames.kt      approximate color names (fallback)
      SpoolTagReader.kt  NFC / MIFARE Classic reading
      HomeActivity.kt    main screen (Scan spools / Check inventory)
      ScanActivity.kt    tag reading screen and add/update inventory dialogs
      InventoryActivity.kt  inventory list, edit % left, delete, add manually
      Inventory.kt       inventory data, JSON storage
      Ui.kt              color swatches and % left picker
    app/src/test/...     unit tests with dumps of real spools

## Changelog

Work in progress is described in `CHANGELOG.pending.md` (local only, gitignored) as
`### Added` / `### Changed` / `### Fixed` sections with `- ` lines. When a batch is ready:

1. Review the notes and set the `Summary:` line; it becomes the commit's first line.
2. Run `python changelog.py`. It shows the commit message and the files that would be
   committed, and asks for confirmation. On yes it commits everything with the notes as the
   message, appends them to `CHANGELOG.archive.md` (local copy, never lost) and resets the
   pending file.

`python changelog.py --show` just prints the pending notes. The version lives in `VERSION`
and in `versionName` in `app/build.gradle.kts`.

## Credits

The tag format and the key derivation are documented by the
[Bambu Research Group RFID-Tag-Guide](https://github.com/Bambu-Research-Group/RFID-Tag-Guide).
This app is an independent reimplementation in Kotlin based on that documentation. It is not
affiliated with, endorsed by, or supported by Bambu Lab. "Bambu Lab" is a trademark of its owner.

The official color names and color values in `app/src/main/assets/bambu_colors.json` are
extracted from `resources/profiles/BBL/filament/filaments_color_codes.json` in
[Bambu Studio](https://github.com/bambulab/BambuStudio), which is licensed under the
GNU AGPL v3, the same licence as this app.

## Licence

HackOn Spool Reader is free (no paid version) and open source under the **GNU Affero General Public License
v3.0 or later (AGPL-3.0)**; see [`LICENSE`](LICENSE). You may use, study, modify and share it;
but if you distribute it, **or run a modified version as a network service**, you must make
your version's complete source available under the same licence.

© 2026 HackOn Systems.
