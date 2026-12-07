#!/usr/bin/env python3
"""Turns Material Symbols SVGs (ready-made icon set, Apache 2.0) into app assets.

Usage: gen_assets.py <material-symbols-svg-package-dir> <repo-root>

  * Android vector drawables: launcher foreground, QS tile, shortcut icons
  * PC: icon.png (tray) and icon.ico (exe), rendered with cairosvg
"""
from __future__ import annotations

import os
import re
import sys

ACCENT = "#95B700"
GRAPHITE = "#141414"

LAUNCHER = ["touchpad_mouse", "touch_app", "mouse"]
TILE = ["touch_app", "mouse"]
SHORTCUTS = {"ic_sc_touchpad": ["touch_app"], "ic_sc_media": ["music_note"], "ic_sc_keyboard": ["keyboard"]}


def find_svg(pkg: str, names: list[str]) -> str:
    for style in ("rounded", "outlined", "sharp"):
        for name in names:
            for variant in (f"{name}-fill.svg", f"{name}.svg"):
                path = os.path.join(pkg, style, variant)
                if os.path.exists(path):
                    print(f"  using {style}/{variant}")
                    return path
    raise SystemExit(f"none of {names} found in {pkg}")


def parse(svg_path: str) -> tuple[tuple[float, float, float, float], list[str]]:
    src = open(svg_path, encoding="utf-8").read()
    vb = re.search(r'viewBox="([^"]+)"', src)
    box = tuple(float(v) for v in vb.group(1).replace(",", " ").split()) if vb else (0, 0, 24, 24)
    paths = re.findall(r'<path[^>]*\sd="([^"]+)"', src)
    if not paths:
        raise SystemExit(f"no paths in {svg_path}")
    return box, paths  # type: ignore[return-value]


def vector(box, paths, size_dp: float, viewport: float, glyph: float, offset: float,
           color: str, background: str | None = None, circle: bool = False) -> str:
    minx, miny, w, _h = box
    s = glyph / w
    tx = offset - minx * s
    ty = offset - miny * s
    bg = ""
    if background:
        if circle:
            r = viewport / 2
            bg = (f'    <path android:fillColor="{background}" android:pathData="M{r},0a{r},{r} 0 1,1 0,{viewport}'
                  f'a{r},{r} 0 1,1 0,-{viewport}z" />\n')
        else:
            bg = f'    <path android:fillColor="{background}" android:pathData="M0,0h{viewport}v{viewport}h-{viewport}z" />\n'
    body = "".join(f'        <path android:fillColor="{color}" android:pathData="{d}" />\n' for d in paths)
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{size_dp}dp" android:height="{size_dp}dp"\n'
        f'    android:viewportWidth="{viewport}" android:viewportHeight="{viewport}">\n'
        f'{bg}'
        f'    <group android:scaleX="{s:.6f}" android:scaleY="{s:.6f}" android:translateX="{tx:.4f}" android:translateY="{ty:.4f}">\n'
        f'{body}'
        '    </group>\n'
        '</vector>\n'
    )


def pc_svg(box, paths) -> str:
    minx, miny, w, _h = box
    glyph = 168
    s = glyph / w
    off = (256 - glyph) / 2
    body = "".join(f'<path d="{d}" fill="{GRAPHITE}"/>' for d in paths)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="256" height="256" viewBox="0 0 256 256">'
            f'<rect width="256" height="256" rx="58" fill="{ACCENT}"/>'
            f'<g transform="translate({off - minx * s},{off - miny * s}) scale({s})">{body}</g></svg>')


def main() -> None:
    pkg, root = sys.argv[1], sys.argv[2]
    draw = os.path.join(root, "android/app/src/main/res/drawable")
    os.makedirs(draw, exist_ok=True)

    print("launcher:")
    box, paths = parse(find_svg(pkg, LAUNCHER))
    # Adaptive icon: 108dp canvas, glyph 52dp centred (inside the 66dp safe zone).
    open(os.path.join(draw, "ic_launcher_foreground.xml"), "w").write(
        vector(box, paths, 108, 108, 52, 28, GRAPHITE))

    print("tile:")
    tbox, tpaths = parse(find_svg(pkg, TILE))
    open(os.path.join(draw, "ic_tile.xml"), "w").write(vector(tbox, tpaths, 24, 24, 24, 0, "#FFFFFFFF"))

    for name, cands in SHORTCUTS.items():
        print(f"{name}:")
        sbox, spaths = parse(find_svg(pkg, cands))
        open(os.path.join(draw, f"{name}.xml"), "w").write(
            vector(sbox, spaths, 48, 48, 26, 11, GRAPHITE, background=ACCENT, circle=True))

    assets = os.path.join(root, "pc/assets")
    os.makedirs(assets, exist_ok=True)
    try:
        import cairosvg
        from PIL import Image
    except ImportError:
        print("cairosvg/Pillow missing: skipping PC icons")
        return
    import io
    png = cairosvg.svg2png(bytestring=pc_svg(box, paths).encode(), output_width=256, output_height=256)
    img = Image.open(io.BytesIO(png)).convert("RGBA")
    img.resize((128, 128), Image.LANCZOS).save(os.path.join(assets, "icon.png"))
    img.save(os.path.join(assets, "icon.ico"),
             sizes=[(16, 16), (20, 20), (24, 24), (32, 32), (40, 40), (48, 48), (64, 64), (128, 128), (256, 256)])
    print("PC icons written")


if __name__ == "__main__":
    main()
