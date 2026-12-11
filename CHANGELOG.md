# Changelog

All notable changes to HackOn Spool Reader. Newest first. Versions follow `VERSION`.
Status words matter here: "built" means it compiled, "tested" means it was run against
real data or real hardware.

## 0.4.0 - 2026-12-11

### Added
- **QIDI Box** tags: material, color and manufacturer, read with QIDI's factory default key and QIDI's published tables. Built and unit-tested; **not tested on a real QIDI spool**.
- **OpenSpool**, **OpenTag3D 2.x** and **Anycubic ACE** tags (NTAG chips, which any NFC phone can read). Built and unit-tested from the published specs; **not tested on a real tag**. Anycubic follows a community-documented layout, so a value may be wrong.
- One inventory for every system: each spool shows which system it belongs to ("Bambu Lab", "QIDI Box", ...) and, when the tag says, its brand.
- **Spreadsheet** button on the inventory screen: share a CSV, save it to the phone, or import an edited CSV. Import matches spools by id, then spool key, updates changed rows, adds new ones and never deletes.
- A pre-commit check that blocks keys, passwords and tokens from being committed (`.githooks`).
- Unit tests for the new formats, the CSV, and migrating older inventory files (53 tests passing in Android Studio).

### Changed
- The reader tries the Bambu Lab key first, then QIDI's default key; a blank or unrelated card is reported as "no filament data" rather than added as a spool.
- Scan and inventory screens work with any supported system, not only Bambu Lab.
- Build tooling: Android Gradle Plugin 9.5.3 and Gradle 9.6.0 (from 8.13.0 and 9.1.0). Supported Android versions are unchanged (minSdk 26).
- README: supported-tags table, credits and a features list.

### Not supported (decided)
- **Elegoo CANVAS**: the published tag guide contradicts itself on byte layout and material encoding.
- **Creality CFS**: the key scheme is not publicly documented.
- **Stock Snapmaker U1 tags**: proprietary and signed. Snapmaker's OpenSpool tags work through OpenSpool.

### Compatibility
- Existing inventories load unchanged: scanned spools become Bambu Lab, manual ones stay unlabelled.

## 0.3.0 - 2026-12-07

### Added
- Bambu's official color names on scans and in the inventory ("Lime Green", "Jade White"), looked up from the material and variant IDs on the tag, in the phone's language when Bambu has a translation.
- `tools/update_bambu_colors.py` to refresh the color table from a Bambu Studio install.

### Changed
- Between 0.2.0 and 0.3.0 (same day): HackOn Systems look (black screen, phosphor green and amber), inventory sorting by type, color or % used, a new launcher icon, signed release builds, and unit tests built from raw dumps of two real PETG spools.
- App ID and package are now `com.hackonsystems.spoolreader` (installs as a new app; an older test build's inventory does not carry over).

### Fixed
- Pop-up questions no longer close when the screen is touched outside them.

## 0.2.0 - 2026-12-07

### Added
- First release: reads the MIFARE Classic tag on Bambu Lab spools and shows filament type, color, temperatures, weight, length, production date and raw blocks.
- Spool inventory on the phone: add full or partial spools, edit % left, add spools by hand, rescanning a known spool recognises it.
- Clear messages when the phone can't read MIFARE Classic, when NFC is off, or when a tag is not a Bambu tag.
- AGPL-3.0 licence.
