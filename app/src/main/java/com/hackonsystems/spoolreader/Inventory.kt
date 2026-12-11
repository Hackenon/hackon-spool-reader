// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * One spool in the inventory, from any supported ecosystem. Manual items have no trayUid/tagUid.
 * [trayUid] is the spool's identity key: Bambu's tray UID, or the tag UID for QIDI
 * (QIDI tags carry no spool serial number).
 */
data class SpoolItem(
    val id: String = UUID.randomUUID().toString(),
    val trayUid: String = "",
    val tagUid: String = "",
    val filamentType: String = "",
    val detailedFilamentType: String = "",
    val colorHex: List<String> = emptyList(),   // "#RRGGBBAA" (tag format) or "#RRGGBB"
    val colorName: String = "",
    val brand: String = "",                     // filament brand when the tag says (OpenSpool, OpenTag3D, Anycubic)
    val materialId: String = "",
    val variantId: String = "",
    val spoolWeightGrams: Int = 0,
    val percentLeft: Int = 100,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = addedAt,
    val source: String = SOURCE_SCAN,
    val ecosystem: Ecosystem = Ecosystem.OTHER,
) {
    val displayType: String
        get() = detailedFilamentType.ifBlank { filamentType }.ifBlank { "Unknown filament" }

    /** Approximate grams left, or null when the spool weight is unknown. */
    val gramsLeft: Int?
        get() = if (spoolWeightGrams > 0) spoolWeightGrams * percentLeft / 100 else null

    companion object {
        const val SOURCE_SCAN = "scan"
        const val SOURCE_MANUAL = "manual"

        /**
         * The spool identity for a scanned tag. Both tags on a Bambu spool share the tray UID;
         * fall back to the tag UID if block 9 could not be read.
         */
        fun spoolKey(tag: BambuTag): String =
            tag.trayUid.takeIf { it.isNotBlank() && it.any { c -> c != '0' } } ?: tag.uid

        fun fromTag(tag: BambuTag, percentLeft: Int, colorName: String): SpoolItem = SpoolItem(
            trayUid = spoolKey(tag),
            tagUid = tag.uid,
            filamentType = tag.filamentType,
            detailedFilamentType = tag.detailedFilamentType,
            colorHex = tag.colorHex,
            colorName = colorName,
            materialId = tag.materialId,
            variantId = tag.variantId,
            spoolWeightGrams = tag.spoolWeightGrams,
            percentLeft = percentLeft.coerceIn(0, 100),
            source = SOURCE_SCAN,
            ecosystem = Ecosystem.BAMBU,
        )

        /** QIDI has no spool serial, so the tag UID is the spool key. */
        fun qidiKey(tag: QidiTag): String = tag.uid

        /** OpenSpool, OpenTag3D and Anycubic tags carry no spool serial, so the tag UID is the key. */
        fun tagKey(uid: String): String = uid

        private fun nearestName(argb: Int) = BambuColors.APPROX + ColorNames.nearest(argb)
        private fun hex(argb: Int) = "#%06X".format(argb and 0xFFFFFF)

        fun fromOpenSpool(tag: OpenSpoolTag, percentLeft: Int): SpoolItem = SpoolItem(
            trayUid = tagKey(tag.uid), tagUid = tag.uid,
            filamentType = tag.type, detailedFilamentType = tag.type,
            colorHex = listOfNotNull(tag.colorHex),
            colorName = tag.colorArgb?.let(::nearestName) ?: "",
            brand = tag.brand,
            percentLeft = percentLeft.coerceIn(0, 100),
            source = SOURCE_SCAN, ecosystem = Ecosystem.OPENSPOOL,
        )

        fun fromOpenTag3D(tag: OpenTag3DTag, percentLeft: Int): SpoolItem = SpoolItem(
            trayUid = tagKey(tag.uid), tagUid = tag.uid,
            filamentType = tag.baseMaterial, detailedFilamentType = tag.detailedMaterial,
            colorHex = tag.colorsArgb.map(::hex),
            colorName = tag.colorName.ifBlank { tag.colorsArgb.firstOrNull()?.let(::nearestName) ?: "" },
            brand = tag.brand,
            spoolWeightGrams = tag.targetWeightG,
            percentLeft = percentLeft.coerceIn(0, 100),
            source = SOURCE_SCAN, ecosystem = Ecosystem.OPENTAG3D,
        )

        fun fromAnycubic(tag: AnycubicTag, percentLeft: Int): SpoolItem = SpoolItem(
            trayUid = tagKey(tag.uid), tagUid = tag.uid,
            filamentType = tag.material, detailedFilamentType = tag.material,
            colorHex = listOf(tag.colorHex), colorName = nearestName(tag.colorArgb),
            brand = tag.brand,
            percentLeft = percentLeft.coerceIn(0, 100),
            source = SOURCE_SCAN, ecosystem = Ecosystem.ANYCUBIC,
        )

        fun fromQidi(tag: QidiTag, percentLeft: Int, colorName: String): SpoolItem = SpoolItem(
            trayUid = qidiKey(tag),
            tagUid = tag.uid,
            filamentType = tag.filamentType,
            detailedFilamentType = tag.materialName,
            colorHex = listOf(tag.colorHex),
            colorName = colorName,
            percentLeft = percentLeft.coerceIn(0, 100),
            source = SOURCE_SCAN,
            ecosystem = Ecosystem.QIDI,
        )
    }
}

