// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Test

class InventorySortTest {
    private fun spool(id: String, type: String, detail: String, color: String, hex: String?, pct: Int) =
        SpoolItem(
            id = id, filamentType = type, detailedFilamentType = detail, colorName = color,
            colorHex = listOfNotNull(hex), percentLeft = pct, addedAt = 1, updatedAt = 1,
        )

    private val red = spool("red", "PLA", "PLA Basic", "Red", "#D32F2FFF", 80)
    private val blue = spool("blue", "PETG", "PETG HF", "Blue", "#1E5BD6FF", 20)
    private val lime = spool("lime", "PETG", "PETG HF", "Lime", "#6EE53CFF", 100)
    private val white = spool("white", "PETG", "PETG HF", "White", "#FFFFFFFF", 50)
    private val black = spool("black", "PLA", "PLA Matte", "Black", "#000000FF", 5)
    private val gray = spool("gray", "ABS", "ABS", "Gray", "#808080FF", 60)
    private val manual = spool("manual", "TPU", "TPU 95A", "Mystery", null, 70)
    private val all = listOf(red, blue, lime, white, black, gray, manual)

    private fun ids(mode: SortMode, desc: Boolean = false) = InventorySort.sort(all, mode, desc).map { it.id }

    @Test
    fun byTypeThenDetailThenColor() {
        assertEquals(listOf("gray", "blue", "lime", "white", "red", "black", "manual"), ids(SortMode.TYPE))
    }

    @Test
    fun byColorHueThenNeutralsDarkToLightThenNoColor() {
        // red (hue 0) -> lime (~102) -> blue (~220); then black, gray, white; then no color
        assertEquals(listOf("red", "lime", "blue", "black", "gray", "white", "manual"), ids(SortMode.COLOR))
    }

    @Test
    fun byUsedMostUsedFirst() {
        assertEquals(listOf("black", "blue", "white", "gray", "manual", "red", "lime"), ids(SortMode.USED))
    }

    @Test
    fun descendingReverses() {
        assertEquals(ids(SortMode.USED).reversed(), ids(SortMode.USED, desc = true))
        assertEquals(ids(SortMode.TYPE).reversed(), ids(SortMode.TYPE, desc = true))
    }

    @Test
    fun dualColorUsesFirstColor() {
        val dual = red.copy(id = "dual", colorHex = listOf("#1E5BD6FF", "#D32F2FFF"))
        assertEquals(InventorySort.colorKey(blue), InventorySort.colorKey(dual))
    }
}
