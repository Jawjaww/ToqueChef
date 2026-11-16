#!/usr/bin/env python3
"""Convertit un SVG simple en vector drawable Android, en conservant son viewBox.

    python3 tools/icons/svg.py dessin.svg nom

Gère circle, rect (rx), line, path et les groupes `transform`. Les couleurs d'origine sont
conservées : Android met le viewBox à l'échelle de la vue, aucun recalcul de coordonnées.
"""
import re
import sys


def circle_path(cx, cy, r):
    return f"M{cx-r},{cy}a{r},{r} 0 1 0 {2*r},0a{r},{r} 0 1 0 {-2*r},0Z"


def rect_path(x, y, w, h, rx):
    if rx <= 0:
        return f"M{x},{y}h{w}v{h}h{-w}Z"
    return (f"M{x+rx},{y}h{w-2*rx}a{rx},{rx} 0 0 1 {rx},{rx}v{h-2*rx}a{rx},{rx} 0 0 1 {-rx},{rx}"
            f"h{-(w-2*rx)}a{rx},{rx} 0 0 1 {-rx},{-rx}v{-(h-2*rx)}a{rx},{rx} 0 0 1 {rx},{-rx}Z")


def attr(tag, name, default=None):
    m = re.search(rf'(?<![\w-]){name}="([^"]*)"', tag)
    return m.group(1) if m else default


def colour(c, default):
    if c is None or c == "none":
        return default
    c = c.strip()
    if c.startswith("#"):
        return "#FF" + c[1:].upper() if len(c) == 7 else default
    return {"white": "#FFFFFFFF", "black": "#FF000000"}.get(c, default)


def convert(svg, vw, vh):
    out, stack = [], []
    state = {"fill": None, "stroke": None, "sw": 1.0}
    saved = []
    for m in re.finditer(r"<g\b[^>]*>|</g>|<(circle|rect|line|path)\b[^>]*?/?>", svg):
        tag = m.group(0)
        if tag.startswith("<g"):
            t = attr(tag, "transform", "") or ""
            tr = re.search(r"translate\(\s*(-?[\d.]+)[ ,]+(-?[\d.]+)\s*\)", t)
            sc = re.search(r"scale\(\s*(-?[\d.]+)", t)
            tx = float(tr.group(1)) if tr else 0.0
            ty = float(tr.group(2)) if tr else 0.0
            s = float(sc.group(1)) if sc else 1.0
            saved.append(dict(state))
            if attr(tag, "fill"): state["fill"] = attr(tag, "fill")
            if attr(tag, "stroke"): state["stroke"] = attr(tag, "stroke")
            if attr(tag, "stroke-width"): state["sw"] = float(attr(tag, "stroke-width"))
            out.append(f'    <group\n        android:translateX="{tx:g}"\n'
                       f'        android:translateY="{ty:g}"\n'
                       f'        android:scaleX="{s:g}"\n'
                       f'        android:scaleY="{s:g}">\n')
            continue
        if tag == "</g>":
            out.append("    </group>\n")
            if saved: state = saved.pop()
            continue
        name = m.group(1)
        fill = colour(attr(tag, "fill") or state["fill"], "#FFFFFFFF")
        stroke = colour(attr(tag, "stroke") or state["stroke"], None)
        sw = float(attr(tag, "stroke-width") or state["sw"])
        if name == "rect":
            # fond de carte (rect plein cadre) : inutile dans une icône
            if (attr(tag, "x", "0") in ("0", "0.0") and attr(tag, "y", "0") in ("0", "0.0")
                    and float(attr(tag, "width")) >= vw and float(attr(tag, "height")) >= vh):
                continue
        if name == "circle":
            d = circle_path(float(attr(tag, "cx")), float(attr(tag, "cy")), float(attr(tag, "r")))
        elif name == "rect":
            d = rect_path(float(attr(tag, "x", "0")), float(attr(tag, "y", "0")),
                          float(attr(tag, "width")), float(attr(tag, "height")),
                          float(attr(tag, "rx", "0")))
        elif name == "line":
            d = (f"M{attr(tag,'x1')},{attr(tag,'y1')}L{attr(tag,'x2')},{attr(tag,'y2')}")
        else:
            d = attr(tag, "d")
        if stroke:
            out.append(f'        <path\n            android:pathData="{d}"\n'
                       f'            android:strokeColor="{stroke}"\n'
                       f'            android:strokeWidth="{sw:g}"\n'
                       f'            android:strokeLineCap="round" />\n')
        else:
            out.append(f'        <path\n            android:pathData="{d}"\n'
                       f'            android:fillColor="{fill}" />\n')
    return "".join(out)


def main():
    src, name = sys.argv[1], sys.argv[2]
    mono = "--mono" in sys.argv
    svg = open(src, encoding="utf-8").read()
    vb = re.search(r'viewBox="([\d.\-]+)\s+([\d.\-]+)\s+([\d.]+)\s+([\d.]+)"', svg)
    vw, vh = (float(vb.group(3)), float(vb.group(4))) if vb else (100.0, 100.0)
    body = convert(svg, vw, vh)
    if mono:
        # Une seule couleur : l'icône est ensuite teintée par l'application (blanc sur bouton vert).
        body = re.sub(r'android:(fillColor|strokeColor)="#[0-9A-Fa-f]{8}"',
                      r'android:\1="#FFFFFFFF"', body)
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {name} : dessin fourni par le projet, couleurs d'origine, viewBox conservé. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="{vw:g}"
    android:viewportHeight="{vh:g}">
{body}</vector>
'''
    open(f"app/src/main/res/drawable/ic_{name}.xml", "w").write(xml)
    print(name, "ok", vw, vh)


if __name__ == "__main__":
    main()
