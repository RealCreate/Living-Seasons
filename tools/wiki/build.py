#!/usr/bin/env python3
"""Writes the GitHub wiki from docs/guide.

    build.py <output folder>

docs/guide/README.md is the wiki's first page. Its headings and links are the menu, and the text of a link is the name of the
page it leads to. Pages that an earlier run wrote and that are gone now are deleted; pages someone added by hand stay.
Stops with a list of what is wrong when a link or picture leads nowhere, or when the guide leaves something out.
"""
import json
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SITE = "https://github.com/RealCreate/Living-Seasons"
RAW = "https://raw.githubusercontent.com/RealCreate/Living-Seasons/main"
GUIDE = "docs/guide"
HOME = f"{GUIDE}/README.md"
FRONT = "README.md"
LIST = ".made-from-docs"
PICTURES = (".png", ".jpg", ".jpeg", ".gif", ".webp")
# The options of every config file have to be in the guide, except those that only remember a world's version.
CONFIGS = ["config/SeasonsConfig", "skills/SkillsConfig", "carving/RuneConfig", "villagers/VillagerConfig", "band/BandConfig",
           "dragonfight/DragonFightConfig", "dragon/ElderConfig", "bosses/BossConfig", "dragonarmor/DragonConfig", "worldgen/WorldSettings"]
NOT_OPTIONS = {"villageRoom"}
RECIPES = "src/main/resources/data/livingseasons/recipe"
# Recipes that the guide tells in words: dyeing a thing, turning a saddle back, and other bottles of the same potion.
IN_WORDS = re.compile(r".*_dyed|.*_again|(?:splash|lingering)_potion_.*")
LINK = re.compile(r'(\]\()([^)\s]+)(\))|((?:src|href)=")([^"]+)(")')

problems = []


