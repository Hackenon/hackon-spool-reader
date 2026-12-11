// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/** One NDEF record: [type] is the MIME type for TNF 2 records, e.g. "application/json". */
class NdefRec(val tnf: Int, val type: String, val payload: ByteArray)

/**
 * Minimal reader for the NDEF message stored on an NFC Forum Type 2 tag (NTAG213/215/216).
 * Pure Kotlin so it can be unit tested. Input is the tag's user memory starting at page 4.
 * Returns an empty list when there is no well-formed NDEF message.
 */
object NdefTlv {
    private const val TLV_NULL = 0x00
    private const val TLV_NDEF = 0x03
    private const val TLV_TERMINATOR = 0xFE
    const val TNF_MIME = 0x02

    fun records(memory: ByteArray): List<NdefRec> {
        var i = 0
        while (i < memory.size) {
            when (val t = memory[i].toInt() and 0xFF) {
                TLV_NULL -> i++
                TLV_TERMINATOR -> return emptyList()
                else -> {
                    if (i + 1 >= memory.size) return emptyList()
                    var len = memory[i + 1].toInt() and 0xFF
                    var start = i + 2
                    if (len == 0xFF) {
                        if (i + 3 >= memory.size) return emptyList()
                        len = ((memory[i + 2].toInt() and 0xFF) shl 8) or (memory[i + 3].toInt() and 0xFF)
                        start = i + 4
                    }
                    if (t == TLV_NDEF) {
                        if (start + len > memory.size) return emptyList()
                        return parseMessage(memory.copyOfRange(start, start + len))
                    }
                    i = start + len        // lock control / memory control TLVs: skip
                }
            }
        }
        return emptyList()
    }

    private fun parseMessage(m: ByteArray): List<NdefRec> {
        val out = ArrayList<NdefRec>()
        var i = 0
        while (i < m.size) {
            val flags = m[i].toInt() and 0xFF
            val shortRecord = flags and 0x10 != 0
            val hasId = flags and 0x08 != 0
            val chunked = flags and 0x20 != 0
            val tnf = flags and 0x07
            if (chunked) return emptyList()
            if (i + 2 > m.size) return emptyList()
            val typeLen = m[i + 1].toInt() and 0xFF
            var p = i + 2
            val payloadLen: Int
            if (shortRecord) {
                if (p >= m.size) return emptyList()
                payloadLen = m[p].toInt() and 0xFF; p += 1
            } else {
                if (p + 4 > m.size) return emptyList()
                val n = ((m[p].toLong() and 0xFF) shl 24) or ((m[p + 1].toLong() and 0xFF) shl 16) or
                    ((m[p + 2].toLong() and 0xFF) shl 8) or (m[p + 3].toLong() and 0xFF)
                if (n > m.size) return emptyList()
                payloadLen = n.toInt(); p += 4
            }
            var idLen = 0
            if (hasId) {
                if (p >= m.size) return emptyList()
                idLen = m[p].toInt() and 0xFF; p += 1
            }
            if (p + typeLen + idLen + payloadLen > m.size) return emptyList()
            val type = String(m, p, typeLen, Charsets.US_ASCII).lowercase()
            p += typeLen + idLen
            out += NdefRec(tnf, type, m.copyOfRange(p, p + payloadLen))
            i = p + payloadLen
            if (flags and 0x40 != 0) break   // ME: last record
        }
        return out
    }
}
