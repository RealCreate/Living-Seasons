"""Draws what leads to the elder dragon (seven memories, the chart, its horn, the altar, the effect) and writes its data and texts.

Run from anywhere: python3 tools/dragon/build_elder_items.py
The dragon itself comes from build_elder.py.
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

RES = Path(__file__).resolve().parents[2] / "src/main/resources"
ASSETS = RES / "assets/livingseasons"
DATA = RES / "data"
NS = "livingseasons"

# Dark, middle, light: the colors of the crystals in its ring.
KINDS = {
    "void": ("#2c0860", "#8a2cf0", "#e0b0ff"), "ember": ("#5c1002", "#ff5a14", "#ffd080"), "frost": ("#12405e", "#6ad0ff", "#f0fcff"),
    "bloom": ("#4a0a2a", "#e8408c", "#ffd0e8"), "sun": ("#5c3402", "#ffb41e", "#fff4b0"), "soul": ("#02352f", "#18c8b0", "#c8fff4"),
    "tide": ("#061a54", "#2a74ff", "#b4d8ff"),
}
INK = ("#07060c", "#12101c", "#1f1b30", "#322c4a")
GOLD = ("#3a2508", "#6f4c14", "#a87a28", "#d8b050")

TEXTS = {
    "entity.livingseasons.elder_dragon": "Elder Dragon",
    "entity.livingseasons.elder_bolt": "Bolt of the Elder Dragon",
    "effect.livingseasons.elder_sight": "Elder Sight",
    "item.minecraft.potion.effect.elder_sight": "Potion of Elder Sight",
    "item.minecraft.splash_potion.effect.elder_sight": "Splash Potion of Elder Sight",
    "item.minecraft.lingering_potion.effect.elder_sight": "Lingering Potion of Elder Sight",
    "item.minecraft.tipped_arrow.effect.elder_sight": "Arrow of Elder Sight",
    "key.livingseasons.dragon_bolts": "Elder Dragon: seven bolts",
    "death.attack.livingseasons.elder_wrath": "%1$s fell to the wrath of %2$s",
    "death.attack.livingseasons.elder_wrath.player": "%1$s fell to the wrath of %2$s",
    "block.livingseasons.elder_altar": "Elder Altar",
    "item.livingseasons.void_memory": "Memory of the Void",
    "item.livingseasons.ember_memory": "Memory of Ember",
    "item.livingseasons.frost_memory": "Memory of Frost",
    "item.livingseasons.bloom_memory": "Memory of Bloom",
    "item.livingseasons.sun_memory": "Memory of the Sun",
    "item.livingseasons.soul_memory": "Memory of the Soul",
    "item.livingseasons.tide_memory": "Memory of the Tide",
    "livingseasons.elder.memory.void": "\"It sleeps where the void is deepest, high over the far End.\"",
    "livingseasons.elder.memory.ember": "\"Its fire was the first. Mine is only a spark of it.\"",
    "livingseasons.elder.memory.frost": "\"No eye can see it. Something in a bottle must open yours.\"",
    "livingseasons.elder.memory.bloom": "\"The amber of the old trees remembers its light. Brew it.\"",
    "livingseasons.elder.memory.sun": "\"When it burns like the sun, stand behind a pillar.\"",
    "livingseasons.elder.memory.soul": "\"It is one, and we are seven. It was there before us.\"",
    "livingseasons.elder.memory.tide": "\"Beat it, and it will carry you. It bows to no one else.\"",
    "livingseasons.elder.memory.tip": "One of seven clues. All of them together make a chart.",
    "item.livingseasons.elder_chart": "Elder Chart",
    "item.livingseasons.elder_chart.tip": "Use it in the End: it shows the way to the elder dragon.",
    "item.livingseasons.elder_chart.tip2": "Under its lair, use it again to be carried up.",
    "item.livingseasons.elder_chart.wrong": "Its stars only light up in the End",
    "item.livingseasons.elder_chart.way": "The elder dragon sleeps %s blocks to the %s",
    "item.livingseasons.elder_horn": "Horn of the Elder Dragon",
    "item.livingseasons.elder_horn.tip": "Calls the elder dragon to you, wherever you are.",
    "livingseasons.elder.way.0": "north", "livingseasons.elder.way.1": "northeast", "livingseasons.elder.way.2": "east", "livingseasons.elder.way.3": "southeast",
    "livingseasons.elder.way.4": "south", "livingseasons.elder.way.5": "southwest", "livingseasons.elder.way.6": "west", "livingseasons.elder.way.7": "northwest",
    "livingseasons.elder.told": "%s has already told you what %s remembers",
    "livingseasons.elder.recipe.hard": "There is a recipe on the back of the chart. You need Alchemy level %s to read it.",
    "livingseasons.elder.recipe.learned": "You learned to brew the Potion of Elder Sight: an Awkward Potion with ender amber. It takes Alchemy level %s.",
    "livingseasons.elder.brew.hard": "You need Alchemy level %s to brew this",
    "livingseasons.elder.brew.unknown": "You don't know what ender amber does in a brewing stand",
    "livingseasons.elder.asleep": "Something huge is breathing here. It does not wake from a touch.",
    "livingseasons.elder.stranger": "The elder dragon does not know you",
    "livingseasons.elder.heals": "The elder dragon is healing. It can come back in %s min.",
    "livingseasons.elder.fights": "The elder dragon is in a fight",
    "livingseasons.elder.here": "The elder dragon is right here",
    "livingseasons.elder.taken": "The elder dragon is carrying someone else",
    "livingseasons.elder.no_room": "There is no room for the elder dragon here",
    "livingseasons.elder.comes": "The elder dragon has heard you",
    "livingseasons.elder.gone": "The elder dragon is not here now",
    "livingseasons.elder.wait": "The altar is still cold. Wait a moment.",
    "livingseasons.elder.knows_you": "The elder dragon already knows you",
    "livingseasons.elder.needs_chart": "Hold the Elder Chart to the altar",
    "livingseasons.elder.needs_sight": "You hear it breathe, but you see nothing. You need the Potion of Elder Sight.",
    "livingseasons.elder.glances": "Your blows barely scratch its hide. Train your weapon skill.",
    "livingseasons.elder.controls": "%s to race, %s for its breath, %s for seven bolts",
    "livingseasons.elder.power.void": "The void pulls at you. Run outward!",
    "livingseasons.elder.power.ember": "Fire falls from the sky",
    "livingseasons.elder.power.frost": "The ground freezes and cracks",
    "livingseasons.elder.power.bloom": "Something grows under your feet. Keep moving!",
    "livingseasons.elder.power.sun": "It burns like the sun. Hide behind a pillar!",
    "livingseasons.elder.power.soul": "Seven souls hunt you. Run to the side!",
    "livingseasons.elder.power.tide": "A flood is coming. Jump!",
    "livingseasons.elder.stage.ember": "The elder dragon calls on Ember", "livingseasons.elder.stage.frost": "The elder dragon calls on Frost",
    "livingseasons.elder.stage.bloom": "The elder dragon calls on Bloom", "livingseasons.elder.stage.sun": "The elder dragon calls on the Sun",
    "livingseasons.elder.stage.soul": "The elder dragon calls on the Soul", "livingseasons.elder.stage.tide": "The elder dragon calls on the Tide",
    "livingseasons.elder.stage.void": "The elder dragon calls on the Void", "livingseasons.elder.stage.alpha": "All seven at once",
    "livingseasons.elder.alpha": "All Seven",
    "livingseasons.elder.lost": "The elder dragon has lost interest in you. Come back stronger.",
    "livingseasons.elder.won.first": "%s woke the elder dragon and beat it. There is no other in this world.",
    "livingseasons.elder.won": "%s passed the test of the elder dragon",
    "livingseasons.elder.friend": "The elder dragon bows to you. Get on its back, or call it with its horn from anywhere.",
    "livingseasons.elder.caught": "The elder dragon does not let you go that easily",
    "livingseasons.elder.fell": "The elder dragon fell. It heals high in the sky, and hears your horn again in %s minutes.",
}


def rgb(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n")


def save(image, folder, name):
    path = ASSETS / "textures" / folder / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def outline(image, color):
    """A dark line around everything that is drawn."""
    out = image.copy()
    w, h = image.size
    for y in range(h):
        for x in range(w):
            if image.getpixel((x, y))[3] == 0 and any(0 <= x + i < w and 0 <= y + j < h and image.getpixel((x + i, y + j))[3] for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out.putpixel((x, y), rgb(color))
    return out


def memory(kind):
    """A black scale of the elder dragon with an eye of light in it."""
    dark, middle, light = KINDS[kind]
    image = Image.new("RGBA", (16, 16))
    rnd = random.Random(kind)
    for y in range(1, 15):
        t = (y - 1) / 13
        half = 5.6 * math.sin(math.pi * (0.16 + 0.8 * t) ** 0.8) + 0.3
        for x in range(16):
            dx = x - 7.5
            if abs(dx) <= half:
                tone = 1 + (dx < -half + 1.6) + (y < 4) - (dx > half - 1.6)
                image.putpixel((x, y), rgb(INK[max(0, min(3, tone + (rnd.random() < 0.15)))]))
    for y in range(4, 12):
        for x in range(3, 13):
            dx, dy = (x - 7.5) / 4.3, (y - 7.5) / (3.3)
            d = abs(dx) ** 1.3 + abs(dy) ** 1.3
            if d < 1 and image.getpixel((x, y))[3]:
                slit = abs(x - 7.5) < 0.8
                image.putpixel((x, y), rgb(INK[0] if slit and abs(y - 7.5) < 2.6 else light if d < 0.42 else middle if d < 0.78 else dark))
    for x, y in ((7, 1), (8, 1), (7, 14), (8, 14)):
        image.putpixel((x, y), rgb(GOLD[2 if x == 7 else 1]))
    save(outline(image, INK[0]), "item", kind + "_memory")


def chart():
    """Dark parchment, rolled at both ends, with the seven as a ring of stars."""
    image = Image.new("RGBA", (16, 16))
    rnd = random.Random(5)
    for y in range(2, 14):
        for x in range(1, 15):
            image.putpixel((x, y), rgb(INK[1 + (rnd.random() < 0.3)]))
    for x in range(0, 16):
        for y, tone in ((1, 3), (2, 2), (13, 2), (14, 1)):
            image.putpixel((x, y), rgb(GOLD[tone if 0 < x < 15 else 0]))
    for i, kind in enumerate(KINDS):
        a = math.tau * i / 7 - math.pi / 2
        x, y = round(7.5 + 4.4 * math.cos(a)), round(7.6 + 3.9 * math.sin(a))
        image.putpixel((x, y), rgb(KINDS[kind][1 if i % 2 else 2]))
        px, py = round(7.5 + 2.6 * math.cos(a)), round(7.6 + 2.3 * math.sin(a))
        image.putpixel((px, py), rgb(INK[3]))
    for x, y in ((7, 7), (8, 7), (7, 8), (8, 8)):
        image.putpixel((x, y), rgb("#fff2c8" if x == y else GOLD[3]))
    save(outline(image, INK[0]), "item", "elder_chart")


def horn():
    """A curved black horn with bands of tarnished gold."""
    image = Image.new("RGBA", (16, 16))
    for step in range(60):
        t = step / 59
        a = math.pi * (1.02 - 0.86 * t)
        cx, cy = 9.4 + 7.2 * math.cos(a) * (1 - 0.1 * t), 13.2 - 10.2 * math.sin(a) * (0.55 + 0.45 * t)
        r = 0.45 + 2.3 * (1 - t) ** 0.9
        for y in range(16):
            for x in range(16):
                dx, dy = x - cx, y - cy
                if dx * dx + dy * dy <= r * r:
                    band = 0.05 < t < 0.13 or 0.42 < t < 0.5 or 0.72 < t < 0.77
                    ramp = GOLD if band else INK
                    image.putpixel((x, y), rgb(ramp[max(0, min(3, int(2 - (dx + dy) * 0.6)))]))
    for i, kind in enumerate(("void", "ember", "tide")):
        t = (0.27, 0.35, 0.6)[i]
        a = math.pi * (1.02 - 0.86 * t)
        image.putpixel((round(9.4 + 7.2 * math.cos(a) * (1 - 0.1 * t)), round(13.2 - 10.2 * math.sin(a) * (0.55 + 0.45 * t))), rgb(KINDS[kind][1]))
    save(outline(image, INK[0]), "item", "elder_horn")


def effect():
    image = Image.new("RGBA", (18, 18))
    for y in range(18):
        for x in range(18):
            dx, dy = (x - 8.5) / 8, (y - 8.5) / 5
            d = abs(dx) ** 1.5 + abs(dy) ** 1.5
            r = math.hypot(x - 8.5, y - 8.5)
            if d < 1:
                kinds = list(KINDS.values())
                c = kinds[int((math.atan2(y - 8.5, x - 8.5) / math.tau) % 1 * 7)][1] if 2 < r < 4.3 else "#fff2c8" if r <= 2 else INK[1]
                image.putpixel((x, y), rgb(INK[0] if abs(x - 8.5) < 1 and r < 3.6 else c))
            elif d < 1.35:
                image.putpixel((x, y), rgb(GOLD[3 if y < 9 else 2]))
    save(image, "mob_effect", "elder_sight")


def altar():
    rnd = random.Random(11)

    def stone():
        image = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                edge = x in (0, 15) or y in (0, 15)
                image.putpixel((x, y), rgb(INK[max(0, min(3, 1 + (rnd.random() < 0.35) + (y == 0 or x == 0) - (edge and (y == 15 or x == 15))))]))
        return image

    top = stone()
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 5.2 < r < 6.3:
                top.putpixel((x, y), rgb(GOLD[2 + (x + y < 14)]))
            elif r < 1.8:
                top.putpixel((x, y), rgb("#fff2c8"))
    for i, kind in enumerate(KINDS):
        a = math.tau * i / 7 - math.pi / 2
        x, y = round(7.5 + 3.6 * math.cos(a)), round(7.5 + 3.6 * math.sin(a))
        top.putpixel((x, y), rgb(KINDS[kind][1]))
    save(top, "block", "elder_altar_top")
    side = stone()
    for x in range(1, 15):
        side.putpixel((x, 2), rgb(GOLD[2]))
        side.putpixel((x, 13), rgb(GOLD[1]))
    for i, kind in enumerate(KINDS):
        x = 1 + i * 2 + (i > 3)
        for y in range(5 + i % 2, 11 - i % 2):
            side.putpixel((x, y), rgb(KINDS[kind][1 if 5 < y < 10 else 0]))
    save(side, "block", "elder_altar_side")

    def box(lo, hi, side_uv):
        faces = {n: {"texture": "#side", "uv": side_uv} for n in ("north", "south", "east", "west")}
        faces["up"] = {"texture": "#top"}
        faces["down"] = {"texture": "#side"}
        return {"from": lo, "to": hi, "faces": faces}

    write(ASSETS / "models/block/elder_altar.json", {
        "parent": "minecraft:block/block", "textures": {"side": f"{NS}:block/elder_altar_side", "top": f"{NS}:block/elder_altar_top", "particle": f"{NS}:block/elder_altar_side"},
        "elements": [box([0, 0, 0], [16, 3, 16], [0, 13, 16, 16]), box([3, 3, 3], [13, 11, 13], [0, 3, 16, 12]), box([0, 11, 0], [16, 16, 16], [0, 0, 16, 5])]})
    write(ASSETS / "blockstates/elder_altar.json", {"variants": {"": {"model": f"{NS}:block/elder_altar"}}})


def data():
    names = [k + "_memory" for k in KINDS] + ["elder_chart", "elder_horn"]
    for name in names:
        write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{name}"}})
        write(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/handheld" if name == "elder_horn" else "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{name}"}})
    write(DATA / f"{NS}/recipe/elder_chart.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [f"{NS}:{k}_memory" for k in KINDS], "result": {"id": f"{NS}:elder_chart"}})
    for bottle in ("potion", "splash_potion", "lingering_potion"):
        def brew(name, item, potion, reagent, out, result):
            write(DATA / f"{NS}/recipe/brewing/{name}.json", {
                "type": "minecraft:brewing", "input": {"item": item, "potion_contents": {"potions": potion}},
                "output": {"components": {"minecraft:potion_contents": {"potion": result}}, "id": out}, "reagent": {"item": reagent}})
        brew(f"{bottle}_elder_sight", f"minecraft:{bottle}", "minecraft:awkward", f"{NS}:ender_amber", f"minecraft:{bottle}", f"{NS}:elder_sight")
    write(DATA / f"{NS}/damage_type/elder_wrath.json", {"exhaustion": 0.1, "message_id": f"{NS}.elder_wrath", "scaling": "never"})
    write(DATA / f"{NS}/{NS}/mount_demands/elder_dragon.json", {"mount": f"{NS}:elder_dragon", "riding": 50, "strength": 45, "toughness": 45, "luck": 25})
    path = ASSETS / "lang/en_us.json"
    lang = json.loads(path.read_text())
    lang.update(TEXTS)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


for k in KINDS:
    memory(k)
chart()
horn()
effect()
altar()
data()
