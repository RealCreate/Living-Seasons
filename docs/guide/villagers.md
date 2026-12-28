[← Back to the front page](../../README.md) · [All guides](README.md)

# Villagers

Reputation, quests, trading, caravans, guides and guards.

## What a village thinks of you

![Your reputation when you enter a village](../village-card.png)

### Reputation

Every village has its own opinion of you. When you enter one, a parchment with its name and your bar slides in at the left edge and away again, and it comes back when something changes. Everyone starts in the middle, as a Stranger.

| Level | From | What it means |
|---|---|---|
| Outlaw | 0 | Nobody trades with you, and the village's golems attack. |
| Distrusted | 150 | A third more to pay. The only quests are those that make up for what you did. |
| Stranger | 350 | Minecraft's own prices, and simple quests. |
| Friend | 650 | A tenth off, goods of the season, and bigger quests. |
| Hero | 900 | A fifth off, the best quests, and a gift every few days. |

- **Up**: quests, trades, beating monsters in the village, winning a raid, curing a zombie villager.
- **Down**: hurting or killing villagers, killing the village's golem, taking from the village's chests. What you put into a chest yourself stays yours.
- Villages nearby hear a fifth of it. Below Stranger, every day forgives a little, and a quest makes up for more.
- Minecraft's own discounts, such as for curing, come on top.
- **Your farms and trading halls are left alone.** Only villages that the world made have an opinion. Golems you built, and golems in a farm, don't count.

### Quests

These are small jobs for a village. The long story from your first village to the End has [its own guide](quests.md).

Every villager with a job is a master of it. Click the scroll at the top of the trading page to see their quests, which pay emeralds, skill XP, reputation and sometimes more. New ones come every two days. Press V for your quests and all villages you know.

![The quests of a master](../village-quests.png)

### Trading

![Trading](../trading.png)

Trading has a page of the same book, with your reputation and the way to the quests at its top.

### Librarians are rune carvers

They sell no enchanted books any more. Their quests give rune dust and runes instead.

### Goods of the season

Friends of a village find something extra in the trades, different for every job and season: berries in spring, honey and stew in winter.

### Trader caravans

![A caravan at a village square](../caravan.png)

Where villages are joined by roads, traders travel them in a cart with two llamas and two guards, and a parchment tells you where one comes from and where it goes.

- They sell goods from the lands they came through, most from the last one: blue ice and snow from the cold, cactus and terracotta from the desert, cherry wood from the blossom lands. They pay well for what the next village lacks.
- A caravan drives into the village, rests at the square for some minutes, waits for the morning if it is late, and goes on to another village. Click the trader to trade, on the road too: the cart stops for you.
- **Ride along**: click the cart or its llamas with an empty hand. There is room for two players between the goods, it costs nothing, and with only riders around the caravan drives faster. A trader who is on the way to or from a village that distrusts you won't take you.
- **Robbers** sometimes attack on the way. The guards get off and fight. Beat monsters near a caravan, and once it arrives you get a gift and the village thinks better of you. Hurting the trader, the guards or the llamas does the opposite.
- They come on top of Minecraft's own wandering trader, who is as he always was. The game rule that turns him off turns caravans off too.
- `config/livingseasons-villagers.json`: `caravans`, `caravanMinutes`, `caravanRobbers`. Operators can call one with `/caravan`.

### Guides and guards for hire

People you can take along, once a village thinks well of you.

![A guide on the road and two hired guards](../hiring.png)

- **Guides.** A friend of a village can buy a guide contract from its cartographer for 6 emeralds. Use it near a road, and a guide with a lantern walks ahead to the closest village you haven't been to. They wait when you fall behind, and go home once you are there.
- **Guards.** Heroes can buy guard contracts from weaponsmiths and armorers for 24 emeralds. A guard follows you for 5 days and fights the monsters around you. Two can come along at once. Click one to have them wait, and again to go on.
- `config/livingseasons-villagers.json`: `guides`, `guidePrice`, `guards`, `guardPrice`, `guardDays`, `mostGuards`.
