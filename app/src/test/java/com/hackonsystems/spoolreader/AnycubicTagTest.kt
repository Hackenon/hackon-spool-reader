// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The dump is the example documented for the community Anycubic ACE layout (pages 4 to 31). */
class AnycubicTagTest {
    private fun page(mem: ByteArray, page: Int, vararg v: Int) {
        v.forEachIndexed { i, x -> mem[(page - 4) * 4 + i] = x.toByte() }
    }

    private fun example(): ByteArray {
        val m = ByteArray(AnycubicTag.MIN_BYTES)
        page(m, 4, 0x7B, 0x00, 0x65, 0x00)
        page(m, 5, 0x41, 0x48, 0x50, 0x4C); page(m, 6, 0x4C, 0x42, 0x2D, 0x31); page(m, 7, 0x30, 0x33, 0, 0)   // AHPLLB-103
        page(m, 10, 0x41, 0x43, 0, 0)                                                                    // AC
        page(m, 15, 0x50, 0x4C, 0x41, 0)                                                                 // PLA
        page(m, 20, 0xFF, 0x00, 0xFF, 0x00)                                                              // ABGR: green
        page(m, 24, 0xC8, 0x00, 0xD2, 0x00)                                                              // 200-210
        page(m, 29, 0x32, 0x00, 0x3C, 0x00)                                                              // 50-60
        page(m, 30, 0xAF, 0x00, 0x4A, 0x01)                                                              // 1.75 mm, 330 m
        page(m, 31, 0xE8, 0x03, 0, 0)
        return m
    }

    @Test
    fun decodesTheDocumentedExample() {
        val t = AnycubicTag.parse("U", example())!!
        assertEquals("AHPLLB-103", t.sku)
        assertEquals("AC", t.brand)
        assertEquals("PLA", t.material)
        assertEquals(0xFF00FF00.toInt(), t.colorArgb)
        assertEquals("#00FF00", t.colorHex)
        assertEquals(200, t.nozzleMinC); assertEquals(210, t.nozzleMaxC)
        assertEquals(50, t.bedMinC); assertEquals(60, t.bedMaxC)
        assertEquals(1.75, t.diameterMm, 0.0001)
        assertEquals(330, t.lengthM)
    }

    @Test
    fun rejectsOtherTags() {
        val wrongHeader = example(); wrongHeader[0] = 0
        assertNull(AnycubicTag.parse("U", wrongHeader))
        val noMaterial = example(); noMaterial.fill(0, 44, 48)
        assertNull(AnycubicTag.parse("U", noMaterial))
        val garbage = example(); garbage[44] = 0x01              // non-printable material text
        assertNull(AnycubicTag.parse("U", garbage))
        assertNull(AnycubicTag.parse("U", ByteArray(20)))
    }
}
