"""Shared palette and pixel helpers for the generated MC Prison art."""
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/mcprison"


def rgba(value, alpha=255):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (alpha,)


def ramp(*values):
    return [rgba(v) for v in values]


# Every ramp runs dark to light. Shadows lean blue and highlights lean warm.
WALL = ramp("#54565d", "#696b70", "#7d7f81", "#8c8e8d", "#999a97", "#a7a8a3")
CONCRETE = ramp("#33363e", "#41454d", "#4e525a", "#5a5f66", "#676c72", "#767b80")
FLOOR = ramp("#3f4249", "#4d5057", "#5a5d63", "#65686d", "#707377", "#7d8083")
STEEL = ramp("#2b3038", "#444b55", "#626a75", "#828b95", "#a5adb5", "#cdd3d7")
GUNMETAL = ramp("#1d2027", "#2c313a", "#3b424d", "#4b5461", "#606a77", "#7d8893")
PAINT = ramp("#26343f", "#33475a", "#415a6e", "#507083", "#648697", "#83a3b0")
ORANGE = ramp("#6e2c12", "#96400f", "#bf5714", "#de6f1c", "#f08a32", "#ffad5c")
NAVY = ramp("#111624", "#1a2136", "#242e49", "#303d5e", "#40507a", "#586a96")
LINEN = ramp("#77767a", "#98979a", "#b5b4b2", "#cccbc6", "#dedcd5", "#efede6")
RUST = ramp("#3f2219", "#5e3220", "#7f4527", "#a05c30", "#bd7a43", "#d49a62")
WOOD = ramp("#33231a", "#4c3524", "#694a30", "#87613d", "#a57c50", "#c09a6b")
RED = ramp("#3c0f14", "#66171a", "#972322", "#c5342b", "#e8573f", "#ff9a78")
YELLOW = ramp("#4f3a14", "#7d5c18", "#b28620", "#dcae2e", "#f4cf4f", "#ffee9c")
WATER = ramp("#24405a", "#315a78", "#437796", "#5f97b0", "#8dbccb", "#c3e0e4")
CLEAR = (0, 0, 0, 0)


def rng(name):
    return random.Random("mcprison:" + name)


def new(w=16, h=16, color=CLEAR):
    return Image.new("RGBA", (w, h), color)


def save(img, path):
    target = ASSETS / "textures" / (path + ".png")
    target.parent.mkdir(parents=True, exist_ok=True)
    img.save(target)
    return img


def speckle(name, w=16, h=16, clusters=26, spread=(2, 5)):
    """Tileable grid of -1/0/+1 offsets made of short horizontal clusters."""
    r = rng(name)
    grid = [[0] * w for _ in range(h)]
    for _ in range(clusters):
        x, y, tone = r.randrange(w), r.randrange(h), r.choice((-1, 1))
        for i in range(r.randint(*spread)):
            grid[y % h][(x + i) % w] = tone
            if r.random() < 0.3:
                grid[(y + 1) % h][(x + i) % w] = tone
    return grid


def fill(colors, level, name, **kw):
    """A 16x16 tile of one material with clustered tone variation."""
    img, grid = new(), speckle(name, **kw)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), colors[level + grid[y][x]])
    return img


def rect(img, x0, y0, x1, y1, color):
    """Fill pixels x0..x1 and y0..y1 inclusive."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            if 0 <= x < img.width and 0 <= y < img.height:
                img.putpixel((x, y), color)


def bevel(img, x0, y0, x1, y1, light, dark):
    rect(img, x0, y0, x1, y0, light)
    rect(img, x0, y0, x0, y1, light)
    rect(img, x0, y1, x1, y1, dark)
    rect(img, x1, y0, x1, y1, dark)


def art(rows, key):
    """Turn rows of characters into a 16x16 sprite; '.' and ' ' are clear."""
    img = new()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row[:16]):
            if ch not in ". ":
                img.putpixel((x, y), key[ch])
    return img


def outline(img, color):
    """Add a one pixel outline around everything already drawn."""
    out = img.copy()
    for y in range(img.height):
        for x in range(img.width):
            if img.getpixel((x, y))[3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < img.width and 0 <= ny < img.height and img.getpixel((nx, ny))[3]:
                    out.putpixel((x, y), color)
                    break
    return out
