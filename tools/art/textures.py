"""Draws the block, item and icon textures."""
import json
import math

from PIL import Image

from common import *


def cinder(name, clusters=22):
    """Running-bond cinder blocks: two courses, each 16 wide and 8 tall."""
    img, grid = new(), speckle(name, clusters=clusters)
    for y in range(16):
        course, row = y // 8, y % 8
        for x in range(16):
            col = (x + (8 if course else 0)) % 16
            if row == 7 or col == 15:
                c = WALL[1]
            elif row == 0 or col == 0:
                c = WALL[5 if grid[y][x] >= 0 else 4]
            elif row == 6 or col == 14:
                c = WALL[2]
            else:
                c = WALL[3 + max(-1, grid[y][x])] if grid[y][x] else WALL[3]
            img.putpixel((x, y), c)
    return img


def walls():
    save(cinder("wall0"), "block/prison_wall")
    chipped = cinder("wall1", 30)
    for x, y in ((4, 5), (5, 5), (5, 6), (12, 11), (11, 11), (12, 12)):
        chipped.putpixel((x, y), WALL[1])
    chipped.putpixel((6, 6), WALL[5])
    save(chipped, "block/prison_wall_chipped")
    stained = cinder("wall2", 26)
    for x, top, length in ((3, 1, 5), (4, 1, 3), (10, 9, 5), (11, 9, 4), (12, 9, 2)):
        for y in range(top, top + length):
            r, g, b, a = stained.getpixel((x, y))
            stained.putpixel((x, y), (r - 14, g - 18, b - 26, a))
    save(stained, "block/prison_wall_stained")

    cracked = cinder("wall0")
    main = [(9, 0), (9, 1), (8, 2), (8, 3), (7, 4), (7, 5), (6, 6), (7, 7), (8, 8), (8, 9),
            (9, 10), (9, 11), (8, 12), (8, 13), (9, 14), (9, 15)]
    twigs = [(6, 3), (5, 3), (4, 2), (3, 2), (5, 7), (4, 7), (3, 8), (2, 9), (2, 10),
             (9, 7), (10, 6), (11, 6), (12, 5), (13, 5), (10, 11), (11, 12), (12, 12), (13, 13)]
    for x, y in main + twigs:
        cracked.putpixel((x, y), WALL[0])
        if (x + 1, y) not in main + twigs and x < 15:
            cracked.putpixel((x + 1, y), WALL[5])
    for x, y in ((7, 6), (8, 7), (7, 8), (8, 10), (6, 7)):
        cracked.putpixel((x, y), CONCRETE[0])
    save(cracked, "block/cracked_prison_wall")