def read(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as f:
        return f.read()


def without_code(text):
    return re.sub(r"```.*?```", "", text, flags=re.S)


def anchors(text):
    """The ids GitHub gives to headings."""
    found = set(re.findall(r'(?:id|name)="([^"]+)"', text))
    for heading in re.findall(r"^#+ (.*)$", without_code(text), re.M):
        heading = re.sub(r"\[([^]]*)\]\([^)]*\)", r"\1", re.sub(r"[`*]|<[^>]+>", "", heading)).strip().lower()
        base = slug = re.sub(r"[^\w\- ]", "", heading).replace(" ", "-")
        n = 0
        while slug in found:
            n += 1
            slug = f"{base}-{n}"
        found.add(slug)
    return found


def menu():
    """[(heading, [(name, file)])] from the first page."""
    out = []
    for line in read(HOME).splitlines():
        if line.startswith("## "):
            out.append((line[3:], []))
        link = re.match(r"- \*\*\[([^]]+)\]\(([^)]+)\)\*\*", line)
        if link:
            out[-1][1].append((link[1], os.path.normpath(os.path.join(GUIDE, link[2]))))
    return out


def address(name):
    return re.sub(r"[^\w-]", "", name.replace(" ", "-"))


def convert(path, pages):
    text = read(path)

    names = {page: file for file, page in pages.items()}

    def target(link):
        wiki = re.fullmatch(re.escape(f"{SITE}/wiki") + r"(?:/([\w-]+))?(?:#(.+))?", link)
        if wiki:
            file = names.get(wiki[1] or "Home")
            if not file or wiki[2] and wiki[2] not in anchors(read(file)):
                problems.append(f"{path}: {link} is not in the wiki")
        if re.match(r"[a-z]+:", link):
            return link
        # Links to the repository's own pages, which only GitHub knows.
        site = re.match(r"(?:\.\./)+((?:releases|issues)\b.*)", link)
        if site:
            return f"{SITE}/{site[1]}"
        file, _, anchor = link.partition("#")
        file = os.path.normpath(os.path.join(os.path.dirname(path), file)) if file else path
        if not os.path.exists(os.path.join(ROOT, file)):
            problems.append(f"{path}: {link} leads nowhere")
            return link
        if anchor and file.endswith(".md") and anchor not in anchors(read(file)):
            problems.append(f"{path}: {link} leads to a heading that is not there")
        if file == path and anchor:
            return "#" + anchor
        if file.endswith(PICTURES):
            return f"{RAW}/{file}"
        kind = "tree" if os.path.isdir(os.path.join(ROOT, file)) else "blob"
        page = f"{SITE}/wiki/{pages[file]}" if file in pages else f"{SITE}/{kind}/main/{file}"
        return page + ("#" + anchor if anchor else "")

    def swap(m):
        return m[1] + target(m[2]) + m[3] if m[1] else m[4] + target(m[5]) + m[6]

    # Code blocks stay as they are.
    parts = re.split(r"(```.*?```)", text, flags=re.S)
    text = "".join(p if p.startswith("```") else LINK.sub(swap, p) for p in parts)
    # The wiki shows the name of the page above it, and has its menu beside it.
    text = re.sub(r"\A(<!--.*?-->\n)?(\[← Back.*\n)?\s*# .*\n+", "", text)
    return text


def check_complete(texts):
    guide = "\n".join(texts)
    for config in CONFIGS:
        code = read(f"src/main/java/net/livingseasons/{config}.java")
        for option in re.findall(r"^\tpublic (?!static|final|record|class)[^()=;]*?(\w+)\s*(?:=|;)", code, re.M):
            if option not in NOT_OPTIONS and not option.endswith("Shapes") and f"`{option}`" not in guide:
                problems.append(f"the option {option} ({config}) is not in the guide, see {GUIDE}/settings.md")
    names = json.loads(read("src/main/resources/assets/livingseasons/lang/en_us.json"))
    biomes = read(f"{GUIDE}/biomes.md")
    for key, name in names.items():
        if re.fullmatch(r"biome\.livingseasons\.\w+", key) and name not in biomes:
            problems.append(f"the biome {name} is not in {GUIDE}/biomes.md")
    recipes = read(f"{GUIDE}/recipes.md")
    for _, _, files in os.walk(os.path.join(ROOT, RECIPES)):
        for name in sorted(f.removesuffix(".json") for f in files):
            if not IN_WORDS.fullmatch(name) and f"/recipes/{name}.png" not in recipes:
                problems.append(f"the recipe {name} is not in {GUIDE}/recipes.md, with its picture docs/pictures/recipes/{name}.png")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    out = sys.argv[1]
    sections = menu()
    pages = {HOME: "Home"}
    for _, links in sections:
        for name, file in links:
            pages[file] = address(name)
    for file in sorted(os.listdir(os.path.join(ROOT, GUIDE))):
        if f"{GUIDE}/{file}" not in pages:
            problems.append(f"{GUIDE}/{file} has no line in {HOME}")

    wiki = {f"{page}.md": convert(file, pages) for file, page in pages.items()}
    convert(FRONT, pages)       # only to check its links
    history = f"{pages['CHANGELOG.md']}.md"
    wiki[history] = wiki[history][wiki[history].index("## "):]
    wiki["_Sidebar.md"] = f"**[Living Seasons]({SITE}/wiki)**\n\n" + "\n".join(
        f"**{heading}**\n\n" + "".join(f"- [{name}]({SITE}/wiki/{pages[file]})\n" for name, file in links) for heading, links in sections)
    wiki["_Footer.md"] = f"[Download]({SITE}/releases/latest) · [Front page]({SITE}) · [Report a bug]({SITE}/issues)\n"
    check_complete([read(f) for f in pages if f.startswith(GUIDE)])
    if problems:
        sys.exit("\n".join(problems))

    os.makedirs(out, exist_ok=True)
    made = os.path.join(out, LIST)
    if os.path.exists(made):
        with open(made, encoding="utf-8") as f:
            for old in f.read().split("\n"):
                if old and old not in wiki and os.path.basename(old) == old and os.path.exists(os.path.join(out, old)):
                    os.remove(os.path.join(out, old))
    for name, text in wiki.items():
        with open(os.path.join(out, name), "w", encoding="utf-8") as f:
            f.write(text)
    with open(made, "w", encoding="utf-8") as f:
        f.write("\n".join(sorted(wiki)) + "\n")
    print(f"{len(wiki)} pages")


if __name__ == "__main__":
    main()
