"""Makes Pulse's launcher icon from the owner's picture (docs/design/logo-source.png): the image itself, not a redraw.

    python3 -I tools/make_launcher_icon.py docs/design/logo-source.png app/src/main/res docs/design

The picture is transparent around the heat blob, so it goes on a dark background as the adaptive icon's foreground,
scaled until everything clearly visible fits the circle a launcher may cut (72 dp). The monochrome (themed) icon is
the finger's stroke and the bold rings solid, over the blob at a lower alpha. Rerun it if the logo changes.
"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

src, res, docs = sys.argv[1:4]
BACKGROUND = "#101820"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
SIZE = 1296  # 108 dp at 12 px per dp

img = Image.open(src).convert("RGBA")
alpha = np.asarray(img)[..., 3] / 255.0
# The solid part of the blob decides the centre and the scale; the faint outer lines may run off the edge.
ys, xs = np.nonzero(alpha > 0.5)
cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
reach = np.sqrt((xs - cx) ** 2 + (ys - cy) ** 2).max()
scale = (35 * 12) / reach


def place(layer):
    big = layer.resize((round(layer.width * scale), round(layer.height * scale)), Image.LANCZOS)
    out = Image.new("RGBA", (SIZE, SIZE))
    out.paste(big, (round(SIZE / 2 - cx * scale), round(SIZE / 2 - cy * scale)))
    return out


colour = place(img)

# Monochrome: the blob as a soft shape, with the two fingertips, their bright rings and the swipe between on top.
mask = Image.fromarray(((alpha > 0.55) * 95).astype(np.uint8)).filter(ImageFilter.GaussianBlur(3))
d = ImageDraw.Draw(mask)
top, bottom = (648, 293), (376, 641)
for (x, y), radius, width in ((bottom, 180, 20), (top, 84, 24), (bottom, 84, 24)):
    d.ellipse((x - radius, y - radius, x + radius, y + radius), outline=255, width=width)
for i in range(400):  # the swipe: a quadratic curve through the picture's own stroke
    t = i / 399
    x = (1 - t) ** 2 * top[0] + 2 * t * (1 - t) * 412 + t * t * bottom[0]
    y = (1 - t) ** 2 * top[1] + 2 * t * (1 - t) * 393 + t * t * bottom[1]
    d.ellipse((x - 27, y - 27, x + 27, y + 27), fill=255)
mono = place(Image.merge("RGBA", [Image.new("L", mask.size, 255)] * 3 + [mask]))

for name, k in DENSITIES.items():
    folder = os.path.join(res, f"mipmap-{name}")
    os.makedirs(folder, exist_ok=True)
    px = int(108 * k)
    colour.resize((px, px), Image.LANCZOS).save(os.path.join(folder, "ic_launcher_foreground.png"))
    mono.resize((px, px), Image.LANCZOS).save(os.path.join(folder, "ic_launcher_monochrome.png"))

os.makedirs(os.path.join(res, "values"), exist_ok=True)
with open(os.path.join(res, "values", "ic_launcher_background.xml"), "w") as f:
    f.write(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">{BACKGROUND}</color>\n</resources>\n')
os.makedirs(os.path.join(res, "mipmap-anydpi-v26"), exist_ok=True)
with open(os.path.join(res, "mipmap-anydpi-v26", "ic_launcher.xml"), "w") as f:
    f.write('''<?xml version="1.0" encoding="utf-8"?>
<!-- Pulse's launcher icon: the owner's picture, made by tools/make_launcher_icon.py. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
''')

full = Image.new("RGBA", (SIZE, SIZE), BACKGROUND)
full.alpha_composite(colour)
themed = Image.new("RGBA", (SIZE, SIZE), "#D3E3FD")
ink = Image.new("RGBA", (SIZE, SIZE), "#0B1D47")
ink.putalpha(mono.split()[3])
themed.alpha_composite(ink)
safe = 21 * 12  # the 66 dp safe zone, as app-common's apps list asks
full.convert("RGB").crop((safe, safe, SIZE - safe, SIZE - safe)).resize((256, 256), Image.LANCZOS).save(os.path.join(docs, "icon-256.png"))

preview = Image.new("RGB", (900, 330), "#3A3D42")
for i, (picture, shape) in enumerate(((full, "circle"), (full, "square"), (themed, "circle"))):
    shown = picture.crop((216, 216, SIZE - 216, SIZE - 216)).resize((960, 960), Image.LANCZOS)
    cut = Image.new("L", shown.size)
    draw = ImageDraw.Draw(cut)
    draw.ellipse((0, 0, 959, 959), fill=255) if shape == "circle" else draw.rounded_rectangle((0, 0, 959, 959), 230, fill=255)
    preview.paste(shown.convert("RGB").resize((240, 240), Image.LANCZOS), (40 + i * 290, 45), cut.resize((240, 240), Image.LANCZOS))
preview.save(os.path.join(docs, "icon-preview.png"))