def floors():
    img, grid = new(), speckle("floor", clusters=24)
    for y in range(16):
        for x in range(16):
            tx, ty = x % 8, y % 8
            level = 3 if (x // 8 + y // 8) % 2 else 2
            if tx == 7 or ty == 7:
                c = FLOOR[0]
            elif tx == 0 or ty == 0:
                c = FLOOR[level + 1]
            else:
                c = FLOOR[level + (grid[y][x] if grid[y][x] < 0 else 0)]
            img.putpixel((x, y), c)
    for x, y in ((3, 10), (4, 11), (5, 11), (11, 3), (12, 3)):
        img.putpixel((x, y), FLOOR[4])
    save(img, "block/prison_floor")

    img = fill(CONCRETE, 3, "reinforced", clusters=30)
    bevel(img, 0, 0, 15, 15, CONCRETE[4], CONCRETE[1])
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        rect(img, x, y, x + 1, y + 1, STEEL[2])
        img.putpixel((x, y), STEEL[4])
        img.putpixel((x + 1, y + 1), STEEL[0])
    rect(img, 1, 7, 14, 7, CONCRETE[1])
    rect(img, 1, 8, 14, 8, CONCRETE[4])
    save(img, "block/reinforced_concrete")


def materials():
    """Plain material tiles that the detailed models map onto."""
    def brushed(colors, level, name):
        return fill(colors, level, name, clusters=9, spread=(4, 9))

    save(brushed(STEEL, 3, "steel"), "block/steel")
    save(brushed(GUNMETAL, 3, "gunmetal"), "block/gunmetal")

    bars = new()
    for y in range(16):
        for x in range(16):
            bars.putpixel((x, y), (STEEL[4], STEEL[2])[x % 2])
    r = rng("bars")
    for _ in range(9):
        x, y = r.randrange(8) * 2, r.randrange(15)
        bars.putpixel((x, y), STEEL[5])
        bars.putpixel((x + 1, y + 1), STEEL[1])
    save(bars, "block/bars")

    door = fill(PAINT, 3, "painted", clusters=16)
    save(door, "block/painted_steel")
    panel = fill(PAINT, 3, "panel", clusters=14)
    bevel(panel, 0, 0, 15, 15, PAINT[4], PAINT[1])
    bevel(panel, 2, 2, 13, 13, PAINT[2], PAINT[4])
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        panel.putpixel((x, y), PAINT[5])
    save(panel, "block/security_door_panel")

    hazard = new()
    for y in range(16):
        for x in range(16):
            stripe = (x + y) % 8 < 4
            c = YELLOW[4 if y % 4 == 0 else 3] if stripe else GUNMETAL[1 if y % 4 else 2]
            hazard.putpixel((x, y), c)
    save(hazard, "block/hazard")

    glass = new(color=WATER[1])
    for y in range(16):
        for x in range(16):
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                glass.putpixel((x, y), GUNMETAL[2])
            elif (x + y) % 16 in (5, 6):
                glass.putpixel((x, y), WATER[3])
    save(glass, "block/wired_glass")

    lock = fill(GUNMETAL, 3, "lock", clusters=8)
    bevel(lock, 0, 0, 15, 15, GUNMETAL[5], GUNMETAL[1])
    rect(lock, 5, 4, 10, 8, GUNMETAL[1])
    rect(lock, 7, 5, 8, 11, GUNMETAL[0])
    save(lock, "block/lock_plate")


def props():
    vent = fill(STEEL, 3, "vent", clusters=12)
    bevel(vent, 0, 0, 15, 15, STEEL[5], STEEL[1])
    bevel(vent, 1, 1, 14, 14, STEEL[4], STEEL[2])
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        vent.putpixel((x, y), STEEL[0])
    save(vent, "block/vent_frame")

    washer = fill(LINEN, 3, "washer", clusters=10)
    bevel(washer, 0, 0, 15, 15, LINEN[5], LINEN[0])
    save(washer.copy(), "block/washer_side")
    # Control strip: detergent drawer, dial and lamp.
    rect(washer, 1, 1, 14, 3, LINEN[1])
    rect(washer, 2, 2, 6, 2, LINEN[4])
    rect(washer, 9, 1, 10, 2, GUNMETAL[2])
    washer.putpixel((13, 2), RED[4])
    # Round door: a steel ring around dark glass, with laundry in the water.
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 9.5)
            if r < 5.2:
                tone = STEEL[4 if x + y < 17 else 2]
                if r < 3.8:
                    tone = GUNMETAL[1] if y < 9 else WATER[2]
                washer.putpixel((x, y), tone)
    for x, y in ((6, 10), (7, 10), (7, 11), (8, 11), (9, 11), (9, 12)):
        washer.putpixel((x, y), ORANGE[3])
    for x, y in ((5, 8), (6, 7), (7, 7)):
        washer.putpixel((x, y), WATER[4])
    save(washer, "block/washer_front")

    mesh = new()
    for y in range(16):
        for x in range(16):
            a, b = (x + y) % 8, (x - y) % 8
            if a == 0:
                mesh.putpixel((x, y), STEEL[4 if y % 8 < 4 else 5])
            elif b == 0:
                mesh.putpixel((x, y), STEEL[3 if y % 8 < 4 else 2])
    save(mesh, "block/chain_link_mesh")

    razor = new()
    # Overlapping loops: every far half first, then the near halves on top.
    for near in (False, True):
        for cx in (-8, 0, 8, 16, 24):
            for step in range(720):
                t = math.radians(step / 2)
                if (math.cos(t) < 0) != near:
                    continue
                x, y = round(cx + 5.6 * math.cos(t)), round(7.5 + 6.6 * math.sin(t))
                if 0 <= x < 16 and 0 <= y < 16:
                    razor.putpixel((x, y), STEEL[4 if near else 2])
    for x, y in ((2, 3), (13, 3), (7, 1), (7, 14), (2, 12), (13, 12), (5, 8), (10, 7)):
        razor.putpixel((x, y), STEEL[5])
        razor.putpixel((x, y + 1 if y < 15 else y - 1), STEEL[1])
    save(razor, "block/razor_wire")

    mattress = fill(LINEN, 3, "mattress", clusters=12)
    for x in range(2, 16, 4):
        rect(mattress, x, 0, x, 15, PAINT[4])
    save(mattress, "block/mattress")
    blanket = new()
    grid = speckle("blanket", clusters=20)
    for y in range(16):
        for x in range(16):
            level = 2 + (1 if (x + y) % 2 and grid[y][x] >= 0 else 0) + min(0, grid[y][x])
            blanket.putpixel((x, y), GUNMETAL[level + 1])
    for y in (4, 5, 12):
        rect(blanket, 0, y, 15, y, ORANGE[3 if y != 5 else 2])
    save(blanket, "block/blanket")
    pillow = fill(LINEN, 4, "pillow", clusters=9)
    bevel(pillow, 0, 0, 15, 15, LINEN[5], LINEN[2])
    save(pillow, "block/pillow")

    water = fill(WATER, 3, "water", clusters=14)
    save(water, "block/basin_water")
    dark = fill(GUNMETAL, 1, "dark", clusters=8)
    save(dark, "block/dark_metal")

    top = fill(STEEL, 4, "table", clusters=0)
    for i in range(3, 8):
        top.putpixel((i, 11 - i), STEEL[5])
        top.putpixel((i + 6, 17 - i), STEEL[5])
    for x, y in ((11, 3), (12, 3), (2, 13), (3, 13), (8, 8)):
        top.putpixel((x, y), STEEL[3])
    save(top, "block/table_top")

    for half in ("lower", "upper"):
        locker = fill(PAINT, 3, "locker" + half, clusters=14)
        rect(locker, 0, 0, 0, 15, PAINT[4])
        rect(locker, 15, 0, 15, 15, PAINT[1])
        if half == "upper":
            rect(locker, 0, 0, 15, 0, PAINT[5])
            for y in (3, 5, 7):
                rect(locker, 4, y, 11, y, PAINT[0])
                rect(locker, 4, y + 1, 11, y + 1, PAINT[4])
            rect(locker, 5, 11, 10, 13, LINEN[4])
            rect(locker, 6, 12, 9, 12, GUNMETAL[2])
        else:
            rect(locker, 0, 15, 15, 15, PAINT[1])
            for y in (9, 11):
                rect(locker, 4, y, 11, y, PAINT[0])
                rect(locker, 4, y + 1, 11, y + 1, PAINT[4])
            for x, y in ((3, 3), (4, 3), (4, 4), (12, 13)):
                locker.putpixel((x, y), RUST[3])
        save(locker, "block/locker_door_" + half)

    for lit in (False, True):
        lens, colors = new(), YELLOW if lit else WATER
        for y in range(16):
            for x in range(16):
                d = max(abs(x - 7.5), abs(y - 7.5)) + 0.4 * min(abs(x - 7.5), abs(y - 7.5))
                if lit:
                    c = rgba("#fffdf0") if d < 4 else colors[5] if d < 7.4 else colors[4]
                else:
                    c = colors[3] if d < 4 else colors[2] if d < 7.4 else colors[1]
                lens.putpixel((x, y), c)
        rect(lens, 3, 3, 5, 3, rgba("#ffffff") if lit else colors[5])
        rect(lens, 3, 3, 3, 5, rgba("#ffffff") if lit else colors[5])
        save(lens, "block/searchlight_lens" + ("_on" if lit else ""))

    def dome(offset):
        img = new()
        for y in range(16):
            for x in range(16):
                level = offset
                if (x + y) % 8 < 2:
                    level += 1
                if y > 12 or x > 13:
                    level -= 1
                img.putpixel((x, y), RED[max(0, min(5, level))])
        rect(img, 3, 3, 4, 4, RED[min(5, offset + 2)])
        return img

    save(dome(2), "block/alarm_light")
    levels = (2, 3, 4, 5, 4, 3)
    strip = new(16, 16 * len(levels))
    for i, level in enumerate(levels):
        strip.paste(dome(level), (0, 16 * i))
    save(strip, "block/alarm_light_on")
    (ASSETS / "textures/block/alarm_light_on.png.mcmeta").write_text(
        json.dumps({"animation": {"frametime": 3, "interpolate": True}}, indent=2) + "\n")


