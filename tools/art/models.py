"""Writes block models, blockstates, item models and the English language file."""
import json
from itertools import product

from common import ASSETS

B = "mcprison:block/"
SIDES = ("north", "south", "east", "west", "up", "down")
FACING_Y = {"north": 0, "east": 90, "south": 180, "west": 270}


def write(path, data):
    target = ASSETS / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2) + "\n")


def box(x0, y0, z0, x1, y1, z1, tex, skip=(), only=None, faces=None, **extra):
    """A cube. Faces on the block boundary are culled against solid neighbours.

    faces maps a side to a texture name, or to (texture, uv).
    """
    edge = dict(west=x0 == 0, east=x1 == 16, down=y0 == 0, up=y1 == 16, north=z0 == 0, south=z1 == 16)
    out = {}
    for side in only or SIDES:
        if side in skip:
            continue
        spec = (faces or {}).get(side, tex)
        name, uv = spec if isinstance(spec, tuple) else (spec, None)
        out[side] = {"texture": "#" + name}
        if uv:
            out[side]["uv"] = list(uv)
        if edge[side]:
            out[side]["cullface"] = side
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], **extra, "faces": out}


def model(name, elements, particle, **extra):
    names = sorted({f["texture"][1:] for e in elements for f in e["faces"].values()})
    write(f"models/block/{name}.json",
          {"parent": "minecraft:block/block", **extra,
           "textures": {"particle": B + particle, **{n: B + n for n in names}}, "elements": elements})


def state(name, data):
    write(f"blockstates/{name}.json", data)


def ref(name, y=0, x=0):
    out = {"model": B + name}
    if x:
        out["x"] = x
    if y:
        out["y"] = y
    return out


def item_block(name, parent=None):
    write(f"models/item/{name}.json", {"parent": B + (parent or name)})


def item_flat(name, parent="generated"):
    write(f"models/item/{name}.json",
          {"parent": "minecraft:item/" + parent, "textures": {"layer0": "mcprison:item/" + name}})


def cubes():
    for tex in ("prison_wall", "prison_wall_chipped", "prison_wall_stained", "cracked_prison_wall",
                "prison_floor", "reinforced_concrete"):
        write(f"models/block/{tex}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": B + tex}})
    state("prison_wall", {"variants": {"": [
        {"model": B + "prison_wall", "weight": 6}, {"model": B + "prison_wall_chipped", "weight": 2},
        {"model": B + "prison_wall_stained", "weight": 1}]}})
    for name in ("cracked_prison_wall", "prison_floor", "reinforced_concrete"):
        state(name, {"variants": {"": ref(name)}})
    for name in ("prison_wall", "cracked_prison_wall", "prison_floor", "reinforced_concrete"):
        item_block(name)


def connecting(name, post, arm):
    """Blockstate for pane-shaped blocks: a post condition and four arms."""
    parts = [post] if post else []
    for side, y in FACING_Y.items():
        parts.append({"when": {side: "true"}, "apply": ref(arm, y)})
    return parts


def keep_ends(elements):
    """Always draw tops and bottoms: the pane above may lack this arm, yet would still cull them."""
    for e in elements:
        for side in ("up", "down"):
            e["faces"].get(side, {}).pop("cullface", None)
    return elements


def bars():
    rail = [(2, 4), (12, 14)]
    post = [box(7, 0, 7, 9, 16, 9, "bars")]
    post += [box(6.5, a, 6.5, 9.5, b, 9.5, "gunmetal") for a, b in rail]
    arm = [box(7, 0, 3, 9, 16, 5, "bars")]
    # The shared bar on the block edge stops at the rails, whose ends lie in the same plane.
    for y0, y1 in ((0, 2), (4, 12), (14, 16)):
        arm.append(box(7, y0, 0, 9, y1, 1, "bars", skip=[s for s, y in (("down", y0), ("up", y1)) if 0 < y < 16]))
    arm += [box(6.5, a, 0, 9.5, b, 6.5, "gunmetal", skip=("south",)) for a, b in rail]
    model("cell_bars_post", keep_ends(post), "bars")
    model("cell_bars_side", keep_ends(arm), "bars")
    state("cell_bars", {"multipart": connecting("cell_bars", {"apply": ref("cell_bars_post")}, "cell_bars_side")})
    item_flat("cell_bars")


