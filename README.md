# HackOn Spool Reader (Bambu Lab, QIDI, OpenSpool, OpenTag3D and Anycubic filament RFID, Android)

An Android app that reads the RFID tag on a Bambu Lab, QIDI Box, OpenSpool, OpenTag3D or Anycubic ACE filament spool with the
phone's NFC and shows the filament type and color (for Bambu spools also temperatures,
weight and length) plus the raw tag blocks. Spools from every supported brand go into one
inventory, and each is labelled with its system. It also keeps an inventory of your spools: scan a spool to add it as a new
full spool or a partial one (% left), check the inventory list, edit % left, add spools
without a tag by hand, and delete spools.

## Features

- Reads Bambu Lab, QIDI Box, OpenSpool, OpenTag3D and Anycubic ACE spool tags with the phone's NFC.
- One inventory for all spools, each labelled with its system and brand.
- Full or partial spools with % left; add spools by hand; rescanning a known spool recognises it.
- Spreadsheet export and import (CSV) so you can work on the inventory on a PC.
- Sort by type, color or % used.
- Everything stays on the phone: no account, no cloud, no tracking.
- Free and open source under AGPL-3.0.

See [CHANGELOG.md](CHANGELOG.md) for what changed in each version.

Based on the [Bambu Research Group RFID-Tag-Guide](https://github.com/Bambu-Research-Group/RFID-Tag-Guide):
- `BambuKeys.kt` is a port of `deriveKeys.py` (HKDF-SHA256 of the tag UID -> 16 sector keys).
- `BambuTag.kt` is a port of the field layout in `parse.py` / `BambuLabRfid.md`.

## Important: your phone must support MIFARE Classic

Bambu Lab and QIDI Box spools use **MIFARE Classic 1K** tags (OpenSpool, OpenTag3D and Anycubic ACE use NTAG tags, which any NFC phone can read). Only phones with an **NXP** NFC controller can
read these. Many phones (most Samsung Galaxy and Google Pixel models, among others) have
non-NXP chips: they will detect the tag and its UID but cannot unlock or read it.
The app tells you which case you are in:

- "cannot read MIFARE Classic tags" -> the phone's NFC chip is the problem, not the app.
- "would not unlock with the Bambu Lab keys or QIDI's default key" -> the tag is probably not a
  Bambu Lab or QIDI spool tag.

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

## Supported tags

| System | Status | Notes |
|---|---|---|
| Bambu Lab (AMS) | Supported, tested on real spools | Full layout: type, color, temperatures, weight, length, dates. |
| QIDI Box | Supported, **not yet tested on a real spool** | Written from QIDI's own tag guide ([wiki.qidi3d.com/en/QIDIBOX/RFID](https://wiki.qidi3d.com/en/QIDIBOX/RFID)). The tag stores only material, color and manufacturer, so QIDI spools have no weight or temperatures in the app. |
| OpenSpool | Supported, **not yet tested on a real tag** | NDEF JSON on NTAG215/216 ([github.com/RobThree/OpenSpool](https://github.com/RobThree/OpenSpool)): type, color, brand, temperatures. No weight. |
| OpenTag3D 2.x | Supported, **not yet tested on a real tag** | NDEF binary record on NTAG215/216 ([opentag3d.info/spec](https://opentag3d.info/spec)): material, brand, colors, diameter, temperatures, weight, dates. |
| Anycubic ACE | Supported, **not yet tested on a real tag**, less certain | No official spec; layout is community documented (one example tag), so a value may be wrong. Plain NTAG pages: SKU, brand, material, color, temperatures, diameter, length. |
| Elegoo CANVAS | Not supported | Elegoo's published tag guide contradicts itself on the byte layout and material encoding, so it cannot be read reliably without a real tag to check against. |
| Creality CFS | Not supported | The tag is encrypted and the key scheme is not publicly documented. |
| Snapmaker U1 (stock tags) | Not supported | Proprietary and signed; no public format. |

How a tag is recognized: NTAG tags are read as plain pages and checked for an OpenTag3D or OpenSpool NDEF record, then for the Anycubic ACE header. MIFARE Classic tags: the app first tries the Bambu Lab key derived from the tag's UID. If
that does not open the tag, it tries QIDI's factory default key on sector 1 and checks that
block 4 holds valid QIDI material and color codes (a blank tag or another card is not taken for a spool).

Existing inventories keep working: spools saved by earlier versions have no system recorded and
are treated as Bambu Lab (scanned) or unlabelled (added by hand).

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
- QIDI colors: the tag stores a color code (1 to 24) that maps to an RGB value in QIDI's table;
  QIDI does not publish color names, so the name shown is the nearest palette name marked `≈`.
  QIDI tags have no per-spool serial number, so a spool is identified by its tag UID.
- QIDI manufacturer code: the guide documents only the default value 1; other values are
  shown as they are.
- The app keeps the raw blocks of the last read of each spool in its private storage
  (`files/dumps/<tray UID>.bin`, or `files/dumps/qidi-<tag UID>.bin` for QIDI) for debugging and test data.
- Build: Gradle 9.6.0, AGP 9.5.3, Kotlin 2.2.20, compileSdk 35, minSdk 26 (Android 8).
  Gradle 9.1+ is needed when building with Android Studio's bundled Java 25.
- The inventory is stored on the phone (`inventory.json` in the app's private storage). To use it on a PC, tap **Spreadsheet** on the inventory screen: share or save a CSV (opens in Excel, Google Sheets or LibreOffice, one row per spool). Edit it and use **Import CSV** to load it back: rows are matched by id (then spool key), changed rows update the app, new rows are added, and nothing is deleted. Keep the `id` and `spool_key` columns unchanged.
  Uninstalling the app deletes it.

## Files

    app/src/main/java/com/hackonsystems/spoolreader/
      BambuKeys.kt       key derivation from UID
      BambuTag.kt        decodes the tag blocks
      BambuColors.kt     Bambu's official color names (table in assets/bambu_colors.json)
      Ecosystem.kt       which system a spool belongs to
      NdefTlv.kt         minimal NDEF reader for NTAG tags
      OpenSpoolTag.kt, OpenTag3DTag.kt, AnycubicTag.kt   parsers for those formats
      QidiTag.kt         decodes a QIDI Box tag and holds QIDI's material and color tables
      ColorNames.kt      approximate color names (fallback)
      SpoolTagReader.kt  NFC reading (MIFARE Classic and NTAG); works out which system a tag is
      HomeActivity.kt    main screen (Scan spools / Check inventory)
      ScanActivity.kt    tag reading screen and add/update inventory dialogs
      InventoryActivity.kt  inventory list, edit % left, delete, add manually
      Inventory.kt       inventory data, JSON storage
      InventoryCsv.kt    CSV export, import and merge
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

OpenSpool and OpenTag3D support is written from their published specifications, and Anycubic ACE support from the community-documented layout at [DnG-Crafts/ACE-RFID](https://github.com/DnG-Crafts/ACE-RFID) (field layout only, no code copied). The app is not affiliated with Anycubic, OpenSpool or OpenTag3D.

QIDI Box support is written from QIDI's published
[QIDI BOX RFID-Tag-Guide](https://wiki.qidi3d.com/en/QIDIBOX/RFID) (tag layout, default key,
material and color codes). No code from community QIDI tools was used. The app is not affiliated with,
endorsed by, or supported by QIDI. "QIDI" is a trademark of its owner.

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
