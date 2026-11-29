"""Patch the reference HyperiOS APK: rename package, rebrand label, install AOSiOS icon."""
import os
import shutil
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else "decoded"
ASSETS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "assets", "icons")

OLD_DOT, NEW_DOT = b"dev.hyperios.app", b"berr.aosios.fact"
OLD_SLASH, NEW_SLASH = b"dev/hyperios/app", b"berr/aosios/fact"
EXTS = {".smali", ".xml", ".list", ".prop", ".yml", ".txt", ".json", ".properties", ".version", ".pro"}

for dirpath, _, filenames in os.walk(ROOT):
    for name in filenames:
        if os.path.splitext(name)[1].lower() not in EXTS:
            continue
        path = os.path.join(dirpath, name)
        with open(path, "rb") as f:
            data = f.read()
        patched = data.replace(OLD_DOT, NEW_DOT).replace(OLD_SLASH, NEW_SLASH)
        if patched != data:
            with open(path, "wb") as f:
                f.write(patched)

src = os.path.join(ROOT, "smali", "dev", "hyperios", "app")
dst = os.path.join(ROOT, "smali", "berr", "aosios", "fact")
if os.path.isdir(src):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    if os.path.isdir(dst):
        shutil.rmtree(dst)
    shutil.move(src, dst)

strings = os.path.join(ROOT, "res", "values", "strings.xml")
with open(strings, "r", encoding="utf-8") as f:
    text = f.read()
assert '<string name="app_name">HyperiOS</string>' in text, "unexpected app_name"
with open(strings, "w", encoding="utf-8") as f:
    f.write(text.replace('<string name="app_name">HyperiOS</string>',
                         '<string name="app_name">AOSiOS</string>'))

colors = os.path.join(ROOT, "res", "values", "colors.xml")
with open(colors, "r", encoding="utf-8") as f:
    text = f.read()
text = text.replace('<color name="ic_launcher_background">@android:color/system_accent1_300</color>',
                    '<color name="ic_launcher_background">#1668FF</color>')
text = text.replace('<color name="ic_launcher_foreground">@android:color/system_accent1_0</color>',
                    '<color name="ic_launcher_foreground">#FFFFFFFF</color>')
with open(colors, "w", encoding="utf-8") as f:
    f.write(text)

for rel in ("ic_launcher_foreground.xml", "ic_launcher_flat_foreground.xml"):
    path = os.path.join(ROOT, "res", "drawable", rel)
    if os.path.exists(path):
        os.remove(path)

for density in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
    target = os.path.join(ROOT, "res", "mipmap-" + density)
    for name in ("ic_launcher.png", "ic_launcher_round.png",
                 "ic_launcher_flat.png", "ic_launcher_flat_round.png"):
        shutil.copyfile(os.path.join(ASSETS, density, name), os.path.join(target, name))
for name in ("ic_launcher_foreground.png", "ic_launcher_flat_foreground.png"):
    shutil.copyfile(os.path.join(ASSETS, "drawable", name),
                    os.path.join(ROOT, "res", "drawable", name))

print("patched", ROOT)
