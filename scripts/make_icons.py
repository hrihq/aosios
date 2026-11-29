"""Regenerate launcher icons from the user-supplied AOSiOS artwork."""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ICONS = os.path.join(ROOT, "assets", "icons")
MASTER = Image.open(os.path.join(ICONS, "master.png")).convert("RGBA")
FG = Image.open(os.path.join(ICONS, "master-fg.png")).convert("RGBA")
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

for density, size in SIZES.items():
    base = MASTER.resize((size, size), Image.LANCZOS)
    target = os.path.join(ICONS, density)
    os.makedirs(target, exist_ok=True)
    base.save(os.path.join(target, "ic_launcher.png"))
    base.save(os.path.join(target, "ic_launcher_flat.png"))

    mask = Image.new("L", (size * 4, size * 4), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    round_icon = base.copy()
    round_icon.putalpha(mask)
    round_icon.save(os.path.join(target, "ic_launcher_round.png"))
    round_icon.save(os.path.join(target, "ic_launcher_flat_round.png"))

drawable = os.path.join(ICONS, "drawable")
os.makedirs(drawable, exist_ok=True)
FG.resize((1024, 1024), Image.LANCZOS).save(os.path.join(drawable, "ic_launcher_foreground.png"))
FG.resize((1024, 1024), Image.LANCZOS).save(os.path.join(drawable, "ic_launcher_flat_foreground.png"))

print("icons regenerated")
