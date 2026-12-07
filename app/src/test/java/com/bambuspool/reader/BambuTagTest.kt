// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.bambuspool.reader

import org.junit.Assert.assertEquals
import org.junit.Test

/** Test vectors come from examples/exampleDump.bin and exampleKeyfile.bin in the RFID-Tag-Guide repo. */
class BambuTagTest {
    private fun hex(s: String) = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val exampleBlocks = listOf(
        "75886B1D8B080400034339DB5B5E0A90", "4130302D4130000047464130300000 00".replace(" ", ""),
        "504C4100000000000000000000000000", "6E5B0EC6EF7C87878769000000000000",
        "504C4120426173696300000000000000", "FF6A13FFFA0000000000E03F00000000",
        "3700080001002D00DC00DC0000000000", "4CE96076285F87878769000000000000",
        "8813100EE803E8039A99193FCDCC4C3E", "D7AC3B89A16B47C4B061728044E1F2D5",
        "00000000E11900000000000000000000", "0B0373BE835B87878769000000000000",
        "323032325F31305F31355F30385F3236", "36303932323032000000000000000000",
        "00000000520000000000000000000000", "906B2736C95887878769000000000000",
        "00000000000000000000000000000000", "00000000000000000000000000000000",
    ).map(::hex)

    @Test
    fun derivesKnownKeys() {
        val keys = BambuKeys.deriveKeysA(hex("75886B1D")).map { BambuTag.hex(it) }
        assertEquals(16, keys.size)
        assertEquals("6E5B0EC6EF7C", keys[0])
        assertEquals("4CE96076285F", keys[1])
        assertEquals("0B0373BE835B", keys[2])
        assertEquals("906B2736C958", keys[3])
        assertEquals("0A7C3AA6E3CB", keys[4])
        assertEquals("D9805EEC7045", keys[15])
    }

    @Test
    fun parsesExampleDump() {
        val t = BambuTag.parse(exampleBlocks)
        assertEquals("75886B1D", t.uid)
        assertEquals("PLA", t.filamentType)
        assertEquals("PLA Basic", t.detailedFilamentType)
        assertEquals(listOf("#FF6A13FF"), t.colorHex)
        assertEquals(0xFFFF6A13.toInt(), t.colors[0])
        assertEquals("GFA00", t.materialId)
        assertEquals("A00-A0", t.variantId)
        assertEquals(250, t.spoolWeightGrams)
        assertEquals(1.75f, t.filamentDiameterMm, 0.001f)
        assertEquals(82, t.filamentLengthM)
        assertEquals(66.25f, t.spoolWidthMm, 0.001f)
        assertEquals(220, t.maxHotendC)
        assertEquals(220, t.minHotendC)
        assertEquals(45, t.bedTempC)
        assertEquals(55, t.dryingTempC)
        assertEquals(8, t.dryingTimeH)
        assertEquals("2022_10_15_08_26", t.productionDate)
        assertEquals("Orange", ColorNames.nearest(t.colors[0]))
    }

    @Test
    fun parsesSecondColor() {
        val blocks = exampleBlocks.toMutableList()
        // format 0x0002, count 2, second color stored reversed (A B G R) -> #0000FFFF (blue)
        blocks[16] = hex("02000200FFFF00000000000000000000")
        val t = BambuTag.parse(blocks)
        assertEquals(listOf("#FF6A13FF", "#0000FFFF"), t.colorHex)
    }
}