def fence():
    straight = ({"north", "south"}, {"east", "west"})
    combos = []
    for flags in product((False, True), repeat=4):
        on = {s for s, f in zip(FACING_Y, flags) if f}
        if on not in straight:
            combos.append({s: str(s in on).lower() for s in FACING_Y})
    model("chain_link_fence_post",
          keep_ends([box(7, 0, 7, 9, 16, 9, "bars")]), "steel")
    model("chain_link_fence_node",
          [box(7.25, 14, 7.25, 8.75, 15.5, 8.75, "steel")], "steel")
    model("chain_link_fence_side", [
        box(8, 0, 0, 8, 16, 8, "chain_link_mesh", only=("east", "west"), faces={
            "west": ("chain_link_mesh", (0, 0, 8, 16)), "east": ("chain_link_mesh", (8, 0, 0, 16))}),
        box(7.25, 14, 0, 8.75, 15.5, 7.25, "steel", skip=("south",))], "steel", ambientocclusion=False)
    parts = [{"when": {"OR": combos}, "apply": ref("chain_link_fence_post")},
             {"apply": ref("chain_link_fence_node")}]
    state("chain_link_fence", {"multipart": parts + connecting("", None, "chain_link_fence_side")})
    item_flat("chain_link_fence")

    coil = []
    for angle in (-45, 45):
        coil.append(box(8, 0, 0, 8, 14, 8, "razor_wire", only=("east", "west"), faces={
            "west": ("razor_wire", (0, 0, 8, 16)), "east": ("razor_wire", (8, 0, 0, 16))},
            rotation={"origin": [8, 7, 8], "axis": "z", "angle": angle}, shade=False))
        for f in coil[-1]["faces"].values():
            f.pop("cullface", None)
    model("razor_wire_side", coil, "steel", ambientocclusion=False)
    parts = connecting("", None, "razor_wire_side")
    # A lone coil still needs to be visible.
    alone = {s: "false" for s in FACING_Y}
    parts += [{"when": alone, "apply": ref("razor_wire_side", y)} for y in (0, 180)]
    state("razor_wire", {"multipart": parts})
    write("models/item/razor_wire.json", {"parent": "minecraft:item/generated",
                                          "textures": {"layer0": B + "razor_wire"}})


def mirror_z(elements):
    """Flip a door model so its hinge is on the other edge."""
    out = []
    for e in elements:
        e = json.loads(json.dumps(e))
        z0, z1 = e["from"][2], e["to"][2]
        e["from"][2], e["to"][2] = 16 - z1, 16 - z0
        faces, swapped = e["faces"], {}
        for side, f in faces.items():
            side = {"north": "south", "south": "north"}.get(side, side)
            if "cullface" in f:
                f["cullface"] = side
            if "uv" in f and side in ("east", "west"):
                u0, v0, u1, v1 = f["uv"]
                f["uv"] = [u1, v0, u0, v1]
            swapped[side] = f
        e["faces"] = swapped
        out.append(e)
    return out


