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

class OpenSpoolTagTest {
    private val example = """{"protocol":"openspool","version":"1.0","type":"PLA","color_hex":"FFAABB","brand":"Generic","min_temp":"220","max_temp":"240"}"""

    @Test
    fun parsesTheDocumentedExample() {
        val t = OpenSpoolTag.parse("04AABBCCDDEE80", example)!!
        assertEquals("PLA", t.type)
        assertEquals("Generic", t.brand)
        assertEquals("#FFAABB", t.colorHex)
        assertEquals(0xFFFFAABB.toInt(), t.colorArgb)
        assertEquals(220, t.minTempC)
        assertEquals(240, t.maxTempC)
        assertEquals("1.0", t.version)
    }

    @Test
    fun fieldValidation() {
        fun f(protocol: String = "openspool", type: String = "PETG", color: String = "00FF00", min: String = "230", max: String = "250") =
            OpenSpoolTag.fromFields("U", protocol, "1.0", type, color, "B", min, max)
        assertEquals("PETG", f()!!.type)
        assertEquals("PETG", f(protocol = "OpenSpool")!!.type)
        assertNull(f(protocol = "other"))
        assertNull(f(type = " "))
        assertNull(f(color = "XYZ")!!.colorRgb)            // bad color: tag still accepted, no color
        assertEquals(0x00FF00, f(color = "#00ff0080")!!.colorRgb)   // alpha dropped
        assertNull(f(min = "hot")!!.minTempC)
    }

    @Test
    fun numbersAsJsonNumbersAreAccepted() {
        val t = OpenSpoolTag.parse("U", """{"protocol":"openspool","type":"ABS","min_temp":240,"max_temp":260}""")!!
        assertEquals(240, t.minTempC)
        assertEquals(260, t.maxTempC)
    }

    @Test
    fun notOpenSpoolJson() {
        assertNull(OpenSpoolTag.parse("U", "not json"))
        assertNull(OpenSpoolTag.parse("U", """{"name":"x"}"""))
    }
}
