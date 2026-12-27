"""Renders the finished assets to PNG sheets, so they can be judged without starting the game.

Usage: python3 preview.py OUTPUT_DIRECTORY
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from common import ASSETS
from entities import BOXES, face
from geometry import CORNERS, load_model, quads, rotation, state_quads, texture

BACKGROUND = (112, 120, 130)


def render(faces, size, scale, yaw=35, pitch=28, center=(8, 8, 8), cull=True, spin=None):
    """Orthographic z-buffered render with the game's fixed face shading."""
    w, h = size
    view = spin if spin is not None else rotation("x", pitch) @ rotation("y", yaw)
    color = np.full((h, w, 3), BACKGROUND, np.uint8)
    depth = np.full((h, w), -1e9)
    for pts, uv, tex, normal, _, shade in faces:
        if cull and (view @ normal)[2] <= 1e-6:
            continue
        p = (pts - np.array(center, float)) @ view.T
        sx, sy, sz = w / 2 + p[:, 0] * scale, h / 2 - p[:, 1] * scale, p[:, 2]
        x0, x1 = max(0, int(sx.min())), min(w, int(sx.max()) + 2)
        y0, y1 = max(0, int(sy.min())), min(h, int(sy.max()) + 2)
        if x0 >= x1 or y0 >= y1:
            continue
        ex, ey = (sx[1] - sx[0], sy[1] - sy[0]), (sx[3] - sx[0], sy[3] - sy[0])
        det = ex[0] * ey[1] - ex[1] * ey[0]
        if abs(det) < 1e-9:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5 - sx[0], np.arange(y0, y1) + 0.5 - sy[0])
        a, b = (gx * ey[1] - gy * ey[0]) / det, (gy * ex[0] - gx * ex[1]) / det
        z = sz[0] + a * (sz[1] - sz[0]) + b * (sz[3] - sz[0])
        img = texture(tex) if isinstance(tex, str) else tex
        unit = img.shape[1] / 16 if isinstance(tex, str) else 1
        u = uv[0, 0] + a * (uv[1, 0] - uv[0, 0]) + b * (uv[3, 0] - uv[0, 0])
        v = uv[0, 1] + a * (uv[1, 1] - uv[0, 1]) + b * (uv[3, 1] - uv[0, 1])
        iu = np.clip((u * unit).astype(int), 0, img.shape[1] - 1)
        iv = np.clip((v * unit).astype(int), 0, img.shape[0] - 1)
        texel = img[iv, iu]
        hit = (a >= 0) & (a < 1) & (b >= 0) & (b < 1) & (texel[..., 3] > 127) & (z > depth[y0:y1, x0:x1])
        light = 0.6 * normal[0] ** 2 + 0.8 * normal[2] ** 2 + (1.0 if normal[1] > 0 else 0.5) * normal[1] ** 2
        shaded = (texel[..., :3] * (light if shade else 1.0)).astype(np.uint8)
        color[y0:y1, x0:x1][hit] = shaded[hit]
        depth[y0:y1, x0:x1][hit] = z[hit]
    return Image.fromarray(color)


