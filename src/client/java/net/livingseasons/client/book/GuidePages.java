package net.livingseasons.client.book;

import net.livingseasons.LivingSeasons;
import net.livingseasons.book.OpenBooks;
import net.livingseasons.client.deeds.AdvancementsView;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** How to go on: one page for each part of the game, a ladder of a few steps with what you have done already in gold. */
final class GuidePages {
	/** One step of a ladder. The test says whether the player has done it, and is null where nothing counts it. */
	private record Step(String icon, @Nullable Predicate<Player> test) {
	}

	private record Topic(String id, Step... steps) {
	}

	/** In the order in which most players meet them. The texts are livingseasons.guide.&lt;id&gt; and .1 to .4 in the language file. */
	private static final List<Topic> TOPICS = List.of(
		new Topic("skills", deed("writable_book", "skills/level_10"), deed("target", "skills/trial"), deed("blue_dye", "skills/perk"), deed("nether_star", "skills/prestige")),
		new Topic("paths", new Step("map", p -> path(p) >= 2), new Step("name_tag", p -> Paths.main(p) != null), new Step("blaze_powder", p -> path(p) >= 5), new Step("netherite_scrap", p -> path(p) >= 50)),
		new Topic("challenges", deed("clock", "year/challenge"), deed("emerald", "year/challenge"), deed("nether_star", "year/challenge_all"), new Step("compass", null)),
		new Topic("villages", deed("bell", "places/village"), deed("writable_book", "places/quest"), deed("livingseasons:footman_oath", "band/soldiers"), deed("iron_sword", "places/guard")),
		new Topic("people", deed("bell", "home/talk"), deed("cookie", "home/wish"), deed("goat_horn", "home/joke"), deed("poppy", "home/natures")),
		new Topic("home", deed("red_bed", "home/move_in"), new Step("livingseasons:settlers_banner", null), deed("spyglass", "home/away"), deed("cake", "home/happy")),
		new Topic("work", deed("emerald", "hands/hire"), deed("livingseasons:work_post", "hands/post"), deed("livingseasons:storehouse_plans", "hands/desk"), deed("writable_book", "hands/ordered")),
		new Topic("mine", deed("livingseasons:mine_plans", "below/mine"), deed("iron_pickaxe", "below/miner"), deed("livingseasons:smithy_plans", "below/smithy"), deed("anvil", "below/smith")),
		new Topic("build", deed("livingseasons:builders_book", "plans/builder"), deed("bricks", "plans/begin"), deed("oak_log", "plans/done"), deed("red_bed", "plans/hamlet")),
		new Topic("families", deed("poppy", "hearts/match"), deed("firework_rocket", "hearts/wedding"), deed("cake", "hearts/born"), deed("book", "hearts/school")),
		new Topic("walls", deed("oak_fence", "walls/begin"), deed("bow", "walls/defender"), deed("iron_bars", "walls/stone"), deed("iron_sword", "walls/siege")),
		new Topic("market", deed("emerald", "market/trader"), deed("livingseasons:cart", "market/trip"), deed("brush", "market/keeper"), deed("lead", "market/roost_stay")),
		new Topic("festive", deed("livingseasons:wreath", "winter/wreath"), deed("livingseasons:warm_lights", "winter/lights"), deed("livingseasons:colored_lights", "winter/festive_home"), deed("livingseasons:bow_wreath", "winter/festive_village")),
		new Topic("trees", deed("stone_axe", "woods/fell"), deed("iron_axe", "woods/big"), deed("diamond_axe", "woods/huge"), deed("jungle_sapling", "woods/colossal")),
		new Topic("stones", deed("livingseasons:wayshrine", "places/runestone_wake"), deed("livingseasons:runestone", "places/runestone"), deed("livingseasons:great_runestone", "places/runestone_cross"), new Step("filled_map", OpenBooks::mayTravel)),
		new Topic("carts", new Step("livingseasons:cart", null), deed("lead", "places/road"), deed("saddle", "skills/riding"), new Step("livingseasons:cage", null)),
		new Topic("backpack", new Step("livingseasons:traveler_backpack", p -> done("pack/first")), deed("livingseasons:royal_backpack", "pack/royal"), deed("livingseasons:dragonscale_backpack", "pack/dragon"), deed("livingseasons:elder_backpack", "pack/elder")),
		new Topic("stores", deed("livingseasons:vault", "stores/vault"), deed("livingseasons:ledger", "stores/ledger"), deed("livingseasons:copper_pipe", "stores/pipe"), deed("livingseasons:recipe_scroll", "stores/ordered")),
		new Topic("far", deed("leather_boots", "world/far"), deed("chest", "deeds/chest_many"), deed("diamond_chestplate", "world/far_more"), deed("netherite_helmet", "world/far_most")),
		new Topic("runes", new Step("livingseasons:rune", p -> done("skills/carve_first")), deed("enchanting_table", "skills/carve_first"), deed("livingseasons:greater_rune", "skills/carve_ten"), deed("netherite_sword", "skills/carve_twenty")),
		new Topic("mill", new Step("livingseasons:rune_mill", null), deed("iron_chestplate", "workshop/mill"), deed("anvil", "workshop/mill_whole"), new Step("amethyst_shard", null)),
		new Topic("volcano", new Step("lava_bucket", null), new Step("livingseasons:fire_opal_ore", null), new Step("diamond_pickaxe", null), new Step("livingseasons:fire_opal", null)),
		new Topic("nether", deed("netherrack", "beyond/fortress"), deed("blaze_rod", "beyond/blazes"), deed("gilded_blackstone", "beyond/bastion"), deed("ancient_debris", "beyond/debris")),
		new Topic("gate", deed("ender_eye", "places/stronghold"), new Step("end_portal_frame", GuidePages::opensPortal), deed("end_crystal", "beyond/end"), deed("dragon_head", "hoard/dragon_egg")),
		new Topic("end", deed("chorus_flower", "beyond/end_islands"), new Step("livingseasons:star_shard", null), new Step("livingseasons:star_compass", null), new Step("livingseasons:ender_amber", null)),
		new Topic("dragon", deed("dragon_egg", "hoard/dragon_egg"), deed("campfire", "beyond/dragon_brush"), deed("livingseasons:ember_scale", "beyond/dragon_brush_all"), new Step("saddle", GuidePages::ridesDragons)),
		new Topic("armor", deed("livingseasons:dragon_scroll", "beyond/dragon_scroll"), deed("livingseasons:dragon_scale", "beyond/dragon_scales"), deed("livingseasons:dragon_wings", "beyond/dragon_wings"), deed("livingseasons:void_dust", "beyond/dragon_dust")),
		new Topic("elder", deed("livingseasons:void_memory", "beyond/elder_memories"), deed("livingseasons:elder_chart", "beyond/elder_lair"), deed("livingseasons:elder_horn", "beyond/elder_won"), deed("livingseasons:elder_scale", "beyond/elder_set")),
		new Topic("awake", deed("spyglass", "awake/stirs"), deed("livingseasons:ember_scale", "awake/marked"), deed("netherite_ingot", "awake/marked_many"), deed("wither_skeleton_skull", "awake/hundred")),
		new Topic("steps", deed("livingseasons:battle_scrap", "temper/scrap"), deed("anvil", "temper/step"), deed("livingseasons:frostheart", "temper/step_ten"), deed("netherite_chestplate", "temper/set_one")));

