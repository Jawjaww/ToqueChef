#!/usr/bin/env python3
"""Découpe une planche d'icônes en fichiers individuels.

    python3 tools/icons/slice.py planche.png [dossier]

La planche doit respecter la géométrie de docs/ICONS.md :
    1024 x 640 px, 8 colonnes, 5 rangées, cases de 112 px, gouttière 16 px, marge 8 px.
Chaque case est découpée dans l'ordre des noms ci-dessous et écrite en PNG 96x96.
"""
import os
import sys
from PIL import Image

NAMES = [
    "back", "search", "play", "pause", "stop", "thermo", "speed", "clock",
    "reverse", "scale", "book", "star", "star_filled", "settings", "plus", "minus",
    "check", "close", "knead", "steam", "flame", "bolt", "sync", "lid",
    "warning", "home", "whisk", "egg", "chevron", "link", "info", "pot",
    "timer", "blade", "menu", "chef_hat", "wrench", "", "", "",
]

CELL, GUTTER, MARGIN, INSET = 112, 16, 8, 8

def main():
    src = sys.argv[1]
    out_dir = sys.argv[2] if len(sys.argv) > 2 else "docs/icons"
    os.makedirs(out_dir, exist_ok=True)
    sheet = Image.open(src).convert("RGBA")
    if sheet.size != (1024, 640):
        print(f"ATTENTION : planche {sheet.size} au lieu de 1024x640", file=sys.stderr)
    written = 0
    for i, name in enumerate(NAMES):
        if not name:
            continue
        r, c = divmod(i, 8)
        x = MARGIN + c * (CELL + GUTTER) + INSET
        y = MARGIN + r * (CELL + GUTTER) + INSET
        icon = sheet.crop((x, y, x + CELL - 2 * INSET, y + CELL - 2 * INSET))
        icon.save(os.path.join(out_dir, f"ic_{name}.png"))
        written += 1
    print(f"{written} icônes découpées dans {out_dir}")

if __name__ == "__main__":
    main()
