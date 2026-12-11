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
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryCsvTest {
    private val bambu = SpoolItem(
        id = "a1", trayUid = "0123456789ABCDEF0123456789ABCDEF", tagUid = "DEADBEEF",
        filamentType = "PLA", detailedFilamentType = "PLA Basic",
        colorHex = listOf("#FF6A13FF", "#0000FFFF"), colorName = "Orange, \"Blue\"",
        materialId = "GFA00", variantId = "A00-A0", spoolWeightGrams = 1000,
        percentLeft = 42, addedAt = 1_000_000L, updatedAt = 2_000_000L,
        source = SpoolItem.SOURCE_SCAN, ecosystem = Ecosystem.BAMBU,
    )
    private val qidi = SpoolItem(
        id = "q1", trayUid = "04A1B2C3", tagUid = "04A1B2C3", filamentType = "PLA",
        detailedFilamentType = "PLA Rapido", colorHex = listOf("#FAFAFA"), colorName = "White",
        percentLeft = 80, addedAt = 3_000_000L, updatedAt = 3_000_000L,
        source = SpoolItem.SOURCE_SCAN, ecosystem = Ecosystem.QIDI, brand = "Acme, Inc.",
    )
    private val manual = SpoolItem(
        id = "m1", filamentType = "PETG", detailedFilamentType = "PETG", colorName = "Line1\nLine2",
        spoolWeightGrams = 750, percentLeft = 100, addedAt = 5_000_000L, updatedAt = 5_000_000L,
        source = SpoolItem.SOURCE_MANUAL, ecosystem = Ecosystem.OTHER,
    )

    @Test
    fun roundTripKeepsEverything() {
        val csv = InventoryCsv.toCsv(listOf(bambu, qidi, manual))
        assertTrue(csv.startsWith("﻿id,system,"))
        val parsed = InventoryCsv.parse(csv)!!
        assertEquals(0, parsed.skipped)
        assertEquals(setOf(bambu, qidi, manual), parsed.items.toSet())
    }

    @Test
    fun usesCrlfAndShowsSystemLabel() {
        val lines = InventoryCsv.toCsv(listOf(qidi)).split("\r\n")
        assertEquals(3, lines.size)            // header, one row, trailing empty
        assertTrue(lines[1].contains(",QIDI Box,"))
    }

    @Test
    fun formulaLikeTextIsDefusedAndRestored() {
        val evil = manual.copy(colorName = "=HYPERLINK(\"x\")", detailedFilamentType = "-ABS")
        val csv = InventoryCsv.toCsv(listOf(evil))
        assertTrue(csv.contains("'=HYPERLINK"))
        val back = InventoryCsv.parse(csv)!!.items.single()
        assertEquals(evil.colorName, back.colorName)
        assertEquals("-ABS", back.detailedFilamentType)
    }

    @Test
    fun columnOrderAndExtraColumnsDoNotMatter() {
        val text = "notes,percent_left,filament_type,color_name\n" +
            "hello,55%,PLA,Red\n,,,\nx,,,\n"
        val r = InventoryCsv.parse(text)!!
        assertEquals(1, r.items.size)
        assertEquals(1, r.skipped)             // the "x" row has no filament type
        val it = r.items.single()
        assertEquals("PLA", it.filamentType)
        assertEquals(55, it.percentLeft)
        assertEquals(SpoolItem.SOURCE_MANUAL, it.source)
        assertEquals(Ecosystem.OTHER, it.ecosystem)
    }

    @Test
    fun percentIsClampedAndBadNumbersDefault() {
        val r = InventoryCsv.parse("filament_type,percent_left,spool_weight_g\nPLA,250,abc\nABS,-5,1000\nTPU,,\n")!!
        assertEquals(listOf(100, 0, 100), r.items.map { it.percentLeft })
        assertEquals(listOf(0, 1000, 0), r.items.map { it.spoolWeightGrams })
    }

    @Test
    fun notACsvOfOursReturnsNull() {
        assertNull(InventoryCsv.parse(""))
        assertNull(InventoryCsv.parse("name,age\nBob,3\n"))
    }

    @Test
    fun mergeAddsUpdatesAndNeverDeletes() {
        val existing = listOf(bambu, manual)
        val incoming = listOf(
            bambu.copy(percentLeft = 10),                       // same id, edited on the PC
            qidi,                                               // new
            manual,                                             // identical
        )
        val m = InventoryCsv.merge(existing, incoming, now = 9_000_000L)
        assertEquals(1, m.added); assertEquals(1, m.updated); assertEquals(1, m.unchanged)
        assertEquals(3, m.items.size)
        val b = m.items.first { it.id == "a1" }
        assertEquals(10, b.percentLeft)
        assertEquals(9_000_000L, b.updatedAt)
        assertEquals(1_000_000L, b.addedAt)
    }

    @Test
    fun mergeMatchesBySpoolKeyWhenIdDiffers() {
        val fromSheet = bambu.copy(id = "other-id", percentLeft = 5)
        val m = InventoryCsv.merge(listOf(bambu), listOf(fromSheet), now = 1L)
        assertEquals(1, m.items.size)
        assertEquals("a1", m.items.single().id)
        assertEquals(5, m.items.single().percentLeft)
        assertNotNull(m.items.single())
    }
}