def doors():
    def cell(half):
        lower = half == "bottom"
        parts = [box(0.5, 0, 0, 2.5, 16, 2, "gunmetal"), box(0.5, 0, 14, 2.5, 16, 16, "gunmetal")]
        rails = [(0, 2), (12, 14)] if lower else [(14, 16), (5, 7)]
        parts += [box(0.5, a, 2, 2.5, b, 14, "gunmetal", skip=("north", "south")) for a, b in rails]
        for z in (3.5, 7, 10.5):
            y0, y1 = (2, 16) if lower else (0, 14)
            skip = ("down", "up")
            parts.append(box(0.75, y0, z, 2.25, y1, z + 2, "bars", skip=skip, faces={
                s: ("bars", (0, 16 - y1, 2, 16 - y0)) for s in ("north", "south", "east", "west")}))
        if lower:
            plate = ("lock_plate", (0, 0, 16, 16))
            parts.append(box(0, 7, 10, 3, 13, 15.5, "gunmetal", faces={"west": plate, "east": plate}))
        else:
            parts += [box(0, 1, 0.25, 3, 3, 1.75, "steel"), box(0, 11, 0.25, 3, 13, 1.75, "steel")]
        return parts

    def security(half):
        p = "security_door_panel"
        if half == "bottom":
            parts = [box(0.5, 0, 0, 2.5, 16, 16, "painted_steel", faces={"east": p, "west": p})]
            parts += [box(0.25, 1, 1, 2.75, 5, 15, "hazard", faces={
                "north": "gunmetal", "south": "gunmetal", "up": "gunmetal", "down": "gunmetal"})]
            parts.append(box(0, 10, 2.5, 3, 12, 13.5, "steel"))
            return parts
        parts = [box(0.5, 0, 0, 2.5, 16, 4, "painted_steel"), box(0.5, 0, 12, 2.5, 16, 16, "painted_steel"),
                 box(0.5, 0, 4, 2.5, 5, 12, "painted_steel", skip=("north", "south")),
                 box(0.5, 13, 4, 2.5, 16, 12, "painted_steel", skip=("north", "south")),
                 box(1.25, 5, 4, 1.75, 13, 12, "wired_glass", only=("east", "west"))]
        for z0, z1, y0, y1 in ((3, 13, 4, 5.5), (3, 13, 12.5, 14), (3, 4.5, 5.5, 12.5), (11.5, 13, 5.5, 12.5)):
            skip = ("down", "up") if z1 - z0 < 2 else ()
            parts.append(box(0.25, y0, z0, 2.75, y1, z1, "steel", skip=skip))
        parts.append(box(0, 0.5, 12.5, 3, 3.5, 15, "lock_plate"))
        return parts

    for name, build, particle in (("cell_door", cell, "gunmetal"), ("security_door", security, "painted_steel")):
        for half in ("bottom", "top"):
            left = build(half)
            model(f"{name}_{half}_left", left, particle)
            model(f"{name}_{half}_right", mirror_z(left), particle)
        variants = {}
        base = {"east": 0, "south": 90, "west": 180, "north": 270}
        for facing, (half, end), hinge, is_open in product(
                base, (("lower", "bottom"), ("upper", "top")), ("left", "right"), (False, True)):
            # Opening turns the slab a quarter and swaps which end holds the hinge.
            geometry = hinge if not is_open else {"left": "right", "right": "left"}[hinge]
            y = (base[facing] + ((90 if hinge == "left" else 270) if is_open else 0)) % 360
            key = f"facing={facing},half={half},hinge={hinge},open={str(is_open).lower()}"
            variants[key] = ref(f"{name}_{end}_{geometry}", y)
        state(name, {"variants": variants})
        item_flat(name)


def vent():
    def flat(y):
        parts = [box(0, y, 0, 16, y + 3, 2, "vent_frame"), box(0, y, 14, 16, y + 3, 16, "vent_frame"),
                 box(0, y, 2, 2, y + 3, 14, "vent_frame", skip=("north", "south")),
                 box(14, y, 2, 16, y + 3, 14, "vent_frame", skip=("north", "south"))]
        for z in (3, 6, 9, 12):
            parts.append(box(2, y + 0.75, z, 14, y + 2.25, z + 1.5, "steel", skip=("east", "west")))
        return parts

    parts = [box(0, 0, 13, 16, 2, 16, "vent_frame"), box(0, 14, 13, 16, 16, 16, "vent_frame"),
             box(0, 2, 13, 2, 14, 16, "vent_frame", skip=("up", "down")),
             box(14, 2, 13, 16, 14, 16, "vent_frame", skip=("up", "down"))]
    parts += [box(2, y, 13.75, 14, y + 1.5, 15.25, "steel", skip=("east", "west")) for y in (3, 6, 9, 12)]
    model("vent_cover_bottom", flat(0), "vent_frame")
    model("vent_cover_top", flat(13), "vent_frame")
    model("vent_cover_open", parts, "vent_frame")
    variants = {}
    for facing, half in product(FACING_Y, ("bottom", "top")):
        y = FACING_Y[facing]
        variants[f"facing={facing},half={half},open=false"] = ref("vent_cover_" + half, y)
        variants[f"facing={facing},half={half},open=true"] = ref("vent_cover_open", y)
    state("vent_cover", {"variants": variants})
    item_block("vent_cover", "vent_cover_bottom")


