# The story of the world

Everything here is a spoiler. The guide for players is [guide/quests.md](guide/quests.md#the-torn-pages).

## What really happened

1. The seasons are the breath of the First, which is the elder dragon: out for spring and summer, in for fall and winter.
2. The Waymakers followed the breath. They built the roads, bridges and runestones, and the breath runs through the stones, so the runes glow in the color of the season.
3. Four great houses closed all stones at once to keep a summer. For forty days nothing ripened or healed. Then the stones cracked and the First cried out.
4. The First left through the Nether, where its bed still burns, into the End. Its seven dragons flew after it. The breath no longer reaches the far lands, so monsters grow there.
5. The houses became the four clans: Thorn, Cinder, Hollow and Frost.
6. Before the stones, people thanked every season at a circle where it came out of the ground: a stag, a giant, a great bird and a mammoth of ice. The houses called them
   to keep them. Nobody has brought an offering since, so they come angry, and stronger every year.
   In the hall of each house one stayed behind and went on with its task: the knight with the garden, the smith with the iron bands for the stones, the gravedigger with the
   dead of the forty days, and the horn blower with the signal to come home. Deep below, where the roads of all stones come together, sits the Waymaker who turned the key
   for the houses. When the First cried out it turned the key back, but it was too late.
7. The Ender Dragon is a child of the First, chained with crystals to guard the way. Beating it frees it. Setting crystals up again chains it again.
8. 211 Waymakers went after the First, and 210 went into the End. The Endlings are their descendants.
9. The last one closed the door from outside, wrote the book, tore out its pages and forgot everything, so that no clan could learn the way. That one is the player.
10. The First bows to someone who is strong enough to hold it and lets it go.

The voice that tells the story while people play is the First. It has known all along who the player is, and says so at its bed. What it says is in `tools/voices/lines.txt`.
It loves a good story and small jokes, and it is not angry any more, only tired.

The last page ends in empty paper: whatever is added later can go on from there.

## How it works

`story/Lore.java` has the pages, what brings each one back, and the hints. A page waits for something that `Deeds` counts. A new page needs a line in `PAGES`, and
`livingseasons.lore.<id>`, `.text` and `.lost` in the language file. Never rename an id, it is saved. `/lore <player> find <page>`, `find all` and `forget` are for testing,
and `LS_SMOKE=1 LS_ONLY=LoreTest ./gradlew runClientGameTest` checks all of it.
