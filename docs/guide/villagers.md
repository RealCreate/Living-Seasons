[← Back to the front page](../../README.md) · [All guides](README.md)

# Villagers

Families, a home of your own, reputation, quests, trading, caravans, guides and guards.

## The people of a village

![Couples and children in a village](../pictures/village-people.jpg)

Every villager is someone. They have a name, a nature, and hair and clothes that fit the land they live in. Men and women can do every job.

- **Couples** live in most houses, now and then with a child. They share a family name, and a child looks like its parents.
- **Talk with them.** Sneak and click someone with a job, or press the speech bubble at the top of the trading page. Everyone else talks at a normal click. A normal click on someone with a job still opens trading.
- **Mood.** A talk, a good joke and a wish that comes true make people happier. Losing someone makes them sad. Not everybody laughs at every joke: a grumpy villager is hard work.
- **Wishes.** Ask often, and they tell you what they would love to have. Bring it for a happier villager and a little reputation.
- **News.** They know who you are looking for in the [quest line](quests.md#companions), and where.

![Talking with a farmer](../pictures/talk.jpg)

## A home village

Pick one village to live in. Go there, press **V**, then **Home village**, and move in.

![The page of your home village](../pictures/home-village.jpg)

| Place | Homes | Who may move in |
|---|---|---|
| Camp | 2 tents | You found it yourself |
| Farmstead, hamlet, village | up to 16 | A **Friend** |
| Town, city | 17 and more | A **Hero** |

- **It lives on while you play**, wherever you are: crops grow and people work, even when you are 6,000 blocks away. It rests while you are not in the game.
- **Its people never die for good.** Someone who is beaten rests in bed for a day, and is sad about it. This is only for the people on your village's list, while they are in the village.
- **The list** is made when you move in. Ask newcomers to join when you talk to them, or tell someone they are free to go.
- Friends can live in the same village. You can move, but you have one home at a time.

### Found a camp

![A camp with two tents](../pictures/camp.jpg)

Craft a [Settlers' Banner](recipes.md#settlers-banner) and plant it on flat ground, well away from other villages. You get a fire, two tents and a couple to start with, and the camp is your home.

### Your farms and trading halls

Villager breeders, trading halls and iron farms work as they always did, inside a home village too. Whoever is not on the list is an ordinary villager with Minecraft's own rules. Is someone in your farm on the list by accident, say when you want to turn them into a zombie for better prices? Talk to them and choose **You are free to go**.

### For servers

One home village runs for each player who is in the game, 8 at most. In `config/livingseasons-villagers.json`: `homeRuns` (false: villages rest when nobody is near), `mostHomesRunning` (8), `homeReach` (8 chunks from the middle at most) and `homeSafe` (false: people die as in Minecraft).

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

Every villager with a job is a master of it. Click the scroll at the top of the trading page to see their quests, which pay emeralds, skill XP, reputation and sometimes more. New ones come every two days. Press V for your quests and the villages you know.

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
