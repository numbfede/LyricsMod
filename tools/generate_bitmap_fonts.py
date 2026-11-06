"""Converte i TTF in font bitmap di Minecraft.

I font TTF passano da un percorso di rendering separato che nel gioco produce geometria
rotta, mentre i font bitmap usano lo stesso percorso del font predefinito.
Uso: python tools/generate_bitmap_fonts.py (dalla cartella del progetto)
"""
import json
from pathlib import Path

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

ASSETS = Path("src/main/resources/assets/numbfedelyrics")
SOURCES = Path("tools/font-src")
FONTS = ["anton", "bebas", "bangers", "poppins", "marker"]

CELL_W, CELL_H = 72, 64
COLUMNS = 16
BASELINE = 46          # riga del baseline nella cella
# Unità doppie rispetto al testo finale (la mod le dimezza): il gioco arrotonda ogni larghezza
# all'unità e aggiunge 1, quindi unità più piccole danno una spaziatura molto più fedele.
HEIGHT, ASCENT = 28, 20
CAP_HEIGHT = 30
OVERSAMPLE = 4

CHARS = [c for c in map(chr, list(range(0x21, 0x7F)) + list(range(0xA1, 0x100))
                        + [0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2026]) if c != "­"]


def fit_size(path):
    size = 40
    while size < 400:
        font = ImageFont.truetype(str(path), size)
        box = font.getbbox("H", anchor="ls")
        if box[3] - box[1] >= CAP_HEIGHT * OVERSAMPLE:
            return size
        size += 1
    raise ValueError(path)


def generate(name):
    path = SOURCES / f"{name}.ttf"
    cmap = TTFont(path).getBestCmap()
    chars = [c for c in CHARS if ord(c) in cmap]
    font = ImageFont.truetype(str(path), fit_size(path))

    rows = [chars[i:i + COLUMNS] for i in range(0, len(chars), COLUMNS)]
    rows[-1] = rows[-1] + ["\u0000"] * (COLUMNS - len(rows[-1]))
    sheet = Image.new("RGBA", (CELL_W * COLUMNS, CELL_H * len(rows)), (255, 255, 255, 0))

    clipped = []
    for r, row in enumerate(rows):
        for c, char in enumerate(row):
            if char == "\u0000":
                continue
            big = Image.new("L", (CELL_W * OVERSAMPLE, CELL_H * OVERSAMPLE), 0)
            box = font.getbbox(char, anchor="ls")
            x = -box[0] + OVERSAMPLE  # bordo sinistro allineato, larghezza letta dal gioco
            ImageDraw.Draw(big).text((x, BASELINE * OVERSAMPLE), char, font=font, fill=255, anchor="ls")
            top = BASELINE * OVERSAMPLE + box[1]
            bottom = BASELINE * OVERSAMPLE + box[3]
            if top < 0 or bottom > CELL_H * OVERSAMPLE or x + box[2] > CELL_W * OVERSAMPLE:
                clipped.append(char)
            alpha = big.resize((CELL_W, CELL_H), Image.LANCZOS)
            glyph = Image.merge("RGBA", (Image.new("L", alpha.size, 255),) * 3 + (alpha,))
            sheet.paste(glyph, (c * CELL_W, r * CELL_H))
    if clipped:
        print(name, "glifi tagliati:", "".join(clipped))

    sheet.save(ASSETS / "textures/font" / f"{name}.png", optimize=True)
    space = round(font.getlength(" ") / OVERSAMPLE * HEIGHT / CELL_H)
    definition = {
        "providers": [
            {"type": "space", "advances": {" ": max(2, space), " ": max(2, space)}},
            {"type": "bitmap", "file": f"numbfedelyrics:font/{name}.png", "height": HEIGHT, "ascent": ASCENT,
             "chars": ["".join(row) for row in rows]},
            {"type": "reference", "id": "minecraft:default"},
        ]
    }
    (ASSETS / "font" / f"{name}.json").write_text(json.dumps(definition, ensure_ascii=True, indent=2), encoding="utf-8")
    print(name, "size", font.size, "chars", len(chars), "sheet", sheet.size, "kb", (ASSETS / "textures/font" / f"{name}.png").stat().st_size // 1024)


for name in FONTS:
    generate(name)
