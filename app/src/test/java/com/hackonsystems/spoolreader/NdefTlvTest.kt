// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NdefTlvTest {
    /** One short MIME record (MB, ME, SR) wrapped in an NDEF TLV, padded like tag memory. */
    private fun tlv(mime: String, payload: ByteArray, pad: Int = 8): ByteArray {
        val type = mime.toByteArray(Charsets.US_ASCII)
        val rec = byteArrayOf(0xD2.toByte(), type.size.toByte(), payload.size.toByte()) + type + payload
        val lenField = if (rec.size < 0xFF) byteArrayOf(rec.size.toByte())
        else byteArrayOf(0xFF.toByte(), (rec.size shr 8).toByte(), rec.size.toByte())
        return byteArrayOf(0x03) + lenField + rec + byteArrayOf(0xFE.toByte()) + ByteArray(pad)
    }

    @Test
    fun readsAShortMimeRecord() {
        val r = NdefTlv.records(tlv("application/json", "{}".toByteArray())).single()
        assertEquals(NdefTlv.TNF_MIME, r.tnf)
        assertEquals("application/json", r.type)
        assertEquals("{}", String(r.payload))
    }

    @Test
    fun longMessagesUseThreeByteLength() {
        val payload = ByteArray(300) { it.toByte() }
        val rec = byteArrayOf(0xC2.toByte(), 3.toByte(), 0, 0, 1, 0x2C) + "a/b".toByteArray() + payload   // not short: 4-byte payload length
        val mem = byteArrayOf(0x03, 0xFF.toByte(), (rec.size shr 8).toByte(), rec.size.toByte()) + rec + byteArrayOf(0xFE.toByte())
        val r = NdefTlv.records(mem).single()
        assertEquals("a/b", r.type)
        assertEquals(300, r.payload.size)
        assertEquals(payload.toList(), r.payload.toList())
    }

    @Test
    fun skipsNullAndLockControlTlvsBeforeTheMessage() {
        val lock = byteArrayOf(0x01, 0x03, 0xA0.toByte(), 0x10, 0x44)
        val mem = byteArrayOf(0x00) + lock + tlv("application/opentag3d", byteArrayOf(1, 2, 3))
        assertEquals("application/opentag3d", NdefTlv.records(mem).single().type)
    }

    @Test
    fun rawDataAndTruncatedMessagesGiveNothing() {
        assertTrue(NdefTlv.records(byteArrayOf(0x7B, 0x00, 0x65, 0x00, 0x41, 0x48)).isEmpty())   // Anycubic-style raw pages
        assertTrue(NdefTlv.records(ByteArray(0)).isEmpty())
        val cut = tlv("application/json", "hello".toByteArray()).copyOf(6)
        assertTrue(NdefTlv.records(cut).isEmpty())
        assertNull(NdefTlv.records(byteArrayOf(0xFE.toByte())).firstOrNull())
    }
}
