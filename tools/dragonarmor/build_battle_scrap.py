#!/usr/bin/env python3
"""Draws battle scrap, a bent piece of netherite plate with a glowing cut, and writes its model. Run it from anywhere."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "boss"))
from build_items import ASSETS, Icon, write  # noqa: E402

PLATE = ("2a2226", "3d3338", "5a4c52", "8a7a80")

i = Icon("battle_scrap")
i.line((3.5, 11.5), (11.5, 4.5), 6, PLATE, 4.4)
i.line((9, 11), (13, 12.5), 3, PLATE, 1.6)
i.dots("ffb02e", (5, 11), (6, 10), (7, 9), (8, 7), (9, 6)).dots("fff0a0", (7, 8), (8, 8)).dots("ff7a18", (4, 12), (10, 5))
i.dots("c9bbd8", (10, 3), (11, 3), (3, 9), (4, 8))
i.save()
write(ASSETS / "items/battle_scrap.json", {"model": {"type": "minecraft:model", "model": "livingseasons:item/battle_scrap"}})
write(ASSETS / "models/item/battle_scrap.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "livingseasons:item/battle_scrap"}})
