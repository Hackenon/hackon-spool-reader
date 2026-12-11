// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/**
 * Decoded Anycubic ACE tag (NTAG213/215 or Ultralight-compatible, raw plaintext pages, no NDEF).
 *
 * There is no official Anycubic specification. The layout is the community-documented one
 * (DnG-Crafts ACE-RFID), which is based on one example tag, so treat it as less certain than
 * the other formats. Offsets are bytes from the start of page 4 (byte = (page - 4) * 4):
 *   page 4      header 7B 00 65 00 (meaning not documented; used here as the signature)
 *   pages 5-8   SKU, ASCII          pages 10-13  brand, ASCII      pages 15-18  material, ASCII
 *   page 20     color, bytes A B G R
 *   page 24     nozzle min, max (16-bit little-endian, degrees C)
 *   page 29     bed min, max (16-bit little-endian, degrees C)
 *   page 30     diameter (hundredths of mm) and length (m), 16-bit little-endian
 * Other pages are not documented. The tag has no weight and no per-spool serial number.
 */
data class AnycubicTag(
    val uid: String,
    val sku: String,
    val brand: String,
    val material: String,
    val colorArgb: Int,
    val nozzleMinC: Int,
    val nozzleMaxC: Int,
    val bedMinC: Int,
    val bedMaxC: Int,
    val diameterMm: Double,
    val lengthM: Int,
) {
    val colorHex: String get() = "#%06X".format(colorArgb and 0xFFFFFF)

    companion object {
        /** Bytes needed: pages 4 to 31. */
        const val MIN_BYTES = 28 * 4
        private val HEADER = byteArrayOf(0x7B, 0x00, 0x65, 0x00)

        /**
         * Parses user memory starting at page 4. Returns null unless the header matches and the
         * material field is printable ASCII, so other NTAG tags are not mistaken for ACE spools.
         */
        fun parse(uid: String, mem: ByteArray): AnycubicTag? {
            if (mem.size < MIN_BYTES) return null
            for (i in HEADER.indices) if (mem[i] != HEADER[i]) return null
            val material = ascii(mem, 44, 16)?.trim().orEmpty()
            if (material.isEmpty()) return null
            // Color bytes are A, B, G, R; the alpha byte is not used.
            val b = u8(mem, 65); val g = u8(mem, 66); val r = u8(mem, 67)
            return AnycubicTag(
                uid = uid,
                sku = ascii(mem, 4, 16)?.trim().orEmpty(),
                brand = ascii(mem, 24, 16)?.trim().orEmpty(),
                material = material,
                colorArgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b,
                nozzleMinC = u16(mem, 80), nozzleMaxC = u16(mem, 82),
                bedMinC = u16(mem, 100), bedMaxC = u16(mem, 102),
                diameterMm = u16(mem, 104) / 100.0, lengthM = u16(mem, 106),
            )
        }

        private fun u8(b: ByteArray, off: Int) = b[off].toInt() and 0xFF
        private fun u16(b: ByteArray, off: Int) = u8(b, off) or (u8(b, off + 1) shl 8)

        /** ASCII text up to the first zero byte, or null if it contains non-printable bytes. */
        private fun ascii(b: ByteArray, off: Int, len: Int): String? {
            val sb = StringBuilder()
            for (i in off until minOf(off + len, b.size)) {
                val c = u8(b, i)
                if (c == 0) break
                if (c < 0x20 || c > 0x7E) return null
                sb.append(c.toChar())
            }
            return sb.toString()
        }
    }
}