	/** Our advancements that the player has, looked up again when a guide page is opened. */
	private static final Set<String> DONE = new HashSet<>();

	private GuidePages() {
	}

	private static Step deed(String icon, String advancement) {
		return new Step(icon, p -> done(advancement));
	}

	private static boolean done(String advancement) {
		return DONE.contains(advancement);
	}

	private static int path(Player player) {
		int best = 0;
		for (Path path : Path.values()) {
			best = Math.max(best, Paths.data(player).level(path));
		}
		return best;
	}

	private static boolean opensPortal(Player player) {
		SkillData data = Skills.data(player);
		return data.bestLevel(MountDemand.bestWeapon(data)) >= 30 && data.bestLevel(Skill.TOUGHNESS) >= 30 && data.bestLevel(Skill.EXPLORATION) >= 25 && data.bestLevel(Skill.ENCHANTING) >= 20;
	}

	private static boolean ridesDragons(Player player) {
		SkillData data = Skills.data(player);
		return data.bestLevel(MountDemand.bestWeapon(data)) >= 30 && data.bestLevel(Skill.TOUGHNESS) >= 30 && data.bestLevel(Skill.RIDING) >= 35 && data.bestLevel(Skill.LUCK) >= 15;
	}

	private static void look() {
		var connection = Minecraft.getInstance().getConnection();
		DONE.clear();
		if (connection != null) {
			((AdvancementsView) connection.getAdvancements()).livingseasons$progress().forEach((holder, progress) -> {
				if (progress.isDone() && holder.id().getNamespace().equals(LivingSeasons.MOD_ID)) {
					DONE.add(holder.id().getPath());
				}
			});
		}
	}

	static void add(OpenBook book, List<Page> pages) {
		look();
		TOPICS.forEach(topic -> pages.add(new Ladder(book, topic)));
	}

	private static final class Ladder extends Page {
		private static final int TOP = 39, STEP = 40;
		private final Topic topic;

		Ladder(OpenBook book, Topic topic) {
			super(book);
			this.topic = topic;
		}

		@Override
		void shown() {
			look();
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.guide." + topic.id));
			boolean before = true;
			for (int i = 0; i < topic.steps.length; i++) {
				Step step = topic.steps[i];
				boolean done = step.test != null && step.test.test(player());
				int y = TOP + i * STEP;
				if (i + 1 < topic.steps.length) {
					g.fill(X + 13, y + 26, X + 15, y + STEP, done ? Art.GOLD : Art.TROUGH);
				}
				// Gold for done, blue for what comes next, plain for all others.
				boolean next = !done && before && step.test != null;
				Art.part(g, X + 1, y, done ? 0 : next ? 28 : 56, 26, 26, 26);
				g.item(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(step.icon))), X + 6, y + 5);
				if (done) {
					Art.check(g, X + 19, y + 18);
				}
				before = done || step.test == null && before;
				Component text = Component.translatable("livingseasons.guide." + topic.id + "." + (i + 1), book.travelLevel());
				int lines = font.split(text, W - 36).size();
				write(g, text, X + 34, y + 13 - lines * 5, W - 36, done ? Seals.FADED : Seals.INK);
			}
		}
	}
}
