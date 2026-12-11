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

class InventoryJsonTest {

    private val scanned = SpoolItem(
        id = "a1", trayUid = "0123456789ABCDEF0123456789ABCDEF", tagUid = "DEADBEEF",
        filamentType = "PLA", detailedFilamentType = "PLA Basic",
        colorHex = listOf("#FF6A13FF", "#0000FFFF"), colorName = "Orange / Blue",
        materialId = "GFA00", variantId = "A00-A0", spoolWeightGrams = 1000,
        percentLeft = 42, addedAt = 1000L, updatedAt = 2000L, source = SpoolItem.SOURCE_SCAN,
    )
    private val manual = SpoolItem(
        id = "b2", filamentType = "PETG", detailedFilamentType = "PETG", colorName = "Black",
        spoolWeightGrams = 0, percentLeft = 100, addedAt = 5L, updatedAt = 5L, source = SpoolItem.SOURCE_MANUAL,
    )

    @Test
    fun roundTrip() {
        val back = InventoryJson.fromJson(InventoryJson.toJson(listOf(scanned, manual)))
        assertEquals(listOf(scanned, manual), back)
    }

    @Test
    fun emptyAndMissingFields() {
        assertEquals(emptyList<SpoolItem>(), InventoryJson.fromJson(""))
        val item = InventoryJson.fromJson("""[{"id":"x","filamentType":"ABS"}]""").single()
        assertEquals("ABS", item.filamentType)
        assertEquals(100, item.percentLeft)
        assertEquals(emptyList<String>(), item.colorHex)
    }

    @Test
    fun gramsLeft() {
        assertEquals(420, scanned.gramsLeft)
        assertNull(manual.gramsLeft)
    }

    @Test
    fun parseColor() {
        assertEquals(0xFFFF6A13.toInt(), InventoryJson.parseColor("#FF6A13FF"))   // tag RGBA
        assertEquals(0x80FF6A13.toInt(), InventoryJson.parseColor("#FF6A1380"))
        assertEquals(0xFF00FF00.toInt(), InventoryJson.parseColor("00ff00"))
        assertNull(InventoryJson.parseColor("#12345"))
        assertNull(InventoryJson.parseColor("#GG0000"))
    }

    @Test
    fun sortedByTypeThenColor() {
        val a = manual.copy(id = "1", detailedFilamentType = "PLA Basic", colorName = "White")
        val b = manual.copy(id = "2", detailedFilamentType = "ABS", colorName = "Red")
        val c = manual.copy(id = "3", detailedFilamentType = "pla basic", colorName = "Black")
        assertEquals(listOf("2", "3", "1"), InventoryJson.sorted(listOf(a, b, c)).map { it.id })
    }

    @Test
    fun ecosystemRoundTripsAndOldFilesAreMigrated() {
        val qidi = scanned.copy(id = "q1", trayUid = "11223344", ecosystem = Ecosystem.QIDI)
        val bambu = scanned.copy(id = "b1", ecosystem = Ecosystem.BAMBU)
        assertEquals(listOf(qidi, bambu), InventoryJson.fromJson(InventoryJson.toJson(listOf(qidi, bambu))))

        // inventory.json written before multi-brand support has no "ecosystem" field.
        val old = InventoryJson.fromJson(
            """[{"id":"s","source":"scan","filamentType":"PLA"},{"id":"m","source":"manual","filamentType":"PETG"},""" +
                """{"id":"u","source":"scan","ecosystem":"from-the-future"}]"""
        )
        assertEquals(Ecosystem.BAMBU, old[0].ecosystem)
        assertEquals(Ecosystem.OTHER, old[1].ecosystem)
        assertEquals(Ecosystem.BAMBU, old[2].ecosystem)               // unknown id falls back like a missing one
    }

    @Test
    fun fromTagIsBambu() {
        val blank = BambuTag.parse(List(18) { null })
        assertEquals(Ecosystem.BAMBU, SpoolItem.fromTag(blank, 100, "x").ecosystem)
    }

    @Test
    fun spoolKeyFallsBackToTagUid() {
        val blank = BambuTag.parse(List(18) { null })
        assertEquals(blank.uid, SpoolItem.spoolKey(blank))
        val withTray = blank.copy(trayUid = "00112233")
        assertEquals("00112233", SpoolItem.spoolKey(withTray))
    }
}
