#!/usr/bin/env python3
"""Estimates how many hours of play the big steps of the progression take, before and after the balance of 1.55.0.

The numbers of the mod are copied from RuneConfig, Leveling, Fights, Skills, ElderConfig and DragonConfig. What a player does in an
hour is a guess, written down in PLAY. It is one player who explores and fights, without mob farms. So read the results as
"about 10 hours" against "about 40 hours", not as exact times.

Run: python3 tools/balance/estimate.py
"""
PLAY = dict(
    kills=40,       # monsters an hour, over everything one does
    chests=8,       # treasure chests an hour
    damage=70,      # damage that gets through the armor in an hour
    wanted=0.4,     # share of found runes that one has a use for; the rest is ground to dust, three for one
)
# (hours played, blocks from the start where one mostly is by then)
JOURNEY = [(0, 0), (4, 800), (10, 2800), (20, 5000), (35, 9000), (60, 15000), (100, 25000), (150, 36000)]
STEPS = [(1, 0, 1), (5, 0, 2), (12, 0, 3), (25, 0, 4), (40, 0, 5), (50, 1, 1), (62, 1, 2), (75, 1, 3), (88, 1, 4), (100, 1, 5)]

OLD = dict(name="before", start=lambda n: 600 + 400 * (n - 1) + 25 * n * (n - 1), chest=(0.45, 0.05), monster=(0.03, 0.004),
           greater=(5, 3), lesson=0.0, tough=2, brew=75, elder=(8, 2, 6))
NEW = dict(name="after", start=lambda n: 800 + 800 * (n - 1) + 50 * n * (n - 1), chest=(0.6, 0.07), monster=(0.04, 0.006),
           greater=(3, 2), lesson=0.1, tough=3, brew=60, elder=(16, 4, 4))


def total(level):
    return 0.6 * (level - 1) ** 2.5


def level_of(xp):
    return min(100, int((xp / 0.6) ** 0.4) + 1)


def place(hour):
    for (h0, d0), (h1, d1) in zip(JOURNEY, JOURNEY[1:]):
        if hour < h1:
            return d0 + (d1 - d0) * (hour - h0) / (h1 - h0)
    return JOURNEY[-1][1]


def play(c, hours=400):
    """Hours until each milestone, in steps of a quarter of an hour."""
    out, dt = {}, 0.25
    weapon = tough = ench = 0.0
    runes = [0.0, 0.0]
    found = [0.0, 0.0]
    hour = 0.0

    def reach(name, done):
        if done and name not in out:
            out[name] = hour

    while hour < hours:
        hour += dt
        danger = sum(place(hour) >= c["start"](n) for n in range(1, 21))
        kills = PLAY["kills"] / (1 + 0.04 * danger) * dt
        learn = 1 + c["lesson"] * danger
        weapon += 10 * kills * learn
        tough += c["tough"] * PLAY["damage"] * learn * dt
        n = PLAY["chests"] * dt * (c["chest"][0] + c["chest"][1] * danger) + kills * (c["monster"][0] + c["monster"][1] * danger)
        first, pace = c["greater"]
        share = 0 if danger < first else min(0.9, 0.15 * (1 + (danger - first) / pace))
        for i, part in enumerate((n * (1 - share), n * share)):
            found[i] += part
            runes[i] += part * (PLAY["wanted"] + (1 - PLAY["wanted"]) / 3)
        ench += 20 * n
        # Carves whole enchantments up to the highest step that is open, on one piece of gear after another.
        opened = [i for i, s in enumerate(STEPS) if level_of(ench) >= s[0]]
        for kind in (0, 1):
            row = [i for i in opened if STEPS[i][1] == kind]
            cost = sum(STEPS[i][2] for i in row)
            while row and runes[kind] >= cost:
                runes[kind] -= cost
                ench += sum(60 * (i + 1) if i < 5 else 400 * (i - 4) for i in row)
        reach("Greater runes begin", danger >= first)
        reach("50 runes found", sum(found) >= 50)
        reach("Runes to III (Enchanting 12)", level_of(ench) >= 12)
        reach("Runes to V (Enchanting 40)", level_of(ench) >= 40)
        reach("Runes to X (Enchanting 100)", level_of(ench) >= 100)
        reach("Strength 30", level_of(weapon) >= 30)
        reach("Toughness 30", level_of(tough) >= 30)
        reach("End portal opens", level_of(weapon) >= 30 and level_of(tough) >= 30 and level_of(ench) >= 20)
        reach("Elder dragon lets you ride", level_of(weapon) >= 45 and level_of(tough) >= 45)
    return out


def main():
    results = [play(OLD), play(NEW)]
    names = list(dict.fromkeys(n for r in results for n in r))
    print(f"{'Hours of play until':38}{'before':>8}{'after':>8}")
    for n in names:
        print(f"{n:38}" + "".join(f"{r[n]:8.0f}" if n in r else f"{'-':>8}" for r in results))
    # A batch of three bottles taken all the way: awkward 12, effect 36, stronger 30, splash 18, lingering 60.
    print("\nBrewing for the Potion of Elder Sight, four stands side by side")
    for c in (OLD, NEW):
        batches = total(c["brew"]) / 156
        print(f"  {c['name']:7} Alchemy {c['brew']}: {batches:4.0f} batches, {batches * 5 * 20 / 4 / 3600 + batches / 60:4.1f} hours")
    print("\nElder scales for a whole set of armor (64), and ender amber for it")
    for c in (OLD, NEW):
        win, brush, glue = c["elder"]
        print(f"  {c['name']:7} {(64 - win) / brush / 2:4.1f} hours of brushing, {4 * (4 + 10 + glue)} amber")
    print("\nWhere each danger level begins, in blocks from the start")
    for n in (1, 2, 3, 4, 5, 7, 10, 15, 20):
        old = f"{OLD['start'](n):6.0f}{'from the start' if n <= 2 else format(OLD['start'](n) / 8, '.0f'):>16}"
        print(f"  {n:2}  before{old}   after{NEW['start'](n):6.0f}{'from the start' if n <= 2 else format(NEW['start'](n - 2) / 2, '.0f'):>16}   (Overworld, Nether)")


if __name__ == "__main__":
    main()
