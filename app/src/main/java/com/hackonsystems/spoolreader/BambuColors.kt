// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.json.JSONObject

/**
 * Bambu Lab's official color names, from Bambu Studio's filaments_color_codes.json
 * (bundled as assets/bambu_colors.json; refresh with tools/update_bambu_colors.py).
 *
 * The tag stores a material ID (block 1, e.g. "GFG02") and a variant ID (e.g. "G02-W0");
 * the part after '-' is Bambu's color code ("W0"). Pure Kotlin + org.json, so it is unit tested.
 */
class BambuColors(json: String) {
    private class Entry(val id: String, val code: String, val colors: List<String>, val names: Map<String, String>)

    private val byCode = HashMap<String, Entry>()
    private val byColor = HashMap<String, Entry>()

    init {
        val arr = JSONObject(json).getJSONArray("entries")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val colorsArr = o.getJSONArray("colors")
            val namesObj = o.getJSONObject("names")
            val e = Entry(
                id = o.getString("id"),
                code = o.getString("code"),
                colors = (0 until colorsArr.length()).map { colorsArr.getString(it).uppercase() },
                names = namesObj.keys().asSequence().associateWith { namesObj.getString(it) },
            )
            byCode["${e.id}|${e.code}"] = e
            e.colors.firstOrNull()?.let { byColor.putIfAbsent("${e.id}|$it", e) }
        }
    }

    val size: Int get() = byCode.size

    /**
     * Official name for a spool, in [language] when Bambu has a translation, else English.
     * Tries material ID + color code, then material ID + exact first color. Null if unknown.
     */
    fun officialName(materialId: String, variantId: String, colorHex: List<String>, language: String = "en"): String? {
        if (materialId.isBlank()) return null
        val code = variantId.substringAfter('-', "").trim()
        val entry = byCode["$materialId|$code"].takeIf { code.isNotEmpty() }
            ?: colorHex.firstOrNull()?.let { byColor["$materialId|${it.uppercase()}"] }
            ?: return null
        return entry.names[language]?.takeIf { it.isNotBlank() } ?: entry.names["en"]
    }

    companion object {
        /** Marks a name guessed from the color value rather than Bambu's table. */
        const val APPROX = "≈ "

        /** Official name if known, else the nearest palette name(s) marked approximate. */
        fun nameFor(
            table: BambuColors?, materialId: String, variantId: String,
            colorHex: List<String>, colors: List<Int>, language: String,
        ): String =
            table?.officialName(materialId, variantId, colorHex, language)
                ?: (APPROX + colors.joinToString(" / ") { ColorNames.nearest(it) })
    }
}
