#!/usr/bin/env python3
"""Planche de contrôle des icônes : rastérise les vector drawables du projet.

    python3 tools/icons/render.py [sortie.png]

Produit une image avec chaque icône à 24, 32 et 40 px, sur fond blanc puis gris, afin de juger
la netteté et la lisibilité avant de brancher quoi que ce soit dans l'application.
"""
import math
import re
import sys
import glob
import os
from PIL import Image, ImageDraw, ImageChops

SUP = 8  # suréchantillonnage

def tokens(d):
    return re.findall(r"[MmLlHhVvCcSsQqTtAaZz]|-?\d*\.?\d+(?:e-?\d+)?", d)

def flatten(d, samples=16):
    """Retourne une liste de sous-chemins (listes de points) en coordonnées 24x24."""
    t = tokens(d)
    i = 0
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    paths, pts = [], []
    cmd = None
    last_c = None   # dernier point de contrôle (pour S et T)
    def num():
        nonlocal i
        v = float(t[i]); i += 1
        return v
    while i < len(t):
        if re.match(r"[A-Za-z]", t[i]):
            cmd = t[i]; i += 1
        rel = cmd.islower()
        c = cmd.upper()
        if c == "M":
            x, y = num(), num()
            if rel: x, y = cur[0] + x, cur[1] + y
            if pts: paths.append(pts)
            cur = (x, y); start = cur; pts = [cur]
            # Après le premier couple, les suivants sont des lignes implicites (SVG).
            cmd = "l" if rel else "L"
        elif c == "L":
            x, y = num(), num()
            if rel: x, y = cur[0] + x, cur[1] + y
            cur = (x, y); pts.append(cur)
        elif c == "H":
            x = num()
            if rel: x = cur[0] + x
            cur = (x, cur[1]); pts.append(cur)
        elif c == "V":
            y = num()
            if rel: y = cur[1] + y
            cur = (cur[0], y); pts.append(cur)
        elif c == "C":
            x1, y1, x2, y2, x, y = (num() for _ in range(6))
            if rel:
                x1, y1 = cur[0] + x1, cur[1] + y1
                x2, y2 = cur[0] + x2, cur[1] + y2
                x, y = cur[0] + x, cur[1] + y
            p0 = cur
            for s in range(1, samples + 1):
                u = s / samples
                mx = (1-u)**3*p0[0] + 3*(1-u)**2*u*x1 + 3*(1-u)*u*u*x2 + u**3*x
                my = (1-u)**3*p0[1] + 3*(1-u)**2*u*y1 + 3*(1-u)*u*u*y2 + u**3*y
                pts.append((mx, my))
            cur = (x, y)
        elif c == "Q":
            x1, y1, x, y = (num() for _ in range(4))
            if rel:
                x1, y1 = cur[0] + x1, cur[1] + y1
                x, y = cur[0] + x, cur[1] + y
            p0 = cur
            for s in range(1, samples + 1):
                u = s / samples
                mx = (1-u)**2*p0[0] + 2*(1-u)*u*x1 + u*u*x
                my = (1-u)**2*p0[1] + 2*(1-u)*u*y1 + u*u*y
                pts.append((mx, my))
            cur = (x, y)
        elif c == "S":
            x2, y2, x, y = (num() for _ in range(4))
            if rel:
                x2, y2 = cur[0] + x2, cur[1] + y2
                x, y = cur[0] + x, cur[1] + y
            x1, y1 = (2*cur[0]-last_c[0], 2*cur[1]-last_c[1]) if last_c else cur
            p0 = cur
            for k in range(1, samples + 1):
                u = k / samples
                mx = (1-u)**3*p0[0] + 3*(1-u)**2*u*x1 + 3*(1-u)*u*u*x2 + u**3*x
                my = (1-u)**3*p0[1] + 3*(1-u)**2*u*y1 + 3*(1-u)*u*u*y2 + u**3*y
                pts.append((mx, my))
            last_c = (x2, y2); cur = (x, y)
        elif c == "T":
            x, y = num(), num()
            if rel: x, y = cur[0] + x, cur[1] + y
            x1, y1 = (2*cur[0]-last_c[0], 2*cur[1]-last_c[1]) if last_c else cur
            p0 = cur
            for k in range(1, samples + 1):
                u = k / samples
                mx = (1-u)**2*p0[0] + 2*(1-u)*u*x1 + u*u*x
                my = (1-u)**2*p0[1] + 2*(1-u)*u*y1 + u*u*y
                pts.append((mx, my))
            last_c = (x1, y1); cur = (x, y)
        elif c == "A":
            rx, ry, rot, large, sweep, x, y = (num() for _ in range(7))
            if rel: x, y = cur[0] + x, cur[1] + y
            pts.extend(arc_points(cur, rx, ry, large, sweep, (x, y)))
            cur = (x, y)
        elif c == "Z":
            if pts: pts.append(start); paths.append(pts); pts = []
            cur = start
        else:
            i += 1
    if pts: paths.append(pts)
    return paths

