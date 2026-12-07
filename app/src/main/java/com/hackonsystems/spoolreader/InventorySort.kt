// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/** Sort orders for the inventory list. Pure Kotlin so it can be unit tested on the JVM. */
enum class SortMode { TYPE, COLOR, USED }

object InventorySort {
    private val text = String.CASE_INSENSITIVE_ORDER

    private val byType: Comparator<SpoolItem> =
        compareBy(text, SpoolItem::filamentType)
            .thenBy(text, SpoolItem::displayType)
            .thenBy(text, SpoolItem::colorName)

    private val byColor: Comparator<SpoolItem> =
        compareBy<SpoolItem> { colorKey(it).group }
            .thenBy { colorKey(it).value }
            .thenBy(text, SpoolItem::colorName)
            .then(byType)

    /** Most used first: lowest % left first, then by type and color. */
    private val byUsed: Comparator<SpoolItem> =
        compareBy<SpoolItem> { it.percentLeft }.then(byType)

    fun sort(items: List<SpoolItem>, mode: SortMode, descending: Boolean = false): List<SpoolItem> {
        val c = when (mode) {
            SortMode.TYPE -> byType
            SortMode.COLOR -> byColor
            SortMode.USED -> byUsed
        }
        return items.sortedWith(if (descending) c.reversed() else c)
    }

    /**
     * Color sort key: chromatic colors (group 0) ordered by hue around the color wheel,
     * then blacks/grays/whites (group 1) ordered dark to light, then spools with no color
     * (group 2). Dual-color spools sort by their first color.
     */
    data class ColorKey(val group: Int, val value: Float)

    fun colorKey(item: SpoolItem): ColorKey {
        val argb = item.colorHex.firstNotNullOfOrNull { InventoryJson.parseColor(it) }
            ?: return ColorKey(2, 0f)
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val lightness = (max + min) / 2f
        // Low saturation (or nearly black/white) counts as neutral.
        val saturation = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * lightness - 1f))
        if (saturation < 0.15f || max < 0.08f || min > 0.94f) return ColorKey(1, lightness)
        val hue = when (max) {
            r -> 60f * (((g - b) / delta) % 6f)
            g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return ColorKey(0, hue)
    }
}
