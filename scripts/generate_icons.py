import os
import zipfile
from PIL import Image, ImageDraw

SRC = r"C:\Users\Hacker\.gemini\antigravity\brain\d8c7894a-d338-49c3-a786-faa8eda9dbda\.user_uploaded\media_1798354485928_214926f6.jpg"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WS_ROOT = os.path.dirname(ROOT)


def make_squircle_icon(base_rgb: Image.Image, size: int) -> Image.Image:
    ss = size * 4
    resized = base_rgb.resize((ss, ss), Image.Resampling.LANCZOS).convert("RGBA")
    mask = Image.new("L", (ss, ss), 0)
    draw = ImageDraw.Draw(mask)
    radius = int(ss * 0.217)
    draw.rounded_rectangle([0, 0, ss - 1, ss - 1], radius=radius, fill=255)
    resized.putalpha(mask)
    return resized.resize((size, size), Image.Resampling.LANCZOS)


def make_round_icon(base_rgb: Image.Image, size: int) -> Image.Image:
    ss = size * 4
    resized = base_rgb.resize((ss, ss), Image.Resampling.LANCZOS).convert("RGBA")
    mask = Image.new("L", (ss, ss), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse([0, 0, ss - 1, ss - 1], fill=255)
    resized.putalpha(mask)
    return resized.resize((size, size), Image.Resampling.LANCZOS)


def main():
    raw = Image.open(SRC).convert("RGB")
    # Crop centered #10 icon artwork (401, 401, 1599, 1599)
    cropped = raw.crop((401, 401, 1599, 1599))

    created = []

    # 1. Android mipmap + drawable
    android_res = os.path.join(ROOT, "android-app", "src", "main", "res")
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for d, px in densities.items():
        mdir = os.path.join(android_res, f"mipmap-{d}")
        os.makedirs(mdir, exist_ok=True)
        p_sq = os.path.join(mdir, "ic_launcher.png")
        p_rd = os.path.join(mdir, "ic_launcher_round.png")
        make_squircle_icon(cropped, px).save(p_sq, format="PNG")
        make_round_icon(cropped, px).save(p_rd, format="PNG")
        created.extend([p_sq, p_rd])

    ddir = os.path.join(android_res, "drawable-nodpi")
    os.makedirs(ddir, exist_ok=True)
    p_andr_logo = os.path.join(ddir, "tideloop_logo.png")
    make_squircle_icon(cropped, 256).save(p_andr_logo, format="PNG")
    created.append(p_andr_logo)

    # 2. Windows .ico & logo
    win_res = os.path.join(ROOT, "windows-app", "src", "main", "resources")
    os.makedirs(win_res, exist_ok=True)
    p_win_ico = os.path.join(win_res, "tideloop.ico")
    p_win_png = os.path.join(win_res, "tideloop_logo.png")
    win_master = make_squircle_icon(cropped, 256)
    win_master.save(p_win_png, format="PNG")
    win_master.save(
        p_win_ico,
        format="ICO",
        sizes=[(16, 16), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )
    created.extend([p_win_ico, p_win_png])

    # 3. Web public icons
    web_pub = os.path.join(ROOT, "web-app", "public")
    os.makedirs(web_pub, exist_ok=True)
    for fname, sz in [
        ("favicon-32x32.png", 32),
        ("apple-touch-icon.png", 180),
        ("icon-192.png", 192),
        ("icon-512.png", 512),
    ]:
        p = os.path.join(web_pub, fname)
        make_squircle_icon(cropped, sz).save(p, format="PNG")
        created.append(p)
    p_web_ico = os.path.join(web_pub, "favicon.ico")
    win_master.save(p_web_ico, format="ICO", sizes=[(16, 16), (32, 32), (48, 48)])
    created.append(p_web_ico)

    # 4. Browser Extension icons
    ext_dir = os.path.join(ROOT, "extension", "icons")
    os.makedirs(ext_dir, exist_ok=True)
    for sz in [16, 32, 48, 128]:
        p = os.path.join(ext_dir, f"icon{sz}.png")
        make_squircle_icon(cropped, sz).save(p, format="PNG")
        created.append(p)

    # 5. Export JiXi-TideLoop-Icon-Pack.zip
    zip_path = os.path.join(WS_ROOT, "JiXi-TideLoop-Icon-Pack.zip")
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for p in created:
            arc = os.path.relpath(p, ROOT).replace("\\", "/")
            zf.write(p, arc)

    print(f"Generated {len(created)} icon assets and archived {zip_path}")


if __name__ == "__main__":
    main()
