// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.nfc.Tag
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import java.io.IOException

sealed class ReadResult {
    data class Success(val tag: BambuTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    data class QidiSuccess(val tag: QidiTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    data class OpenSpoolSuccess(val tag: OpenSpoolTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    data class OpenTag3DSuccess(val tag: OpenTag3DTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    data class AnycubicSuccess(val tag: AnycubicTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    /** An NTAG/Ultralight tag was read but it is not OpenSpool, OpenTag3D or Anycubic ACE data. */
    data class UnknownTag(val uidHex: String) : ReadResult()
    /** The phone sees the tag but cannot speak MIFARE Classic (common on non-NXP NFC chips). */
    data class MifareUnsupported(val uidHex: String) : ReadResult()
    /** Neither the Bambu keys derived from the UID nor QIDI's default key opened the tag. */
    data class AuthFailed(val uidHex: String, val sector: Int) : ReadResult()
    /** QIDI's default key opened the tag, but block 4 does not hold QIDI filament data (blank or another card). */
    data class NoFilamentData(val uidHex: String) : ReadResult()
    data class Error(val message: String) : ReadResult()
}

/**
 * Reads a filament spool tag and works out which ecosystem it belongs to.
 * NTAG/Ultralight tags (OpenSpool, OpenTag3D, Anycubic ACE) are read as plain pages. MIFARE Classic
 * tags try Bambu Lab first (keys derived from the UID), then QIDI Box (default key).
 * Creality CFS and stock Snapmaker U1 tags are not supported. Must be called off the main thread.
 */
object SpoolTagReader {
    private const val SECTORS_TO_READ = 5   // Bambu: blocks 0..19; data lives in blocks 0..17
    private const val TIMEOUT_MS = 1000

    fun read(tag: Tag): ReadResult {
        val uid = tag.id
        val uidHex = BambuTag.hex(uid)

        val techs = tag.techList.toList()
        if (MifareUltralight::class.java.name in techs && MifareClassic::class.java.name !in techs) {
            return readNtag(tag, uidHex)
        }

        val mifare = try {
            MifareClassic.get(tag)
        } catch (e: RuntimeException) {
            // Some non-NXP phones throw here instead of returning null.
            null
        } ?: return ReadResult.MifareUnsupported(uidHex)

        if (uid.size != 4) {
            return ReadResult.Error("Unexpected UID length ${uid.size} bytes ($uidHex). Bambu Lab and QIDI tags use 4-byte UIDs.")
        }

        try {
            mifare.connect()
            mifare.timeout = TIMEOUT_MS
            val keys = BambuKeys.deriveKeysA(uid)
            if (mifare.authenticateSectorWithKeyA(0, keys[0])) return readBambu(mifare, keys)
            // Sector 0 did not open with the Bambu key, so this is not a Bambu tag. A failed
            // authentication leaves the tag deselected, so reconnect before trying QIDI.
            reconnect(mifare)
            return readQidi(mifare, uidHex)
        } catch (e: IOException) {
            return ReadResult.Error("Lost the tag while reading. Hold the phone still on the spool and try again. (${e.message})")
        } finally {
            try { mifare.close() } catch (_: IOException) {}
        }
    }

    private fun reconnect(mifare: MifareClassic) {
        try { mifare.close() } catch (_: IOException) {}
        mifare.connect()
        mifare.timeout = TIMEOUT_MS
    }

    /** Reads sectors 0..4 (blocks 0..17) of a Bambu Lab tag. Sector 0 is already unlocked. */
    private fun readBambu(mifare: MifareClassic, keys: List<ByteArray>): ReadResult {
        val blocks = MutableList<ByteArray?>(SECTORS_TO_READ * 4) { null }
        for (sector in 0 until SECTORS_TO_READ) {
            if (sector != 0 && !mifare.authenticateSectorWithKeyA(sector, keys[sector])) continue
            val first = mifare.sectorToBlock(sector)
            for (i in 0 until mifare.getBlockCountInSector(sector)) {
                blocks[first + i] = mifare.readBlock(first + i)
            }
        }
        return ReadResult.Success(BambuTag.parse(blocks), blocks)
    }

    /** Reads block 4 (sector 1, block 0) of a QIDI Box tag using the factory default key. */
    private fun readQidi(mifare: MifareClassic, uidHex: String): ReadResult {
        val sector = QidiTag.DATA_SECTOR
        var unlocked = mifare.authenticateSectorWithKeyA(sector, MifareClassic.KEY_DEFAULT)
        if (!unlocked) {
            reconnect(mifare)
            unlocked = mifare.authenticateSectorWithKeyB(sector, MifareClassic.KEY_DEFAULT)
        }
        if (!unlocked) return ReadResult.AuthFailed(uidHex, sector)

        val block = mifare.readBlock(QidiTag.DATA_BLOCK)
        val tag = QidiTag.parse(uidHex, block) ?: return ReadResult.NoFilamentData(uidHex)
        val raw = MutableList<ByteArray?>(QidiTag.DATA_BLOCK + 1) { null }
        raw[QidiTag.DATA_BLOCK] = block
        return ReadResult.QidiSuccess(tag, raw)
    }

    // ---- NTAG / Ultralight (OpenSpool, OpenTag3D, Anycubic ACE) ----

    private const val NTAG_MAX_BYTES = 320     // user memory to read, from page 4 (20 reads of 16 bytes)
    private const val NTAG_MIN_BYTES = AnycubicTag.MIN_BYTES

    private fun readNtag(tag: Tag, uidHex: String): ReadResult {
        val ul = try { MifareUltralight.get(tag) } catch (e: RuntimeException) { null }
            ?: return ReadResult.UnknownTag(uidHex)
        try {
            ul.connect()
            ul.timeout = TIMEOUT_MS
            // Page 3 is the NFC Forum capability container: E1, version, size/8, access.
            val head = ul.readPages(0)
            val formatted = (head[12].toInt() and 0xFF) == 0xE1
            val userBytes = (head[14].toInt() and 0xFF) * 8
            val wanted = (if (formatted) userBytes else NTAG_MIN_BYTES).coerceIn(NTAG_MIN_BYTES, NTAG_MAX_BYTES)

            val chunks = ArrayList<ByteArray>()
            var page = 4
            while (chunks.size * 16 < wanted) {
                val c = try { ul.readPages(page) } catch (e: IOException) {
                    if (chunks.isEmpty()) throw e else break   // ran past the end of a small tag
                }
                chunks += c
                page += 4
            }
            val mem = chunks.fold(ByteArray(0)) { acc, c -> acc + c }
            val raw: List<ByteArray?> = chunks

            val records = NdefTlv.records(mem)
            records.firstOrNull { it.tnf == NdefTlv.TNF_MIME && it.type == OpenTag3DTag.MIME }?.let { r ->
                OpenTag3DTag.parse(uidHex, r.payload)?.let { return ReadResult.OpenTag3DSuccess(it, raw) }
            }
            records.firstOrNull { it.tnf == NdefTlv.TNF_MIME && it.type == "application/json" }?.let { r ->
                OpenSpoolTag.parse(uidHex, String(r.payload, Charsets.UTF_8))?.let { return ReadResult.OpenSpoolSuccess(it, raw) }
            }
            AnycubicTag.parse(uidHex, mem)?.let { return ReadResult.AnycubicSuccess(it, raw) }
            return ReadResult.UnknownTag(uidHex)
        } catch (e: IOException) {
            return ReadResult.Error("Lost the tag while reading. Hold the phone still on the spool and try again. (${e.message})")
        } finally {
            try { ul.close() } catch (_: IOException) {}
        }
    }
}
