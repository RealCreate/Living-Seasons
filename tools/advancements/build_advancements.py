#!/usr/bin/env python3
"""Turns list.txt into the game's advancement files and the mod's own deeds.json.

Run from anywhere: python3 tools/advancements/build_advancements.py
Checks: --items FILE...  every item must be in each of these lists (one id per line, one list per Minecraft version)
        --titles FILE    no title may be in this list (one per line), so that we never reuse another pack's names

Every criterion is minecraft:impossible: Deeds.java counts what players do and grants them. That keeps the files the
same on every Minecraft version, and needs no function that runs every tick.
"""
import argparse
import json
import re
import shutil
from pathlib import Path

HERE = Path(__file__).resolve().parent
RES = HERE.parents[1] / "src/main/resources"
OUT = RES / "data/livingseasons/advancement"
XP = {"task": 10, "goal": 50, "challenge": 200}
SKILLS = "woodcutting mining digging farming swords archery toughness fishing husbandry agility luck axes spears maces tridents shields exploration riding enchanting dragoncraft alchemy".split()
OURS = {"livingseasons:leaf_pile", "livingseasons:settlers_banner", "livingseasons:scorched_earth", "livingseasons:dragon_scale", "livingseasons:dragon_wings", "livingseasons:dragon_shard", "livingseasons:dragon_scroll", "livingseasons:elder_scale", "livingseasons:ender_amber", "livingseasons:star_shard", "livingseasons:void_memory", "livingseasons:soul_memory", "livingseasons:elder_chart",
        "livingseasons:elder_horn"} \
    | {f"livingseasons:{kind}_{what}" for kind in "void ember frost bloom sun soul tide".split() for what in ("scale", "shard", "dust")}
MAX_STEPS = 100


def ident(name):
    return name if ":" in name else "minecraft:" + name


def split_count(text):
    m = re.fullmatch(r"(.*?)(?: x (\d+))?", text.strip())
    return m[1].strip(), int(m[2] or 1)


def reward(text):
    out = []
    for part in filter(None, (p.strip() for p in text.split("+"))):
        name, n = split_count(part)
        if name.startswith("skill:"):
            assert name[6:] in SKILLS, name
            out.append({"skill": name[6:], "amount": n})
            continue
        m = re.fullmatch(r"([a-z_:]+)(?:\{([a-z_]+)\})?", name)
        assert m, name
        out.append({"item": ident(m[1]), "amount": n} | ({"with": m[2]} if m[2] else {}))
    return out


def goals(text):
    """A list of goals that all have to be met. Each: the stats that count for it, how many, and in how many steps it shows."""
    parts = [split_count(p) for p in text.split(",")]
    out = []
    for i, (stats, n) in enumerate(parts):
        steps = min(n, MAX_STEPS) if len(parts) == 1 else 1
        out.append({"stats": [s.strip() for s in stats.split("|")], "need": n, "steps": steps, "name": f"{i}_"})
    return out


def read():
    chapters = []
    for number, line in enumerate((HERE / "list.txt").read_text().splitlines(), 1):
        if not line.strip() or line.startswith("#"):
            continue
        cells = [c.strip() for c in line.lstrip("@").split(" | ")]
        if line.startswith("@"):
            key, title, description, icon, background = cells
            chapters.append({"id": key, "title": title, "description": description, "icon": ident(icon), "background": background, "deeds": []})
            continue
        assert len(cells) == 8, f"line {number}: {len(cells)} cells"
        key, parent, icon, frame, title, description, goal, gift = cells
        assert frame in XP, f"line {number}: {frame}"
        deed = {"id": key, "parent": None if parent == "-" else parent, "icon": ident(icon), "frame": frame, "title": title,
                "description": description, "reward": reward(gift)}
        if goal != "chapter":
            deed["goals"] = goals(goal)
        known = {d["id"] for d in chapters[-1]["deeds"]}
        assert key not in known and key != "root", f"line {number}: {key} twice"
        assert parent == "-" or parent in known, f"line {number}: no parent {parent}"
        chapters[-1]["deeds"].append(deed)
    return chapters


def criteria(chapter, deed):
    if "goals" in deed:
        return [f"{g['name']}{i}" for g in deed["goals"] for i in range(1, g["steps"] + 1)]
    return [d["id"] for d in chapter["deeds"] if d is not deed]


def advancement(chapter, deed):
    names = criteria(chapter, deed)
    return {
        "parent": f"livingseasons:{chapter['id']}/{deed['parent'] or 'root'}",
        "display": {"icon": {"id": deed["icon"]}, "title": deed["title"], "description": deed["description"], "frame": deed["frame"]},
        "criteria": {n: {"trigger": "minecraft:impossible"} for n in names},
        "requirements": [[n] for n in names],
        "rewards": {"experience": XP[deed["frame"]]},
    }


def main():
    args = argparse.ArgumentParser()
    args.add_argument("--items", nargs="*", default=[])
    args.add_argument("--titles")
    args = args.parse_args()
    chapters = read()
    deeds = [d for c in chapters for d in c["deeds"]]

    titles = [d["title"] for d in deeds] + [c["title"] for c in chapters]
    assert len(set(titles)) == len(titles), sorted(t for t in titles if titles.count(t) > 1)
    used = {c["icon"] for c in chapters} | {d["icon"] for d in deeds} | {r["item"] for d in deeds for r in d["reward"] if "item" in r}
    for path in args.items:
        have = {ident(i) for i in Path(path).read_text().split()} | OURS
        assert not used - have, f"{path}: no {sorted(used - have)}"
    if args.titles:
        plain = lambda t: re.sub(r"[^a-z0-9]", "", t.lower())
        theirs = {plain(t) for t in Path(args.titles).read_text().splitlines()}
        assert not [t for t in titles if plain(t) in theirs], [t for t in titles if plain(t) in theirs]

    for old in OUT.glob("*"):
        # recipes/ comes from tools/runestones.
        if old.name != "recipes":
            shutil.rmtree(old)
    for c in chapters:
        (OUT / c["id"]).mkdir(parents=True)
        root = {
            "display": {"icon": {"id": c["icon"]}, "title": c["title"], "description": c["description"],
                        "background": f"minecraft:block/{c.pop('background')}", "show_toast": False, "announce_to_chat": False},
            "criteria": {"open": {"trigger": "minecraft:impossible"}},
        }
        (OUT / c["id"] / "root.json").write_text(json.dumps(root, indent="\t") + "\n")
        for d in c["deeds"]:
            (OUT / c["id"] / f"{d['id']}.json").write_text(json.dumps(advancement(c, d), separators=(",", ":")) + "\n")
    (RES / "assets/livingseasons").mkdir(parents=True, exist_ok=True)
    (RES / "livingseasons.deeds.json").write_text(json.dumps(chapters, indent=1) + "\n")
    print(len(chapters), "chapters,", len(deeds), "advancements,", {f: sum(d["frame"] == f for d in deeds) for f in XP})


main()
