#!/usr/bin/env python3
"""Génère la planche de référence des icônes : docs/icon-grid.png (1024 x 640).

Reproduit le dessin des icônes maison (Icon.kt) et rastérise les fichiers vectoriels, sur la
géométrie décrite dans docs/ICONS.md : 8 x 5 cases de 112 px, gouttière 16, marge 8, dessin 96 px.
"""
import glob
import math
import os
import re
import importlib.util
from PIL import Image, ImageDraw, ImageFont

SS = 4  # suréchantillonnage

NAMES = [
    "back", "search", "play", "pause", "stop", "thermo", "speed", "clock",
    "reverse", "scale", "book", "star", "star_filled", "settings", "plus", "minus",
    "check", "close", "knead", "steam", "flame", "bolt", "sync", "lid",
    "warning", "home", "whisk", "egg", "chevron", "link", "info", "pot",
    "timer", "blade", "menu", "chef_hat", "wrench", "", "", "",
]
CELL, GUTTER, MARGIN, INSET = 112, 16, 8, 8


class Canvas:
    """Petit substitut de Canvas, en unités 24, rendu à 96 px."""
    def __init__(self, size):
        self.size = size
        self.k = size / 24.0
        self.img = Image.new("L", (size * SS, size * SS), 0)
        self.d = ImageDraw.Draw(self.img)

    def _p(self, x, y):
        return (x * self.k * SS, y * self.k * SS)

    def line(self, x1, y1, x2, y2, w=2.0):
        self.d.line([self._p(x1, y1), self._p(x2, y2)], fill=255, width=max(1, int(w * self.k * SS)))

    def circle(self, cx, cy, r, fill=True, w=2.0):
        box = [self._p(cx - r, cy - r), self._p(cx + r, cy + r)]
        if fill:
            self.d.ellipse(box, fill=255)
        else:
            self.d.ellipse(box, outline=255, width=max(1, int(w * self.k * SS)))

    def oval(self, x1, y1, x2, y2, fill=False, w=2.0):
        box = [self._p(x1, y1), self._p(x2, y2)]
        if fill:
            self.d.ellipse(box, fill=255)
        else:
            self.d.ellipse(box, outline=255, width=max(1, int(w * self.k * SS)))

    def roundrect(self, x1, y1, x2, y2, r, fill=False, w=2.0):
        box = [self._p(x1, y1), self._p(x2, y2)]
        rr = r * self.k * SS
        if fill:
            self.d.rounded_rectangle(box, radius=rr, fill=255)
        else:
            self.d.rounded_rectangle(box, radius=rr, outline=255, width=max(1, int(w * self.k * SS)))

    def arc(self, x1, y1, x2, y2, start, sweep, w=2.0):
        box = [self._p(x1, y1), self._p(x2, y2)]
        self.d.arc(box, start=start, end=start + sweep, fill=255, width=max(1, int(w * self.k * SS)))

    def polyline(self, pts, w=2.0, close=False):
        if len(pts) < 2:
            return
        pp = [self._p(x, y) for x, y in pts]
        if close:
            pp.append(pp[0])
        self.d.line(pp, fill=255, width=max(1, int(w * self.k * SS)), joint="curve")

    def filled(self, pts):
        if len(pts) >= 3:
            self.d.polygon([self._p(x, y) for x, y in pts], fill=255)

    def result(self, size):
        return self.img.resize((size, size), Image.LANCZOS)


