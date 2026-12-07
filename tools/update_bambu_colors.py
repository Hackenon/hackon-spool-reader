#!/usr/bin/env python
# HackOn Spool Reader
# Copyright (C) 2026 HackOn Systems
#
# This file is part of HackOn Spool Reader, licensed under the GNU Affero
# General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
# permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

"""Refresh app/src/main/assets/bambu_colors.json from Bambu Studio's color table.

Source: Bambu Studio (AGPL-3.0), resources/profiles/BBL/filament/filaments_color_codes.json
  python tools/update_bambu_colors.py                      # use the local Bambu Studio install
  python tools/update_bambu_colors.py <path-to-json>       # use a given copy, e.g. one downloaded from
      https://github.com/bambulab/BambuStudio/blob/master/resources/profiles/BBL/filament/filaments_color_codes.json
Keeps only the fields the app needs: material id, color code, type, colors and names.
"""

import json
import sys
from pathlib import Path

DEFAULT = Path(r"C:\Program Files\Bambu Studio\resources\profiles\BBL\filament\filaments_color_codes.json")
OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "bambu_colors.json"

src = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT
data = json.loads(src.read_text(encoding="utf-8"))["data"]
out = [{
    "id": e["fila_id"],
    "code": e["color_code"],
    "type": e.get("fila_type", ""),
    "colors": [c.upper() for c in e.get("fila_color", [])],
    "names": e.get("fila_color_name", {}),
} for e in data if e.get("fila_id") and e.get("color_code")]
out.sort(key=lambda e: (e["id"], e["code"]))
OUT.write_text(json.dumps({"source": "Bambu Studio filaments_color_codes.json (AGPL-3.0)",
                           "entries": out}, ensure_ascii=False, separators=(",", ":")),
               encoding="utf-8")
print(f"Wrote {len(out)} colors for {len({e['id'] for e in out})} materials to {OUT}")