def stroke(img, points, colors):
    """Two pixel wide line, light on its upper-left pixel."""
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)
            img.putpixel((x, y + 1), colors[0])
            img.putpixel((x, y), colors[1])


def items():
    metal = dict(K=STEEL[0], D=STEEL[2], M=STEEL[3], L=STEEL[4], W=STEEL[5])
    save(art(["", "..........KKKK", ".........KMLLWK", "........KMDDMLWK", "........KDDMMMLK",
              "........KDMMMMLK", "........KMMMMLK", "........KLLLLK", ".......KLMKKK",
              "......KLMK", ".....KLMK", "....KLMK", "...KLMK", "..KLMK", "..KMK", "...K"],
             metal), "item/spoon")
    save(art(["", "....KKKKKK", "...KWLLLLMKKBB", "....KKKKMMLOOdB", "........KKOoOd",
              ".........BOoOLK", "........BbBdMLK", ".......BbB.KMLK", "......BbB...KLK",
              ".....BbB....KLK", "....BbB.....KLK", "...BbB......KWK", "..BbB........K",
              ".BbB", ".BB"],
             dict(metal, B=WOOD[0], b=WOOD[3], O=ORANGE[3], o=ORANGE[5], d=ORANGE[1])),
         "item/makeshift_pickaxe")
    grip = dict(metal, r=ORANGE[0], R=ORANGE[2], O=ORANGE[3], Y=ORANGE[5])
    save(art(["", ".............KK", "............KLWK", "...........KMLK", "..........KMLK",
              ".........KMLK", "........KMLK", ".......KMLK", "....rrKMLK", "...rROrLK",
              "..rROYOr", ".rROYORr", "rROYORr", "rOYORr", "rROrr", ".rr"], grip),
         "item/screwdriver")
    save(art(["", "............KKK", "...........KMLWK", "..........KMDLMK", ".........KMDMDLK",
              "........KMDMDLK", ".......KMDMDLK", "......KMDMDLK", ".....KMDMDLK", ".....KDMDLK",
              "....bKKMLK", "...bBCbKK", "..bBCBb", ".bBCBb", ".bCBb", "..bb"],
             dict(metal, b=WOOD[0], B=WOOD[3], C=WOOD[5])), "item/file")
    save(art(["", ".............kk", "............kglk", "...........kghgk", "..........kghgk",
              ".........kghgk", "........kghgk", "....kk.kghgk", "...kglkghgk", "...kgggwgk",
              "....kggwk", "....kghgk", "...kghgk", "..kghgk", "..kggk", "...kk"],
             dict(k=NAVY[0], g=GUNMETAL[2], h=GUNMETAL[4], l=GUNMETAL[5], w=YELLOW[3])),
         "item/guard_baton")

    cutters = new()
    stroke(cutters, [(8, 8), (5, 8), (1, 10)], (RED[2], RED[4]))
    stroke(cutters, [(8, 8), (7, 10), (5, 14)], (RED[2], RED[4]))
    for x, y, c in ((8, 7, 4), (9, 7, 4), (8, 8, 3), (9, 8, 5), (10, 6, 4), (9, 6, 4), (10, 7, 3),
                    (10, 5, 4), (10, 4, 4), (10, 3, 4), (11, 2, 5), (12, 1, 5), (11, 3, 3),
                    (11, 7, 3), (12, 6, 3), (12, 5, 3), (13, 4, 3), (14, 3, 4), (11, 6, 3), (13, 5, 2),
                    (12, 2, 4), (9, 9, 2), (10, 8, 2)):
        cutters.putpixel((x, y), STEEL[c])
    save(outline(cutters, STEEL[0]), "item/wire_cutters")

    card = new()
    rect(card, 1, 4, 14, 12, LINEN[4])
    rect(card, 1, 4, 14, 6, NAVY[4])
    rect(card, 1, 4, 14, 4, NAVY[5])
    rect(card, 6, 5, 9, 5, GUNMETAL[0])
    rect(card, 2, 8, 5, 11, PAINT[4])
    rect(card, 3, 8, 4, 9, rgba("#d9a27c"))
    rect(card, 2, 10, 5, 11, NAVY[2])
    rect(card, 7, 8, 12, 8, GUNMETAL[3])
    rect(card, 7, 10, 10, 10, LINEN[1])
    rect(card, 12, 10, 13, 11, YELLOW[3])
    card.putpixel((12, 10), YELLOW[5])
    rect(card, 1, 12, 14, 12, LINEN[2])
    rect(card, 6, 2, 9, 3, STEEL[3])
    rect(card, 6, 2, 9, 2, STEEL[5])
    save(outline(card, NAVY[0]), "item/guard_keycard")

    tray = new()
    rect(tray, 1, 4, 14, 12, STEEL[3])
    rect(tray, 1, 4, 14, 4, STEEL[5])
    rect(tray, 1, 12, 14, 13, STEEL[2])
    for x0, y0, x1, y1 in ((2, 5, 7, 8), (9, 5, 13, 8), (2, 10, 13, 11)):
        rect(tray, x0, y0, x1, y1, STEEL[1])
    rect(tray, 3, 5, 7, 7, WOOD[4])
    rect(tray, 3, 5, 6, 5, WOOD[5])
    rect(tray, 4, 7, 7, 7, WOOD[2])
    green = ramp("#3f5a26", "#5d8033", "#8aac4c")
    for i, (x, y) in enumerate((x, y) for y in range(5, 8) for x in range(9, 14)):
        tray.putpixel((x, y), green[(x * 2 + y) % 3])
    rect(tray, 3, 9, 9, 11, rgba("#c2a56a"))
    rect(tray, 4, 9, 8, 9, rgba("#e2ca92"))
    rect(tray, 4, 11, 9, 11, rgba("#997a45"))
    rect(tray, 11, 10, 12, 11, RED[3])
    tray.putpixel((11, 10), RED[4])
    save(outline(tray, STEEL[0]), "item/prison_meal")

    save(art(["", "", "....KK....KK", "...KccK..KccK", "....KbcKKcbK", ".....KOOOOK", ".....KoOOok",
              "....KbccbbaK", "...KbccbbbaaK", "..KbccbbbbbaaK", "..KbcbbsbbsbaK", "..KbbbbbssbbaK",
              "..KabbbsbbsaaK", "..KaabbbbbaaaK", "...KKaaaaaaKK", ".....KKKKKK"],
             dict(K=WOOD[0], k=WOOD[0], a=WOOD[2], b=WOOD[3], c=WOOD[5], O=ORANGE[3], o=ORANGE[1],
                  s=WOOD[1])), "item/contraband_pouch")

    bars = new()
    for x in (1, 5, 9, 13):
        rect(bars, x, 0, x, 15, STEEL[4])
        rect(bars, x + 1, 0, x + 1, 15, STEEL[1])
    for y in (2, 12):
        rect(bars, 0, y, 15, y, STEEL[4])
        rect(bars, 0, y + 1, 15, y + 1, STEEL[1])
        for x in (1, 5, 9, 13):
            bars.putpixel((x, y), STEEL[5])
    save(bars, "item/cell_bars")

    fence = Image.open(ASSETS / "textures/block/chain_link_mesh.png").convert("RGBA")
    rect(fence, 0, 1, 15, 1, STEEL[4])
    rect(fence, 0, 2, 15, 2, STEEL[1])
    for x in (0, 14):
        rect(fence, x, 0, x, 15, STEEL[4])
        rect(fence, x + 1, 0, x + 1, 15, STEEL[1])
    save(fence, "item/chain_link_fence")

    door = new()
    rect(door, 4, 0, 11, 15, STEEL[3])
    rect(door, 4, 0, 11, 0, STEEL[5])
    rect(door, 4, 0, 4, 15, STEEL[4])
    rect(door, 11, 0, 11, 15, STEEL[1])
    for y0, y1 in ((2, 6), (10, 13)):
        for x in (5, 7, 9):
            rect(door, x, y0, x, y1, CLEAR)
    rect(door, 9, 7, 11, 9, GUNMETAL[2])
    door.putpixel((10, 8), YELLOW[4])
    save(door, "item/cell_door")
    door = new()
    rect(door, 4, 0, 11, 15, PAINT[3])
    bevel(door, 4, 0, 11, 15, PAINT[5], PAINT[1])
    rect(door, 6, 2, 9, 5, WATER[1])
    door.putpixel((6, 2), WATER[4])
    door.putpixel((7, 3), WATER[3])
    rect(door, 5, 8, 10, 8, STEEL[4])
    rect(door, 5, 9, 10, 9, STEEL[1])
    for x in range(5, 11):
        for y in (12, 13):
            door.putpixel((x, y), YELLOW[3] if (x + y) % 4 < 2 else GUNMETAL[1])
    save(door, "item/security_door")


