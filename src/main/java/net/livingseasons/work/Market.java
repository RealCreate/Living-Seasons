package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.VillagerConfig;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a home village sells to others and buys from them. Whatever is sold often is worth less for some days, so nobody gets rich with
 * a single farm. Things that players should find themselves are on neither list: no runes, no scales, no diamonds, no netherite.
 */
final class Market {
	/** How many of a thing make an emerald. */
	static final Map<Item, Integer> SELLS = list("wheat 26, carrot 28, potato 30, beetroot 20, melon_slice 36, pumpkin 9, bread 10, sugar_cane 32, bamboo 64, sweet_berries 28, apple 14, brown_mushroom 16, red_mushroom 16, "
		+ "cod 18, salmon 15, tropical_fish 8, pufferfish 6, white_wool 20, egg 20, feather 28, leather 8, rabbit_hide 12, beef 14, porkchop 12, mutton 14, chicken 18, rabbit 8, "
		+ "oak_log 20, spruce_log 20, birch_log 20, jungle_log 20, acacia_log 20, dark_oak_log 20, mangrove_log 20, cherry_log 18, pale_oak_log 18, "
		+ "cobblestone 64, cobbled_deepslate 64, stone 40, brick 24, glass 20, flint 26, clay_ball 28, coal 20, charcoal 24, copper_ingot 16, iron_ingot 6, gold_ingot 5, redstone 24, lapis_lazuli 18");
	/** How many of a thing an emerald buys. Always clearly less than it is worth here, or the same goods would go round and round. */
	static final Map<Item, Integer> BUYS = list("oak_log 10, spruce_log 10, birch_log 10, dark_oak_log 10, cherry_log 8, pale_oak_log 8, coal 10, iron_ingot 3, gold_ingot 2, copper_ingot 8, redstone 8, lapis_lazuli 6, quartz 6, "
		+ "bread 4, cooked_beef 3, beef 4, white_wool 5, string 6, leather 3, slime_ball 2, honeycomb 3, ink_sac 3, gunpowder 3, bone_meal 10, sand 6, red_sand 5, gravel 10, clay_ball 10, terracotta 10, "
		+ "glass 5, brick 8, packed_ice 6, snow_block 12, moss_block 8, cocoa_beans 8, nether_wart 3, blaze_powder 1, amethyst_shard 2, book 1, candle 2, lantern 1, magma_cream 1");
	/** After so many emeralds' worth of a thing, the next is worth half. */
	private static final float FULL = 48;
	/** For less than this part of the price nobody goes to market. */
	private static final float LEAST = 0.2f;
	/** What a village has forgotten of it by the next day. */
	private static final float FORGETS = 0.3f;
	private static final int REPORTS = 4;

