"""Loads the generated JSON into textured quads, the way the game bakes models."""
import json
import math
from functools import lru_cache

import numpy as np
from PIL import Image

from common import ASSETS

# Corners per face in texture order: top-left, bottom-left, bottom-right, top-right.
CORNERS = {
    "north": ("XYz", "Xyz", "xyz", "xYz"), "south": ("xYZ", "xyZ", "XyZ", "XYZ"),
    "west": ("xYz", "xyz", "xyZ", "xYZ"), "east": ("XYZ", "XyZ", "Xyz", "XYz"),
    "up": ("xYz", "xYZ", "XYZ", "XYz"), "down": ("xyZ", "xyz", "Xyz", "XyZ"),
}


def auto_uv(side, a, b):
    (x0, y0, z0), (x1, y1, z1) = a, b
    return {"down": (x0, 16 - z1, x1, 16 - z0), "up": (x0, z0, x1, z1),
            "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
            "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0)}[side]


def rotation(axis, degrees):
    c, s = math.cos(math.radians(degrees)), math.sin(math.radians(degrees))
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


@lru_cache(None)
def texture(ref):
    img = Image.open(ASSETS / "textures" / (ref.split(":")[1] + ".png")).convert("RGBA")
    if ref.startswith("mcprison:block/"):
        img = img.crop((0, 0, img.width, img.width))
    return np.array(img)


@lru_cache(None)
def load_model(ref):
    """Resolve parents inside this mod. Vanilla parents end the chain."""
    path = ASSETS / "models" / (ref.split(":")[1] + ".json")
    data = json.loads(path.read_text())
    parent = data.get("parent", "")
    textures, elements = {}, None
    if parent.startswith("mcprison:"):
        base = load_model(parent)
        textures, elements = dict(base["textures"]), base["elements"]
        data.setdefault("display", base.get("display"))
    elif parent == "minecraft:block/cube_all":
        elements = [{"from": [0, 0, 0], "to": [16, 16, 16],
                     "faces": {s: {"texture": "#all", "cullface": s} for s in CORNERS}}]
    textures.update(data.get("textures", {}))
    return {"textures": textures, "elements": data.get("elements", elements),
            "display": data.get("display"), "parent": parent}


def quads(ref, y=0, x=0, offset=(0, 0, 0)):
    """List of (corners 4x3, uv 4x2 in pixels of 16, texture ref, normal, cullface, shade)."""
    data, out = load_model(ref), []
    spin = rotation("y", -y) @ rotation("x", -x)
    for e in data["elements"]:
        a, b = e["from"], e["to"]
        for side, f in e["faces"].items():
            pts = np.array([[(a, b)[c.isupper()][i] for i, c in enumerate(k)] for k in CORNERS[side]], float)
            normal = np.array({"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0),
                               "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}[side], float)
            if "rotation" in e:
                r, o = rotation(e["rotation"]["axis"], e["rotation"]["angle"]), np.array(e["rotation"]["origin"])
                pts, normal = (pts - o) @ r.T + o, r @ normal
            pts, normal = (pts - 8) @ spin.T + 8 + np.array(offset, float) * 16, spin @ normal
            u0, v0, u1, v1 = f.get("uv", auto_uv(side, a, b))
            uv = np.array([(u0, v0), (u0, v1), (u1, v1), (u1, v0)], float)
            tex = f["texture"]
            while tex.startswith("#"):
                tex = data["textures"][tex[1:]]
            out.append((pts, uv, tex, normal, f.get("cullface"), e.get("shade", True)))
    return out


def matches(when, props):
    if "OR" in when:
        return any(matches(w, props) for w in when["OR"])
    return all(props.get(k) in str(v).split("|") for k, v in when.items())


def state_refs(name, props):
    data = json.loads((ASSETS / "blockstates" / (name + ".json")).read_text())
    if "multipart" in data:
        return [p["apply"] for p in data["multipart"] if matches(p.get("when", {}), props)]
    for key, value in data["variants"].items():
        want = dict(kv.split("=") for kv in key.split(",")) if key else {}
        if matches(want, props):
            return [value[0] if isinstance(value, list) else value]
    raise KeyError((name, props))


def state_quads(name, props=None, offset=(0, 0, 0)):
    return [q for r in state_refs(name, props or {})
            for q in quads(r["model"], r.get("y", 0), r.get("x", 0), offset)]
