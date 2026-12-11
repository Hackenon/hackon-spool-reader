// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

/**
 * Which printer ecosystem a spool's tag belongs to. Every spool lives in the one inventory;
 * this is what the app shows next to it so you can tell them apart.
 * [id] is what is stored in inventory.json, so never change an existing id.
 */
enum class Ecosystem(val id: String, val label: String) {
    BAMBU("bambu", "Bambu Lab"),
    QIDI("qidi", "QIDI Box"),
    OPENSPOOL("openspool", "OpenSpool"),
    OPENTAG3D("opentag3d", "OpenTag3D"),
    ANYCUBIC("anycubic", "Anycubic ACE"),

    /** Added by hand, or from a tag format the app does not know. */
    OTHER("other", "Other");

    companion object {
        fun fromId(id: String?): Ecosystem? = values().firstOrNull { it.id == id }
    }
}
