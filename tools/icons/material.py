#!/usr/bin/env python3
"""Convertit un pictogramme Material Symbols en vector drawable Toque (grille 24).

    python3 tools/icons/material.py <nom-material> <nom-toquechef>

Le tracé SVG (viewport 960, y négatif) est normalisé : coordonnées absolues, grille 24,
remplissage pair-impair. Le fichier final est noir et teinté à l'exécution.
"""
import importlib.util
import re
import subprocess
import sys

DST = "app/src/main/res/drawable"


def fetch(mat):
    url = f"https://fonts.gstatic.com/s/i/short-term/release/materialsymbolsoutlined/{mat}/fill1/24px.svg"
    svg = subprocess.run(["curl", "-sS", "-m", "20", url], capture_output=True, text=True).stdout
    m = re.search(r"<path d=\"([^\"]+)\"", svg)
    if not m:
        raise SystemExit(f"tracé introuvable pour {mat}")
    return m.group(1)


def main():
    mat, name = sys.argv[1], sys.argv[2]
    spec = importlib.util.spec_from_file_location("r", "tools/icons/render.py")
    r = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(r)
    except SystemExit:
        pass
    d = fetch(mat)
    subs = r.flatten(d, samples=10)
    # viewport Material : 960 unités, y de -960 à 0 -> on ramène sur 0..24
    polys = []
    for sp in subs:
        pts = [(x / 40.0, (y + 960) / 40.0) for x, y in sp]
        if len(pts) >= 3:
            polys.append(pts)
    body = "".join(
        "    <path\n        android:fillColor=\"#FF000000\"\n        android:fillType=\"evenOdd\"\n"
        "        android:pathData=\"" + "".join(
            f"{'M' if i == 0 else 'L'}{x:.2f},{y:.2f}" for i, (x, y) in enumerate(p)
        ) + "Z\" />\n"
        for p in polys
    )
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {mat} : Material Symbols (Apache 2.0), normalisé sur grille 24, teinté à l'exécution. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
{body}</vector>
'''
    open(f"{DST}/ic_{name}.xml", "w").write(xml)
    print(f"{name}: {len(polys)} contours")


if __name__ == "__main__":
    main()
