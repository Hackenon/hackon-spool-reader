// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Derives the 16 MIFARE Classic "Key A" values for a Bambu Lab spool tag from its 4-byte UID.
 *
 * Port of deriveKeys.py from https://github.com/Bambu-Research-Group/RFID-Tag-Guide :
 *   HKDF(uid, 6, master, SHA256, 16, context=b"RFID-A\0")
 * i.e. HKDF-SHA256 with IKM = UID, salt = master key, info = "RFID-A\0",
 * producing 16 keys of 6 bytes each (one per sector).
 */
object BambuKeys {
    private val MASTER = byteArrayOf(
        0x9a.toByte(), 0x75, 0x9c.toByte(), 0xf2.toByte(), 0xc4.toByte(), 0xf7.toByte(), 0xca.toByte(), 0xff.toByte(),
        0x22, 0x2c, 0xb9.toByte(), 0x76, 0x9b.toByte(), 0x41, 0xbc.toByte(), 0x96.toByte()
    )
    private val INFO = "RFID-A\u0000".toByteArray(Charsets.US_ASCII)
    const val KEY_LENGTH = 6
    const val SECTOR_COUNT = 16

    fun deriveKeysA(uid: ByteArray): List<ByteArray> {
        val okm = hkdfSha256(ikm = uid, salt = MASTER, info = INFO, length = KEY_LENGTH * SECTOR_COUNT)
        return (0 until SECTOR_COUNT).map { okm.copyOfRange(it * KEY_LENGTH, (it + 1) * KEY_LENGTH) }
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /** RFC 5869 HKDF (extract + expand) with SHA-256. */
    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmac(salt, ikm)
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var written = 0
        var counter = 1
        while (written < length) {
            previous = hmac(prk, previous + info + byteArrayOf(counter.toByte()))
            val n = minOf(previous.size, length - written)
            System.arraycopy(previous, 0, out, written, n)
            written += n
            counter++
        }
        return out
    }
}
