"""Checks the art for missing references, unmatched states and Z-fighting. Exits 1 on any problem."""
import json
import sys
from itertools import product

import numpy as np
from PIL import Image

from common import ASSETS
from geometry import load_model, state_quads
from models import FACING_Y, NAMES

BOOL = ("false", "true")
FACING = tuple(FACING_Y)
PANE = {s: BOOL for s in FACING}
DOOR = dict(facing=FACING, half=("lower", "upper"), hinge=("left", "right"), open=BOOL)
STATES = {
    "cell_bars": PANE, "chain_link_fence": PANE, "razor_wire": PANE, "cell_door": DOOR, "security_door": DOOR,
    "vent_cover": dict(facing=FACING, half=("bottom", "top"), open=BOOL),
    "prison_bed": dict(facing=FACING, part=("foot", "head")), "prison_toilet": dict(facing=FACING),
    "prison_sink": dict(facing=FACING), "washing_machine": dict(facing=FACING), "prison_locker": dict(facing=FACING, half=("lower", "upper")),
    "searchlight": dict(facing=FACING, lit=BOOL), "alarm": dict(facing=FACING, lit=BOOL),
}
# Parallel faces closer than this many pixels can flicker at a distance.
MIN_GAP = 0.24


def all_states(name):
    props = STATES.get(name, {})
    return [dict(zip(props, values)) for values in product(*props.values())]


def overlaps(a, b):
    """True when two faces point the same way, nearly touch, and cover each other."""
    if a[3] @ b[3] < 0.999 or abs((a[0][0] - b[0][0]) @ a[3]) >= MIN_GAP:
        return False
    for edge in (a[0][1] - a[0][0], a[0][2] - a[0][1]):
        axis = edge / np.linalg.norm(edge)
        pa, pb = a[0] @ axis, b[0] @ axis
        if min(pa.max(), pb.max()) - max(pa.min(), pb.min()) < 1e-6:
            return False
    return True


def main():
    problems, used, states = [], set(), 0

    def check_texture(ref, where):
        if ref.startswith("mcprison:"):
            used.add(ref)
            if not (ASSETS / "textures" / (ref.split(":")[1] + ".png")).exists():
                problems.append(f"{where}: missing texture {ref}")

    for path in sorted(ASSETS.rglob("*.json")):
        json.loads(path.read_text())
    for path in sorted((ASSETS / "models").rglob("*.json")):
        ref = "mcprison:" + str(path.relative_to(ASSETS / "models"))[:-5]
        try:
            model = load_model(ref)
        except (OSError, KeyError) as error:
            problems.append(f"{ref}: {error!r}")
            continue
        for tex in model["textures"].values():
            check_texture(tex, ref)
        for e in model["elements"] or []:
            if any(a > b for a, b in zip(e["from"], e["to"])):
                problems.append(f"{ref}: inverted element {e['from']} {e['to']}")
            for f in e["faces"].values():
                if f["texture"][1:] not in model["textures"]:
                    problems.append(f"{ref}: undefined {f['texture']}")
                if any(not 0 <= v <= 16 for v in f.get("uv", ())):
                    problems.append(f"{ref}: uv outside the texture {f['uv']}")

    for name in NAMES["block"]:
        for props in all_states(name):
            states += 1
            faces = state_quads(name, props)
            if not faces:
                problems.append(f"{name} {props}: draws nothing")
            for i, a in enumerate(faces):
                if a[0].min() < -1e-6 or a[0].max() > 16 + 1e-6:
                    problems.append(f"{name} {props}: leaves its block")
                for b in faces[i + 1:]:
                    if overlaps(a, b):
                        problems.append(f"{name} {props}: {a[2]} over {b[2]} at "
                                        f"{a[0].min(0).round(2)}..{a[0].max(0).round(2)}")
    for kind in ("block", "item"):
        for name in NAMES[kind]:
            if not (ASSETS / f"models/item/{name}.json").exists():
                problems.append(f"no item model for {name}")

    for path in sorted((ASSETS / "textures").rglob("*.png")):
        ref = "mcprison:" + str(path.relative_to(ASSETS / "textures"))[:-4]
        if ref not in used and "/entity/" not in str(path):
            problems.append(f"unused texture {ref}")
        w, h = Image.open(path).size
        if w % 16 or h % 16:
            problems.append(f"{ref}: odd size {w}x{h}")

    sounds = ASSETS / "sounds.json"
    if sounds.exists():
        lang = json.loads((ASSETS / "lang/en_us.json").read_text())
        for event, data in json.loads(sounds.read_text()).items():
            if data["subtitle"] not in lang:
                problems.append(f"sound {event}: no subtitle text")
            for s in data["sounds"]:
                s = s if isinstance(s, str) else s["name"]
                if not (ASSETS / "sounds" / (s.split(":")[1] + ".ogg")).exists():
                    problems.append(f"sound {event}: missing file {s}")
    print("\n".join(dict.fromkeys(problems)))
    print(f"{states} block states checked, {len(problems)} problems")
    return bool(problems)


if __name__ == "__main__":
    sys.exit(main())