def star_pts(cx=12.0, cy=12.8, r1=9.5, r2=4.2):
    pts = []
    for i in range(10):
        r = r1 if i % 2 == 0 else r2
        a = math.radians(-90 + i * 36)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def draw(name, c):
    """Transcription fidèle des branches de Icon.kt."""
    if name == "back":
        c.line(6.5, 12, 18, 12); c.line(6.5, 12, 11.5, 7); c.line(6.5, 12, 11.5, 17)
    elif name == "chevron":
        c.polyline([(9, 5), (16, 12), (9, 19)])
    elif name == "search":
        c.circle(10.5, 10.5, 6.5, fill=False); c.line(15.5, 15.5, 20.5, 20.5)
    elif name == "play":
        c.filled([(7, 4.5), (19.5, 12), (7, 19.5)])
    elif name == "pause":
        c.roundrect(6, 5, 10, 19, 1, fill=True); c.roundrect(14, 5, 18, 19, 1, fill=True)
    elif name == "stop":
        c.roundrect(6, 6, 18, 18, 2, fill=True)
    elif name == "thermo":
        c.roundrect(9.5, 2.5, 14.5, 15, 2.5); c.circle(12, 17.5, 4, fill=True); c.line(12, 8, 12, 16)
    elif name == "speed":
        c.arc(3, 5, 21, 23, 160, 220); c.line(12, 14, 16.5, 9); c.circle(12, 14, 1.6)
    elif name in ("clock", "timer"):
        c.circle(12, 13, 8.5, fill=False); c.line(12, 13, 12, 8.5); c.line(12, 13, 15, 15)
        if name == "timer": c.line(10, 2.5, 14, 2.5)
    elif name == "reverse":
        c.arc(4, 4, 20, 20, -60, -260); c.polyline([(17, 3), (16.5, 6.8), (20.5, 7)])
    elif name == "scale":
        c.roundrect(3, 7, 21, 20, 3); c.arc(7, 10, 17, 18, 200, 140); c.line(12, 14, 14, 11.5); c.line(8, 4, 16, 4)
    elif name == "book":
        c.polyline([(12, 6), (9, 4), (6, 4), (3, 5), (3, 19), (6, 18), (9, 18), (12, 20),
                    (15, 18), (18, 18), (21, 19), (21, 5), (18, 4), (15, 4), (12, 6)])
        c.line(12, 6, 12, 20)
    elif name in ("star", "star_filled"):
        pts = star_pts()
        if name == "star_filled": c.filled(pts)
        else: c.polyline(pts, close=True)
    elif name == "settings":
        c.circle(12, 12, 3.2, fill=False)
        for i in range(8):
            a = math.radians(i * 45)
            c.line(12 + 6.2 * math.cos(a), 12 + 6.2 * math.sin(a), 12 + 9.2 * math.cos(a), 12 + 9.2 * math.sin(a))
        c.circle(12, 12, 6.2, fill=False)
    elif name == "plus":
        c.line(12, 5, 12, 19); c.line(5, 12, 19, 12)
    elif name == "minus":
        c.line(5, 12, 19, 12)
    elif name == "check":
        c.polyline([(5, 12.5), (10, 17.5), (19, 7)])
    elif name == "close":
        c.line(6, 6, 18, 18); c.line(18, 6, 6, 18)
    elif name == "knead":
        c.polyline([(4, 15), (4, 9), (9, 7), (12, 9), (15, 7), (20, 9), (20, 15), (20, 19), (4, 19), (4, 15)])
        c.line(9, 12.5, 11, 14.5); c.line(13, 12.5, 15, 14.5)
    elif name == "steam":
        for x in (7, 12, 17):
            c.polyline([(x, 20), (x - 2, 16), (x + 2, 13), (x, 9), (x - 1, 7), (x + 1, 5), (x, 3.5)])
    elif name == "flame":
        c.polyline([(12, 2.5), (15, 7), (18.5, 10), (18.5, 15), (15, 21.5), (12, 21.5),
                    (9, 21.5), (5.5, 19.5), (5.5, 15), (5.5, 12), (7.5, 10), (8.5, 9),
                    (9, 11.5), (10, 12.5), (11, 13), (11, 9), (10, 6), (12, 2.5)])
    elif name == "bolt":
        c.filled([(13.5, 2.5), (5, 13.5), (11.5, 13.5), (10.5, 21.5), (19, 10.5), (12.5, 10.5)])
    elif name == "sync":
        c.arc(4.5, 4.5, 19.5, 19.5, 200, 140); c.arc(4.5, 4.5, 19.5, 19.5, 20, 140)
        c.polyline([(18.5, 3.5), (19, 8), (14.5, 8)]); c.polyline([(5.5, 20.5), (5, 16), (9.5, 16)])
    elif name == "lid":
        c.roundrect(3, 11, 21, 21, 2); c.line(5, 8, 19, 4); c.line(10.5, 6, 10, 4.2)
    elif name == "warning":
        c.polyline([(12, 3), (22, 20.5), (2, 20.5)], close=True)
        c.line(12, 9.5, 12, 14); c.circle(12, 17.3, 1.2)
    elif name == "home":
        c.polyline([(6.5, 11.5), (12, 6.5), (17.5, 11.5)])
        c.polyline([(8, 11), (8, 17.5), (16, 17.5), (16, 11)])
        c.polyline([(10.8, 17.5), (10.8, 14.6), (13.2, 14.6), (13.2, 17.5)])
    elif name == "whisk":
        c.line(12, 21.5, 12, 15); c.oval(7, 2.5, 17, 16); c.oval(9.5, 2.5, 14.5, 16)
    elif name == "blade":
        for i in range(4):
            a = math.radians(i * 90)
            def rot(x, y):
                dx, dy = x - 12, y - 12
                return (12 + dx * math.cos(a) - dy * math.sin(a), 12 + dx * math.sin(a) + dy * math.cos(a))
            c.polyline([rot(12, 12), rot(15.5, 6.5), rot(12, 2.5)], close=True)
    elif name == "egg":
        c.oval(7, 5, 17, 19)
    elif name == "pot":
        c.roundrect(4, 9, 20, 20, 3); c.line(2, 11, 4, 11); c.line(20, 11, 22, 11)
        c.line(7, 6, 17, 6); c.line(12, 3.5, 12, 6)
    elif name == "menu":
        c.line(4, 7, 20, 7); c.line(4, 12, 20, 12); c.line(4, 17, 20, 17)
    elif name == "chef_hat":
        c.circle(12, 4, 5, fill=False); c.circle(7, 15, 5, fill=False); c.circle(17, 15, 5, fill=False)
        c.polyline([(6.5, 18), (17.5, 18), (17.5, 20.5), (6.5, 20.5)], close=True)
    elif name == "link":
        c.circle(12, 12, 4); c.circle(12, 12, 8.5, fill=False)
    elif name == "info":
        c.circle(12, 12, 9, fill=False); c.line(12, 11, 12, 16.5); c.circle(12, 7.8, 1.2)
    elif name == "wrench":
        c.arc(3.4, 3.4, 11.4, 11.4, 45, 250); c.line(8.6, 8.6, 19.6, 19.6); c.line(19.4, 4.6, 5.4, 18.6)
    else:
        c.circle(12, 12, 2)  # inconnu