def icon():
    """Mod icon: a prisoner gripping the bars, drawn at 32x32 and enlarged."""
    skin = Image.open(ASSETS / "textures/entity/prisoner/prisoner_0.png")
    img = new(32, 32, NAVY[1])
    wall = Image.open(ASSETS / "textures/block/prison_wall.png")
    for x in (0, 16):
        for y in (0, 16):
            img.paste(wall, (x, y))
    img = Image.blend(img, new(32, 32, NAVY[0]), 0.6)

    def part(box, scale=2):
        crop = skin.crop(box)
        return crop.resize((crop.width * scale, crop.height * scale), Image.NEAREST)

    img.paste(part((20, 20, 28, 27)), (8, 21))
    img.paste(part((44, 20, 48, 26)), (1, 22))
    img.paste(part((36, 52, 40, 58)), (23, 22))
    img.paste(part((8, 8, 16, 16)), (8, 5))
    for x in (4, 15, 26):
        rect(img, x, 0, x, 31, STEEL[5])
        rect(img, x + 1, 0, x + 1, 31, STEEL[2])
    for x in (3, 25):
        rect(img, x, 18, x + 3, 22, rgba("#d9a27c"))
        rect(img, x, 18, x + 3, 18, rgba("#eab993"))
        for y in (20, 22):
            rect(img, x, y, x + 3, y, rgba("#9c6450"))
    for y0, y1 in ((0, 2), (29, 31)):
        rect(img, 0, y0, 31, y1, GUNMETAL[3])
        rect(img, 0, y0, 31, y0, GUNMETAL[5])
        rect(img, 0, y1, 31, y1, GUNMETAL[1])
    img.resize((128, 128), Image.NEAREST).save(ASSETS / "icon.png")
