package net.livingseasons.villagers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/livingseasons-villagers.json: what villages think of what you do. Reputation goes from 0 to 1000. */
public final class VillagerConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static VillagerConfig INSTANCE = new VillagerConfig();

	/** Every player has a reputation in every village. Off = no bar, no quests, and Minecraft's own prices. */
	public boolean reputation = true;
	/** Villagers with a job give quests. */
	public boolean quests = true;
	/** Friends of a village are offered what the season brings. */
	public boolean seasonalTrades = true;
	/** Librarians sell enchanted books, as in Minecraft. Without runes they always do. */
	public boolean librariansSellBooks = false;

	/** Where a stranger starts, and where each level begins. */
	public int start = 500;
	public int distrustedFrom = 150;
	public int strangerFrom = 350;
	public int friendFrom = 650;
	public int heroFrom = 900;

	public int trade = 2;
	public int mostFromTradesPerDay = 20;
	public int monster = 4;
	public int mostFromMonstersPerDay = 40;
	public int raidWon = 200;
	public int villagerCured = 100;
	/** For easy, harder and master quests. */
	public int[] quest = {30, 45, 60};
	/** For a quest that makes up for what you did. */
	public int amends = 80;
	public int villagerHurt = -40;
	public int villagerKilled = -160;
	public int golemKilled = -120;
	/** For every chest you take from. */
	public int stolen = -30;
	/** What every new day brings back, up to where strangers begin, so that nobody is an outlaw forever. */
	public int forgivenPerDay = 10;

	/** Villages this close hear of what you do, and how much of it counts there. */
	public int newsTravels = 1200;
	public float newsShare = 0.2f;

	/** Part of the price that is added or taken off. */
	public float distrustedPrice = 0.35f;
	public float friendPrice = -0.1f;
	public float heroPrice = -0.2f;

	/** Quests you can have at the same time, and days until the villagers think of new ones. */
	public int mostQuests = 6;
	public int questDays = 2;
	/** Multiplies the skill XP and the emeralds that quests give. */
	public float questRewards = 1f;
	/** Days between the gifts for a hero. */
	public int giftDays = 3;

	/** Trader caravans travel the roads between villages. Minecraft's own wandering trader comes as always. */
	public boolean caravans = true;
	/** Minutes between two caravans for someone who stays near a road, about. */
	public int caravanMinutes = 20;
	/** For every monster you beat near a caravan, once it has arrived, and the most it can be for one trip. */
	public int caravanHelp = 10;
	public int mostFromCaravan = 100;
	/** How likely it is that robbers attack a caravan on its way to the next village while you are near. */
	public float caravanRobbers = 0.35f;

	/** Robbers camp beside the roads now and then, and hold someone from a village. */
	public boolean robberCamps = true;
	/** Minutes between two camps for someone who travels the roads, about, and how many there can be in a world. */
	public int robberMinutes = 40;
	public int mostRobberCamps = 6;
	/** For someone who was freed and went back to their village. */
	public int rescued = 80;

	/** Friends of a village can hire a guide at its cartographer, and heroes guards at its smiths. Prices are in emeralds. */
	public boolean guides = true;
	public int guidePrice = 6;
	public boolean guards = true;
	public int guardPrice = 24;
	/** How long a guard stays, in Minecraft days, and how many can go with you at the same time. */
	public int guardDays = 5;
	public int mostGuards = 2;

	/** The village where a player lives keeps running while they play, wherever they are. */
	public boolean homeRuns = true;
	/** How many such villages run at the same time on a server, and how many chunks from their middle at most. */
	public int mostHomesRunning = 8;
	public int homeReach = 9;
	/** People of a home village never die for good: whoever is beaten rests in bed for a day. */
	public boolean homeSafe = true;

	/** The people of a home village can be hired. The price is in emeralds, once. */
	public boolean workers = true;
	public int workerPrice = 12;
	/** How many can work for one village. */
	public int mostWorkers = 24;
	/** Multiplies how fast they work, and how fast they learn. */
	public float workSpeed = 1f;
	public float workLearning = 1f;
	/** They eat once a day from the storehouse, and are slower when there is nothing. */
	public boolean workersEat = true;

	/** The people of a home village fall in love and have children in their own way. Off = as in Minecraft, with beds and bread. */
	public boolean families = true;
	/** Multiplies how likely babies are, and the fewest days between two of one couple. */
	public float babies = 1f;
	public int babyPause = 3;
	/** How many Minecraft days children take to grow up. */
	public int childDays = 3;
	/** No more babies in a village with so many people. */
	public int mostPeople = 120;

	/** In winter the people of a home village hang wreaths on the doors of their houses, and take them down in spring. */
	public boolean wreaths = true;

	/** Up to how many homes a village can be built out. Two or three people live in each. */
	public int mostHomes = 60;
	/** How many buildings can be going up at the same time in one village. */
	public int mostSites = 4;
	/** Multiplies what a building takes: 1 is everything that is in its walls. 0 makes building free. */
	public float buildingCost = 0.5f;
	/** How far builders may dig in or fill up, in blocks. */
	public int buildingUneven = 5;

	/** Builders put walls around a home village. Multiplies what they take: 1 is everything that is in them, 0 makes them free. */
	public boolean walls = true;
	public float wallCost = 0.5f;
	/** The gates shut at night and when enemies come near. They always open for players. */
	public boolean gatesShut = true;
	/** Multiplies how much a gate endures before an army breaks it. */
	public float gateStrength = 1f;

	/** Traders of a home village travel to others and sell what the storehouse has too much of. */
	public boolean trading = true;
	/** How many traders of one village can be on the road on the same day. */
	public int mostTraders = 3;
	/** Multiplies how many emeralds one trip can bring: 24 for an apprentice, 64 for a master. */
	public float tradeLimit = 1f;
	/** Dragon keepers feed, heal and brush the dragons that stay at a roost. */
	public boolean dragonKeepers = true;

	public static void load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + "-villagers.json");
		try {
			if (Files.exists(path)) {
				try (Reader reader = Files.newBufferedReader(path)) {
					VillagerConfig loaded = GSON.fromJson(reader, VillagerConfig.class);
					if (loaded != null) {
						INSTANCE = loaded;
					}
				}
			}
			INSTANCE.sanitize();
			try (Writer writer = Files.newBufferedWriter(path)) {
				GSON.toJson(INSTANCE, writer);
			}
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read {}, using defaults", path, e);
			INSTANCE = new VillagerConfig();
		}
	}

	private void sanitize() {
		distrustedFrom = Math.clamp(distrustedFrom, 0, 1000);
		strangerFrom = Math.clamp(strangerFrom, distrustedFrom, 1000);
		friendFrom = Math.clamp(friendFrom, strangerFrom, 1000);
		heroFrom = Math.clamp(heroFrom, friendFrom, 1000);
		start = Math.clamp(start, 0, 1000);
		if (quest == null || quest.length != 3) {
			quest = new int[]{30, 45, 60};
		}
		newsTravels = Math.max(0, newsTravels);
		newsShare = Math.clamp(newsShare, 0f, 1f);
		distrustedPrice = Math.clamp(distrustedPrice, 0f, 5f);
		friendPrice = Math.clamp(friendPrice, -0.9f, 5f);
		heroPrice = Math.clamp(heroPrice, -0.9f, 5f);
		mostQuests = Math.clamp(mostQuests, 1, 6);
		questDays = Math.max(1, questDays);
		questRewards = Math.clamp(questRewards, 0f, 100f);
		giftDays = Math.max(1, giftDays);
		caravanMinutes = Math.max(1, caravanMinutes);
		mostFromCaravan = Math.max(0, mostFromCaravan);
		guidePrice = Math.clamp(guidePrice, 1, 64);
		guardPrice = Math.clamp(guardPrice, 1, 64);
		guardDays = Math.max(1, guardDays);
		mostGuards = Math.clamp(mostGuards, 0, 20);
		robberMinutes = Math.max(1, robberMinutes);
		mostRobberCamps = Math.clamp(mostRobberCamps, 0, 100);
		caravanRobbers = Math.clamp(caravanRobbers, 0f, 1f);
		forgivenPerDay = Math.max(0, forgivenPerDay);
		mostHomesRunning = Math.clamp(mostHomesRunning, 0, 1000);
		homeReach = Math.clamp(homeReach, 1, 16);
		babies = Math.clamp(babies, 0f, 100f);
		babyPause = Math.clamp(babyPause, 0, 1000);
		childDays = Math.clamp(childDays, 1, 1000);
		mostPeople = Math.clamp(mostPeople, 0, 1000);
		workerPrice = Math.clamp(workerPrice, 0, 64);
		mostTraders = Math.clamp(mostTraders, 0, 100);
		tradeLimit = Math.clamp(tradeLimit, 0f, 100f);
		mostWorkers = Math.clamp(mostWorkers, 0, 1000);
		workSpeed = Math.clamp(workSpeed, 0.05f, 50f);
		workLearning = Math.clamp(workLearning, 0f, 100f);
		mostHomes = Math.clamp(mostHomes, 0, 500);
		mostSites = Math.clamp(mostSites, 1, 50);
		buildingCost = Math.clamp(buildingCost, 0f, 20f);
		wallCost = Math.clamp(wallCost, 0f, 20f);
		gateStrength = Math.clamp(gateStrength, 0.01f, 1000f);
		buildingUneven = Math.clamp(buildingUneven, 0, 10);
	}
}
