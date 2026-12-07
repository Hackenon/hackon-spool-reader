// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.nfc.Tag
import android.nfc.tech.MifareClassic
import java.io.IOException

sealed class ReadResult {
    data class Success(val tag: BambuTag, val rawBlocks: List<ByteArray?>) : ReadResult()
    /** The phone sees the tag but cannot speak MIFARE Classic (common on non-NXP NFC chips). */
    data class MifareUnsupported(val uidHex: String) : ReadResult()
    /** Keys derived from the UID did not open the tag, so it is probably not a Bambu spool. */
    data class AuthFailed(val uidHex: String, val sector: Int) : ReadResult()
    data class Error(val message: String) : ReadResult()
}

/**
 * Reads sectors 0..4 (blocks 0..17) of a Bambu Lab spool tag using keys derived from its UID.
 * Must be called off the main thread.
 */
object SpoolTagReader {
    private const val SECTORS_TO_READ = 5   // blocks 0..19; data lives in blocks 0..17

    fun read(tag: Tag): ReadResult {
        val uid = tag.id
        val uidHex = BambuTag.hex(uid)

        val mifare = try {
            MifareClassic.get(tag)
        } catch (e: RuntimeException) {
            // Some non-NXP phones throw here instead of returning null.
            null
        } ?: return ReadResult.MifareUnsupported(uidHex)

        if (uid.size != 4) {
            return ReadResult.Error("Unexpected UID length ${uid.size} bytes ($uidHex). Bambu tags use 4-byte UIDs.")
        }

        val keys = BambuKeys.deriveKeysA(uid)
        val blocks = MutableList<ByteArray?>(SECTORS_TO_READ * 4) { null }

        try {
            mifare.connect()
            mifare.timeout = 1000
            for (sector in 0 until SECTORS_TO_READ) {
                if (!mifare.authenticateSectorWithKeyA(sector, keys[sector])) {
                    // Sector 0 failing means this is not a Bambu tag (or the key derivation is wrong).
                    if (sector == 0) return ReadResult.AuthFailed(uidHex, sector)
                    continue
                }
                val first = mifare.sectorToBlock(sector)
                for (i in 0 until mifare.getBlockCountInSector(sector)) {
                    blocks[first + i] = mifare.readBlock(first + i)
                }
            }
        } catch (e: IOException) {
            return ReadResult.Error("Lost the tag while reading. Hold the phone still on the spool and try again. (${e.message})")
        } finally {
            try { mifare.close() } catch (_: IOException) {}
        }

        return ReadResult.Success(BambuTag.parse(blocks), blocks)
    }
}
