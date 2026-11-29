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

nav = os.path.join(ROOT, "smali", "nz0.smali")
with open(nav, "r", encoding="utf-8") as f:
    text = f.read()
old_array = "filled-new-array/range {v1 .. v80}, [Loz0;"
assert old_array in text, "About nav array not found"
text = text.replace(old_array, "filled-new-array/range {v1 .. v79}, [Loz0;", 1)
with open(nav, "w", encoding="utf-8") as f:
    f.write(text)

scope = os.path.join(ROOT, "unknown", "META-INF", "xposed", "scope.list")
with open(scope, "r", encoding="utf-8") as f:
    text = f.read()
if "com.ss.android.ugc.trill" not in text:
    text = text.rstrip("\n") + "\ncom.ss.android.ugc.trill\n"
    with open(scope, "w", encoding="utf-8") as f:
        f.write(text)

hook = os.path.join(ROOT, "smali", "berr", "aosios", "fact", "PhysicsHook.smali")
with open(hook, "r", encoding="utf-8") as f:
    text = f.read()
old_dispatch = '''    :cond_4
    invoke-interface {p1}, Lio/github/libxposed/api/XposedModuleInterface$PackageReadyParam;->getPackageName()Ljava/lang/String;

    .line 139
    .line 140
    .line 141
    move-result-object v1

    .line 142
    const-string v6, "com.android.systemui"
'''
new_dispatch = '''    :cond_4
    invoke-interface {p1}, Lio/github/libxposed/api/XposedModuleInterface$PackageReadyParam;->getPackageName()Ljava/lang/String;

    .line 139
    .line 140
    .line 141
    move-result-object v1

    const-string v6, "com.ss.android.ugc.trill"

    invoke-static {v1, v6}, Lg60;->f(Ljava/lang/Object;Ljava/lang/Object;)Z

    move-result v1

    if-eqz v1, :cond_tiktok

    invoke-interface {p1}, Lio/github/libxposed/api/XposedModuleInterface$PackageReadyParam;->getPackageName()Ljava/lang/String;

    move-result-object v1

    .line 142
    const-string v6, "com.android.systemui"
'''
assert old_dispatch in text, "PhysicsHook dispatch not found"
text = text.replace(old_dispatch, new_dispatch, 1)
old_systemui = '''    .line 247
    .line 248
    :cond_6
    invoke-interface {p1}, Lio/github/libxposed/api/XposedModuleInterface$PackageReadyParam;->getPackageName()Ljava/lang/String;
'''
new_systemui = '''    :cond_tiktok
    new-instance v0, Lberr/aosios/fact/nav/TikTokFloatingBar;

    invoke-direct {v0, p0}, Lberr/aosios/fact/nav/TikTokFloatingBar;-><init>(Lio/github/libxposed/api/XposedModule;)V

    invoke-virtual {v0}, Lberr/aosios/fact/nav/TikTokFloatingBar;->onPackageReady()V

    goto/16 :goto_a

    .line 247
    .line 248
    :cond_6
    invoke-interface {p1}, Lio/github/libxposed/api/XposedModuleInterface$PackageReadyParam;->getPackageName()Ljava/lang/String;
'''
assert old_systemui in text, "PhysicsHook systemui label not found"
text = text.replace(old_systemui, new_systemui, 1)
with open(hook, "w", encoding="utf-8") as f:
    f.write(text)

hook_target = os.path.join(ROOT, "smali_classes2", "berr", "aosios", "fact", "PhysicsHook.smali")
os.makedirs(os.path.dirname(hook_target), exist_ok=True)
shutil.move(hook, hook_target)

colors = os.path.join(ROOT, "res", "values", "colors.xml")
with open(colors, "r", encoding="utf-8") as f:
    text = f.read()
text = text.replace('<color name="ic_launcher_background">@android:color/system_accent1_300</color>',
                    '<color name="ic_launcher_background">#014EFE</color>')
text = text.replace('<color name="ic_launcher_foreground">@android:color/system_accent1_0</color>',
                    '<color name="ic_launcher_foreground">#FFFFFFFF</color>')
text = text.replace('<color name="ic_launcher_flat_background">#fdfdf9</color>',
                    '<color name="ic_launcher_flat_background">#014EFE</color>')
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

smali_src = os.path.join(os.path.dirname(ASSETS), "smali")
for dirpath, _, filenames in os.walk(smali_src):
    rel = os.path.relpath(dirpath, smali_src)
    target_dir = os.path.join(ROOT, "smali_classes2", rel)
    os.makedirs(target_dir, exist_ok=True)
    for name in filenames:
        if name.endswith(".smali"):
            shutil.copyfile(os.path.join(dirpath, name), os.path.join(target_dir, name))

print("patched", ROOT)
