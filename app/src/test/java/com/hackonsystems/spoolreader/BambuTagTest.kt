// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Test data: raw blocks 0..19 of two real Bambu Lab PETG HF spools, read by this app on a
 * Pixel 4a (5G). Each dump only exists because the derived keys unlocked every sector on the
 * phone, which is the real check of BambuKeys. (Sector trailers read back with Key A as zeros,
 * as MIFARE Classic always does, so the keys cannot be compared against the dump itself.)
 */
class BambuTagTest {
    private fun dump(name: String): List<ByteArray> {
        val bytes = javaClass.classLoader!!.getResourceAsStream("dumps/$name.bin")!!.use { it.readBytes() }
        assertEquals(20 * BambuTag.BLOCK_SIZE, bytes.size)
        return (0 until 20).map { bytes.copyOfRange(it * BambuTag.BLOCK_SIZE, (it + 1) * BambuTag.BLOCK_SIZE) }
    }

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    /** Regression values; computed independently with Python's hmac/hashlib HKDF. */
    @Test
    fun derivesKeysForRealSpools() {
        val white = BambuKeys.deriveKeysA(hex("BA9322FE")).map { BambuTag.hex(it) }
        assertEquals(16, white.size)
        assertEquals("9AA280B0A3BB", white[0])
        assertEquals("FBE4EED6BBFD", white[1])
        assertEquals("7563B9B07243", white[4])
        assertEquals("5FB7B0814B9E", white[15])

        val lime = BambuKeys.deriveKeysA(hex("0AECBFFD")).map { BambuTag.hex(it) }
        assertEquals("EDB33098C55E", lime[0])
        assertEquals("0DF66950918D", lime[1])
        assertEquals("6830C2E5C7DA", lime[4])
        assertEquals("1617713A18AC", lime[15])
    }

    @Test
    fun parsesWhitePetgHf() {
        val t = BambuTag.parse(dump("petg-hf-white"))
        assertEquals("BA9322FE", t.uid)
        assertEquals("PETG", t.filamentType)
        assertEquals("PETG HF", t.detailedFilamentType)
        assertEquals(listOf("#FFFFFFFF"), t.colorHex)
        assertEquals(0xFFFFFFFF.toInt(), t.colors[0])
        assertEquals("White", ColorNames.nearest(t.colors[0]))
        assertEquals("GFG02", t.materialId)
        assertEquals("G02-W0", t.variantId)
        assertEquals(1000, t.spoolWeightGrams)
        assertEquals(1.75f, t.filamentDiameterMm, 0.001f)
        assertEquals(325, t.filamentLengthM)
        assertEquals(6.66f, t.spoolWidthMm, 0.001f)
        assertEquals(0.2f, t.nozzleDiameterMm, 0.001f)
        assertEquals(230, t.minHotendC)
        assertEquals(260, t.maxHotendC)
        assertEquals(0, t.bedTempC)
        assertEquals(65, t.dryingTempC)
        assertEquals(8, t.dryingTimeH)
        assertEquals("2024_10_19_14_08", t.productionDate)
        assertEquals("E941D3E4F8AD4EB2977A388455BE7893", t.trayUid)
    }

    @Test
    fun parsesLimePetgHf() {
        val t = BambuTag.parse(dump("petg-hf-lime"))
        assertEquals("0AECBFFD", t.uid)
        assertEquals("PETG", t.filamentType)
        assertEquals("PETG HF", t.detailedFilamentType)
        assertEquals(listOf("#6EE53CFF"), t.colorHex)
        assertEquals("Lime", ColorNames.nearest(t.colors[0]))
        assertEquals("GFG02", t.materialId)
        assertEquals("G02-G1", t.variantId)
        assertEquals(1000, t.spoolWeightGrams)
        assertEquals(1.75f, t.filamentDiameterMm, 0.001f)
        assertEquals(325, t.filamentLengthM)
        assertEquals(230, t.minHotendC)
        assertEquals(260, t.maxHotendC)
        assertEquals(65, t.dryingTempC)
        assertEquals(8, t.dryingTimeH)
        assertEquals("2024_08_29_13_14", t.productionDate)
        assertEquals("08855121594544139B4383825B66105C", t.trayUid)
        assertEquals(t.trayUid, SpoolItem.spoolKey(t))
    }

    @Test
    fun parsesSecondColor() {
        val blocks = dump("petg-hf-white").toMutableList()
        // format 0x0002, count 2, second color stored reversed (A B G R) -> #0000FFFF (blue)
        blocks[16] = hex("02000200FFFF00000000000000000000")
        val t = BambuTag.parse(blocks)
        assertEquals(listOf("#FFFFFFFF", "#0000FFFF"), t.colorHex)
    }
}
