#!/usr/bin/env python3
"""Aset HUD Medieval Fantasy, tema EMAS: panel kayu-gelap berbingkai emas, tombol bilah ornamen, logo, ikon.

Dibuat prosedural dengan Pillow (kualitas siap pakai, bukan ilustrasi tangan). Ganti PNG di assets/png/
dengan nama file sama bila punya ilustrasi final.   Jalankan:  python3 assets/generate_assets.py
"""
import math
import os
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "png")
os.makedirs(OUT, exist_ok=True)

# Palet emas
INK = (12, 8, 4)
BROWN_D = (22, 15, 8)
BROWN = (44, 30, 14)
GOLD_SHADOW = (92, 62, 16)
GOLD_DARK = (150, 106, 28)
GOLD = (212, 165, 55)
GOLD_LIGHT = (250, 220, 120)
GOLD_HI = (255, 244, 196)
AMBER = (255, 176, 40)
CREAM = (250, 240, 215)
SS = 4
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"


def font(size):
    try:
        return ImageFont.truetype(FONT_BOLD, size * SS)
    except OSError:
        return ImageFont.load_default()


def canvas(w, h):
    return Image.new("RGBA", (w * SS, h * SS), (0, 0, 0, 0))


def finish(img, name):
    w, h = img.size[0] // SS, img.size[1] // SS
    img.resize((w, h), Image.LANCZOS).save(os.path.join(OUT, name))


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gold_gradient(w, h, vertical=True):
    """Gradien emas berkilau: gelap, terang, tengah, gelap (kesan logam)."""
    stops = [(0.0, GOLD_LIGHT), (0.35, GOLD), (0.55, GOLD_DARK), (0.8, GOLD), (1.0, GOLD_SHADOW)]
    g = Image.new("RGBA", (w, h))
    px = g.load()
    n = h if vertical else w
    for i in range(n):
        t = i / max(1, n - 1)
        for k in range(len(stops) - 1):
            if stops[k][0] <= t <= stops[k + 1][0]:
                u = (t - stops[k][0]) / (stops[k + 1][0] - stops[k][0])
                c = lerp(stops[k][1], stops[k + 1][1], u)
                break
        for j in range(w if vertical else h):
            px[(j, i) if vertical else (i, j)] = c + (255,)
    return g


def paste_gold(img, mask):
    g = gold_gradient(img.size[0], img.size[1])
    g.putalpha(ImageChops.multiply(g.split()[3], mask))
    img.alpha_composite(g)


def glow(img, color, radius, strength=0.9):
    blur = img.filter(ImageFilter.GaussianBlur(radius * SS))
    a = blur.split()[3].point(lambda v: int(v * strength))
    halo = Image.new("RGBA", img.size, color + (0,))
    halo.putalpha(a)
    return Image.alpha_composite(halo, img)


