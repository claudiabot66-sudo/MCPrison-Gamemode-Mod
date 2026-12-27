"""Draws guard and prisoner skins on the vanilla 64x64 player layout."""
from common import *

BOXES = {
    "head": (0, 0, 8, 8, 8), "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4), "jacket": (16, 32, 8, 12, 4),
    "arm_r": (40, 16, 4, 12, 4), "sleeve_r": (40, 32, 4, 12, 4),
    "arm_l": (32, 48, 4, 12, 4), "sleeve_l": (48, 48, 4, 12, 4),
    "leg_r": (0, 16, 4, 12, 4), "pants_r": (0, 32, 4, 12, 4),
    "leg_l": (16, 48, 4, 12, 4), "pants_l": (0, 48, 4, 12, 4),
}
# Extra cubes on the right half of the guard's 128x64 sheet.
BOXES.update({
    "riot_helmet": (64, 22, 8, 8, 8), "riot_visor": (96, 22, 8, 5, 1), "belt": (64, 38, 8, 2, 4),
    "radio": (88, 38, 2, 3, 1), "antenna": (94, 38, 1, 2, 1), "holster": (98, 38, 2, 4, 2),
    "keys": (106, 38, 1, 3, 2), "right_epaulette": (64, 44, 4, 1, 4),
    "left_epaulette": (80, 44, 4, 1, 4), "riot_vest": (64, 49, 8, 9, 4),
})
SIDES = ("right", "front", "left", "back")

SKINS = [ramp("#9c6450", "#c08468", "#d9a27c", "#eab993"),
         ramp("#5a3524", "#774a32", "#8f5d3f", "#a77350"),
         ramp("#7f5138", "#a06b48", "#ba845c", "#cf9c72"),
         ramp("#a8705c", "#cf9478", "#e6b494", "#f5ceb0"),
         ramp("#3a231b", "#513327", "#684434", "#7d5642")]
HAIR = dict(black=ramp("#15131a", "#24212a", "#35313c"), brown=ramp("#2e1d14", "#46301f", "#5f4330"),
            ginger=ramp("#6b2f12", "#94481b", "#bb6529"), grey=ramp("#5f6066", "#85868b", "#a9aaac"),
            blond=ramp("#80602c", "#aa8541", "#cfab61"))


def face(part, side):
    u, v, w, h, d = BOXES[part]
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
            "back": (u + 2 * d + w, v + d, w, h)}[side]


