#!/usr/bin/env python3
"""Cuts the real recordings into the sounds of the game. game_sounds.py <folder with recordings, named by Freesound id>
Writes the .ogg files and their part of sounds.json. Who recorded what is in sounds/wild/CREDITS.txt, which this writes too."""
import functools
import json
import subprocess
import sys
from pathlib import Path

import numpy as np

RATE = 44100
RAW = Path(sys.argv[1])
ASSETS = Path(__file__).parents[2] / "src/main/resources/assets/livingseasons"
CREDITS = {104655: ("dobroide", "CC BY 4.0"), 269223: ("dobroide", "CC BY 4.0"), 519596: ("Nivatius", "CC0"), 519599: ("Nivatius", "CC0"),
    164882: ("timsc", "CC0"), 570988: ("TRP", "CC0"), 528191: ("fthgurdy", "CC0"), 528177: ("fthgurdy", "CC0"), 570301: ("ffdown", "CC0"), 517482: ("Artemis_R_Swann", "CC0"),
    372219: ("BeeProductive", "CC0"), 418425: ("naturenotesuk", "CC0"), 427402: ("naturenotesuk", "CC0"), 407490: ("mike_stranks", "CC0"), 101344: ("raoul_slayer", "CC0"),
    203593: ("raoul_slayer", "CC0"), 181357: ("chris_dagorne", "CC0"), 181358: ("chris_dagorne", "CC0"), 393804: ("emanuele.caro", "CC0"),
    389404: ("BeeProductive", "CC0"), 429156: ("isbeorn", "CC0"), 607242: ("D4XX", "CC0"), 332851: ("Travesia_Sonora", "CC0"), 189530: ("tinga", "CC0"), 189523: ("tinga", "CC0"), 189532: ("tinga", "CC0"),
    567130: ("TRP", "CC0"), 616983: ("TRP", "CC0"), 574287: ("TRP", "CC0"), 467956: ("JPBILLINGSLEYJR", "CC0"), 574280: ("TRP", "CC0"), 423346: ("Kinoton", "CC0"),
    486554: ("gleith", "CC0"), 545415: ("Vortichez", "CC BY 4.0"), 150861: ("al.barbosa", "CC0"), 150873: ("al.barbosa", "CC0"), 337999: ("wjoojoo", "CC BY 4.0"), 385797: ("geraldfiebig", "CC0"),
    499564: ("felix.blume", "CC0"), 176281: ("AnemoneBlondie", "CC0"), 176282: ("AnemoneBlondie", "CC0"), 479588: ("craigsmith", "CC0"),
    437933: ("craigsmith", "CC0"), 511430: ("iwanPlays", "CC0"), 23142: ("stackpool", "CC0"), 196123: ("Yuval", "CC0"), 579416: ("noetzli", "CC0"), 407489: ("mike_stranks", "CC0"),
    572954: ("DrinkingWindGames", "CC BY 4.0"), 223697: ("PerMagnusLindborg", "CC0"), 574430: ("TRP", "CC0"), 539299: ("Garuda1982", "CC BY 4.0"), 271367: ("klankbeeld", "CC BY 4.0"),
    65264: ("dobroide", "CC BY 4.0"), 15025: ("reinsamba", "CC BY 4.0"), 61510: ("visionari1", "CC0"),
    399609: ("alanmcki", "CC BY 4.0"), 343682: ("MBARI_MARS", "CC BY 4.0"), 437947: ("craigsmith", "CC0"), 482850: ("craigsmith", "CC0"), 161691: ("felix.blume", "CC0"), 198937: ("mikewest", "CC0"),
    103117: ("geronimo83", "CC0"), 35142: ("roubignolle", "CC BY 4.0"), 34684: ("roubignolle", "CC BY 4.0"), 35143: ("roubignolle", "CC BY 4.0"), 458902: ("eardeer", "CC BY 4.0"), 405211: ("felix.blume", "CC0"),
    270383: ("stratcat322", "CC0"), 344820: ("YleArkisto", "CC BY 4.0"), 535810: ("Breviceps", "CC0"), 157763: ("felix.blume", "CC0"), 170483: ("felix.blume", "CC0"), 437099: ("craigsmith", "CC0"), 475483: ("o_ciz", "CC0"),
    386396: ("BeeProductive", "CC0"), 400860: ("InspectorJ", "CC BY 4.0"), 376669: ("felix.blume", "CC0"), 163115: ("agarwalkunal", "CC0"), 520484: ("Sheyvan", "CC0"), 59186: ("dobroide", "CC BY 4.0"),
    437968: ("craigsmith", "CC0"), 350753: ("CCCanary", "CC0"), 556136: ("Walking.With.Microphones", "CC BY 4.0"), 428146: ("naturenotesuk", "CC0"), 626987: ("klankbeeld", "CC BY 4.0"), 459676: ("Karola3206", "CC0"),
    556236: ("Walking.With.Microphones", "CC BY 4.0"), 64063: ("Benboncan", "CC BY 4.0"), 389304: ("AlanCat", "CC0"), 527390: ("TEDAgame", "CC0"), 616622: ("TRP", "CC0"), 570989: ("TRP", "CC0"), 571212: ("TRP", "CC0"),
    156416: ("reinsamba", "CC BY 4.0"), 243496: ("YleArkisto", "CC BY 4.0"), 425241: ("Garuda1982", "CC0"), 612679: ("Foleyhaven", "CC0"), 620079: ("Foleyhaven", "CC0"), 624338: ("Foleyhaven", "CC0"),
    352698: ("Jofae", "CC0"), 233173: ("JarredGibb", "CC0")}