/** Pure JSON (de)serialization, kept separate from file I/O so it can be unit tested. */
object InventoryJson {
    fun toJson(items: List<SpoolItem>): String {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("trayUid", s.trayUid)
                put("tagUid", s.tagUid)
                put("filamentType", s.filamentType)
                put("detailedFilamentType", s.detailedFilamentType)
                put("colorHex", JSONArray(s.colorHex))
                put("colorName", s.colorName)
                put("brand", s.brand)
                put("materialId", s.materialId)
                put("variantId", s.variantId)
                put("spoolWeightGrams", s.spoolWeightGrams)
                put("percentLeft", s.percentLeft)
                put("addedAt", s.addedAt)
                put("updatedAt", s.updatedAt)
                put("source", s.source)
                put("ecosystem", s.ecosystem.id)
            })
        }
        return arr.toString(2)
    }

    fun fromJson(json: String): List<SpoolItem> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val colors = o.optJSONArray("colorHex")
            val source = o.optString("source", SpoolItem.SOURCE_SCAN)
            SpoolItem(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                trayUid = o.optString("trayUid"),
                tagUid = o.optString("tagUid"),
                filamentType = o.optString("filamentType"),
                detailedFilamentType = o.optString("detailedFilamentType"),
                colorHex = if (colors == null) emptyList() else (0 until colors.length()).map { colors.getString(it) },
                colorName = o.optString("colorName"),
                brand = o.optString("brand"),
                materialId = o.optString("materialId"),
                variantId = o.optString("variantId"),
                spoolWeightGrams = o.optInt("spoolWeightGrams", 0),
                percentLeft = o.optInt("percentLeft", 100),
                addedAt = o.optLong("addedAt", 0L),
                updatedAt = o.optLong("updatedAt", 0L),
                source = source,
                // Files from before multi-brand support have no ecosystem: scanned spools were
                // all Bambu Lab, manual entries have none.
                ecosystem = Ecosystem.fromId(o.optString("ecosystem"))
                    ?: if (source == SpoolItem.SOURCE_MANUAL) Ecosystem.OTHER else Ecosystem.BAMBU,
            )
        }
    }

    /** Parses "#RRGGBBAA" (tag format), "#RRGGBB" or "RRGGBB" into an Android ARGB int, or null. */
    fun parseColor(hex: String): Int? {
        val h = hex.trim().removePrefix("#")
        if (h.any { it.digitToIntOrNull(16) == null }) return null
        return when (h.length) {
            6 -> (0xFF000000 or h.toLong(16)).toInt()
            8 -> {
                val v = h.toLong(16)
                val rgb = (v shr 8) and 0xFFFFFF
                val a = v and 0xFF
                ((a shl 24) or rgb).toInt()
            }
            else -> null
        }
    }

    /** Sort order for the inventory list: filament type, then color name. */
    fun sorted(items: List<SpoolItem>): List<SpoolItem> =
        items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, SpoolItem::displayType)
            .thenBy(String.CASE_INSENSITIVE_ORDER, SpoolItem::colorName))
}

/** Saves the inventory as a JSON array in filesDir/inventory.json. Call from the main thread. */
class InventoryStore(dir: File) {
    private val file = File(dir, "inventory.json")
    private var cache: MutableList<SpoolItem>? = null

    fun all(): List<SpoolItem> = load().toList()

    fun count(): Int = load().size

    fun findBySpoolKey(key: String): SpoolItem? =
        if (key.isBlank()) null else load().firstOrNull { it.trayUid == key }

    fun add(item: SpoolItem) {
        load().add(item); save()
    }

    fun updatePercent(id: String, percent: Int) {
        val items = load()
        val i = items.indexOfFirst { it.id == id }
        if (i < 0) return
        items[i] = items[i].copy(percentLeft = percent.coerceIn(0, 100), updatedAt = System.currentTimeMillis())
        save()
    }

    /**
     * Gives scanned spools Bambu's official color name when the table knows their
     * material and variant IDs. Returns how many entries changed.
     */
    fun backfillNames(table: BambuColors, language: String): Int {
        val items = load()
        var changed = 0
        items.indices.forEach { i ->
            val s = items[i]
            if (s.source != SpoolItem.SOURCE_SCAN || s.ecosystem != Ecosystem.BAMBU) return@forEach
            val official = table.officialName(s.materialId, s.variantId, s.colorHex, language) ?: return@forEach
            if (official != s.colorName) { items[i] = s.copy(colorName = official); changed++ }
        }
        if (changed > 0) save()
        return changed
    }

    /** Replaces the whole list (used by the CSV import after merging). */
    fun replaceAll(items: List<SpoolItem>) {
        val list = load()
        list.clear(); list.addAll(items); save()
    }

    fun delete(id: String) {
        if (load().removeAll { it.id == id }) save()
    }

    private fun load(): MutableList<SpoolItem> {
        cache?.let { return it }
        val items = if (file.exists()) {
            try {
                InventoryJson.fromJson(file.readText()).toMutableList()
            } catch (e: Exception) {
                // Keep the unreadable file instead of overwriting it on the next save.
                file.renameTo(File(file.parentFile, "inventory.corrupt-${System.currentTimeMillis()}.json"))
                mutableListOf()
            }
        } else mutableListOf()
        cache = items
        return items
    }

    private fun save() {
        val tmp = File(file.parentFile, "inventory.json.tmp")
        tmp.writeText(InventoryJson.toJson(load()))
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }

    companion object {
        @Volatile private var instance: InventoryStore? = null
        fun get(context: android.content.Context): InventoryStore =
            instance ?: synchronized(this) {
                instance ?: InventoryStore(context.applicationContext.filesDir).also { store ->
                    instance = store
                    ColorTable.get(context)?.let { store.backfillNames(it, ColorTable.language()) }
                }
            }
    }
}
