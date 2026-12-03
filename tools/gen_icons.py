#!/usr/bin/env python3
"""توليد أيقونات التطبيق (PNG) لأجهزة أندرويد 24-25 (قبل Adaptive Icons)
   + أيقونة الإشعارات البيضاء.
   الاستخدام:  python3 tools/gen_icons.py   (يُنفَّذ داخل جذر المشروع)
"""
from PIL import Image, ImageDraw
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def draw_cap(d, cx, cy, s):
    """رسم قبعة تخرج (graduation cap) بأشكال هندسية بسيطة، s = مقياس"""
    w = s
    h = s * 0.55
    d.polygon([
        (cx - w, cy), (cx, cy - h * 0.55), (cx + w, cy), (cx, cy + h * 0.55)
    ], fill="white")
    d.polygon([
        (cx - w, cy), (cx, cy - h), (cx + w, cy), (cx, cy + h * 0.28)
    ], fill="white")
    d.polygon([
        (cx - w * 0.62, cy + h * 0.30), (cx + w * 0.62, cy + h * 0.30),
        (cx + w * 0.62, cy + h * 0.85), (cx, cy + h * 1.05), (cx - w * 0.62, cy + h * 0.85)
    ], fill="white")
    line_w = max(2, int(s * 0.06))
    d.line([(cx + w * 0.8, cy - h * 0.25), (cx + w * 0.8, cy + h * 0.7)], fill="white", width=line_w)
    d.ellipse([cx + w * 0.8 - line_w, cy + h * 0.7, cx + w * 0.8 + line_w, cy + h * 0.7 + line_w * 2], fill="white")


def make_icon(size, rounded=True):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if rounded:
        d.rounded_rectangle([0, 0, size - 1, size - 1], radius=int(size * 0.22), fill="#1E5AF0")
        d.rounded_rectangle([0, size * 0.55, size - 1, size - 1], radius=int(size * 0.22), fill="#123EAD")
        d.rounded_rectangle([0, 0, size - 1, size * 0.62], radius=int(size * 0.22), fill="#1E5AF0")
    else:
        d.ellipse([0, 0, size - 1, size - 1], fill="#1E5AF0")
    draw_cap(d, size / 2, size / 2 - size * 0.03, size * 0.30)
    return img


for dpi, size in SIZES.items():
    out_dir = os.path.join(RES, "mipmap-%s" % dpi)
    os.makedirs(out_dir, exist_ok=True)
    make_icon(size, rounded=True).save(os.path.join(out_dir, "ic_launcher.png"))
    make_icon(size, rounded=False).save(os.path.join(out_dir, "ic_launcher_round.png"))
    print("mipmap-%s: %spx OK" % (dpi, size))

# أيقونة إشعارات بيضاء بسيطة (جرس)
notif = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
d = ImageDraw.Draw(notif)
d.ellipse([30, 26, 66, 62], fill="white")
d.rectangle([30, 44, 66, 62], fill="white")
d.rectangle([24, 62, 72, 68], fill="white")
d.ellipse([42, 66, 54, 78], fill="white")
out = os.path.join(RES, "drawable", "ic_stat_notification")
notif.save(out + ".png")
print("notification icon OK")