def sheet(images, columns, path):
    w, h = images[0].size
    out = Image.new("RGB", (w * columns, h * -(-len(images) // columns)), BACKGROUND)
    for i, img in enumerate(images):
        out.paste(img, (i % columns * w, i // columns * h))
    out.save(path)


# Part name: pivot offset of the box corner in a Y-down model, in pixels, and its inflation.
BODY = {"head": (-4, -8, -4, 0), "body": (-4, 0, -2, 0), "arm_r": (-8, 0, -2, 0), "arm_l": (4, 0, -2, 0),
        "leg_r": (-4, 12, -2, 0), "leg_l": (0, 12, -2, 0)}
OVERLAY = {"hat": ("head", 0.5), "jacket": ("body", 0.25), "sleeve_r": ("arm_r", 0.25),
           "sleeve_l": ("arm_l", 0.25), "pants_r": ("leg_r", 0.25), "pants_l": ("leg_l", 0.25)}
BELT = {"belt": (-4, 10, -2, 0.4), "radio": (-3.5, 2, -3.5, 0), "antenna": (-3.5, 0, -3.5, 0),
        "holster": (-6, 10, -1, 0), "keys": (4.5, 11, -1, 0), "right_epaulette": (-8, -1, -2, 0.3),
        "left_epaulette": (4, -1, -2, 0.3)}
RIOT = {"riot_helmet": (-4, -8, -4, 0.75), "riot_visor": (-4, -6, -6, 0.3), "riot_vest": (-4, 0, -2, 0.6)}


def mob(path, guard=False, riot=False):
    img = np.array(Image.open(ASSETS / "textures/entity" / (path + ".png")).convert("RGBA"))
    parts = dict(BODY)
    for name, (base, grow) in OVERLAY.items():
        if not (riot and name == "hat"):
            parts[name] = BODY[base][:3] + (grow,)
    if guard:
        parts.update(BELT)
    if riot:
        parts.update(RIOT)
    out = []

    def cube(corner, size, grow, rects):
        x, y, z = corner
        w, h, d = size
        gx, gy, gz = grow if isinstance(grow, tuple) else (grow,) * 3
        # The game flips X and Y when it draws a mob, so its right hand ends up at +x here.
        lo = np.array([-(x + w) - gx, 24 - (y + h) - gy, z - gz])
        hi = np.array([-x + gx, 24 - y + gy, z + d + gz])
        sides = {"front": "north", "back": "south", "right": "east", "left": "west", "top": "up", "bottom": "down"}
        for name, side in sides.items():
            pts = np.array([[(lo, hi)[c.isupper()][i] for i, c in enumerate(k)] for k in CORNERS[side]], float)
            u, v, fw, fh = rects[name]
            uv = np.array([(u, v), (u, v + fh), (u + fw, v + fh), (u + fw, v)], float)
            if name == "top":
                # The lower edge of the top texture meets the front of the box.
                uv = uv[[2, 3, 0, 1]]
            normal = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0),
                      "up": (0, 1, 0), "down": (0, -1, 0)}[side]
            out.append((pts, uv, img, np.array(normal, float), None, True))

    for name, (x, y, z, grow) in parts.items():
        cube((x, y, z), BOXES[name][2:], grow, {s: face(name, s) for s in ("front", "back", "right", "left", "top", "bottom")})
    if guard and not riot:
        u, v = 24, 0
        cube((-3, -6, -6.5), (6, 1, 2), (1.0, 0, 0.2), {
            "top": (u + 2, v, 6, 2), "bottom": (u + 8, v, 6, 2), "right": (u, v + 2, 2, 1),
            "front": (u + 2, v + 2, 6, 1), "left": (u + 8, v + 2, 2, 1), "back": (u + 10, v + 2, 6, 1)})
    return out


def moved(faces, x, y, z, turn=0):
    spin = rotation("y", -turn)
    return [(p @ spin.T + np.array([x, y, z]), uv, t, spin @ n, c, s) for p, uv, t, n, c, s in faces]


def cell_scene():
    """A furnished cell and yard corner built from real block states."""
    faces = []

    def put(name, x, y, z, **props):
        faces.extend(state_quads(name, {k: str(v).lower() for k, v in props.items()}, (x, y, z)))

    solid = {}
    for x in range(-1, 9):
        for z in range(-1, 5):
            solid[x, -1, z] = "prison_floor"
    for y in range(3):
        for x in range(-1, 9):
            solid[x, y, -1] = "cracked_prison_wall" if (x, y) == (2, 1) else "reinforced_concrete" if x > 4 else "prison_wall"
        for z in range(0, 5):
            solid[-1, y, z] = "prison_wall"
        for z in range(0, 3):
            solid[4, y, z] = "prison_wall"
    del solid[1, 2, -1]
    for (x, y, z), name in solid.items():
        for q in state_quads(name, {}, (x, y, z)):
            if tuple(np.array((x, y, z)) + np.round(q[3]).astype(int)) not in solid:
                faces.append(q)
    put("vent_cover", 1, 2, -1, facing="north", half="bottom", open=True)
    put("prison_bed", 0, 0, 0, facing="north", part="head")
    put("prison_bed", 0, 0, 1, facing="north", part="foot")
    put("prison_toilet", 3, 0, 0, facing="south")
    put("prison_sink", 2, 0, 0, facing="south")
    for y in range(3):
        for x in (0, 1, 3):
            if x == 1 or y == 2 or x != 1:
                put("cell_bars", x, y, 3, north=False, south=False, east=True, west=True)
    put("cell_bars", 2, 2, 3, north=False, south=False, east=True, west=True)
    for half, y in (("lower", 0), ("upper", 1)):
        put("cell_door", 2, y, 3, facing="north", half=half, hinge="left", open=True)
        put("prison_locker", 5, y, 0, facing="south", half=half)
        put("prison_locker", 6, y, 0, facing="south", half=half)
        put("security_door", 7, y, 0, facing="south", half=half, hinge="left", open=False)
    put("alarm", 6, 2, 0, facing="south", lit=True)
    put("cafeteria_table", 5, 0, 2)
    put("cafeteria_table", 6, 0, 2)
    put("searchlight", 5, 0, 4, facing="west", lit=True)
    for y in range(2):
        for z in (2, 3, 4):
            put("chain_link_fence", 8, y, z, north=z > 2, south=z < 4, east=False, west=False)
    for z in (2, 3, 4):
        put("razor_wire", 8, 2, z, north=z > 2, south=z < 4, east=False, west=False)
    faces.extend(moved(mob("prisoner/prisoner_0"), 24, 0, 36, 200))
    faces.extend(moved(mob("guard/guard_0", guard=True), 122, 0, 40, 150))
    return faces


def main(out):
    out.mkdir(parents=True, exist_ok=True)
    size, shots = (260, 260), []
    pane = dict(north="false", south="false", east="true", west="true")
    corner = dict(north="true", south="false", east="true", west="false")
    for name, props in (("prison_wall", {}), ("cracked_prison_wall", {}), ("prison_floor", {}),
                        ("reinforced_concrete", {}), ("cell_bars", pane), ("cell_bars", corner),
                        ("chain_link_fence", pane), ("chain_link_fence", corner), ("razor_wire", pane),
                        ("razor_wire", corner), ("vent_cover", dict(facing="south", half="bottom", open="false")),
                        ("vent_cover", dict(facing="south", half="bottom", open="true")),
                        ("prison_toilet", dict(facing="south")), ("prison_sink", dict(facing="south")),
                        ("cafeteria_table", {}), ("searchlight", dict(facing="south", lit="false")),
                        ("searchlight", dict(facing="south", lit="true")), ("alarm", dict(facing="south", lit="true"))):
        shots.append(render(state_quads(name, props), size, 10, yaw=-35))
    for name in ("cell_door", "security_door", "prison_locker"):
        faces = []
        for y, half in enumerate(("lower", "upper")):
            props = dict(facing="south", half=half, hinge="left", open="false")
            faces += state_quads(name, props, (0, y, 0))
        shots.append(render(faces, size, 6.3, yaw=-35, center=(8, 16, 8)))
    faces = state_quads("prison_bed", dict(facing="north", part="head"))
    faces += state_quads("prison_bed", dict(facing="north", part="foot"), (0, 0, 1))
    shots.append(render(faces, size, 7, yaw=-35, center=(8, 5, 16)))
    for name in ("prison_bed", "prison_locker"):
        gui = load_model("mcprison:item/" + name)["display"]["gui"]
        rx, ry, rz = gui["rotation"]
        # Item displays rotate X, then Y, then Z.
        spin = rotation("x", rx) @ rotation("y", ry) @ rotation("z", rz)
        shift = np.linalg.inv(spin) @ np.array(gui["translation"], float) / gui["scale"][0]
        shots.append(render(quads("mcprison:item/" + name), size, 260 / 16 * gui["scale"][0], spin=spin,
                            center=np.array([8, 8, 8]) - shift))
    sheet(shots, 6, out / "blocks.png")

    mobs = [(f"prisoner/prisoner_{i}", {}) for i in range(6)]
    mobs += [(f"guard/guard_{i}", dict(guard=True)) for i in range(3)] + [("guard/guard_0", dict(guard=True, riot=True))]
    shots = [render(mob(p, **kw), (200, 320), 8.5, yaw=yaw, pitch=12, center=(0, 16, 0), cull=False)
             for yaw in (205, 25) for p, kw in mobs]
    sheet(shots, 10, out / "mobs.png")
    render(cell_scene(), (1600, 1000), 9.5, yaw=-28, pitch=32, center=(64, 14, 24)).save(out / "scene.png")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