# name: (loudness, how far it carries in blocks, low cut, high cut, speed, [(recording, from, to)])
SOUNDS = {
    "deer.roar": (.9, 80, 90, 5000, 1, [(104655, .35, 2.9), (104655, 6.7, 8.7), (104655, 18.5, 21.1)]),
    "deer.bark": (.7, 40, 250, 6000, 1, [(203593, 11.5, 11.95), (203593, 17.3, 17.85), (203593, 3.1, 3.6), (203593, 8.0, 8.5)]),
    "bear.growl": (.75, 16, 60, 7000, 1, [(519596, .9, 1.8), (519596, 4.1, 5.0), (519596, 7.9, 8.7)]),
    "bear.roar": (.95, 32, 50, 7000, 1, [(519599, 9, 11.6)]),
    "bear.snore": (.4, 12, 50, 2600, .6, [(519596, .9, 1.75), (519596, 7.9, 8.6)]),
    "squirrel.chatter": (.45, 24, 1500, 11000, 1, [(164882, 20.3, 21.7), (164882, 13.5, 15.9), (164882, .9, 2.1), (164882, 24.4, 25.9)]),
    "squirrel.eat": (.3, 10, 2500, 11500, 1, [(570988, 1, 2.1), (570988, 2.1, 3.2)]),
    "hedgehog.snuffle": (.4, 10, 700, 11000, 1, [(528191, .3, 2.3), (528191, 2.4, 4.4)]),
    "hedgehog.huff": (.55, 12, 500, 11000, 1, [(528177, .55, 1.75)]),
    "robin.sing": (.5, 32, 1700, 11500, 1, [(372219, 21.3, 23.5), (372219, 13.6, 16.6), (372219, 47, 50.6), (372219, 9.1, 11.4), (418425, 10.1, 11.8), (418425, 5.5, 8.6)]),
    "blue_tit.sing": (.45, 32, 2300, 11500, 1, [(427402, 12.8, 14.5), (427402, 6.8, 8.4), (427402, .7, 2.1), (427402, 22, 23.8), (517482, .5, 2.2), (517482, 6.8, 8.0)]),
    "bullfinch.sing": (.4, 28, 1700, 6000, 1, [(181358, 1.0, 1.8), (181358, 5.0, 5.45), (181358, 14.3, 15.2), (181358, 17.2, 17.7)]),
    "swallow.sing": (.4, 28, 1700, 11000, 1, [(393804, 2.7, 8.1), (393804, 9.5, 13.8), (393804, 18.4, 22.3)]),
    "great_tit.sing": (.4, 28, 2300, 10000, 1, [(389404, 14.6, 17.6), (389404, 26.2, 28.95), (429156, 0, 1.6), (607242, 0, 1.95)]),
    "chaffinch.sing": (.45, 28, 1700, 11000, 1, [(332851, .05, 2.4), (332851, 9.8, 12.1), (332851, 19.2, 21.5)]),
    "blackbird.sing": (.45, 28, 1100, 10000, 1, [(189530, 0, 1.7), (189523, 0, 2.55), (189532, 0, 1.7)]),
    "goldfinch.sing": (.4, 28, 2000, 11000, 1, [(616983, .05, 1.55), (616983, 10.9, 14.3), (616983, 23.8, 26.8), (567130, 4.1, 5.0)]),
    "cardinal.sing": (.4, 28, 1300, 10000, 1, [(574287, 1.0, 5.1), (574287, 7.5, 11.6), (467956, 9.7, 13.1), (467956, 17.3, 20.8)]),
    "sparrow.sing": (.35, 28, 1500, 11000, 1, [(574280, 2.0, 5.3), (574280, 9.7, 13.2), (574280, 16.7, 19.6)]),
    "canada_goose.honk": (.6, 90, 250, 8000, 1, [(423346, 3.4, 4.9), (423346, 5.5, 7.1), (423346, 7.6, 9.4), (423346, 1.3, 2.5)]),
    "goose.honk": (.7, 90, 350, 9000, 1, [(407490, 7.4, 8.9), (407490, 8.9, 10.4), (407490, 10.4, 11.9), (407490, 5.6, 6.7)]),
    "barn_owl.screech": (.6, 48, 700, 11500, 1, [(101344, 8.7, 10.1), (101344, 17.7, 19.0), (101344, 23.6, 24.9), (101344, 97.9, 99.2)]),
    "barn_owl.call": (.45, 32, 900, 9000, 1, [(181357, 23.6, 24.4), (181357, 52.0, 52.6), (181357, 58.0, 58.6), (181357, 40.4, 41.1)]),
    "stork.clatter": (.75, 56, 450, 10000, 1, [(269223, 5, 7.4), (269223, 8, 10.4)]),
    "moose.call": (.85, 72, 70, 6000, .92, [(486554, .85, 2.1), (486554, 2.65, 3.6), (486554, 4.1, 5.5)]),
    "moose.grunt": (.6, 24, 70, 5000, .9, [(486554, 13.3, 14.1), (486554, 6.45, 7.2)]),
    "penguin.trumpet": (.6, 40, 200, 8000, .82, [(545415, 2.1, 3.42), (545415, 4.62, 5.75), (545415, 3.42, 4.0)]),  # African penguins, slowed down for the big ones
    "penguin.call": (.55, 36, 300, 10000, 1, [(150873, 2.0, 3.1), (150873, 3.35, 4.45), (150873, 4.75, 5.75), (150861, 14.75, 15.25), (150861, 16.6, 17.05), (150861, 20.4, 20.9)]),
    "rockhopper.call": (.55, 36, 300, 9000, 1.05, [(337999, 15.0, 16.0), (337999, 16.0, 17.0), (337999, 11.7, 12.15)]),
    "puffin.call": (.45, 28, 250, 8000, .66, [(385797, 1.2, 2.7), (385797, 3.1, 4.6), (385797, 6.3, 7.1)]),  # a shearwater, slowed down to the growl of a puffin
    "seal.bark": (.7, 48, 120, 8000, .95, [(499564, .12, 1.2), (499564, 2.0, 2.65), (499564, 3.5, 4.3), (499564, 7.35, 8.0)]),
    "seal.wail": (.45, 24, 200, 7000, 1, [(176282, 6.65, 7.3), (176282, 8.95, 9.6), (176282, 11.0, 12.3), (176281, 7.5, 8.3), (176281, 9.45, 10.25), (176281, 11.55, 12.6)]),
    "snowy_owl.hoot": (.6, 64, 130, 2500, .84, [(479588, 2.6, 5.05), (479588, 6.6, 9.0)]),
    "crocodile.growl": (.85, 48, 40, 4000, 1, [(437933, 8.3, 10.9), (437933, 15.1, 18.2), (437933, 23.1, 25.6), (437933, 25.7, 28.5)]),
    "crocodile.hiss": (.5, 20, 250, 7000, .66, [(539299, 1.7, 3.0), (539299, 2.0, 3.0)]),  # a swan, slowed down
    "crocodile.chirp": (.45, 24, 300, 7000, 1, [(511430, .42, .64), (511430, .68, 1.18), (511430, 2.26, 3.04), (511430, 3.48, 4.08)]),
    "otter.call": (.35, 28, 1200, 11000, .85, [(23142, 16.85, 17.6), (23142, 20.7, 21.4), (23142, 11.4, 12.4), (23142, 17.65, 18.4), (23142, 24.3, 25.5)]),
    "beaver.gnaw": (.55, 16, 200, 9000, 1, [(196123, .4, 2.2), (196123, 7.4, 8.1), (196123, 21.8, 23.2), (196123, 28.7, 29.6)]),  # a horse that chews bark
    "duck.quack": (.5, 36, 250, 9000, 1, [(579416, .4, .64), (579416, .88, 1.55), (579416, 1.32, 2.05), (579416, .4, 2.6)]),
    "duck.whistle": (.4, 32, 700, 9000, 1.3, [(407489, 4.3, 6.3), (407489, 17.0, 19.0), (407489, 19.4, 21.6)]),  # shelducks, a little faster
    "duckling.peep": (.35, 16, 1500, 11000, 1, [(572954, 1.14, 2.3), (572954, 22.48, 23.3), (572954, 20.8, 21.6), (572954, 8.3, 9.6)]),
    "swan.trumpet": (.65, 72, 350, 8000, 1, [(223697, 1.5, 2.9), (223697, .22, 1.02), (223697, 6.1, 7.95), (574430, 24.0, 24.7), (574430, 35.1, 35.8)]),
    "swan.hiss": (.5, 20, 350, 11000, 1, [(539299, 1.6, 3.1), (539299, 8.2, 9.7), (539299, 14.5, 16.5)]),
    "swan.wings": (.4, 32, 250, 5000, 1, [(271367, 7.1, 9.0), (271367, 9.0, 10.9)]),
    "heron.croak": (.65, 56, 300, 8000, 1, [(65264, 1.05, 2.0), (65264, 2.86, 3.7), (65264, 3.9, 4.35), (65264, 4.7, 5.2), (15025, .02, .5)]),
    "kingfisher.call": (.45, 40, 500, 11000, 1.7, [(61510, 3.0, 5.6), (61510, 7.6, 9.4), (61510, 10.2, 12.4)]),  # a kookaburra, the largest kingfisher, faster
    "humpback.song": (.8, 96, 120, 4000, .9, [(399609, .9, 3.7), (399609, 10.5, 13.6), (399609, 37.6, 40.4), (399609, 65.1, 70.6), (399609, 75.9, 79.0), (399609, 21.3, 24.6), (399609, 27.4, 31.0)]),
    "blue_whale.song": (.9, 112, 45, 2500, .8, [(343682, 3.3, 8.0), (343682, 13.8, 18.5), (343682, 24.3, 29.1)]),
    "sperm_whale.click": (.7, 64, 90, 7000, .55, [(437947, 6.4, 8.3), (437947, 8.85, 10.0), (437947, 9.95, 11.9)]),  # the clicks of a dolphin, slowed down
    "orca.call": (.55, 72, 350, 9000, .62, [(161691, 12.2, 13.5), (161691, 8.85, 9.85), (161691, 11.15, 12.3)]),  # the calls of dolphins, slowed down
    "orca.blow": (.6, 40, 60, 9000, .9, [(198937, 15.0, 16.7), (198937, 64.4, 65.85), (198937, 108.85, 110.3)]),
    "whale.blow": (.9, 72, 40, 7000, .55, [(198937, 15.0, 16.7), (198937, 64.4, 65.85), (198937, 108.85, 110.3)]),  # the breath of an orca, slowed down for the great whales
    "whale.splash": (.9, 72, 50, 9000, .8, [(482850, 4.9, 7.1), (482850, 9.3, 12.2)]),
    "elephant.trumpet": (.95, 96, 150, 9000, 1, [(103117, 47.7, 51.3), (103117, 68.9, 70.4), (103117, 95.0, 96.3), (103117, 89.9, 91.5)]),
    "elephant.rumble": (.7, 48, 50, 4000, .8, [(35142, 3.1, 6.8), (35142, 8.3, 10.5), (35142, 10.8, 14.3)]),
    "elephant.spray": (.5, 20, 250, 9000, .7, [(34684, .2, 1.1)]),
    "giraffe.snort": (.4, 20, 120, 7000, .7, [(437099, 9.95, 10.4), (437099, 25.25, 25.9)]),  # a horse, slowed down: giraffes hardly ever make a sound
    "giraffe.eat": (.35, 12, 1200, 10000, 1, [(35143, 60.9, 62.8), (35143, 63.0, 65.2)]),
    "zebra.bark": (.6, 64, 350, 8000, 1.45, [(157763, 3.7, 5.2), (170483, 2.5, 3.9), (157763, 5.5, 7.6), (170483, 8.3, 10.3)]),  # donkeys, a little faster
    "zebra.snort": (.45, 24, 200, 9000, 1.05, [(437099, 50.7, 51.9), (437099, 45.5, 47.3), (475483, 0, .6)]),
    "lion.roar": (1.0, 112, 60, 6000, .95, [(458902, 14.3, 17.3), (458902, 9.8, 12.1), (458902, 18.6, 22.2), (405211, 10.2, 14.3)]),
    "lion.growl": (.65, 20, 70, 6000, 1, [(270383, .4, 2.2), (270383, 3.4, 4.4), (344820, 12.4, 13.9), (344820, 50.9, 52.4)]),
    "rhino.call": (.5, 28, 200, 8000, .85, [(535810, 0, .8), (535810, 1.15, 1.85), (535810, 2.1, 3.1), (535810, 4.15, 5.0)]),
    "rhino.snort": (.65, 28, 90, 6000, .55, [(475483, 0, .6), (437099, 50.7, 51.9)]),  # a horse, slowed down
    "flamingo.honk": (.45, 40, 400, 9000, 1, [(386396, 5.0, 5.9), (386396, 7.3, 10.1), (386396, 10.4, 13.3), (400860, 10.1, 12.6), (400860, 12.4, 14.1)]),
    "toucan.call": (.45, 48, 700, 9000, 1, [(376669, 2.6, 3.6), (376669, 22.0, 23.1), (376669, 51.2, 52.2), (376669, 61.3, 62.4), (163115, 12.0, 13.2), (163115, 31.1, 32.2)]),
    "peacock.scream": (.6, 72, 500, 9000, 1, [(520484, 4.4, 6.4), (520484, 10.8, 12.9), (520484, 16.8, 18.5), (59186, .25, 1.4), (59186, 1.75, 3.0)]),
    "peacock.rattle": (.3, 12, 2200, 11000, 1.35, [(570301, 3.9, 4.6), (570301, 1.2, 2.0)]),  # dry leaves
    "eagle.call": (.6, 96, 900, 10000, 1, [(350753, 5.4, 6.6), (350753, 7.35, 8.8), (437968, 16.65, 18.5), (437968, 6.5, 7.45), (437968, 20.05, 21.0), (437968, 21.5, 22.55)]),
    "woodpecker.drum": (.75, 80, 250, 9000, 1, [(556136, 3.42, 4.15), (556136, 17.82, 18.6), (556136, 112.92, 113.7), (556136, 121.27, 122.0), (428146, 2.47, 3.15)]),
    "woodpecker.tap": (.45, 32, 250, 9000, 1, [(389304, .82, 2.35), (389304, 6.77, 8.2)]),
    "woodpecker.call": (.45, 48, 900, 11000, 1, [(626987, 1.6, 1.85), (626987, 2.45, 2.75), (64063, .2, 2.4), (556236, 1.0, 1.65), (556236, 4.55, 5.25), (459676, 1.7, 3.3)]),
    "badger.growl": (.5, 20, 110, 7000, 1.55, [(519596, .9, 1.8), (519596, 4.1, 5.0), (519596, 7.9, 8.7)]),  # a bear, faster
    "badger.snuffle": (.35, 12, 200, 9000, .85, [(571212, 15.7, 16.7), (571212, 22.05, 23.0), (571212, 21.1, 21.8)]),  # a raccoon, slowed down
    "badger.eat": (.35, 12, 200, 10000, 1, [(527390, 6.05, 8.2), (527390, 14.15, 15.9), (527390, 9.65, 11.35)]),
    "raccoon.chitter": (.45, 32, 300, 10000, 1, [(570989, 71.65, 73.7), (570989, 7.55, 8.2), (570989, 14.3, 15.3), (616622, .75, 1.8), (616622, 43.1, 44.1), (616622, 36.3, 37.4)]),
    "raccoon.hiss": (.5, 20, 300, 11000, 1, [(571212, 54.95, 55.8), (616622, 26.95, 27.55)]),
    "lynx.growl": (.65, 32, 90, 7000, 1, [(243496, 21.9, 25.0), (243496, 50.15, 53.4), (243496, 83.8, 87.0), (243496, 128.8, 131.9)]),
    "lynx.call": (.5, 48, 250, 8000, .82, [(156416, 12.25, 12.95), (156416, 13.35, 13.95), (156416, 16.05, 16.7), (156416, 4.5, 5.2)]),  # a wildcat, slowed down
    "boar.grunt": (.6, 28, 70, 7000, .9, [(612679, .2, 1.3), (620079, .5, 1.5), (620079, 13.9, 14.5), (620079, 9.0, 9.55), (624338, 3.3, 4.7), (624338, 10.75, 11.3), (233173, .7, 1.45)]),
    "boar.squeal": (.7, 48, 150, 9000, .95, [(425241, 3.0, 5.0), (352698, .05, 1.9), (352698, 1.9, 3.75)]),
    "boarlet.squeak": (.4, 20, 300, 10000, 1.5, [(425241, 13.3, 13.8), (624338, 16.55, 16.95), (620079, 5.1, 5.4), (620079, 2.65, 3.15)]),
    "leaves": (.3, 12, 1500, 11000, 1, [(570301, 3.9, 4.6), (570301, 1.2, 2.0)]),
}


