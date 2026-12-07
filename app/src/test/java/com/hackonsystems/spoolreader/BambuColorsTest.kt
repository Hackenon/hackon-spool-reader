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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BambuColorsTest {
    @get:Rule val tmp = TemporaryFolder()

    /** The bundled table, read from the app's assets (unit tests run in the app module dir). */
    private val table: BambuColors by lazy {
        BambuColors(File("src/main/assets/bambu_colors.json").readText())
    }

    private fun tag(name: String): BambuTag {
        val bytes = javaClass.classLoader!!.getResourceAsStream("dumps/$name")!!.readBytes()
        val n = BambuTag.BLOCK_SIZE
        return BambuTag.parse((0 until bytes.size / n).map { bytes.copyOfRange(it * n, (it + 1) * n) })
    }

    @Test
    fun bundledTableLoads() {
        assertTrue("expected hundreds of colors, got ${table.size}", table.size > 200)
    }

    @Test
    fun ownerSpoolsGetOfficialNames() {
        val white = tag("petg-hf-white.bin")
        val lime = tag("petg-hf-lime.bin")
        assertEquals("White", table.officialName(white.materialId, white.variantId, white.colorHex))
        assertEquals("Lime Green", table.officialName(lime.materialId, lime.variantId, lime.colorHex))
    }

    @Test
    fun knownCodes() {
        assertEquals("Blue", table.officialName("GFG02", "G02-B0", emptyList()))
        assertEquals("Orange", table.officialName("GFA00", "A00-A0", emptyList()))
    }

    @Test
    fun fallsBackToExactColorWhenCodeUnknown() {
        assertEquals("Lime Green", table.officialName("GFG02", "", listOf("#6ee53cff")))
    }

    @Test
    fun unknownReturnsNull() {
        assertNull(table.officialName("", "G02-W0", emptyList()))
        assertNull(table.officialName("GFZZZ", "ZZZ-Q9", listOf("#123456FF")))
    }

    @Test
    fun languageWithEnglishFallback() {
        val json = """{"entries":[{"id":"GFX00","code":"R0","type":"X","colors":["#FF0000FF"],
            "names":{"en":"Red","de":"Rot"}}]}"""
        val t = BambuColors(json)
        assertEquals("Rot", t.officialName("GFX00", "X00-R0", emptyList(), "de"))
        assertEquals("Red", t.officialName("GFX00", "X00-R0", emptyList(), "ja"))
    }

    @Test
    fun nameForMarksApproximateFallback() {
        val name = BambuColors.nameFor(null, "GFG02", "G02-W0", listOf("#FFFFFFFF"), listOf(-1), "en")
        assertTrue(name, name.startsWith(BambuColors.APPROX))
        assertEquals("White", BambuColors.nameFor(table, "GFG02", "G02-W0", listOf("#FFFFFFFF"), listOf(-1), "en"))
    }

    @Test
    fun backfillRenamesScannedSpoolsOnly() {
        val dir = tmp.newFolder()
        val store = InventoryStore(dir)
        val lime = tag("petg-hf-lime.bin")
        store.add(SpoolItem.fromTag(lime, 100, "Green"))
        store.add(SpoolItem(filamentType = "PLA", colorName = "Mystery", materialId = "GFG02",
            variantId = "G02-W0", source = SpoolItem.SOURCE_MANUAL))
        assertEquals(1, store.backfillNames(table, "en"))
        val names = InventoryStore(dir).all().map { it.colorName }.sorted()
        assertEquals(listOf("Lime Green", "Mystery"), names)
        assertEquals(0, store.backfillNames(table, "en"))
    }
}
