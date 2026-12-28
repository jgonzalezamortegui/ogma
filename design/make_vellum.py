"""Paints the page an idea is written on: calfskin like the Book of Ballymote's, made from noise alone.
It repeats from top to bottom without a seam. Needs only Pillow. Run: python design/make_vellum.py"""
import math
import random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

W, H = 720, 1440
rng = random.Random(1390)  # The Book of Ballymote, about 1390.

def noise(across, down):
    """Soft noise with this many bumps each way. The rows wrap around, so the bottom meets the top."""
    rows = [[rng.gauss(0, 1) for _ in range(across + 3)] for _ in range(down)]
    small = Image.new('F', (across + 3, down * 3))
    small.putdata([v for _ in range(3) for row in rows for v in row])
    cell_w, cell_h = W / across, H / down
    big = small.resize((round(W + 3 * cell_w), H * 3), Image.BICUBIC)
    left = round(1.5 * cell_w)
    return big.crop((left, H, left + W, H * 2)).tobytes()

def field(*octaves):
    layers = [(memoryview(noise(a, d)).cast('f'), weight) for a, d, weight in octaves]
    total = [0.0] * (W * H)
    for values, weight in layers:
        total = [t + v * weight for t, v in zip(total, values)]
    return total

def drawn(paint, blur, mirror=False):
    image = Image.new('L', (W, H))
    paint(ImageDraw.Draw(image))
    if mirror: image = image.transpose(Image.FLIP_LEFT_RIGHT)
    return image.filter(ImageFilter.GaussianBlur(blur)).tobytes()

def follicles(draw):
    """The tiny dots left by the animal's hair."""
    for _ in range(1500):
        x, y, r = rng.uniform(0, W), rng.uniform(4, H - 4), rng.uniform(0.4, 1.2)
        draw.ellipse((x - r, y - r, x + r, y + r), fill=rng.randint(30, 110))

def other_side(draw):
    """Ink from the other side of the leaf, barely there."""
    for line in range(9):
        y, x = 80 + line * 160, 80
        draw.line((50, y, 670, y + 3), fill=120, width=2)
        while x < 600:
            up, down, lean = rng.choice([(0, 24, 0), (24, 0, 0), (24, 24, 9), (9, 9, 0)])
            for _ in range(rng.randint(1, 5)):
                draw.line((x + lean, y - up, x - lean, y + down), fill=150, width=3)
                x += 9
            x += 11

tone = field((3, 6, .045), (6, 12, .03), (14, 28, .018), (40, 70, .012), (180, 90, .012), (360, 720, .014))
stain = field((3, 5, .8), (8, 16, .35), (24, 48, .15))
vein = field((5, 9, .8), (12, 22, .4), (30, 60, .12))
dots, ghost = drawn(follicles, 0.6), drawn(other_side, 2.2, mirror=True)
pixels = []
for t, s, v, d, g in zip(tone, stain, vein, dots, ghost):
    s = min(max(s - 0.5, 0), 1.6)
    v = math.exp(-(v / 0.03) ** 2)
    d /= 255
    g /= 255
    pixels.append(tuple(
        max(0, min(255, round(base * (1 + t) * (1 - s * a) * (1 - v * b) * (1 - d * c) * (1 - g * e))))
        for base, a, b, c, e in ((219, .05, .035, .35, .2), (200, .075, .045, .42, .23), (164, .12, .06, .5, .26))
    ))
out = Path(__file__).parent.parent / 'core/designsystem/src/main/res/drawable-nodpi/vellum.webp'
page = Image.new('RGB', (W, H))
page.putdata(pixels)
page.save(out, quality=82, method=6)
light = sorted(sum(p) for p in pixels)
print(out.stat().st_size, 'bytes; darkest 1% sums to', light[len(light) // 100], 'middle', light[len(light) // 2])
