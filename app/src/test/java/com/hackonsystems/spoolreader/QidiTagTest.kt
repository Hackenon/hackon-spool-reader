// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Test data is made up from QIDI's published tag guide (wiki.qidi3d.com, QIDI BOX RFID-Tag-Guide),
 * not read from a real spool: no real QIDI tag dump has been tested yet.
 */
class QidiTagTest {
    private fun block(vararg first: Int): ByteArray =
        ByteArray(16).also { b -> first.forEachIndexed { i, v -> b[i] = v.toByte() } }

    @Test
    fun parsesMaterialColorAndManufacturer() {
        val t = QidiTag.parse("AABBCCDD", block(2, 1, 1))!!
        assertEquals("AABBCCDD", t.uid)
        assertEquals(2, t.materialCode)
        assertEquals("PLA Matte", t.materialName)
        assertEquals("PLA", t.filamentType)
        assertEquals(1, t.colorCode)
        assertEquals(0xFFFAFAFA.toInt(), t.colorArgb)
        assertEquals("#FAFAFA", t.colorHex)
        assertEquals(1, t.manufacturerCode)
    }

    @Test
    fun usesTheLastCodesInTheTables() {
        val t = QidiTag.parse("00000000", block(50, 24, 1))!!
        assertEquals("TPU", t.materialName)
        assertEquals("#B87F2B", t.colorHex)
        val petgCf = QidiTag.parse("00000000", block(42, 2, 1))!!
        assertEquals("PETG-CF", petgCf.materialName)
        assertEquals("PETG-CF", petgCf.filamentType)
        assertEquals("#060606", petgCf.colorHex)
    }

    @Test
    fun codesQidiLeavesBlankAreStillSpools() {
        val t = QidiTag.parse("00000000", block(9, 5, 1))!!
        assertEquals("Unknown (code 9)", t.materialName)
    }

    @Test
    fun blankAndOutOfRangeBlocksAreNotSpools() {
        assertNull(QidiTag.parse("00000000", ByteArray(16)))          // blank tag, all zeros
        assertNull(QidiTag.parse("00000000", block(51, 1, 1)))        // material above 50
        assertNull(QidiTag.parse("00000000", block(7, 0, 1)))         // color 0
        assertNull(QidiTag.parse("00000000", block(7, 25, 1)))        // color above 24
        assertNull(QidiTag.parse("00000000", byteArrayOf(7, 1)))      // too short
        assertNotNull(QidiTag.parse("00000000", block(7, 1, 0)))      // manufacturer code is not validated
    }

    @Test
    fun tablesAreComplete() {
        for (c in QidiCodes.COLOR_RANGE) assertEquals(0xFF, (QidiCodes.colorArgb(c) ushr 24) and 0xFF)
        assertEquals(0xFF000000.toInt(), QidiCodes.colorArgb(0))     // out of range falls back to black
        assertEquals("PLA", QidiCodes.materialName(1))
        assertEquals("PVA", QidiCodes.materialName(47))
        assertEquals("PETG Basic", QidiCodes.materialName(39))
    }

    @Test
    fun spoolItemFromQidiTag() {
        val tag = QidiTag.parse("11223344", block(41, 23, 1))!!
        val item = SpoolItem.fromQidi(tag, 150, "≈ Orange")
        assertEquals(Ecosystem.QIDI, item.ecosystem)
        assertEquals("11223344", item.trayUid)
        assertEquals("11223344", SpoolItem.qidiKey(tag))
        assertEquals("PETG", item.filamentType)
        assertEquals("PETG Rapido", item.displayType)
        assertEquals(listOf("#F28636"), item.colorHex)
        assertEquals(100, item.percentLeft)                          // clamped
        assertNull(item.gramsLeft)                                    // QIDI tags have no weight
    }
}
