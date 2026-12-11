// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class ScanActivity : AppCompatActivity(), NfcAdapter.ReaderCallback {

    private var nfcAdapter: NfcAdapter? = null
    private lateinit var store: InventoryStore

    private lateinit var status: TextView
    private lateinit var resultCard: View
    private lateinit var swatches: LinearLayout
    private lateinit var filamentTitle: TextView
    private lateinit var colorText: TextView
    private lateinit var inventoryState: TextView
    private lateinit var details: TextView
    private lateinit var raw: TextView
    private lateinit var settingsButton: Button

    /** While an inventory dialog is open, further tag reads are ignored. */
    private var activeDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        filamentTitle = findViewById(R.id.filamentTitle)
        setTitle(R.string.scan_spools)
        store = InventoryStore.get(this)
        status = findViewById(R.id.status)
        resultCard = findViewById(R.id.resultCard)
        swatches = findViewById(R.id.swatches)
        colorText = findViewById(R.id.colorText)
        inventoryState = findViewById(R.id.inventoryState)
        details = findViewById(R.id.details)
        raw = findViewById(R.id.raw)
        settingsButton = findViewById(R.id.nfcSettings)
        settingsButton.setOnClickListener { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish(); return true
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter
        settingsButton.visibility = View.GONE
        when {
            adapter == null -> status.setText(R.string.no_nfc)
            !adapter.isEnabled -> {
                status.setText(R.string.nfc_off)
                settingsButton.visibility = View.VISIBLE
            }
            else -> {
                if (resultCard.visibility != View.VISIBLE) {
                    status.text = getString(R.string.ready) +
                        if (!hasMifareClassic()) "\n\n" + getString(R.string.mifare_warning) else ""
                }
                adapter.enableReaderMode(
                    this, this,
                    NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                    null
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        super.onDestroy()
    }

    /** NXP-based phones advertise this feature; others usually cannot read MIFARE Classic. */
    private fun hasMifareClassic(): Boolean =
        packageManager.hasSystemFeature("com.nxp.mifare")

    private fun dialogOpen(): Boolean = activeDialog?.isShowing == true

    // Called on a binder thread by Android when a tag is in range.
    override fun onTagDiscovered(tag: Tag) {
        var busy = false
        runOnUiThreadBlocking { busy = dialogOpen() }
        if (busy) return
        runOnUiThread { status.setText(R.string.reading) }
        val result = SpoolTagReader.read(tag)
        runOnUiThread { show(result) }
    }

    private fun runOnUiThreadBlocking(block: () -> Unit) {
        val latch = java.util.concurrent.CountDownLatch(1)
        runOnUiThread { try { block() } finally { latch.countDown() } }
        latch.await()
    }

    private fun show(result: ReadResult) {
        if (isFinishing || isDestroyed) return
        when (result) {
            is ReadResult.Success -> {
                saveDump(SpoolItem.spoolKey(result.tag), result.rawBlocks)
                showTag(result)
                val t = result.tag
                offerInventory(SpoolItem.spoolKey(t), spoolLabel(t)) { pct ->
                    SpoolItem.fromTag(t, pct, ColorTable.nameFor(this, t))
                }
            }
            is ReadResult.QidiSuccess -> {
                saveDump("qidi-" + SpoolItem.qidiKey(result.tag), result.rawBlocks)
                showQidiTag(result)
                val t = result.tag
                offerInventory(SpoolItem.qidiKey(t), qidiLabel(t)) { pct ->
                    SpoolItem.fromQidi(t, pct, qidiColorName(t))
                }
            }
            is ReadResult.OpenSpoolSuccess -> {
                saveDump("openspool-" + result.tag.uid, result.rawBlocks)
                showOpenSpool(result)
                val t = result.tag
                offerInventory(SpoolItem.tagKey(t.uid), "OpenSpool ${t.type}, ${t.brand}".trimEnd(',', ' ')) { pct ->
                    SpoolItem.fromOpenSpool(t, pct)
                }
            }
            is ReadResult.OpenTag3DSuccess -> {
                saveDump("opentag3d-" + result.tag.uid, result.rawBlocks)
                showOpenTag3D(result)
                val t = result.tag
                offerInventory(SpoolItem.tagKey(t.uid), "${t.brand} ${t.detailedMaterial}".trim()) { pct ->
                    SpoolItem.fromOpenTag3D(t, pct)
                }
            }
            is ReadResult.AnycubicSuccess -> {
                saveDump("anycubic-" + result.tag.uid, result.rawBlocks)
                showAnycubic(result)
                val t = result.tag
                offerInventory(SpoolItem.tagKey(t.uid), "Anycubic ${t.material}") { pct ->
                    SpoolItem.fromAnycubic(t, pct)
                }
            }
            is ReadResult.UnknownTag -> {
                resultCard.visibility = View.GONE
                status.text = getString(R.string.unknown_tag, result.uidHex)
            }
            is ReadResult.NoFilamentData -> {
                resultCard.visibility = View.GONE
                status.text = getString(R.string.no_filament_data, result.uidHex)
            }
            is ReadResult.MifareUnsupported -> {
                resultCard.visibility = View.GONE
                status.text = getString(R.string.mifare_unsupported, result.uidHex)
            }
            is ReadResult.AuthFailed -> {
                resultCard.visibility = View.GONE
                status.text = getString(R.string.auth_failed, result.uidHex)
            }
            is ReadResult.Error -> {
                resultCard.visibility = View.GONE
                status.text = result.message
            }
        }
    }

    /**
     * Keeps the raw blocks of the last read of each spool in filesDir/dumps/<name>.bin
     * (16 bytes per block, unread blocks as zeros). Private app storage; useful for debugging
     * and for building test data from real spools. Bambu dumps are named by spool key,
     * QIDI dumps "qidi-<tag UID>".
     */
    private fun saveDump(name: String, rawBlocks: List<ByteArray?>) {
        try {
            val dir = java.io.File(filesDir, "dumps").apply { mkdirs() }
            val bytes = java.io.ByteArrayOutputStream()
            rawBlocks.forEach { bytes.write(it ?: ByteArray(BambuTag.BLOCK_SIZE)) }
            java.io.File(dir, "$name.bin").writeBytes(bytes.toByteArray())
        } catch (_: java.io.IOException) {
            // A failed debug dump must never block reading the spool.
        }
    }

    // ---- Inventory flow ----

    private fun spoolLabel(t: BambuTag): String {
        val type = t.detailedFilamentType.ifBlank { t.filamentType }.ifBlank { "Unknown filament" }
        val color = ColorTable.nameFor(this, t)
        return "$type, $color"
    }

    private fun qidiColorName(t: QidiTag): String = BambuColors.APPROX + ColorNames.nearest(t.colorArgb)

    private fun qidiLabel(t: QidiTag): String = "QIDI ${t.materialName}, ${qidiColorName(t)}"

    /** Offers to add the scanned spool (any ecosystem) or, if it is already there, to update it. */
    private fun offerInventory(key: String, label: String, build: (percent: Int) -> SpoolItem) {
        if (dialogOpen()) return
        val existing = store.findBySpoolKey(key)
        updateInventoryState(existing)
        activeDialog = if (existing == null) askAdd(label, build) else askExisting(existing)
    }

    private fun askAdd(label: String, build: (percent: Int) -> SpoolItem): AlertDialog =
        AlertDialog.Builder(this)
            .setTitle(R.string.add_spool_title)
            .setMessage(label)
            .setPositiveButton(R.string.new_full_spool) { _, _ -> addSpool(build, 100) }
            .setNeutralButton(R.string.partial_spool) { _, _ ->
                activeDialog = askPercent(getString(R.string.partial_spool), 50) { pct -> addSpool(build, pct) }
            }
            .setNegativeButton(R.string.cancel, null)
            .showSticky()

    private fun addSpool(build: (percent: Int) -> SpoolItem, percent: Int) {
        val item = build(percent)
        store.add(item)
        updateInventoryState(item)
        status.setText(R.string.read_ok)
        Toast.makeText(this, getString(R.string.added_toast, item.percentLeft), Toast.LENGTH_SHORT).show()
    }

    private fun askExisting(item: SpoolItem): AlertDialog =
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.already_in_inventory, item.percentLeft))
            .setMessage("${item.displayType}, ${item.colorName}")
            .setPositiveButton(R.string.done, null)
            .setNeutralButton(R.string.update_percent) { _, _ ->
                activeDialog = askPercent(getString(R.string.update_percent), item.percentLeft) { pct ->
                    store.updatePercent(item.id, pct)
                    updateInventoryState(store.findBySpoolKey(item.trayUid))
                    Toast.makeText(this, getString(R.string.updated_toast, pct), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.remove_from_inventory) { _, _ ->
                activeDialog = AlertDialog.Builder(this)
                    .setTitle(R.string.delete_confirm_title)
                    .setMessage("${item.displayType}, ${item.colorName}")
                    .setPositiveButton(R.string.delete) { _, _ ->
                        store.delete(item.id)
                        updateInventoryState(null)
                        Toast.makeText(this, R.string.removed_toast, Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .showSticky()
            }
            .showSticky()

    private fun updateInventoryState(item: SpoolItem?) {
        inventoryState.text = if (item == null) getString(R.string.not_in_inventory)
        else getString(R.string.in_inventory_state, item.percentLeft)
    }

    // ---- Tag details ----

    private fun showTag(result: ReadResult.Success) {
        val t = result.tag
        status.setText(R.string.read_ok)
        resultCard.visibility = View.VISIBLE

        filamentTitle.text = t.detailedFilamentType.ifBlank { t.filamentType }.ifBlank { "Unknown filament" }
        swatches.showSwatches(t.colors, 72)

        colorText.text = ColorTable.nameFor(this, t) + "\n" + t.colorHex.joinToString(" / ")

        details.text = buildString {
            appendLine("System: ${Ecosystem.BAMBU.label}")
            appendLine("Type: ${t.filamentType}")
            appendLine("Material ID: ${t.materialId}   Variant: ${t.variantId}")
            appendLine("Diameter: %.2f mm   Spool: %d g   Length: %d m".format(t.filamentDiameterMm, t.spoolWeightGrams, t.filamentLengthM))
            appendLine("Hotend: ${t.minHotendC}–${t.maxHotendC} °C   Bed: ${t.bedTempC} °C")
            appendLine("Drying: ${t.dryingTempC} °C for ${t.dryingTimeH} h")
            appendLine("Nozzle: ${t.nozzleDiameterMm} mm   Spool width: ${t.spoolWidthMm} mm")
            appendLine("Produced: ${t.productionDate}")
            appendLine("Tag UID: ${t.uid}")
            append("Tray UID: ${t.trayUid}")
        }

        raw.text = result.rawBlocks.mapIndexed { i, b ->
            "%02d: %s".format(i, b?.joinToString(" ") { "%02X".format(it) } ?: "(not read)")
        }.joinToString("\n")
    }

    private fun showQidiTag(result: ReadResult.QidiSuccess) {
        val t = result.tag
        status.setText(R.string.read_ok)
        resultCard.visibility = View.VISIBLE

        filamentTitle.text = t.materialName
        swatches.showSwatches(listOf(t.colorArgb), 72)
        colorText.text = qidiColorName(t) + "\n" + t.colorHex

        details.text = buildString {
            appendLine("System: ${Ecosystem.QIDI.label}")
            appendLine("Type: ${t.filamentType}")
            appendLine("Material code: ${t.materialCode}   Color code: ${t.colorCode}")
            appendLine("Manufacturer code: ${t.manufacturerCode}")
            appendLine("Tag UID: ${t.uid}")
            append(getString(R.string.qidi_note))
        }

        raw.text = result.rawBlocks.mapIndexed { i, b ->
            "%02d: %s".format(i, b?.joinToString(" ") { "%02X".format(it) } ?: "(not read)")
        }.joinToString("\n")
    }

    private fun showRaw(rawBlocks: List<ByteArray?>) {
        raw.text = rawBlocks.mapIndexed { i, b ->
            "%02d: %s".format(i, b?.joinToString(" ") { "%02X".format(it) } ?: "(not read)")
        }.joinToString("\n")
    }

    private fun showOpenSpool(result: ReadResult.OpenSpoolSuccess) {
        val t = result.tag
        status.setText(R.string.read_ok)
        resultCard.visibility = View.VISIBLE
        filamentTitle.text = t.type
        swatches.showSwatches(listOfNotNull(t.colorArgb), 72)
        colorText.text = (t.colorArgb?.let { BambuColors.APPROX + ColorNames.nearest(it) } ?: "") + "\n" + (t.colorHex ?: "")
        details.text = buildString {
            appendLine("System: ${Ecosystem.OPENSPOOL.label}")
            appendLine("Type: ${t.type}   Brand: ${t.brand.ifBlank { "-" }}")
            appendLine("Temperature: ${t.minTempC ?: "?"}–${t.maxTempC ?: "?"} °C   Format version: ${t.version.ifBlank { "?" }}")
            appendLine("Tag UID: ${t.uid}")
            append(getString(R.string.openspool_note))
        }
        showRaw(result.rawBlocks)
    }

    private fun showOpenTag3D(result: ReadResult.OpenTag3DSuccess) {
        val t = result.tag
        status.setText(R.string.read_ok)
        resultCard.visibility = View.VISIBLE
        filamentTitle.text = t.detailedMaterial
        swatches.showSwatches(t.colorsArgb.ifEmpty { listOf(0x00000000) }, 72)
        colorText.text = t.colorName.ifBlank { t.colorsArgb.firstOrNull()?.let { BambuColors.APPROX + ColorNames.nearest(it) } ?: "" } +
            "\n" + t.colorsArgb.joinToString(" / ") { "#%06X".format(it and 0xFFFFFF) }
        details.text = buildString {
            appendLine("System: ${Ecosystem.OPENTAG3D.label}")
            appendLine("Brand: ${t.brand.ifBlank { "-" }}   SKU: ${t.sku.ifBlank { "-" }}")
            appendLine("Diameter: %.2f mm   Weight: %d g   Empty spool: %d g   Length: %d m".format(t.diameterMm, t.targetWeightG, t.emptySpoolG, t.lengthM))
            appendLine("Print: ${t.minPrintC}–${t.maxPrintC} °C (target ${t.targetPrintC})   Bed: ${t.bedMinC}–${t.bedMaxC} °C (target ${t.bedTargetC})")
            appendLine("Density: %.3f g/cm³".format(t.densityGcm3))
            if (t.manufactureDate.isNotEmpty()) appendLine("Produced: ${t.manufactureDate}")
            if (t.serial.isNotBlank()) appendLine("Batch / serial: ${t.serial}")
            appendLine("Tag format: OpenTag3D ${t.versionText}" + if (t.newerThanKnown) " (newer than this app knows; some fields may be missed)" else "")
            append("Tag UID: ${t.uid}")
        }
        showRaw(result.rawBlocks)
    }

    private fun showAnycubic(result: ReadResult.AnycubicSuccess) {
        val t = result.tag
        status.setText(R.string.read_ok)
        resultCard.visibility = View.VISIBLE
        filamentTitle.text = t.material
        swatches.showSwatches(listOf(t.colorArgb), 72)
        colorText.text = BambuColors.APPROX + ColorNames.nearest(t.colorArgb) + "\n" + t.colorHex
        details.text = buildString {
            appendLine("System: ${Ecosystem.ANYCUBIC.label}")
            appendLine("Brand: ${t.brand.ifBlank { "-" }}   SKU: ${t.sku.ifBlank { "-" }}")
            appendLine("Diameter: %.2f mm   Length: %d m".format(t.diameterMm, t.lengthM))
            appendLine("Nozzle: ${t.nozzleMinC}–${t.nozzleMaxC} °C   Bed: ${t.bedMinC}–${t.bedMaxC} °C")
            appendLine("Tag UID: ${t.uid}")
            append(getString(R.string.anycubic_note))
        }
        showRaw(result.rawBlocks)
    }
}
