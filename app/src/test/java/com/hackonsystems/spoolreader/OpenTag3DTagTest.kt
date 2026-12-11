// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Test payloads are built field by field from the OpenTag3D 2.004 field table. */
class OpenTag3DTagTest {
    private fun put16(b: ByteArray, off: Int, v: Int) { b[off] = (v shr 8).toByte(); b[off + 1] = v.toByte() }
    private fun putText(b: ByteArray, off: Int, s: String) { s.toByteArray().copyInto(b, off) }

    private fun payload(version: Int = 2004): ByteArray {
        val b = ByteArray(0xC0)
        put16(b, 0x00, version)
        putText(b, 0x02, "PLA"); putText(b, 0x07, "CF"); putText(b, 0x0C, "Example Brand")
        putText(b, 0x1C, "Orange")
        byteArrayOf(255.toByte(), 166.toByte(), 77, 255.toByte()).copyInto(b, 0x3C)   // color 1: 255,166,77,255
        byteArrayOf(0, 0, 255.toByte(), 255.toByte()).copyInto(b, 0x40)               // color 2: blue
        putText(b, 0x4C, "2024-01-23-1234"); putText(b, 0x6C, "G00-A01")
        put16(b, 0x84, 2024); b[0x86] = 1; b[0x87] = 23
        put16(b, 0x8C, 1750)
        b[0x90] = 42; b[0x91] = 38; b[0x92] = 45         // 210, 190, 225 C
        b[0x94] = 12; b[0x95] = 8; b[0x96] = 12          // 60, 40, 60 C
        put16(b, 0x9C, 1240); put16(b, 0x9E, 1000); put16(b, 0xA0, 105); put16(b, 0xA2, 336)
        return b
    }

    @Test
    fun decodesTheFieldTableExamples() {
        val t = OpenTag3DTag.parse("U", payload())!!
        assertEquals("PLA", t.baseMaterial); assertEquals("CF", t.modifiers); assertEquals("PLA CF", t.detailedMaterial)
        assertEquals("Example Brand", t.brand); assertEquals("Orange", t.colorName)
        assertEquals(listOf(0xFFFFA64D.toInt(), 0xFF0000FF.toInt()), t.colorsArgb)
        assertEquals("2024-01-23-1234", t.serial); assertEquals("G00-A01", t.sku)
        assertEquals("2024-01-23", t.manufactureDate)
        assertEquals(1.75, t.diameterMm, 0.0001)
        assertEquals(210, t.targetPrintC); assertEquals(190, t.minPrintC); assertEquals(225, t.maxPrintC)
        assertEquals(60, t.bedTargetC); assertEquals(40, t.bedMinC); assertEquals(60, t.bedMaxC)
        assertEquals(1.24, t.densityGcm3, 0.0001)
        assertEquals(1000, t.targetWeightG); assertEquals(105, t.emptySpoolG); assertEquals(336, t.lengthM)
        assertEquals("2.004", t.versionText)
    }

    @Test
    fun shortPayloadsReadMissingBytesAsZero() {
        val short = payload().copyOf(0x94)      // ends before bed temperatures and everything after
        val t = OpenTag3DTag.parse("U", short)!!
        assertEquals(210, t.targetPrintC)
        assertEquals(0, t.bedMaxC)
        assertEquals(0, t.targetWeightG)
    }

    @Test
    fun versionsAndRequiredFields() {
        assertNull(OpenTag3DTag.parse("U", payload(1234)))          // other major version
        assertNull(OpenTag3DTag.parse("U", payload(3000)))
        assertTrue(OpenTag3DTag.parse("U", payload(2007))!!.newerThanKnown)   // newer minor: parsed, flagged
        val noMaterial = payload(); noMaterial.fill(0, 0x02, 0x07)
        assertNull(OpenTag3DTag.parse("U", noMaterial))
        val noDiameter = payload(); put16(noDiameter, 0x8C, 0)
        assertNull(OpenTag3DTag.parse("U", noDiameter))
        assertNull(OpenTag3DTag.parse("U", ByteArray(1)))
    }

    @Test
    fun emptyColorSlotsAreSkipped() {
        val b = payload(); b.fill(0, 0x40, 0x44)
        assertEquals(1, OpenTag3DTag.parse("U", b)!!.colorsArgb.size)
    }
}
