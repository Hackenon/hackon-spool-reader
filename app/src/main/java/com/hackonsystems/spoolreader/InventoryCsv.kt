// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * CSV export and import of the inventory, for editing on a PC in Excel, Google Sheets or
 * LibreOffice. Pure Kotlin (no Android classes) so it can be unit tested on the JVM.
 *
 * The file is UTF-8 with a byte order mark (so Excel shows non-ASCII text correctly), comma
 * separated, CRLF line endings, RFC 4180 quoting. On import columns are found by header name, so
 * their order does not matter and extra columns are ignored.
 */
object InventoryCsv {
    val HEADER = listOf(
        "id", "system", "source", "brand", "filament_type", "detailed_type", "color_name", "color_hex",
        "spool_weight_g", "percent_left", "grams_left", "tag_uid", "spool_key",
        "material_id", "variant_id", "added", "updated",
    )

    /** Separator between several colors of one spool in the color_hex column. */
    private const val COLOR_SEPARATOR = " / "
    private const val BOM = "﻿"

    fun toCsv(items: List<SpoolItem>): String {
        val sb = StringBuilder(BOM)
        sb.append(HEADER.joinToString(",")).append("\r\n")
        InventoryJson.sorted(items).forEach { s ->
            val row = listOf(
                s.id, s.ecosystem.label, s.source, s.brand, s.filamentType, s.detailedFilamentType,
                s.colorName, s.colorHex.joinToString(COLOR_SEPARATOR),
                s.spoolWeightGrams.toString(), s.percentLeft.toString(), s.gramsLeft?.toString() ?: "",
                s.tagUid, s.trayUid, s.materialId, s.variantId, formatTime(s.addedAt), formatTime(s.updatedAt),
            )
            sb.append(row.joinToString(",") { quote(it) }).append("\r\n")
        }
        return sb.toString()
    }

    class ParseResult(val items: List<SpoolItem>, val skipped: Int)

    /**
     * Reads a CSV written by [toCsv] (possibly edited, or saved again by a spreadsheet program).
     * Rows without a filament type are skipped and counted. Returns null if the file has no
     * recognizable header (no filament_type column).
     */
    fun parse(text: String): ParseResult? {
        val rows = readRows(text.removePrefix(BOM))
        if (rows.isEmpty()) return null
        val header = rows[0].map { it.trim().lowercase() }
        val col = header.withIndex().associate { (i, name) -> name to i }
        if ("filament_type" !in col) return null

        fun Array<String>.get(name: String): String {
            val i = col[name] ?: return ""
            return if (i < size) this[i].trim() else ""
        }

        var skipped = 0
        val items = ArrayList<SpoolItem>()
        for (r in rows.drop(1)) {
            val row = r.toTypedArray()
            if (row.all { it.isBlank() }) continue
            val type = unguard(row.get("filament_type"))
            if (type.isBlank()) { skipped++; continue }
            val source = row.get("source").lowercase().let {
                if (it == SpoolItem.SOURCE_MANUAL || it == SpoolItem.SOURCE_SCAN) it
                else if (row.get("spool_key").isBlank() && row.get("tag_uid").isBlank()) SpoolItem.SOURCE_MANUAL
                else SpoolItem.SOURCE_SCAN
            }
            val system = row.get("system")
            val ecosystem = Ecosystem.values().firstOrNull {
                it.label.equals(system, true) || it.id.equals(system, true)
            } ?: if (source == SpoolItem.SOURCE_MANUAL) Ecosystem.OTHER else Ecosystem.BAMBU
            val now = System.currentTimeMillis()
            val added = parseTime(row.get("added")) ?: now
            items += SpoolItem(
                id = row.get("id").ifBlank { java.util.UUID.randomUUID().toString() },
                trayUid = row.get("spool_key"),
                tagUid = row.get("tag_uid"),
                filamentType = type,
                detailedFilamentType = unguard(row.get("detailed_type")),
                colorHex = row.get("color_hex").split('/', ';', ',').map { it.trim() }.filter { it.isNotEmpty() },
                colorName = unguard(row.get("color_name")),
                brand = unguard(row.get("brand")),
                materialId = row.get("material_id"),
                variantId = row.get("variant_id"),
                spoolWeightGrams = row.get("spool_weight_g").toDoubleOrNull()?.toInt()?.coerceAtLeast(0) ?: 0,
                percentLeft = row.get("percent_left").removeSuffix("%").trim().toDoubleOrNull()
                    ?.toInt()?.coerceIn(0, 100) ?: 100,
                addedAt = added,
                updatedAt = parseTime(row.get("updated")) ?: added,
                source = source,
                ecosystem = ecosystem,
            )
        }
        return ParseResult(items, skipped)
    }

    class MergeResult(val items: List<SpoolItem>, val added: Int, val updated: Int, val unchanged: Int)

    /**
     * Merges imported rows into the inventory. A row matches an existing spool by id, then by
     * spool key (so a Bambu spool scanned on the phone is not duplicated by a spreadsheet row).
     * The spreadsheet wins for matched spools, because importing is a deliberate act; nothing is
     * ever deleted, so a spool removed from the sheet stays in the app.
     */
    fun merge(existing: List<SpoolItem>, incoming: List<SpoolItem>, now: Long = System.currentTimeMillis()): MergeResult {
        val items = existing.toMutableList()
        var added = 0; var updated = 0; var unchanged = 0
        for (inc in incoming) {
            val i = items.indexOfFirst { it.id == inc.id }.takeIf { it >= 0 }
                ?: if (inc.trayUid.isBlank()) -1 else items.indexOfFirst { it.trayUid == inc.trayUid }
            if (i < 0) { items += inc; added++; continue }
            val old = items[i]
            val merged = inc.copy(id = old.id, addedAt = old.addedAt, updatedAt = old.updatedAt)
            if (merged == old) { unchanged++; continue }
            items[i] = merged.copy(updatedAt = now)
            updated++
        }
        return MergeResult(items, added, updated, unchanged)
    }

    private fun formatTime(ms: Long): String =
        if (ms <= 0L) "" else DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(ms))

    private fun parseTime(s: String): Long? =
        if (s.isBlank()) null else runCatching { Instant.parse(s.trim()).toEpochMilli() }.getOrNull()

    /** Quotes a cell, and defuses spreadsheet formulas (a text cell that starts with = + - @). */
    private fun quote(value: String): String {
        val v = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
        return if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }

    private fun unguard(v: String): String =
        if (v.length > 1 && v[0] == '\'' && v[1] in "=+-@") v.substring(1) else v

    /** RFC 4180 reader: quoted cells may contain commas, quotes ("") and line breaks. */
    private fun readRows(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endCell() { row.add(cell.toString()); cell.setLength(0) }
        fun endRow() { endCell(); rows.add(row); row = ArrayList() }
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> endCell()
                '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; endRow() }
                '\n' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