def arc_points(p0, rx, ry, large, sweep, p1):
    """Approxime un arc SVG par des segments (suffisant pour une planche)."""
    if rx == 0 or ry == 0:
        return [p1]
    x1, y1 = p0; x2, y2 = p1
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    rx, ry = abs(rx), abs(ry)
    lam = dx*dx/(rx*rx) + dy*dy/(ry*ry)
    if lam > 1:
        rx *= math.sqrt(lam); ry *= math.sqrt(lam)
    num = rx*rx*ry*ry - rx*rx*dy*dy - ry*ry*dx*dx
    den = rx*rx*dy*dy + ry*ry*dx*dx
    co = math.sqrt(max(0.0, num/den)) if den else 0.0
    if large == sweep: co = -co
    cx = co * rx * dy / ry + (x1 + x2) / 2
    cy = -co * ry * dx / rx + (y1 + y2) / 2
    def ang(px, py):
        return math.atan2((py - cy) / ry, (px - cx) / rx)
    a1, a2 = ang(x1, y1), ang(x2, y2)
    da = a2 - a1
    if sweep and da < 0: da += 2*math.pi
    if not sweep and da > 0: da -= 2*math.pi
    steps = max(8, int(abs(da) / (math.pi/16)))
    return [(cx + rx*math.cos(a1 + da*s/steps), cy + ry*math.sin(a1 + da*s/steps)) for s in range(1, steps+1)]

def load(path):
    xml = open(path, encoding="utf-8").read()
    even = 'fillType="evenOdd"' in xml
    ds = re.findall(r'android:pathData="([^"]+)"', xml)
    vw = re.search(r'android:viewportWidth="([\d.]+)"', xml)
    vh = re.search(r'android:viewportHeight="([\d.]+)"', xml)
    ty = re.search(r'android:translateY="(-?[\d.]+)"', xml)
    w = float(vw.group(1)) if vw else 24.0
    h = float(vh.group(1)) if vh else 24.0
    dy = float(ty.group(1)) if ty else 0.0
    subs = []
    for d in ds:
        for sp in flatten(d):
            # Normalise vers la grille 24 et applique la translation du groupe.
            subs.append([(x * 24.0 / w, (y + dy) * 24.0 / h) for x, y in sp])
    return subs, even

def draw_icon(img, subpaths, size, ox, oy, colour, bg, even):
    scale = size / 24.0
    # Remplissage pair-impair : les trous (anneaux) se creusent par XOR des sous-chemins.
    acc = Image.new("1", (size*SUP, size*SUP), 0)
    for sp in subpaths:
        if len(sp) < 3: continue
        part = Image.new("1", acc.size, 0)
        ImageDraw.Draw(part).polygon([(x*scale*SUP, y*scale*SUP) for x, y in sp], fill=1)
        acc = ImageChops.logical_xor(acc, part) if even else ImageChops.logical_or(acc, part)
    canvas = acc.convert("L").point(lambda v: 255 if v else 0)
    small = canvas.resize((size, size), Image.LANCZOS)
    layer = Image.new("RGB", (size, size), colour)
    img.paste(layer, (ox, oy), small)

def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "docs/icon-sheet.png"
    files = sorted(glob.glob("app/src/main/res/drawable/ic_*.xml"))
    files = [f for f in files if os.path.basename(f) != "ic_launcher.xml"]
    sizes = [24, 32, 40]
    cols = len(files)
    pad, label_h = 10, 16
    cell_w = max(sizes) + pad*2
    row_h = max(sizes) + pad*2
    width = pad + cols * cell_w
    height = label_h + 2 * row_h + pad  # blanc puis gris
    sheet = Image.new("RGB", (width, height), (255, 255, 255))
    dr = ImageDraw.Draw(sheet)
    dr.rectangle([0, label_h + row_h, width, height], fill=(238, 240, 237))
    for c, f in enumerate(files):
        subpaths, even = load(f)
        name = os.path.basename(f)[3:-4]
        dr.text((pad + c*cell_w, 3), name[:11], fill=(90, 90, 90))
        for r, bg in enumerate([(255, 255, 255), (238, 240, 237)]):
            for s in sizes:
                ox = pad + c*cell_w + (cell_w - s)//2
                oy = label_h + r*row_h + pad + (row_h - pad*2 - s)//2
                draw_icon(sheet, subpaths, s, ox, oy, (60, 120, 70), bg, even)
    sheet.save(out)
    print(out, sheet.size, len(files), "icônes")

if __name__ == "__main__":
    main()
