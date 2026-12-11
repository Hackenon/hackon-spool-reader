// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.content.res.ColorStateList
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import java.io.File
import java.time.LocalDate

class InventoryActivity : AppCompatActivity() {
    private lateinit var store: InventoryStore
    private lateinit var list: RecyclerView
    private lateinit var empty: TextView
    private lateinit var summary: TextView
    private val adapter = SpoolAdapter(::editPercent, ::confirmDelete)
    private lateinit var sortButtons: Map<SortMode, MaterialButton>
    private var sortMode = SortMode.TYPE
    private var sortDescending = false

    private val saveCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeCsv(uri)
    }
    private val openCsv = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readCsv(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inventory)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.check_inventory)
        store = InventoryStore.get(this)
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        summary = findViewById(R.id.summary)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        findViewById<Button>(R.id.addManual).setOnClickListener { addManually() }
        findViewById<Button>(R.id.spreadsheet).setOnClickListener { spreadsheetMenu() }

        val prefs = getPreferences(MODE_PRIVATE)
        sortMode = runCatching { SortMode.valueOf(prefs.getString(PREF_SORT, null) ?: "") }.getOrDefault(SortMode.TYPE)
        sortDescending = prefs.getBoolean(PREF_DESC, false)
        sortButtons = mapOf(
            SortMode.TYPE to findViewById(R.id.sortType),
            SortMode.COLOR to findViewById(R.id.sortColor),
            SortMode.USED to findViewById(R.id.sortUsed),
        )
        sortButtons.forEach { (mode, button) ->
            button.setOnClickListener {
                // Tapping the active sort flips its direction; another one switches to it.
                if (mode == sortMode) sortDescending = !sortDescending
                else { sortMode = mode; sortDescending = false }
                prefs.edit().putString(PREF_SORT, sortMode.name).putBoolean(PREF_DESC, sortDescending).apply()
                refresh()
            }
        }
    }

    private fun updateSortButtons() {
        val phos = getColor(R.color.hackon_phos)
        val black = getColor(R.color.hackon_bg)
        val labels = mapOf(SortMode.TYPE to R.string.sort_type, SortMode.COLOR to R.string.sort_color, SortMode.USED to R.string.sort_used)
        sortButtons.forEach { (mode, button) ->
            val active = mode == sortMode
            button.text = getString(labels.getValue(mode)) + if (active) (if (sortDescending) " ▼" else " ▲") else ""
            button.backgroundTintList = ColorStateList.valueOf(if (active) phos else 0)
            button.setTextColor(if (active) black else phos)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        updateSortButtons()
        val items = InventorySort.sort(store.all(), sortMode, sortDescending)
        adapter.submit(items)
        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        list.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        val grams = items.sumOf { it.gramsLeft ?: 0 }
        summary.text = resources.getQuantityString(R.plurals.inventory_count, items.size, items.size) +
            if (grams > 0) getString(R.string.total_grams, grams) else ""
    }

    private fun csvName() = "spool-inventory-${LocalDate.now()}.csv"

    private fun spreadsheetMenu() {
        val choices = arrayOf(getString(R.string.export_share), getString(R.string.export_save), getString(R.string.import_csv))
        AlertDialog.Builder(this)
            .setTitle(R.string.spreadsheet_title)
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> shareCsv()
                    1 -> if (store.count() == 0) toastEmpty() else saveCsv.launch(csvName())
                    else -> openCsv.launch(arrayOf("*/*"))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .showSticky()
    }

    private fun toastEmpty() = Toast.makeText(this, R.string.export_empty, Toast.LENGTH_SHORT).show()

    private fun shareCsv() {
        if (store.count() == 0) { toastEmpty(); return }
        try {
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, csvName())
            file.writeText(InventoryCsv.toCsv(store.all()), Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.export_share)))
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.export_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun writeCsv(uri: Uri) {
        try {
            val items = store.all()
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(InventoryCsv.toCsv(items).toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, getString(R.string.export_saved_toast, items.size), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.export_failed, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun readCsv(uri: Uri) {
        val parsed = try {
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            InventoryCsv.parse(String(bytes, Charsets.UTF_8))
        } catch (e: Exception) { null }
        if (parsed == null) {
            Toast.makeText(this, R.string.import_failed, Toast.LENGTH_LONG).show(); return
        }
        val merge = InventoryCsv.merge(store.all(), parsed.items)
        if (merge.added == 0 && merge.updated == 0) {
            Toast.makeText(this, R.string.import_nothing, Toast.LENGTH_LONG).show(); return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.import_confirm_title)
            .setMessage(getString(R.string.import_confirm_message, merge.added, merge.updated, merge.unchanged, parsed.skipped))
            .setPositiveButton(R.string.import_button) { _, _ ->
                store.replaceAll(merge.items)
                refresh()
                Toast.makeText(this, getString(R.string.import_done_toast, merge.added, merge.updated), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .showSticky()
    }

    private fun label(item: SpoolItem) = "${item.displayType}, ${item.colorName.ifBlank { "no color" }}"

    private fun editPercent(item: SpoolItem) {
        askPercent(label(item), item.percentLeft) { pct ->
            store.updatePercent(item.id, pct)
            refresh()
        }
    }

    private fun confirmDelete(item: SpoolItem) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_confirm_title)
            .setMessage(label(item))
            .setPositiveButton(R.string.delete) { _, _ ->
                store.delete(item.id)
                refresh()
                Toast.makeText(this, R.string.removed_toast, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .showSticky()
    }

    private fun addManually() {
        val pad = dp(20)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(8), pad, 0)
        }
        fun field(hint: Int, type: Int = InputType.TYPE_CLASS_TEXT, text: String = ""): EditText =
            EditText(this).apply {
                setHint(hint); inputType = type; setText(text)
                form.addView(this)
            }
        val type = field(R.string.hint_type, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        val colorName = field(R.string.hint_color_name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        val colorHex = field(R.string.hint_color_hex)
        val weight = field(R.string.hint_weight, InputType.TYPE_CLASS_NUMBER, "1000")
        form.addView(TextView(this).apply { setText(R.string.percent_left_prompt); setPadding(0, dp(12), 0, 0) })
        val picker = PercentPicker(this, 100)
        picker.view.setPadding(0, 0, 0, 0)
        form.addView(picker.view)

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.add_manually)
            .setView(android.widget.ScrollView(this).apply { addView(form) })
            .setPositiveButton(R.string.save, null)   // overridden below so bad input keeps the dialog open
            .setNegativeButton(R.string.cancel, null)
            .showSticky()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val t = type.text.toString().trim()
            if (t.isEmpty()) { type.error = getString(R.string.error_type); return@setOnClickListener }
            val hexIn = colorHex.text.toString().trim()
            val hex = if (hexIn.isEmpty()) null else InventoryJson.parseColor(hexIn)?.let {
                "#" + hexIn.removePrefix("#").uppercase()
            }
            if (hexIn.isNotEmpty() && hex == null) { colorHex.error = getString(R.string.error_hex); return@setOnClickListener }
            val name = colorName.text.toString().trim().ifEmpty {
                hex?.let { BambuColors.APPROX + ColorNames.nearest(InventoryJson.parseColor(it)!!) } ?: ""
            }
            store.add(SpoolItem(
                filamentType = t,
                detailedFilamentType = t,
                colorHex = listOfNotNull(hex),
                colorName = name,
                spoolWeightGrams = weight.text.toString().toIntOrNull() ?: 0,
                percentLeft = picker.value,
                source = SpoolItem.SOURCE_MANUAL,
                ecosystem = Ecosystem.OTHER,
            ))
            dialog.dismiss()
            refresh()
            Toast.makeText(this, getString(R.string.added_toast, picker.value), Toast.LENGTH_SHORT).show()
        }
    }
}

private const val PREF_SORT = "sort_mode"
private const val PREF_DESC = "sort_descending"

private class SpoolAdapter(
    private val onTap: (SpoolItem) -> Unit,
    private val onDelete: (SpoolItem) -> Unit,
) : RecyclerView.Adapter<SpoolAdapter.Holder>() {
    private var items: List<SpoolItem> = emptyList()

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<SpoolItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val swatches: LinearLayout = v.findViewById(R.id.itemSwatches)
        val ecosystem: TextView = v.findViewById(R.id.itemEcosystem)
        val type: TextView = v.findViewById(R.id.itemType)
        val color: TextView = v.findViewById(R.id.itemColor)
        val left: TextView = v.findViewById(R.id.itemLeft)
        val delete: ImageButton = v.findViewById(R.id.itemDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_spool, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: Holder, position: Int) {
        val item = items[position]
        val ctx = h.itemView.context
        h.swatches.showSwatches(item.colors().ifEmpty { listOf(0x00000000) }, 40)
        // Manual entries have no tag, so there is no ecosystem to show.
        h.ecosystem.text = item.ecosystem.label + if (item.brand.isBlank()) "" else "  ·  ${item.brand}"
        h.ecosystem.visibility = if (item.ecosystem == Ecosystem.OTHER) View.GONE else View.VISIBLE
        h.type.text = item.displayType + if (item.source == SpoolItem.SOURCE_MANUAL) "  (manual)" else ""
        h.color.text = listOf(item.colorName, item.colorHex.joinToString(" / "))
            .filter { it.isNotBlank() }.joinToString("  ")
        h.left.text = item.gramsLeft?.let { ctx.getString(R.string.left_with_grams, item.percentLeft, it) }
            ?: ctx.getString(R.string.left_percent, item.percentLeft)
        h.itemView.setOnClickListener { onTap(item) }
        h.itemView.setOnLongClickListener { onDelete(item); true }
        h.delete.setOnClickListener { onDelete(item) }
    }
}