	/** How a trip went. @param robbed whether robbers took a part */
	record Report(String trader, String town, int emeralds, List<ItemStack> bought, boolean robbed, long day) {
		static final Codec<Report> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("trader").forGetter(Report::trader),
			Codec.STRING.fieldOf("town").forGetter(Report::town),
			Codec.INT.fieldOf("emeralds").forGetter(Report::emeralds),
			ItemStack.CODEC.listOf().fieldOf("bought").forGetter(Report::bought),
			Codec.BOOL.fieldOf("robbed").forGetter(Report::robbed),
			Codec.LONG.fieldOf("day").forGetter(Report::day)
		).apply(i, Report::new));
	}

	/**
	 * What goes on a cart.
	 *
	 * @param sold     what leaves the storehouse
	 * @param emeralds what it brings
	 * @param paid     emeralds from the storehouse, for what costs more than that
	 * @param bought   what comes back
	 * @param glut     how full the markets are after it
	 */
	record Load(Map<Item, Integer> sold, int emeralds, int paid, List<ItemStack> bought, Map<Item, Float> glut) {
		boolean isEmpty() {
			return emeralds == 0 && bought.isEmpty();
		}
	}

	private static final Codec<Map<Item, Integer>> COUNTS = Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.INT);
	private static final Codec<Market> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(m -> m.town),
		COUNTS.optionalFieldOf("sells", Map.of()).forGetter(m -> m.sells),
		COUNTS.optionalFieldOf("buys", Map.of()).forGetter(m -> m.buys),
		Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.FLOAT).optionalFieldOf("glut", Map.of()).forGetter(m -> m.glut),
		Codec.LONG.optionalFieldOf("day", 0L).forGetter(m -> m.day),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("went", Map.of()).forGetter(m -> m.went),
		Errand.CODEC.listOf().optionalFieldOf("errands", List.of()).forGetter(m -> m.errands),
		Report.CODEC.listOf().optionalFieldOf("reports", List.of()).forGetter(m -> m.reports)
	).apply(i, Market::new));
	private static final AttachmentType<Map<String, Market>> ALL = AttachmentRegistry.create(LivingSeasons.id("village_markets"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<String, Market> out = new LinkedHashMap<>();
			list.forEach(m -> out.put(m.town, m));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	final String town;
	/** What may be sold, and how much of it always stays at home. */
	final Map<Item, Integer> sells;
	/** What to bring, until there is so much of it. */
	final Map<Item, Integer> buys;
	/** How much of a thing the markets around have, 1 for so much that it is worth half. */
	private final Map<Item, Float> glut;
	private long day;
	/** On which day each trader went last. */
	private final Map<UUID, Long> went;
	final List<Errand> errands;
	final List<Report> reports;

	private Market(String town, Map<Item, Integer> sells, Map<Item, Integer> buys, Map<Item, Float> glut, long day, Map<UUID, Long> went, List<Errand> errands, List<Report> reports) {
		this.town = town;
		this.sells = new LinkedHashMap<>(sells);
		this.buys = new LinkedHashMap<>(buys);
		this.glut = new HashMap<>(glut);
		this.day = day;
		this.went = new HashMap<>(went);
		this.errands = new ArrayList<>(errands);
		this.reports = new ArrayList<>(reports);
	}

	private static Map<Item, Integer> list(String goods) {
		Map<Item, Integer> out = new LinkedHashMap<>();
		for (String line : goods.split(", ")) {
			String[] parts = line.split(" ");
			BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(parts[0])).ifPresentOrElse(item -> out.put(item, Integer.parseInt(parts[1])),
				() -> LivingSeasons.LOGGER.error("No such thing to trade: {}", parts[0]));
		}
		return java.util.Collections.unmodifiableMap(out);
	}

	static void init() {
	}

	static Market of(MinecraftServer server, String town) {
		return server.overworld().getAttachedOrCreate(ALL).computeIfAbsent(town, t -> new Market(t, Map.of(), Map.of(), Map.of(), 0, Map.of(), List.of(), List.of()));
	}

	void save(MinecraftServer server) {
		Map<String, Market> all = server.overworld().getAttachedOrCreate(ALL);
		all.put(town, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
	}

	@Nullable Errand errand(UUID trader) {
		for (Errand e : errands) {
			if (e.trader.equals(trader)) {
				return e;
			}
		}
		return null;
	}

	/** The markets around empty with the days. */
	private void pass(long today) {
		for (; day < today; day++) {
			if (glut.isEmpty() || today - day > 60) {
				glut.clear();
				day = today;
				return;
			}
			glut.replaceAll((item, g) -> g * (1 - FORGETS));
			glut.values().removeIf(g -> g < 0.02f);
		}
	}

	/** What part of the full price a thing is worth today. */
	float worth(Item item, long today) {
		pass(today);
		return worth(glut.getOrDefault(item, 0f));
	}

	private static float worth(float glut) {
		return 1 / (1 + glut);
	}

	/** Whether this one may still go today. */
	boolean mayGo(UUID trader, long today) {
		return went.getOrDefault(trader, -1L) != today && went.entrySet().stream().filter(e -> e.getValue() == today && !e.getKey().equals(trader)).count() < VillagerConfig.INSTANCE.mostTraders;
	}

	/** How many emeralds one trip can bring. */
	static int limit(Rank rank) {
		return Math.round(new int[] {24, 32, 48, 64}[rank.ordinal()] * VillagerConfig.INSTANCE.tradeLimit);
	}

	/**
	 * Works out the best load for a trip. Changes nothing.
	 *
	 * @param buys  whether there is a market to buy things at
	 * @param price a part of the usual prices
	 */
	Load plan(Store store, Map<Item, Integer> orders, int limit, long today, boolean buys, float price) {
		pass(today);
		Map<Item, Integer> left = new LinkedHashMap<>(), sold = new LinkedHashMap<>();
		Map<Item, Float> full = new HashMap<>(glut);
		sells.forEach((item, keep) -> {
			// Never what someone has asked for on the job board.
			int more = SELLS.containsKey(item) ? store.plain(item) - Math.max(keep, orders.getOrDefault(item, 0)) : 0;
			if (more >= SELLS.getOrDefault(item, 1)) {
				left.put(item, more);
			}
		});
		float earned = 0;
		int stacks = 27;
		while (earned < limit) {
			Item best = null;
			for (Item item : left.keySet()) {
				if (best == null || full.getOrDefault(item, 0f) < full.getOrDefault(best, 0f)) {
					best = item;
				}
			}
			if (best == null || worth(full.getOrDefault(best, 0f)) < LEAST) {
				break;
			}
			int lot = SELLS.get(best), had = sold.getOrDefault(best, 0), size = best.getDefaultMaxStackSize();
			stacks -= (had + lot + size - 1) / size - (had + size - 1) / size;
			if (stacks < 0) {
				break;
			}
			earned += worth(full.getOrDefault(best, 0f)) * price;
			full.merge(best, 1 / FULL, Float::sum);
			sold.merge(best, lot, Integer::sum);
			if (left.merge(best, -lot, Integer::sum) < lot) {
				left.remove(best);
			}
		}
		int emeralds = Math.min(limit, (int) earned), purse = emeralds, saved = store.plain(Items.EMERALD), spent = 0;
		if (emeralds == 0) {
			sold.clear();
			full = glut;
		}
		List<ItemStack> bought = new ArrayList<>();
		if (buys) {
			for (Map.Entry<Item, Integer> want : this.buys.entrySet()) {
				Item item = want.getKey();
				int lot = BUYS.getOrDefault(item, 0), missing = want.getValue() - store.count(item);
				if (lot == 0 || missing <= 0 || sold.containsKey(item)) {
					continue;
				}
				int lots = Math.min((missing + lot - 1) / lot, Math.min(limit, purse + saved) - spent);
				for (int n = lots * lot; n > 0; n -= item.getDefaultMaxStackSize()) {
					bought.add(new ItemStack(item, Math.min(n, item.getDefaultMaxStackSize())));
				}
				spent += Math.max(0, lots);
			}
		}
		return new Load(sold, Math.max(0, emeralds - spent), Math.max(0, spent - emeralds), bought, full);
	}

	/** Someone goes with this load: the markets fill, and that was their trip for today. */
	void goes(UUID trader, Load load, long today) {
		glut.clear();
		glut.putAll(load.glut());
		went.values().removeIf(d -> d < today - 1);
		went.put(trader, today);
	}

	void report(Report report) {
		reports.addFirst(report);
		while (reports.size() > REPORTS) {
			reports.removeLast();
		}
	}
}
