#!/usr/bin/env python3
"""
Generate desktop package icons from GlyphTunes' canonical shared app icon.

The shared Compose resource is the source of truth, so Windows, Linux and
macOS package icons cannot silently drift back to the legacy desktop mark.
"""

import os
import platform
import subprocess
import tempfile
from pathlib import Path

from PIL import Image

REPO_ROOT = Path(__file__).parent.parent
RESOURCES = REPO_ROOT / "desktopApp" / "src" / "desktopMain" / "resources"
SOURCE_LOGO = REPO_ROOT / "shared" / "src" / "commonMain" / "composeResources" / "drawable" / "logo.png"

ICO_SIZES = [16, 32, 48, 64, 128, 256]


def make_icon(canvas: int) -> Image.Image:
    """Return a correctly sized copy of the canonical GlyphTunes app icon."""
    with Image.open(SOURCE_LOGO) as source:
        image = source.convert("RGBA")
    if image.size != (canvas, canvas):
        image = image.resize((canvas, canvas), Image.Resampling.LANCZOS)
    return image


def write_linux_png():
    out = RESOURCES / "logo.png"
    make_icon(512).save(str(out), "PNG")
    print(f"  logo.png  -> {out}")


def write_windows_ico():
    base = make_icon(256)
    out = RESOURCES / "logo.ico"
    base.save(out, format="ICO", sizes=[(size, size) for size in ICO_SIZES])
    print(f"  logo.ico  -> {out}")


def write_macos_icns():
    """Requires macOS + iconutil (ships with Xcode Command Line Tools)."""
    with tempfile.TemporaryDirectory() as td:
        iconset = Path(td) / "icon.iconset"
        iconset.mkdir()
        for base_size in [16, 32, 128, 256, 512]:
            make_icon(base_size).save(iconset / f"icon_{base_size}x{base_size}.png")
            make_icon(base_size * 2).save(iconset / f"icon_{base_size}x{base_size}@2x.png")
        out = RESOURCES / "logo.icns"
        result = subprocess.run(
            ["iconutil", "-c", "icns", str(iconset), "-o", str(out)],
            capture_output=True,
        )
        if result.returncode != 0:
            print(f"  iconutil failed: {result.stderr.decode().strip()}", file=__import__("sys").stderr)
            raise SystemExit(1)
        print(f"  logo.icns -> {out}")


def main():
    if not SOURCE_LOGO.is_file():
        raise SystemExit(f"Missing canonical GlyphTunes icon: {SOURCE_LOGO}")

    print(f"Generating GlyphTunes package icons (platform={platform.system()})...")
    write_linux_png()

    if platform.system() == "Windows":
        write_windows_ico()
        if assets := os.environ.get("MSIX_ASSETS_DIR"):
            directory = Path(assets)
            directory.mkdir(parents=True, exist_ok=True)
            for size in (44, 50, 150):
                make_icon(size).save(directory / f"Logo{size}.png")
    elif platform.system() == "Darwin":
        write_macos_icns()

    print("Done.")


if __name__ == "__main__":
    main()