def vector_icon(name, size):
    """Rastérise un fichier vectoriel existant via tools/icons/render.py."""
    path = f"app/src/main/res/drawable/ic_{name}.xml"
    if not os.path.exists(path):
        return None
    spec = importlib.util.spec_from_file_location("r", "tools/icons/render.py")
    r = importlib.util.module_from_spec(spec)
    try:
        spec.loader.exec_module(r)
    except SystemExit:
        pass
    subs, even = r.load(path)
    img = Image.new("L", (size, size), 0)
    r.draw_icon_l = None
    canvas = Image.new("RGB", (size, size), (0, 0, 0))
    tmp = Image.new("RGB", (size, size), (255, 255, 255))
    r.draw_icon(tmp, subs, size, 0, 0, (0, 0, 0), (255, 255, 255), even)
    # garde le canal le plus sombre comme masque
    return tmp.convert("L").point(lambda v: 255 - v)


def main():
    W, H = 1024, 640
    sheet = Image.new("RGB", (W, H), (255, 255, 255))
    d = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype("/System/Library/Fonts/Supplemental/Arial.ttf", 11)
    except Exception:
        font = ImageFont.load_default()
    for i, name in enumerate(NAMES):
        if not name:
            continue
        r, col = divmod(i, 8)
        x = MARGIN + col * (CELL + GUTTER)
        y = MARGIN + r * (CELL + GUTTER)
        d.rectangle([x, y, x + CELL - 1, y + CELL - 1], outline=(228, 228, 224))
        size = CELL - 2 * INSET
        vec = vector_icon(name, size)
        if vec is not None:
            mask = vec
        else:
            c = Canvas(size)
            draw(name, c)
            mask = c.result(size)
        layer = Image.new("RGB", (size, size), (47, 169, 94))
        box = (x + INSET, y + INSET)
        sheet.paste(layer, box, mask)
        d = ImageDraw.Draw(sheet)
        d.text((x + 4, y + CELL - 14), name, fill=(120, 120, 120), font=font)
    sheet.save("docs/icon-grid.png")
    print("docs/icon-grid.png", sheet.size)


if __name__ == "__main__":
    main()
