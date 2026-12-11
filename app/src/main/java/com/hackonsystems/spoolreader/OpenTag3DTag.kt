// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/**
 * Decoded OpenTag3D tag, version 2.x (https://opentag3d.info/spec): an NDEF record of MIME type
 * application/opentag3d on an NTAG215/216 with a fixed binary layout (big-endian integers,
 * UTF-8 strings, temperatures stored as degrees C divided by 5). Offsets below are within the
 * record payload. Only the commonly useful fields are decoded.
 */
data class OpenTag3DTag(
    val uid: String,
    val version: Int,                 // 2004 means 2.004
    val baseMaterial: String,
    val modifiers: String,
    val brand: String,
    val colorName: String,
    val colorsArgb: List<Int>,        // non-empty colors in order (alpha kept)
    val serial: String,
    val sku: String,
    val diameterMm: Double,
    val targetPrintC: Int,
    val minPrintC: Int,
    val maxPrintC: Int,
    val bedTargetC: Int,
    val bedMinC: Int,
    val bedMaxC: Int,
    val densityGcm3: Double,
    val targetWeightG: Int,
    val emptySpoolG: Int,
    val lengthM: Int,
    val manufactureDate: String,      // "YYYY-MM-DD" or ""
) {
    /** "PLA" or "PLA CF" */
    val detailedMaterial: String get() = if (modifiers.isBlank()) baseMaterial else "$baseMaterial $modifiers"
    val versionText: String get() = "%d.%03d".format(version / 1000, version % 1000)
    val newerThanKnown: Boolean get() = version > SUPPORTED_VERSION

    companion object {
        const val MIME = "application/opentag3d"
        const val SUPPORTED_VERSION = 2004
        const val SUPPORTED_MAJOR = 2

        /**
         * Parses the record payload. Returns null for another major version, or when the required
         * base material or filament diameter is missing. Missing trailing bytes read as zero.
         */
        fun parse(uid: String, payload: ByteArray): OpenTag3DTag? {
            if (payload.size < 2) return null
            val version = u16(payload, 0x00)
            if (version / 1000 != SUPPORTED_MAJOR) return null
            val material = text(payload, 0x02, 5)
            val diameterUm = u16(payload, 0x8C)
            if (material.isBlank() || diameterUm == 0) return null

            val colors = (0 until 4).map { 0x3C + it * 4 }.mapNotNull { off ->
                val r = u8(payload, off); val g = u8(payload, off + 1)
                val b = u8(payload, off + 2); val a = u8(payload, off + 3)
                if (r == 0 && g == 0 && b == 0 && a == 0) null else (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            val year = u16(payload, 0x84); val month = u8(payload, 0x86); val day = u8(payload, 0x87)
            val date = if (year == 0 || month !in 1..12 || day !in 1..31) "" else "%04d-%02d-%02d".format(year, month, day)

            return OpenTag3DTag(
                uid = uid, version = version, baseMaterial = material,
                modifiers = text(payload, 0x07, 5), brand = text(payload, 0x0C, 16),
                colorName = text(payload, 0x1C, 32), colorsArgb = colors,
                serial = text(payload, 0x4C, 32), sku = text(payload, 0x6C, 16),
                diameterMm = diameterUm / 1000.0,
                targetPrintC = u8(payload, 0x90) * 5, minPrintC = u8(payload, 0x91) * 5, maxPrintC = u8(payload, 0x92) * 5,
                bedTargetC = u8(payload, 0x94) * 5, bedMinC = u8(payload, 0x95) * 5, bedMaxC = u8(payload, 0x96) * 5,
                densityGcm3 = u16(payload, 0x9C) / 1000.0,
                targetWeightG = u16(payload, 0x9E), emptySpoolG = u16(payload, 0xA0), lengthM = u16(payload, 0xA2),
                manufactureDate = date,
            )
        }

        private fun u8(b: ByteArray, off: Int): Int = if (off < b.size) b[off].toInt() and 0xFF else 0
        private fun u16(b: ByteArray, off: Int): Int = (u8(b, off) shl 8) or u8(b, off + 1)

        /** UTF-8 text of a fixed-size field, cut at the first zero byte. */
        private fun text(b: ByteArray, off: Int, len: Int): String {
            if (off >= b.size) return ""
            val end = minOf(off + len, b.size)
            var stop = off
            while (stop < end && b[stop].toInt() != 0) stop++
            return String(b, off, stop - off, Charsets.UTF_8).trim()
        }
    }
}
