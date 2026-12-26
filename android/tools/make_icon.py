"""Genera el ícono de SRT For Android: fondo naranja y barras de señal.

Uso: python3 android/tools/make_icon.py
Escribe los PNG legacy por densidad en android/srt/src/main/res/mipmap-*
y la copia grande de la web en web/app-icon.png.
"""
import math
import os

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "srt", "src", "main", "res")
WEB = os.path.join(HERE, "..", "..", "web")
S = 1024

ACCENT = (255, 138, 61)
ACCENT_LIGHT = (255, 197, 154)
DEEP = (42, 18, 6)
WHITE = (253, 241, 233)


def find_font(size):
    for path in (
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    ):
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def draw_icon(round_icon=False):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    if round_icon:
        draw.ellipse((0, 0, S, S), fill=DEEP)
    else:
        draw.rounded_rectangle((0, 0, S, S), radius=int(S * 0.22), fill=DEEP)

    # Halo cálido detrás del símbolo.
    for radius in range(int(S * 0.46), 0, -8):
        alpha = int(120 * (1 - radius / (S * 0.46)))
        draw.ellipse(
            (S // 2 - radius, int(S * 0.40) - radius, S // 2 + radius, int(S * 0.40) + radius),
            fill=(172, 72, 16, alpha),
        )

    # Barras de señal: de menor a mayor, como un flujo que crece.
    bar_w = int(S * 0.085)
    gap = int(S * 0.05)
    heights = [int(S * 0.16), int(S * 0.26), int(S * 0.36)]
    total_w = len(heights) * bar_w + (len(heights) - 1) * gap
    left = (S - total_w) // 2
    base = int(S * 0.50)
    for index, height in enumerate(heights):
        x = left + index * (bar_w + gap)
        color = ACCENT if index < 2 else ACCENT_LIGHT
        draw.rounded_rectangle(
            (x, base - height, x + bar_w, base),
            radius=bar_w // 2,
            fill=color,
        )

    font = find_font(int(S * 0.19))
    text = "SRT"
    box = draw.textbbox((0, 0), text, font=font)
    width = box[2] - box[0]
    draw.text(((S - width) / 2 - box[0], int(S * 0.64)), text, font=font, fill=WHITE)

    if round_icon:
        mask = Image.new("L", (S, S), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, S, S), fill=255)
        img.putalpha(mask)
    return img


def main():
    densities = {
        "mdpi": 48,
        "hdpi": 72,
        "xhdpi": 96,
        "xxhdpi": 144,
        "xxxhdpi": 192,
    }
    square = draw_icon(False)
    circle = draw_icon(True)
    for name, size in densities.items():
        folder = os.path.join(RES, f"mipmap-{name}")
        os.makedirs(folder, exist_ok=True)
        square.resize((size, size), Image.LANCZOS).save(
            os.path.join(folder, "ic_launcher.png")
        )
        circle.resize((size, size), Image.LANCZOS).save(
            os.path.join(folder, "ic_launcher_round.png")
        )
    os.makedirs(WEB, exist_ok=True)
    square.resize((512, 512), Image.LANCZOS).save(os.path.join(WEB, "app-icon.png"))
    print("íconos generados")


if __name__ == "__main__":
    main()
