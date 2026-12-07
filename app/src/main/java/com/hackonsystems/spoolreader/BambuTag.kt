// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decoded contents of a Bambu Lab spool tag.
 * Field layout follows BambuLabRfid.md / parse.py in the RFID-Tag-Guide repo.
 * All numbers on the tag are little-endian.
 */
data class BambuTag(
    val uid: String,
    val filamentType: String,          // block 2, e.g. "PLA"
    val detailedFilamentType: String,  // block 4, e.g. "PLA Basic"
    val colors: List<Int>,             // ARGB ints for Android; 1 or 2 entries
    val colorHex: List<String>,        // "#RRGGBBAA" as stored on the tag
    val materialId: String,            // block 1 bytes 8..15, e.g. "GFA00"
    val variantId: String,             // block 1 bytes 0..7, e.g. "A00-A0"
    val spoolWeightGrams: Int,
    val filamentDiameterMm: Float,
    val filamentLengthM: Int,
    val spoolWidthMm: Float,
    val nozzleDiameterMm: Float,
    val dryingTempC: Int,
    val dryingTimeH: Int,
    val bedTempC: Int,
    val bedTempType: Int,
    val minHotendC: Int,
    val maxHotendC: Int,
    val productionDate: String,
    val trayUid: String,
) {
    companion object {
        const val BLOCK_SIZE = 16

        /**
         * Parse from a list of blocks. Needs blocks 0..17 (sectors 0..4).
         * Blocks that could not be read may be passed as null; fields from them are left blank.
         */
        fun parse(blocks: List<ByteArray?>): BambuTag {
            fun b(i: Int): ByteArray = blocks.getOrNull(i) ?: ByteArray(BLOCK_SIZE)

            val colorBytes = mutableListOf(b(5).copyOfRange(0, 4))   // stored as R G B A
            val b16 = b(16)
            val hasExtraColorInfo = b16[0] == 0x02.toByte() && b16[1] == 0x00.toByte()
            val colorCount = if (hasExtraColorInfo) u16(b16, 2) else 1
            if (colorCount == 2) {
                // second color is stored reversed (A B G R)
                colorBytes += b16.copyOfRange(4, 8).reversedArray()
            }

            return BambuTag(
                uid = hex(b(0).copyOfRange(0, 4)),
                filamentType = str(b(2)),
                detailedFilamentType = str(b(4)),
                colors = colorBytes.map(::rgbaToArgb),
                colorHex = colorBytes.map { "#" + hex(it) },
                materialId = str(b(1).copyOfRange(8, 16)),
                variantId = str(b(1).copyOfRange(0, 8)),
                spoolWeightGrams = u16(b(5), 4),
                filamentDiameterMm = f32(b(5), 8),
                filamentLengthM = u16(b(14), 4),
                spoolWidthMm = u16(b(10), 4) / 100f,
                nozzleDiameterMm = Math.round(f32(b(8), 12) * 10) / 10f,
                dryingTempC = u16(b(6), 0),
                dryingTimeH = u16(b(6), 2),
                bedTempType = u16(b(6), 4),
                bedTempC = u16(b(6), 6),
                maxHotendC = u16(b(6), 8),
                minHotendC = u16(b(6), 10),
                productionDate = str(b(12)),
                trayUid = hex(b(9)),
            )
        }

        fun hex(data: ByteArray): String = data.joinToString("") { "%02X".format(it) }

        private fun str(data: ByteArray): String =
            String(data, Charsets.US_ASCII).replace('\u0000', ' ').trim()

        private fun u16(data: ByteArray, offset: Int): Int =
            (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)

        private fun f32(data: ByteArray, offset: Int): Float =
            ByteBuffer.wrap(data, offset, 4).order(ByteOrder.LITTLE_ENDIAN).float

        /** Tag stores R,G,B,A; Android Color ints are A,R,G,B. */
        private fun rgbaToArgb(c: ByteArray): Int {
            val r = c[0].toInt() and 0xFF
            val g = c[1].toInt() and 0xFF
            val bl = c[2].toInt() and 0xFF
            val a = c[3].toInt() and 0xFF
            return (a shl 24) or (r shl 16) or (g shl 8) or bl
        }
    }
}
