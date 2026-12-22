#!/usr/bin/env python3
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "assets" / "branding"
RES = ROOT / "app" / "src" / "main" / "res"

def load_rgb(path: Path) -> Image.Image:
    if not path.is_file():
        raise FileNotFoundError(f"Branding asset em falta: {path}")
    with Image.open(path) as source:
        source.load()
        return source.convert("RGBA")

banner = load_rgb(ASSETS / "tv_banner.png")
if banner.width / banner.height != 16 / 9:
    raise ValueError(f"tv_banner.png deve ser 16:9; recebido {banner.width}x{banner.height}")
banner = banner.resize((1280, 720), Image.Resampling.LANCZOS)
banner_dir = RES / "drawable-nodpi"
banner_dir.mkdir(parents=True, exist_ok=True)
banner.save(banner_dir / "tv_banner.png", format="PNG", optimize=True)

icon = load_rgb(ASSETS / "ic_launcher.png")
if icon.width != icon.height:
    raise ValueError(f"ic_launcher.png deve ser quadrado; recebido {icon.width}x{icon.height}")
for density, size in (
    ("mdpi", 128),
    ("hdpi", 192),
    ("xhdpi", 256),
    ("xxhdpi", 384),
    ("xxxhdpi", 512),
):
    directory = RES / f"mipmap-{density}"
    directory.mkdir(parents=True, exist_ok=True)
    resized = icon.resize((size, size), Image.Resampling.LANCZOS)
    resized.save(directory / "ic_launcher.png", format="PNG", optimize=True)

print("Branding Crystal Player preparado: banner 1280x720 e ícones mdpi–xxxhdpi.")
