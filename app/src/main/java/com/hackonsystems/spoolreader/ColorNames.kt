// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/**
 * Rough, human-friendly name for a color, by nearest match in a small palette.
 * GUESS: the tag does not store Bambu's marketing color name (e.g. "Jade White"),
 * so this is an approximation. The exact name could later be looked up from the
 * variant ID (block 1) if we build or find a table of Bambu variant IDs.
 */
object ColorNames {
    private val palette = listOf(
        "Black" to 0x000000, "Charcoal" to 0x3A3A3A, "Gray" to 0x808080, "Silver" to 0xC0C0C0,
        "White" to 0xFFFFFF, "Ivory" to 0xF2EFE0, "Red" to 0xD32F2F, "Maroon" to 0x7B1E1E,
        "Pink" to 0xF48FB1, "Magenta" to 0xD81B60, "Orange" to 0xFF7F00, "Brown" to 0x7B4A2D,
        "Beige" to 0xD9C3A0, "Gold" to 0xD4AF37, "Yellow" to 0xFFE000, "Lime" to 0xA4D233,
        "Green" to 0x2E9E44, "Dark Green" to 0x1B5E20, "Teal" to 0x00897B, "Cyan" to 0x00BCD4,
        "Light Blue" to 0x7EC8F2, "Blue" to 0x1E5BD6, "Navy" to 0x1A237E, "Purple" to 0x7B3FA0,
        "Lavender" to 0xB39DDB,
    )

    fun nearest(argb: Int): String {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val best = palette.minBy { (_, c) ->
            val dr = r - ((c shr 16) and 0xFF)
            val dg = g - ((c shr 8) and 0xFF)
            val db = b - (c and 0xFF)
            // weighted RGB distance, cheap approximation of perceived difference
            2 * dr * dr + 4 * dg * dg + 3 * db * db
        }.first
        val alpha = (argb ushr 24) and 0xFF
        return if (alpha in 1..0xFE) "$best (translucent)" else best
    }
}
