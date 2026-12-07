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
                saveDump(result)
                showTag(result)
                offerInventory(result.tag)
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
     * Keeps the raw blocks of the last read of each spool in filesDir/dumps/<spool key>.bin
     * (16 bytes per block, unread blocks as zeros). Private app storage; useful for debugging
     * and for building test data from real spools.
     */
    private fun saveDump(result: ReadResult.Success) {
        try {
            val dir = java.io.File(filesDir, "dumps").apply { mkdirs() }
            val bytes = java.io.ByteArrayOutputStream()
            result.rawBlocks.forEach { bytes.write(it ?: ByteArray(BambuTag.BLOCK_SIZE)) }
            java.io.File(dir, SpoolItem.spoolKey(result.tag) + ".bin").writeBytes(bytes.toByteArray())
        } catch (_: java.io.IOException) {
            // A failed debug dump must never block reading the spool.
        }
    }

    // ---- Inventory flow ----

    private fun spoolLabel(t: BambuTag): String {
        val type = t.detailedFilamentType.ifBlank { t.filamentType }.ifBlank { "Unknown filament" }
        val color = t.colors.joinToString(" / ") { ColorNames.nearest(it) }
        return "$type, $color"
    }

    private fun offerInventory(t: BambuTag) {
        if (dialogOpen()) return
        val existing = store.findBySpoolKey(SpoolItem.spoolKey(t))
        updateInventoryState(existing)
        activeDialog = if (existing == null) askAdd(t) else askExisting(existing)
    }

    private fun askAdd(t: BambuTag): AlertDialog =
        AlertDialog.Builder(this)
            .setTitle(R.string.add_spool_title)
            .setMessage(spoolLabel(t))
            .setPositiveButton(R.string.new_full_spool) { _, _ -> addSpool(t, 100) }
            .setNeutralButton(R.string.partial_spool) { _, _ ->
                activeDialog = askPercent(getString(R.string.partial_spool), 50) { pct -> addSpool(t, pct) }
            }
            .setNegativeButton(R.string.cancel, null)
            .showSticky()

    private fun addSpool(t: BambuTag, percent: Int) {
        val item = SpoolItem.fromTag(t, percent)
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

        colorText.text = t.colors.indices.joinToString(" / ") { i ->
            "${ColorNames.nearest(t.colors[i])}  ${t.colorHex[i]}"
        }

        details.text = buildString {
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
}