NOISY = {399609}


@functools.cache
def quiet(i):
    """A noisy recording, cleaned as a whole."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(RAW / str(i)), "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    return clean(np.frombuffer(raw, np.float32).astype(float)).astype(np.float32).tobytes()


def clean(x, strong=1.7, n=2048):
    """Takes away the steady noise of ships and the sea: only what stands out from the rest of the recording stays."""
    h, w, p = n // 4, np.hanning(n + 1)[:n], np.pad(x, (n, n))
    s = np.array([np.fft.rfft(p[k:k + n] * w) for k in range(0, len(p) - n, h)])
    a = np.apply_along_axis(lambda v: np.convolve(v, np.ones(9) / 9, "same"), 0, np.abs(s))
    g = np.clip((a / (np.percentile(a, 40, axis=0) * strong + 1e-9)) ** 2 - .25, 0, 1)
    s *= np.apply_along_axis(lambda v: np.convolve(v, np.ones(3) / 3, "same"), 1, g)
    o = np.zeros(len(p))
    for i, v in enumerate(s):
        o[i * h:i * h + n] += np.fft.irfft(v) * w
    return o[n:n + len(x)] / 1.5


def cut(i, a, b, low, high, speed):
    f = f"aresample={RATE},highpass=f={low}:p=2,highpass=f={low}:p=2,lowpass=f={high},afftdn=nr=18:nt=w"
    if speed != 1:
        f += f",asetrate={int(RATE * speed)},aresample={RATE}"
    # A little before it goes along, so that the filters know the background.
    lead = min(a, .5)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(a - lead), "-to", str(b), *(["-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-"] if i in NOISY else ["-i", str(RAW / str(i))]), "-ac", "1", "-af", f, "-f", "f32le", "-"], input=quiet(i) if i in NOISY else None, capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).copy()[int(lead / speed * RATE):]
    x /= max(1e-6, np.percentile(np.abs(x), 99.95))
    n, m = min(int(.03 * RATE), len(x) // 5), min(int(.2 * RATE), len(x) // 3)
    x[:n] *= np.linspace(0, 1, n)
    x[-m:] *= np.linspace(1, 0, m) ** 1.5
    return np.tanh(np.clip(x, -1.3, 1.3)) * .95


out, entries = ASSETS / "sounds/wild", {}
out.mkdir(parents=True, exist_ok=True)
for name, (loud, far, low, high, speed, cuts) in SOUNDS.items():
    files = []
    for k, (i, a, b) in enumerate(cuts):
        file = name.replace(".", "_") + (str(k + 1) if len(cuts) > 1 else "")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(out / f"{file}.ogg")],
            input=cut(i, a, b, low, high, speed).astype(np.float32).tobytes(), check=True)
        files.append({"name": f"livingseasons:wild/{file}", "volume": loud} | ({"attenuation_distance": far} if far != 16 else {}))
    entries["wild." + name] = {"sounds": files, "subtitle": "subtitles.livingseasons.wild." + name}
path = ASSETS / "sounds.json"
old = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("wild.")}
path.write_text(json.dumps(old | entries, indent=2) + "\n")
used = {i for v in SOUNDS.values() for i, *_ in v[5]}
(out / "CREDITS.txt").write_text("The sounds in this folder are recordings of real animals, shared on freesound.org. They were cut, filtered and cleaned for the game (tools/animals/game_sounds.py).\n\n"
    + "".join(f"{' and '.join(sorted({n for n, v in SOUNDS.items() if any(i == c[0] for c in v[5])}))}: recording {i} by {CREDITS[i][0]}, {CREDITS[i][1]}, https://freesound.org/s/{i}/\n" for i in sorted(used))
    + "\nCC BY 4.0: https://creativecommons.org/licenses/by/4.0/\nCC0: https://creativecommons.org/publicdomain/zero/1.0/\n")