class Skin:
    def __init__(self, name, width=64):
        self.img, self.name = new(width, 64), name

    def put(self, part, side, x, y, color):
        u, v, w, h = face(part, side)
        assert 0 <= x < w and 0 <= y < h, (part, side, x, y)
        self.img.putpixel((u + x, v + y), color)

    def box(self, part, side, x0, y0, x1, y1, color):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(part, side, x, y, color)

    def ring(self, part, y0, y1, color):
        for side in SIDES:
            self.box(part, side, 0, y0, face(part, side)[2] - 1, y1, color)

    def cloth(self, part, colors, level, y0=0, y1=None, caps=True):
        """Shaded fabric around a limb, darker at the sides and lower edge."""
        h = BOXES[part][3]
        y1 = h - 1 if y1 is None else y1
        for side in SIDES:
            w = face(part, side)[2]
            grid = speckle(self.name + part + side, w, h, clusters=w * h // 9, spread=(1, 3))
            for y in range(y0, y1 + 1):
                for x in range(w):
                    tone = level + min(0, grid[y][x]) + (1 if grid[y][x] > 0 and y < h // 2 else 0)
                    if y == y1 or side == "back" and x in (0, w - 1):
                        tone = level - 1
                    self.put(part, side, x, y, colors[max(0, min(len(colors) - 1, tone))])
        if caps:
            for side, tone in (("top", level + 1), ("bottom", level - 1)):
                _, _, w, h2 = face(part, side)
                self.box(part, side, 0, 0, w - 1, h2 - 1, colors[max(0, min(len(colors) - 1, tone))])

    def solid(self, part, color, top, bottom):
        """One flat color with a lighter top and a darker underside."""
        self.ring(part, 0, BOXES[part][3] - 1, color)
        for side, c in (("top", top), ("bottom", bottom)):
            _, _, w, h = face(part, side)
            self.box(part, side, 0, 0, w - 1, h - 1, c)

    def save(self, path):
        save(self.img, path)


def draw_head(s, skin, hair, style, beard=None, eye="#3b4a63"):
    s.cloth("head", skin, 2)
    s.box("head", "bottom", 0, 0, 7, 7, skin[0])
    s.box("head", "front", 0, 0, 7, 7, skin[2])
    s.box("head", "front", 1, 1, 6, 2, skin[3])
    for x in (0, 7):
        s.box("head", "front", x, 4, x, 7, skin[1])
    s.box("head", "front", 1, 3, 2, 3, hair[0])
    s.box("head", "front", 5, 3, 6, 3, hair[0])
    white = rgba("#f0eee8")
    s.put("head", "front", 1, 4, white)
    s.put("head", "front", 2, 4, rgba(eye))
    s.put("head", "front", 5, 4, rgba(eye))
    s.put("head", "front", 6, 4, white)
    s.box("head", "front", 3, 5, 4, 5, skin[1])
    s.box("head", "front", 3, 6, 4, 6, skin[0])
    for side in ("right", "left"):
        s.box("head", side, 3, 4, 4, 5, skin[1])
        s.put("head", side, 3, 4, skin[0])

    if style != "bald":
        length = {"short": 3, "long": 7, "buzz": 2, "mohawk": 0}[style]
        s.box("head", "top", 0, 0, 7, 7, hair[1])
        for x, y in ((1, 2), (2, 2), (5, 4), (6, 4), (3, 6), (4, 1)):
            s.put("head", "top", x, y, hair[2])
        if style == "mohawk":
            s.box("head", "top", 0, 0, 7, 7, skin[2])
            for part in ("head", "hat"):
                s.box(part, "top", 3, 0, 4, 7, hair[2])
                s.box(part, "back", 3, 0, 4, 5, hair[1])
                s.box(part, "front", 3, 0, 4, 1, hair[2])
        else:
            for side in SIDES:
                w = 7
                bottom = 0 if side == "front" else length
                s.box("head", side, 0, 0, w, bottom, hair[1])
                for x in range(0, 8, 3):
                    s.put("head", side, x, bottom, hair[0])
                    s.put("head", side, (x + 1) % 8, max(0, bottom - 1), hair[2])
            s.box("head", "front", 0, 0, 0, 2, hair[1])
            s.box("head", "front", 7, 0, 7, 2, hair[1])
            if style == "short":
                s.box("head", "front", 1, 1, 3, 1, hair[1])
                s.box("head", "back", 0, 4, 7, 5, hair[0])
        if style == "long":
            for side in ("right", "left", "back"):
                s.box("hat", side, 0, 1, 7, 7, hair[1])
                for x in range(1, 8, 3):
                    s.box("hat", side, x, 2, x, 6, hair[2])
                    s.put("hat", side, x - 1, 7, hair[0])
            s.box("hat", "top", 0, 0, 7, 7, hair[1])
            s.box("hat", "top", 2, 1, 5, 2, hair[2])
            s.box("hat", "front", 0, 0, 7, 0, hair[1])
            s.box("hat", "front", 0, 1, 1, 1, hair[1])
            s.box("hat", "front", 6, 1, 7, 1, hair[1])
            # The sides open around the face.
            s.box("hat", "right", 6, 4, 7, 7, CLEAR)
            s.box("hat", "left", 0, 4, 1, 7, CLEAR)
    if beard == "full":
        s.box("head", "front", 0, 6, 7, 7, hair[1])
        s.box("head", "front", 2, 5, 5, 5, hair[1])
        s.box("head", "front", 3, 6, 4, 6, skin[0])
        s.box("head", "front", 2, 7, 5, 7, hair[2])
        s.box("head", "right", 5, 6, 7, 7, hair[1])
        s.box("head", "left", 0, 6, 2, 7, hair[1])
    elif beard == "moustache":
        s.box("head", "front", 2, 5, 5, 5, hair[1])
        s.put("head", "front", 2, 6, hair[0])
        s.put("head", "front", 5, 6, hair[0])
    elif beard == "stubble":
        s.box("head", "front", 1, 7, 6, 7, skin[1])
        s.put("head", "front", 1, 6, skin[1])
        s.put("head", "front", 6, 6, skin[1])


DIGITS = {"0": "111101101111", "1": "010110010111", "2": "110001010111", "3": "111011001111",
          "4": "101101111001", "5": "111110001110", "7": "111001010010"}


def draw_prisoner(index, skin, hair, style, number, beard=None, stripes=False, sleeves="long",
                  tattoo=False, beanie=False):
    s = Skin(f"prisoner{index}")
    draw_head(s, skin, hair, style, beard)
    suit = LINEN if stripes else ORANGE
    s.cloth("body", suit, 3)
    for part in ("arm_r", "arm_l"):
        s.cloth(part, skin, 2)
        s.cloth(part, suit, 3, 0, 9 if sleeves == "long" else 4, caps=False)
        s.box(part, "top", 0, 0, 3, 3, suit[4])
        s.ring(part, 9 if sleeves == "long" else 4, 9 if sleeves == "long" else 4, suit[1])
        s.box(part, "bottom", 0, 0, 3, 3, skin[1])
    for part in ("leg_r", "leg_l"):
        s.cloth(part, suit, 3)
        s.ring(part, 9, 9, suit[1])
        s.ring(part, 10, 11, GUNMETAL[2])
        s.ring(part, 11, 11, LINEN[4])
        s.box(part, "front", 1, 10, 2, 10, LINEN[4])
        s.box(part, "bottom", 0, 0, 3, 3, GUNMETAL[1])
    if stripes:
        for part in ("body", "arm_r", "arm_l", "leg_r", "leg_l"):
            for y in (1, 2, 5, 6) if part.startswith("leg") else (1, 2, 5, 6, 9, 10):
                if part.startswith("arm") and y > 8:
                    continue
                s.ring(part, y, y, GUNMETAL[1 if y % 2 else 2])
    else:
        s.box("body", "front", 3, 3, 3, 9, ORANGE[1])
        s.box("body", "front", 4, 3, 4, 9, ORANGE[4])
    # Undershirt in the open collar.
    s.box("body", "front", 2, 0, 5, 0, LINEN[4])
    s.box("body", "front", 3, 1, 4, 1, LINEN[4])
    s.box("body", "front", 3, 2, 4, 2, LINEN[2])
    s.put("body", "front", 2, 1, suit[1])
    s.put("body", "front", 5, 1, suit[1])
    s.box("body", "front", 3, 0, 4, 0, skin[1])
    # Waist seam.
    s.ring("body", 10, 10, suit[1] if not stripes else LINEN[1])
    # Chest tag, and a two digit number on the back.
    s.box("body", "front", 5, 4, 7, 5, LINEN[5])
    s.box("body", "front", 5, 5, 6, 5, GUNMETAL[1])
    s.box("body", "back", 0, 2, 7, 7, LINEN[4])
    s.box("body", "back", 0, 7, 7, 7, LINEN[2])
    for i, digit in enumerate(number):
        for n, bit in enumerate(DIGITS[digit]):
            if bit == "1":
                s.put("body", "back", i * 4 + n % 3, 3 + n // 3, GUNMETAL[0])
    if sleeves == "short" and tattoo:
        ink = rgba("#39505e")
        for x, y in ((1, 6), (2, 6), (0, 7), (3, 7), (1, 8), (2, 8), (1, 7)):
            s.put("arm_l", "left", x, y, ink)
            s.put("arm_r", "right", x, y, ink)
        s.ring("arm_l", 10, 10, ink)
    if beanie:
        for side in SIDES:
            s.box("hat", side, 0, 0, 7, 1, GUNMETAL[3])
            for x in range(8):
                s.put("hat", side, x, 2, GUNMETAL[4 if x % 2 else 2])
            for x in range(1, 8, 3):
                s.box("hat", side, x, 0, x, 1, GUNMETAL[2])
        s.box("hat", "top", 0, 0, 7, 7, GUNMETAL[3])
        s.box("hat", "top", 2, 2, 5, 5, GUNMETAL[4])
    s.save(f"entity/prisoner/prisoner_{index}")
    shut_eyes(s, skin)
    s.save(f"entity/prisoner/prisoner_{index}_asleep")


def draw_guard(index, skin, hair, beard=None, shades=False):
    s = Skin(f"guard{index}", 128)
    draw_head(s, skin, hair, "short", beard)
    if shades:
        s.box("head", "front", 0, 4, 7, 4, GUNMETAL[0])
        s.box("head", "front", 1, 5, 2, 5, GUNMETAL[0])
        s.box("head", "front", 5, 5, 6, 5, GUNMETAL[0])
        s.put("head", "front", 1, 4, GUNMETAL[4])
        s.put("head", "front", 5, 4, GUNMETAL[4])
        s.box("head", "right", 5, 4, 7, 4, GUNMETAL[0])
        s.box("head", "left", 0, 4, 2, 4, GUNMETAL[0])
    shirt = PAINT
    s.cloth("body", shirt, 3)
    for part in ("arm_r", "arm_l"):
        s.cloth(part, skin, 2)
        s.cloth(part, shirt, 3, 0, 8, caps=False)
        s.box(part, "top", 0, 0, 3, 3, NAVY[3])
        s.box(part, "top", 1, 0, 2, 3, YELLOW[3])
        s.ring(part, 8, 8, shirt[1])
        s.ring(part, 10, 11, GUNMETAL[1])
        s.ring(part, 10, 10, GUNMETAL[2])
        s.box(part, "bottom", 0, 0, 3, 3, GUNMETAL[0])
    outer = {"arm_r": "right", "arm_l": "left"}
    for part, side in outer.items():
        s.box(part, side, 1, 2, 2, 4, NAVY[2])
        s.put(part, side, 1, 3, YELLOW[4])
        s.put(part, side, 2, 3, YELLOW[2])
    for part in ("leg_r", "leg_l"):
        s.cloth(part, NAVY, 3)
        s.ring(part, 8, 11, GUNMETAL[1])
        s.ring(part, 8, 8, GUNMETAL[2])
        s.ring(part, 11, 11, GUNMETAL[0])
        s.put(part, "front", 1, 9, GUNMETAL[4])
        s.put(part, "front", 2, 10, GUNMETAL[3])
        s.box(part, "bottom", 0, 0, 3, 3, GUNMETAL[0])
    for part, side in (("leg_r", "right"), ("leg_l", "left")):
        s.box(part, side, 2 if side == "right" else 1, 0, 2 if side == "right" else 1, 7, NAVY[5])
    # Collar and tie, visible above the vest.
    s.box("body", "front", 2, 0, 5, 0, shirt[5])
    s.box("body", "front", 3, 0, 4, 5, NAVY[1])
    # Belt.
    s.ring("body", 10, 11, GUNMETAL[1])
    s.ring("body", 10, 10, GUNMETAL[2])
    s.box("body", "front", 3, 10, 4, 11, YELLOW[3])
    s.put("body", "front", 3, 10, YELLOW[5])
    # Stab vest on the jacket layer, open at the collar.
    s.cloth("jacket", NAVY, 2, 1, 8, caps=False)
    s.box("jacket", "front", 2, 1, 5, 2, CLEAR)
    s.box("jacket", "front", 3, 3, 4, 3, CLEAR)
    for side in ("front", "back"):
        s.box("jacket", side, 0, 0, 1, 0, NAVY[3])
        s.box("jacket", side, 6, 0, 7, 0, NAVY[3])
        s.box("jacket", side, 0, 8, 7, 8, NAVY[1])
    for x in (0, 1, 6, 7):
        s.box("jacket", "top", x, 0, x, 3, NAVY[3])
    s.box("jacket", "front", 5, 4, 6, 5, YELLOW[3])
    s.put("jacket", "front", 5, 4, YELLOW[5])
    s.put("jacket", "front", 6, 5, YELLOW[1])
    s.box("jacket", "front", 1, 3, 1, 5, GUNMETAL[4])
    s.put("jacket", "front", 1, 3, RED[4])
    for x in (0, 5):
        s.box("jacket", "front", x, 6, x + 2, 7, NAVY[3])
        s.box("jacket", "front", x, 6, x + 2, 6, NAVY[4])
    s.box("jacket", "back", 0, 3, 7, 5, NAVY[1])
    for x in range(1, 7):
        s.put("jacket", "back", x, 4, LINEN[5 if x % 2 else 3])
    # Peaked cap on the hat layer, plus the separate visor cube at (24, 0).
    for side in SIDES:
        s.box("hat", side, 0, 0, 7, 0, NAVY[4])
        s.box("hat", side, 0, 1, 7, 1, NAVY[3])
        s.box("hat", side, 0, 2, 7, 2, GUNMETAL[0])
    s.box("hat", "top", 0, 0, 7, 7, NAVY[3])
    s.box("hat", "top", 1, 1, 6, 6, NAVY[4])
    s.box("hat", "front", 3, 0, 4, 1, YELLOW[3])
    s.put("hat", "front", 3, 0, YELLOW[5])
    s.put("hat", "front", 4, 1, YELLOW[2])
    rect(s.img, 24, 0, 39, 2, GUNMETAL[0])
    rect(s.img, 26, 0, 31, 1, GUNMETAL[1])
    rect(s.img, 27, 0, 30, 0, GUNMETAL[3])
    draw_guard_gear(s)
    s.save(f"entity/guard/guard_{index}")
    if not shades:
        shut_eyes(s, skin)
    s.save(f"entity/guard/guard_{index}_asleep")


def shut_eyes(s, skin):
    for x in (1, 5):
        s.box("head", "front", x, 4, x + 1, 4, skin[0])


def draw_guard_gear(s):
    """The belt kit every guard wears, and the riot gear for lockdowns."""
    s.solid("belt", GUNMETAL[1], GUNMETAL[2], GUNMETAL[0])
    s.ring("belt", 0, 0, GUNMETAL[2])
    s.box("belt", "front", 3, 0, 4, 1, YELLOW[3])
    s.put("belt", "front", 3, 0, YELLOW[5])
    s.solid("radio", GUNMETAL[3], GUNMETAL[4], GUNMETAL[1])
    s.box("radio", "front", 0, 1, 1, 2, GUNMETAL[1])
    s.put("radio", "front", 0, 0, RED[4])
    s.solid("antenna", GUNMETAL[1], GUNMETAL[3], GUNMETAL[0])
    s.solid("holster", GUNMETAL[2], GUNMETAL[4], GUNMETAL[0])
    s.ring("holster", 0, 0, GUNMETAL[4])
    s.ring("holster", 3, 3, GUNMETAL[1])
    s.solid("keys", STEEL[3], STEEL[4], STEEL[1])
    for side in ("right", "left"):
        s.box("keys", side, 0, 0, 1, 0, STEEL[4])
        s.put("keys", side, 0, 1, YELLOW[3])
        s.put("keys", side, 1, 2, CLEAR)
    for part in ("right_epaulette", "left_epaulette"):
        s.solid(part, NAVY[2], NAVY[3], NAVY[1])
        s.box(part, "top", 1, 1, 2, 2, YELLOW[3])
        s.put(part, "top", 1, 1, YELLOW[5])

    s.cloth("riot_vest", GUNMETAL, 2)
    for side in ("front", "back"):
        s.box("riot_vest", side, 0, 0, 7, 0, GUNMETAL[4])
        s.box("riot_vest", side, 0, 4, 7, 4, GUNMETAL[0])
        s.box("riot_vest", side, 1, 2, 6, 2, LINEN[5])
        for x in (2, 4):
            s.put("riot_vest", side, x, 2, GUNMETAL[2])
        s.box("riot_vest", side, 0, 7, 7, 7, YELLOW[3])
    for side in ("right", "left"):
        s.box("riot_vest", side, 0, 3, 3, 3, GUNMETAL[0])
        s.box("riot_vest", side, 0, 7, 3, 7, YELLOW[3])

    s.cloth("riot_helmet", GUNMETAL, 2)
    s.box("riot_helmet", "bottom", 0, 0, 7, 7, CLEAR)
    s.box("riot_helmet", "top", 1, 1, 6, 6, GUNMETAL[3])
    s.box("riot_helmet", "top", 2, 2, 4, 3, GUNMETAL[4])
    s.box("riot_helmet", "front", 0, 3, 7, 7, CLEAR)
    s.box("riot_helmet", "front", 0, 2, 7, 2, GUNMETAL[0])
    s.box("riot_helmet", "front", 0, 3, 0, 7, GUNMETAL[1])
    s.box("riot_helmet", "front", 7, 3, 7, 7, GUNMETAL[1])
    for side in ("right", "back", "left"):
        s.box("riot_helmet", side, 0, 3, 7, 3, YELLOW[3])
    s.box("riot_helmet", "right", 5, 4, 6, 5, STEEL[3])
    s.box("riot_helmet", "left", 1, 4, 2, 5, STEEL[3])

    # The visor is a frame with glare; the gaps stay clear.
    for side in ("top", "bottom", "right", "left"):
        _, _, w, h = face("riot_visor", side)
        s.box("riot_visor", side, 0, 0, w - 1, h - 1, GUNMETAL[1])
    for side in ("front", "back"):
        s.box("riot_visor", side, 0, 0, 7, 0, GUNMETAL[2])
        s.box("riot_visor", side, 0, 4, 7, 4, GUNMETAL[2])
        s.box("riot_visor", side, 0, 1, 0, 3, GUNMETAL[2])
        s.box("riot_visor", side, 7, 1, 7, 3, GUNMETAL[2])
    for x, y in ((5, 1), (4, 2), (3, 3)):
        s.put("riot_visor", "front", x, y, WATER[5])


def main():
    draw_prisoner(0, SKINS[0], HAIR["brown"], "short", "10", beard="stubble")
    draw_prisoner(1, SKINS[1], HAIR["black"], "buzz", "27", sleeves="short", tattoo=True)
    draw_prisoner(2, SKINS[3], HAIR["ginger"], "bald", "35", beard="full", sleeves="short")
    draw_prisoner(3, SKINS[2], HAIR["black"], "long", "42")
    draw_prisoner(4, SKINS[4], HAIR["grey"], "short", "71", beard="moustache", stripes=True)
    draw_prisoner(5, SKINS[0], HAIR["blond"], "buzz", "53", beard="stubble", beanie=True)
    draw_guard(0, SKINS[0], HAIR["brown"], beard="moustache")
    draw_guard(1, SKINS[4], HAIR["black"], shades=True)
    draw_guard(2, SKINS[2], HAIR["black"])


if __name__ == "__main__":
    main()
