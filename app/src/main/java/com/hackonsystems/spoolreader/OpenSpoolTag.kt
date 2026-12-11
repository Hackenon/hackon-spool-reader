// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.json.JSONObject

/**
 * Decoded OpenSpool tag (https://github.com/RobThree/OpenSpool): an NDEF record of MIME type
 * application/json on an NTAG215/216, holding protocol, version, type, color_hex, brand,
 * min_temp and max_temp. The tag carries no weight and no per-spool serial number.
 */
data class OpenSpoolTag(
    val uid: String,
    val version: String,
    val type: String,
    val colorRgb: Int?,       // 0xRRGGBB, or null when color_hex is missing or invalid
    val brand: String,
    val minTempC: Int?,
    val maxTempC: Int?,
) {
    val colorArgb: Int? get() = colorRgb?.let { 0xFF000000.toInt() or it }
    val colorHex: String? get() = colorRgb?.let { "#%06X".format(it) }

    companion object {
        /** Parses the JSON text of the NDEF record, or returns null if it is not an OpenSpool tag. */
        fun parse(uid: String, json: String): OpenSpoolTag? {
            val o = try { JSONObject(json.trim()) } catch (e: Exception) { return null }
            fun s(key: String) = o.optString(key, "")
            return fromFields(uid, s("protocol"), s("version"), s("type"), s("color_hex"), s("brand"), s("min_temp"), s("max_temp"))
        }

        /** Validates already-extracted text fields (values may arrive as JSON strings or numbers). */
        fun fromFields(
            uid: String, protocol: String, version: String, type: String,
            colorHex: String, brand: String, minTemp: String, maxTemp: String,
        ): OpenSpoolTag? {
            if (!protocol.trim().equals("openspool", ignoreCase = true)) return null
            val t = type.trim()
            if (t.isEmpty()) return null
            return OpenSpoolTag(
                uid = uid, version = version.trim(), type = t, colorRgb = parseRgb(colorHex),
                brand = brand.trim(), minTempC = minTemp.trim().toIntOrNull(), maxTempC = maxTemp.trim().toIntOrNull(),
            )
        }

        /** "FFAABB", "#FFAABB" or "FFAABBCC" (alpha ignored) to 0xRRGGBB, or null. */
        fun parseRgb(text: String): Int? {
            val h = text.trim().removePrefix("#")
            if ((h.length != 6 && h.length != 8) || h.any { it.digitToIntOrNull(16) == null }) return null
            return h.substring(0, 6).toInt(16)
        }
    }
}
