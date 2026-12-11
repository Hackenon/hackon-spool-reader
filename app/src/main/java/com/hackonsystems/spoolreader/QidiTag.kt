// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/**
 * Decoded contents of a QIDI Box filament tag (MIFARE Classic 1K, FM11RF08S-compatible).
 *
 * Layout and code tables are from QIDI's own "QIDI BOX RFID-Tag-Guide"
 * (https://wiki.qidi3d.com/en/QIDIBOX/RFID): the data sits in sector 1, block 0 (block 4),
 * and only its first three bytes are defined:
 *   byte 0 = material code (1..50), byte 1 = color code (1..24), byte 2 = manufacturer code (default 1).
 * The tag stores no weight, temperatures, diameter or per-spool serial number.
 */
data class QidiTag(
    val uid: String,
    val materialCode: Int,
    val colorCode: Int,
    val manufacturerCode: Int,
) {
    /** Name from QIDI's table, e.g. "PLA Matte", or "Unknown (code 9)" for codes QIDI leaves blank. */
    val materialName: String get() = QidiCodes.materialName(materialCode)

    /** Base type used for sorting, e.g. "PLA" for "PLA Matte" and "PETG-CF" for "PETG-CF". */
    val filamentType: String get() = materialName.substringBefore(' ')

    val colorArgb: Int get() = QidiCodes.colorArgb(colorCode)

    /** "#RRGGBB", the same format manual inventory entries use. */
    val colorHex: String get() = "#%06X".format(colorArgb and 0xFFFFFF)

    companion object {
        const val DATA_SECTOR = 1
        const val DATA_BLOCK = 4

        /**
         * Parses block 4. Returns null when the block does not hold QIDI filament data
         * (a blank tag is all zeros, so material code 0), so that a random MIFARE card that
         * happens to use the default key is not mistaken for a spool.
         */
        fun parse(uid: String, block: ByteArray): QidiTag? {
            if (block.size < 3) return null
            val material = block[0].toInt() and 0xFF
            val color = block[1].toInt() and 0xFF
            val maker = block[2].toInt() and 0xFF
            if (material !in QidiCodes.MATERIAL_RANGE || color !in QidiCodes.COLOR_RANGE) return null
            return QidiTag(uid, material, color, maker)
        }
    }
}

/** QIDI Box material and color code tables, copied from QIDI's published tag guide. */
object QidiCodes {
    val MATERIAL_RANGE = 1..50
    val COLOR_RANGE = 1..24

    /** Codes missing here are left blank in QIDI's table. */
    private val materials = mapOf(
        1 to "PLA", 2 to "PLA Matte", 3 to "PLA Metal", 4 to "PLA Silk", 5 to "PLA-CF",
        6 to "PLA-Wood", 7 to "PLA Basic", 8 to "PLA Matte Basic",
        11 to "ABS", 12 to "ABS-GF", 13 to "ABS-Metal", 14 to "ABS-Odorless",
        18 to "ASA", 19 to "ASA-AERO",
        24 to "UltraPA", 25 to "PA-CF", 26 to "UltraPA-CF25", 27 to "PA12-CF",
        30 to "PAHT-CF", 31 to "PAHT-GF", 32 to "Support For PAHT", 33 to "Support For PET/PA",
        34 to "PC/ABS-FR", 37 to "PET-CF", 38 to "PET-GF",
        39 to "PETG Basic", 40 to "PETG Tough", 41 to "PETG Rapido", 42 to "PETG-CF",
        43 to "PETG-GF", 44 to "PPS-CF", 45 to "PETG Translucent",
        47 to "PVA", 49 to "TPU-Aero", 50 to "TPU",
    )

    /** RGB888 values for color codes 1..24, in order. */
    private val colors = intArrayOf(
        0xFAFAFA, 0x060606, 0xD9E3ED, 0x5CF30F, 0x63E492, 0x2850FF,
        0xFE98FE, 0xDFD628, 0x228332, 0x99DEFF, 0x1714B0, 0xCEC0FE,
        0xCADE4B, 0x1353AB, 0x5EA9FD, 0xA878FF, 0xFE717A, 0xFF362D,
        0xE2DFCD, 0x898F9B, 0x6E3812, 0xCAC59F, 0xF28636, 0xB87F2B,
    )

    fun materialName(code: Int): String = materials[code] ?: "Unknown (code $code)"

    /** Opaque ARGB for a color code; black if the code is out of range. */
    fun colorArgb(code: Int): Int =
        if (code in COLOR_RANGE) (0xFF000000.toInt() or colors[code - 1]) else 0xFF000000.toInt()
}