def gem(d, cx, cy, r, color=AMBER):
    s = SS
    d.polygon([(cx, cy - r * s), (cx + r * s, cy), (cx, cy + r * s), (cx - r * s, cy)],
              fill=color + (255,), outline=GOLD_HI + (255,))
    d.polygon([(cx, cy - r * s), (cx + r * s, cy), (cx, cy)], fill=(255, 255, 255, 110))
    d.line([(cx - r * s * 0.35, cy - r * s * 0.2), (cx, cy - r * s * 0.55)], fill=(255, 255, 255, 200), width=max(1, s // 2))


def wood_panel(w, h, radius):
    """Latar gelap hangat dengan tekstur kisi tipis dan vinyet."""
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    for y in range(h * SS):
        t = y / (h * SS)
        c = lerp(BROWN, BROWN_D, t)
        d.line([(0, y), (w * SS, y)], fill=c + (228,))
    step = 14 * SS
    for k in range(-h * SS, w * SS, step):
        d.line([(k, 0), (k + h * SS, h * SS)], fill=(255, 210, 120, 10), width=SS)
        d.line([(k + h * SS, 0), (k, h * SS)], fill=(255, 210, 120, 10), width=SS)
    vign = Image.new("L", img.size, 0)
    ImageDraw.Draw(vign).rounded_rectangle([14 * SS, 14 * SS, (w - 14) * SS, (h - 14) * SS], radius=radius * SS, fill=255)
    vign = vign.filter(ImageFilter.GaussianBlur(26 * SS))
    shade = Image.new("RGBA", img.size, (0, 0, 0, 0))
    shade.putalpha(vign.point(lambda v: 150 - int(v * 150 / 255)))
    img = Image.alpha_composite(img, shade)
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=radius * SS, fill=255)
    img.putalpha(ImageChops.multiply(img.split()[3], mask))
    return img


def frame(img, w, h, radius, thick=5):
    """Bingkai emas logam: pita tebal bergradien + garis dalam + garis luar."""
    ring = Image.new("L", img.size, 0)
    rd = ImageDraw.Draw(ring)
    rd.rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=radius * SS, fill=255)
    rd.rounded_rectangle([thick * SS, thick * SS, (w - thick) * SS - 1, (h - thick) * SS - 1],
                         radius=max(1, radius - thick) * SS, fill=0)
    paste_gold(img, ring)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=radius * SS, outline=INK + (255,), width=SS)
    i = (thick + 3) * SS
    d.rounded_rectangle([i, i, w * SS - 1 - i, h * SS - 1 - i], radius=max(1, radius - thick - 3) * SS,
                        outline=GOLD_DARK + (255,), width=SS)
    i2 = (thick + 5) * SS
    d.rounded_rectangle([i2, i2, w * SS - 1 - i2, h * SS - 1 - i2], radius=max(1, radius - thick - 5) * SS,
                        outline=GOLD_SHADOW + (200,), width=SS)


def corner_ornament(img, x, y, sx, sy, size=34):
    """Filigree sudut: lengkung ganda, spiral, daun, dan permata amber."""
    d = ImageDraw.Draw(img)
    s = SS

    def P(px, py):
        return (x + sx * px * s, y + sy * py * s)

    for off, col, wd in [(0, GOLD_LIGHT, 2), (3, GOLD, 2), (6, GOLD_DARK, 1)]:
        pts = []
        for k in range(0, 91, 5):
            a = math.radians(k)
            pts.append(P(off + (size - off) * (1 - math.cos(a)) * 0.9, off + (size - off) * (1 - math.sin(a)) * 0.9))
        d.line(pts, fill=col + (255,), width=wd * s)
    # spiral kecil di ujung lengkung
    for (ex, ey) in [(size, 3), (3, size)]:
        cx, cy = P(ex, ey)
        d.ellipse([cx - 3 * s, cy - 3 * s, cx + 3 * s, cy + 3 * s], outline=GOLD_LIGHT + (255,), width=s)
    # daun
    for (px, py, ang) in [(14, 14, 45), (22, 8, 20), (8, 22, 70)]:
        cx, cy = P(px, py)
        a = math.radians(ang)
        tip = (cx + sx * math.cos(a) * 7 * s, cy + sy * math.sin(a) * 7 * s)
        d.polygon([(cx, cy), (cx + sx * 3 * s, cy - sy * 2 * s), tip, (cx - sx * 2 * s, cy + sy * 3 * s)],
                  fill=GOLD + (255,), outline=GOLD_SHADOW + (255,))
    cx, cy = P(8, 8)
    gem(d, cx, cy, 5)


def crest(img, cx, y, wing=44):
    """Hiasan tengah atas: permata besar diapit sayap runcing."""
    d = ImageDraw.Draw(img)
    s = SS
    for sx in (-1, 1):
        pts = [(cx + sx * 6 * s, y), (cx + sx * wing * s, y - 4 * s), (cx + sx * (wing + 10) * s, y),
               (cx + sx * wing * s, y + 4 * s), (cx + sx * 6 * s, y + 2 * s)]
        d.polygon(pts, fill=GOLD + (255,), outline=GOLD_SHADOW + (255,))
        d.line([(cx + sx * 8 * s, y), (cx + sx * (wing + 6) * s, y)], fill=GOLD_HI + (255,), width=s)
    gem(d, cx, y, 8)