def shift(elements, dx=0, dy=0, dz=0):
    """Move a part for a combined item model, dropping block-edge culling."""
    out = []
    for e in json.loads(json.dumps(elements)):
        x0, y0, z0 = e["from"]
        x1, y1, z1 = e["to"]
        auto = {"down": (x0, 16 - z1, x1, 16 - z0), "up": (x0, z0, x1, z1),
                "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0)}
        for side, f in e["faces"].items():
            f.setdefault("uv", list(auto[side]))
            f.pop("cullface", None)
        e["from"] = [x0 + dx, y0 + dy, z0 + dz]
        e["to"] = [x1 + dx, y1 + dy, z1 + dz]
        out.append(e)
    return out


def tall_item(name, elements, particle, rotation, scale, offset=(0, 0, 0)):
    display = {"gui": {"rotation": rotation, "translation": list(offset), "scale": [scale] * 3},
               "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.2] * 3},
               "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.4] * 3},
               "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.28] * 3},
               "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.3] * 3},
               "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.3] * 3}}
    names = sorted({f["texture"][1:] for e in elements for f in e["faces"].values()})
    write(f"models/item/{name}.json", {
        "parent": "minecraft:block/block", "textures": {"particle": B + particle, **{n: B + n for n in names}},
        "display": display, "elements": elements})


def bed():
    # Both halves are drawn for facing=north, with the head end at z=0.
    foot = [box(0, 3, 0, 16, 5, 16, "gunmetal", skip=("north",)),
            box(0, 0, 14, 2, 3, 16, "gunmetal", skip=("up",)), box(14, 0, 14, 16, 3, 16, "gunmetal", skip=("up",)),
            box(1, 5, 0, 15, 8, 15, "mattress", skip=("north", "down")),
            box(0.5, 5.25, 0, 15.5, 8.5, 12, "blanket", skip=("north",)),
            box(0, 5, 15.25, 16, 9, 16, "gunmetal", skip=("down",))]
    head = [box(0, 3, 0, 16, 5, 16, "gunmetal", skip=("south",)),
            box(0, 0, 0, 2, 3, 2, "gunmetal", skip=("up",)), box(14, 0, 0, 16, 3, 2, "gunmetal", skip=("up",)),
            box(1, 5, 1, 15, 8, 16, "mattress", skip=("south", "down")),
            box(0.5, 5.25, 10, 15.5, 8.5, 16, "blanket", skip=("south",)),
            box(0.25, 5.5, 8, 15.75, 8.75, 10, "pillow"),
            box(3, 8, 1.5, 13, 9.25, 6.5, "pillow", skip=("down",)),
            box(0, 5, 0, 16, 9, 0.75, "gunmetal", skip=("down",))]
    model("prison_bed_foot", foot, "gunmetal")
    model("prison_bed_head", head, "gunmetal")
    state("prison_bed", {"variants": {
        f"facing={f},part={p}": ref("prison_bed_" + p, y) for f, y in FACING_Y.items() for p in ("foot", "head")}})
    tall_item("prison_bed", shift(head, dz=-8) + shift(foot, dz=8), "gunmetal", [30, 160, 0], 0.5325, (2, 3, 0))


def horizontal(name, build, particle):
    model(name, build, particle)
    state(name, {"variants": {f"facing={f}": ref(name, y) for f, y in FACING_Y.items()}})
    item_block(name)


def furniture():
    toilet = [box(5.5, 0, 5, 10.5, 4, 12, "gunmetal", skip=("up",)),
              box(4, 4, 3, 12, 6, 12.5, "steel"),
              box(4, 6, 3, 12, 9, 4.5, "steel", skip=("down",)),
              box(4, 6, 4.5, 5.5, 9, 12.5, "steel", skip=("north", "down")),
              box(10.5, 6, 4.5, 12, 9, 12.5, "steel", skip=("north", "down")),
              box(5.5, 7, 4.5, 10.5, 7, 12.5, "basin_water", only=("up",)),
              box(3.5, 0, 12.5, 12.5, 15, 16, "steel"),
              box(3, 15, 12, 13, 16, 16, "gunmetal"),
              box(7, 11.5, 12, 9, 13.5, 12.5, "lock_plate", skip=("south",))]
    horizontal("prison_toilet", toilet, "steel")
    sink = [box(2, 6, 14.5, 14, 16, 16, "steel"),
            box(2, 7, 5, 14, 8.5, 14.5, "steel", skip=("south",)),
            box(2, 8.5, 5, 14, 12, 6.5, "steel", skip=("down",)),
            box(2, 8.5, 6.5, 3.5, 12, 14.5, "steel", skip=("north", "south", "down")),
            box(12.5, 8.5, 6.5, 14, 12, 14.5, "steel", skip=("north", "south", "down")),
            box(3.5, 9.5, 6.5, 12.5, 9.5, 14.5, "basin_water", only=("up",)),
            box(7.25, 13, 9, 8.75, 14, 14.5, "gunmetal", skip=("south",)),
            box(7.25, 12, 9, 8.75, 13, 10, "gunmetal", skip=("up",)),
            box(4, 13, 13, 5.5, 14.5, 14.5, "alarm_light", skip=("south",)),
            box(10.5, 13, 13, 12, 14.5, 14.5, "basin_water", skip=("south",)),
            box(7, 0, 10, 9, 7, 12, "gunmetal", skip=("up",))]
    horizontal("prison_sink", sink, "steel")

    horizontal("washing_machine", [box(0, 0, 0, 16, 16, 16, "washer_side", faces={"north": "washer_front"})], "washer_side")

    model("cafeteria_table", [
        box(0, 14, 0, 16, 16, 16, "steel", faces={"up": "table_top"}),
        box(6, 1, 6, 10, 14, 10, "gunmetal", skip=("up", "down")),
        box(3, 0, 3, 13, 1, 13, "gunmetal")], "table_top")
    state("cafeteria_table", {"variants": {"": ref("cafeteria_table")}})
    item_block("cafeteria_table")

    halves = {}
    for half in ("lower", "upper"):
        inner = "up" if half == "lower" else "down"
        door = "locker_door_" + half
        parts = [box(0, 0, 1, 16, 16, 16, "painted_steel", skip=(inner,)),
                 box(0.5, 0.5 if half == "lower" else 0, 0.25, 15.5, 16 if half == "lower" else 15.5, 1,
                     "painted_steel", skip=("south", inner), faces={"north": (door, (0, 0, 16, 16))})]
        if half == "lower":
            parts.append(box(2, 12, 0, 3, 16, 0.25, "steel", skip=("south", "up")))
        else:
            parts.append(box(2, 0, 0, 3, 2, 0.25, "steel", skip=("south", "down")))
        halves[half] = parts
        model("prison_locker_" + half, parts, "painted_steel")
    state("prison_locker", {"variants": {
        f"facing={f},half={h}": ref("prison_locker_" + h, y) for f, y in FACING_Y.items() for h in halves}})
    tall_item("prison_locker", shift(halves["lower"], dy=-8) + shift(halves["upper"], dy=8),
              "painted_steel", [30, 225, 0], 0.4)


def lights():
    for lit in (False, True):
        end = "_on" if lit else ""
        lens = "searchlight_lens" + end
        glow = {"shade": False} if lit else {}
        lamp = [box(3, 0, 3, 13, 2, 13, "gunmetal"),
                box(2, 2, 7, 3.5, 10, 9, "steel"), box(12.5, 2, 7, 14, 10, 9, "steel"),
                box(2, 0, 7, 3, 2, 9, "steel", skip=("east", "up")),
                box(13, 0, 7, 14, 2, 9, "steel", skip=("west", "up")),
                box(3.5, 7.5, 7.25, 12.5, 9, 8.75, "gunmetal", skip=("east", "west")),
                box(4, 4, 4, 12, 13, 12, "gunmetal", skip=("north",)),
                box(5, 5, 12, 11, 12, 13.5, "dark_metal", skip=("north",)),
                box(3.75, 3.75, 2, 12.25, 4.75, 4, "hazard"), box(3.75, 12.25, 2, 12.25, 13.25, 4, "hazard"),
                box(3.75, 4.75, 2, 4.75, 12.25, 4, "hazard", skip=("up", "down")),
                box(11.25, 4.75, 2, 12.25, 12.25, 4, "hazard", skip=("up", "down")),
                box(4.75, 4.75, 3, 11.25, 12.25, 3, lens, only=("north",),
                    faces={"north": (lens, (0, 0, 16, 16))}, **glow)]
        model("searchlight" + end, lamp, "gunmetal")
        light = "alarm_light" + end
        cap = (light, (0, 0, 16, 16))
        alarm = [box(4, 4, 14, 12, 12, 16, "gunmetal"),
                 box(4.5, 4.5, 13, 11.5, 11.5, 14, "hazard", skip=("south",)),
                 box(5.5, 5.5, 10.5, 10.5, 10.5, 13, light, skip=("south",), faces={"north": cap}, **glow),
                 box(5, 7.5, 10, 5.5, 8.5, 13, "steel", skip=("south", "east")),
                 box(10.5, 7.5, 10, 11, 8.5, 13, "steel", skip=("south", "west")),
                 box(5.5, 7.5, 10, 10.5, 8.5, 10.5, "steel", skip=("east", "west"))]
        model("alarm" + end, alarm, "gunmetal")
    for name in ("searchlight", "alarm"):
        state(name, {"variants": {
            f"facing={f},lit={str(lit).lower()}": ref(name + ("_on" if lit else ""), y)
            for f, y in FACING_Y.items() for lit in (False, True)}})
        item_block(name)


def flat_items():
    for name in ("prison_meal", "guard_keycard", "contraband_pouch"):
        item_flat(name)
    for name in ("spoon", "makeshift_pickaxe", "screwdriver", "wire_cutters", "file", "guard_baton"):
        item_flat(name, "handheld")
    for name in ("prisoner", "guard"):
        write(f"models/item/{name}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})


NAMES = {
    "block": ["prison_wall", "cracked_prison_wall", "prison_floor", "reinforced_concrete", "cell_bars",
              "cell_door", "security_door", "vent_cover", "prison_bed", "prison_toilet", "prison_sink",
              "cafeteria_table", "washing_machine", "prison_locker", "chain_link_fence", "razor_wire", "searchlight", "alarm"],
    "item": ["spoon", "makeshift_pickaxe", "screwdriver", "wire_cutters", "file", "guard_baton",
             "guard_keycard", "prison_meal", "contraband_pouch", "prisoner_spawn_egg", "guard_spawn_egg"],
    "entity": ["prisoner", "guard"],
}
SUBTITLES = {
    "alarm_siren": "Alarm wails", "schedule_bell": "Prison bell rings", "guard_whistle": "Guard whistles",
    "cell_door_open": "Cell door slides open", "cell_door_close": "Cell door slams shut",
    "security_door_open": "Security door unlocks", "security_door_close": "Security door locks",
    "tool_chip": "Wall chips", "tool_unscrew": "Screw turns", "tool_snip": "Wire snips",
    "tool_file": "Metal rasps", "block_breach": "Barrier gives way", "caught": "Prisoner caught",
    "escape": "Prisoner escapes",
}


def lang():
    entries = {f"{kind}.mcprison.{name}": name.replace("_", " ").title()
               for kind, names in NAMES.items() for name in names}
    entries.update({f"subtitles.mcprison.{k}": v for k, v in SUBTITLES.items()})
    # Gameplay text is written by hand in the same file, so only these keys are replaced.
    path = ASSETS / "lang/en_us.json"
    current = json.loads(path.read_text()) if path.exists() else {}
    write("lang/en_us.json", {**current, **entries})


def main():
    for step in (cubes, bars, fence, doors, vent, bed, furniture, lights, flat_items, lang):
        step()


if __name__ == "__main__":
    main()