def divider(img, x1, x2, y):
    d = ImageDraw.Draw(img)
    s = SS
    mid = (x1 + x2) / 2
    for (a, b) in [(x1, mid - 14), (mid + 14, x2)]:
        d.line([(a * s, y * s), (b * s, y * s)], fill=GOLD_SHADOW + (255,), width=3 * s)
        d.line([(a * s, y * s), (b * s, y * s)], fill=GOLD + (255,), width=s)
    gem(d, mid * s, y * s, 6)
    for sx in (-1, 1):
        px = (mid + sx * 20) * s
        d.polygon([(px, y * s - 3 * s), (px + sx * 5 * s, y * s), (px, y * s + 3 * s)], fill=GOLD_LIGHT + (255,))


def panel(name, w, h, radius=12):
    img = wood_panel(w, h, radius)
    frame(img, w, h, radius)
    for (x, y, sx, sy) in [(3, 3, 1, 1), (w - 4, 3, -1, 1), (3, h - 4, 1, -1), (w - 4, h - 4, -1, -1)]:
        corner_ornament(img, x * SS, y * SS, sx, sy)
    crest(img, w * SS // 2, 8 * SS)
    divider(img, 30, w - 30, 40)
    divider(img, 30, w - 30, h - 34)
    finish(glow(img, AMBER, 4, 0.35), name)


def button(name, label, selected, w=224, h=32):
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    s = SS
    # badan
    body = Image.new("RGBA", img.size, (0, 0, 0, 0))
    bd = ImageDraw.Draw(body)
    for y in range(h * s):
        t = y / (h * s)
        c = lerp(GOLD_LIGHT, GOLD_DARK, t) if selected else lerp((58, 40, 18), (26, 17, 8), t)
        bd.line([(0, y), (w * s, y)], fill=c + (255,))
    shape = Image.new("L", img.size, 0)
    ImageDraw.Draw(shape).polygon([(0, h * s // 2), (9 * s, 1 * s), ((w - 9) * s, 1 * s), (w * s, h * s // 2),
                                   ((w - 9) * s, (h - 1) * s), (9 * s, (h - 1) * s)], fill=255)
    body.putalpha(ImageChops.multiply(body.split()[3], shape))
    img.alpha_composite(body)
    # bingkai emas
    ring = Image.new("L", img.size, 0)
    rd = ImageDraw.Draw(ring)
    poly = [(0, h * s // 2), (9 * s, 1 * s), ((w - 9) * s, 1 * s), (w * s, h * s // 2), ((w - 9) * s, (h - 1) * s),
            (9 * s, (h - 1) * s)]
    rd.polygon(poly, fill=255)
    inner = [(5 * s, h * s // 2), (11 * s, 4 * s), ((w - 11) * s, 4 * s), ((w - 5) * s, h * s // 2),
             ((w - 11) * s, (h - 4) * s), (11 * s, (h - 4) * s)]
    rd.polygon(inner, fill=0)
    paste_gold(img, ring)
    d = ImageDraw.Draw(img)
    d.line(poly + [poly[0]], fill=INK + (255,), width=s)
    d.line([(11 * s, 4 * s), ((w - 11) * s, 4 * s)], fill=(255, 255, 255, 60 if not selected else 120), width=s)
    gem(d, 7 * s, h * s // 2, 3, AMBER if not selected else (255, 255, 255))
    gem(d, (w - 7) * s, h * s // 2, 3, AMBER if not selected else (255, 255, 255))
    if label:
        f = font(12)
        tw = d.textlength(label, font=f)
        x = (w * s - tw) / 2
        y = h * s / 2 + s
        if selected:
            d.text((x + s, y + s), label, font=f, fill=(255, 235, 170, 160), anchor="lm")
            d.text((x, y), label, font=f, fill=(40, 22, 4, 255), anchor="lm")
        else:
            d.text((x + s, y + s), label, font=f, fill=INK + (255,), anchor="lm")
            d.text((x, y), label, font=f, fill=GOLD_LIGHT + (255,), anchor="lm")
    if selected:
        img = glow(img, AMBER, 5, 1.0)
    finish(img, name)


def logo(name, w=420, h=76):
    img = canvas(w, h)
    s = SS
    body = Image.new("RGBA", img.size, (0, 0, 0, 0))
    bd = ImageDraw.Draw(body)
    for y in range(h * s):
        bd.line([(0, y), (w * s, y)], fill=lerp(BROWN, BROWN_D, y / (h * s)) + (240,))
    shape = Image.new("L", img.size, 0)
    ImageDraw.Draw(shape).polygon([(0, h * s // 2), (20 * s, 8 * s), ((w - 20) * s, 8 * s), (w * s, h * s // 2),
                                   ((w - 20) * s, (h - 8) * s), (20 * s, (h - 8) * s)], fill=255)
    body.putalpha(ImageChops.multiply(body.split()[3], shape))
    img.alpha_composite(body)
    ring = Image.new("L", img.size, 0)
    rd = ImageDraw.Draw(ring)
    rd.polygon([(0, h * s // 2), (20 * s, 8 * s), ((w - 20) * s, 8 * s), (w * s, h * s // 2),
                ((w - 20) * s, (h - 8) * s), (20 * s, (h - 8) * s)], fill=255)
    rd.polygon([(7 * s, h * s // 2), (23 * s, 13 * s), ((w - 23) * s, 13 * s), ((w - 7) * s, h * s // 2),
                ((w - 23) * s, (h - 13) * s), (23 * s, (h - 13) * s)], fill=0)
    paste_gold(img, ring)
    d = ImageDraw.Draw(img)
    f = font(24)
    text = "VEYRION WARDROBE"
    tw = d.textlength(text, font=f)
    x = (w * s - tw) / 2
    d.text((x + 2 * s, h * s / 2 + 2 * s), text, font=f, fill=INK + (255,), anchor="lm")
    d.text((x, h * s / 2), text, font=f, fill=GOLD_LIGHT + (255,), anchor="lm")
    d.text((x, h * s / 2 - s), text, font=f, fill=GOLD_HI + (70,), anchor="lm")
    for sx in (-1, 1):
        gem(d, (w / 2 + sx * (tw / s / 2 + 26)) * s, h * s / 2, 7)
        gem(d, (w / 2 + sx * (tw / s / 2 + 44)) * s, h * s / 2, 4, GOLD_LIGHT)
    finish(glow(img, AMBER, 6, 0.6), name)


def crystal(name, color):
    w = h = 32
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    s = SS
    pts = [(16 * s, 2 * s), (27 * s, 11 * s), (23 * s, 29 * s), (9 * s, 29 * s), (5 * s, 11 * s)]
    d.polygon([(x, y + s) for x, y in pts], fill=INK + (255,))
    d.polygon(pts, fill=color + (240,), outline=GOLD_LIGHT + (255,))
    d.polygon([(16 * s, 2 * s), (16 * s, 29 * s), (9 * s, 29 * s), (5 * s, 11 * s)], fill=(255, 255, 255, 70))
    d.line([(5 * s, 11 * s), (27 * s, 11 * s)], fill=(255, 255, 255, 150), width=s)
    d.line([(16 * s, 11 * s), (23 * s, 29 * s)], fill=(0, 0, 0, 50), width=s)
    finish(glow(img, color, 3, 0.9), name)


def portrait(name, w=128, h=170):
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=10 * SS, fill=(10, 6, 2, 120))
    frame(img, w, h, 10, 4)
    for (x, y, sx, sy) in [(2, 2, 1, 1), (w - 3, 2, -1, 1), (2, h - 3, 1, -1), (w - 3, h - 3, -1, -1)]:
        corner_ornament(img, x * SS, y * SS, sx, sy, 24)
    finish(img, name)


def input_field(name, w=224, h=30):
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    s = SS
    d.rounded_rectangle([0, 0, w * s - 1, h * s - 1], radius=5 * s, fill=(8, 5, 2, 235))
    frame(img, w, h, 5, 2)
    d = ImageDraw.Draw(img)
    f = font(10)
    d.text((10 * s, h * s / 2), "https://i.imgur.com/xxxxx.png", font=f, fill=(150, 125, 80, 255), anchor="lm")
    finish(img, name)


def card(name, selected, w=104, h=132):
    img = wood_panel(w, h, 8)
    if selected:
        gl = Image.new("RGBA", img.size, AMBER + (40,))
        gl.putalpha(ImageChops.multiply(gl.split()[3], img.split()[3]))
        img.alpha_composite(gl)
    frame(img, w, h, 8, 3 if not selected else 4)
    for (x, y, sx, sy) in [(2, 2, 1, 1), (w - 3, 2, -1, 1), (2, h - 3, 1, -1), (w - 3, h - 3, -1, -1)]:
        corner_ornament(img, x * SS, y * SS, sx, sy, 16)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([14 * SS, 14 * SS, (w - 14) * SS, (h - 40) * SS], radius=4 * SS, fill=(0, 0, 0, 90),
                        outline=GOLD_DARK + (255,), width=SS)
    divider(img, 14, w - 14, h - 30)
    finish(glow(img, AMBER, 5, 0.9) if selected else img, name)


def actionbar(name, w=440, h=44):
    img = wood_panel(w, h, 8)
    frame(img, w, h, 8, 3)
    for (x, y, sx, sy) in [(2, 2, 1, 1), (w - 3, 2, -1, 1), (2, h - 3, 1, -1), (w - 3, h - 3, -1, -1)]:
        corner_ornament(img, x * SS, y * SS, sx, sy, 12)
    finish(img, name)


def nameplate(name, w=200, h=30):
    img = canvas(w, h)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, w * SS - 1, h * SS - 1], radius=6 * SS, fill=(12, 8, 4, 225))
    frame(img, w, h, 6, 2)
    finish(img, name)


def main():
    input_field("input_field.png")
    card("card_outfit.png", False)
    card("card_outfit_selected.png", True)
    actionbar("actionbar.png")
    nameplate("nameplate.png")
    panel("panel_right.png", 300, 400)
    panel("panel_outfits.png", 300, 400)
    logo("logo_banner.png")
    portrait("frame_portrait.png")
    crystal("status_loading.png", AMBER)
    crystal("status_success.png", (90, 220, 130))
    crystal("status_error.png", (230, 70, 70))
    labels = {"url": "UNGGAH SKIN VIA URL", "outfits": "OUTFIT COLLECTION", "model": "MODEL SKIN",
              "preview": "PREVIEW", "apply": "TERAPKAN", "save": "SIMPAN", "close": "TUTUP",
              "skin": "SKIN", "classic": "CLASSIC", "slim": "SLIM", "validate": "VALIDASI", "upload": "UPLOAD",
              "cancel": "BATAL", "prev": "< SEBELUMNYA", "next": "SELANJUTNYA >", "use": "GUNAKAN",
              "delete": "HAPUS", "rename": "GANTI NAMA", "back": "KEMBALI"}
    for key, text in labels.items():
        button(f"button_{key}.png", text, False)
        button(f"button_{key}_selected.png", text, True)
    button("slot_outfit.png", "", False, 224, 26)
    button("slot_outfit_selected.png", "", True, 224, 26)
    print("Selesai:", len(os.listdir(OUT)), "file")


if __name__ == "__main__":
    main()
