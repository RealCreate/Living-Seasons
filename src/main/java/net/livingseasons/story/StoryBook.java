package net.livingseasons.story;

import net.livingseasons.band.Role;
import net.livingseasons.skills.Trial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The quest line, chapter by chapter. It goes the way the game does: a first village, the roads, the far lands, the Nether and
 * the End. The texts are livingseasons.story.&lt;chapter&gt; and livingseasons.story.&lt;chapter&gt;.&lt;number of the step&gt; in the language file.
 */
public final class StoryBook {
	public enum Kind {
		/** Come to a village. */
		VILLAGE,
		/** Finish quests of villagers. */
		HELP,
		/** Find someone in another village. */
		FIND,
		/** Beat monsters in a real fight, you or those who are with you. */
		SLAY,
		/** Hand things to the companion of this chapter. */
		BRING,
		/** Do something that a skill also counts. */
		DO,
		/** Have soldiers with you. */
		RECRUIT,
		/** Beat an army. */
		ARMY,
		NETHER, END, DRAGON
	}

	/**
	 * @param danger how dangerous the land has to be where this happens, at least, see {@link net.livingseasons.danger.Danger}
	 * @param keys   which monsters or things count, everything if empty
	 * @param item   what to bring, or what stands for the step in the book
	 */
	public record Step(Kind kind, int amount, int danger, Set<String> keys, Trial.@Nullable Kind event, Item item) {
	}

	/**
	 * @param who     the companion who joins in it
	 * @param rewards "emerald x 8", "rune x 2" or "greater"
	 */
	public record Chapter(String id, @Nullable Role who, Item icon, List<Step> steps, List<String> rewards) {
	}

	private static final String[] UNDEAD = {"zombie", "husk", "drowned", "zombie_villager", "skeleton", "stray", "bogged", "parched", "wither_skeleton"};

	public static final List<Chapter> CHAPTERS = List.of(
		new Chapter("fire", Role.ROWAN, Items.CAMPFIRE, List.of(
			step(Kind.VILLAGE, 1, 0, Items.BELL),
			step(Kind.HELP, 1, 0, Items.WRITABLE_BOOK),
			step(Kind.FIND, 1, 0, Items.SHIELD),
			step(Kind.SLAY, 10, 0, Items.ROTTEN_FLESH, UNDEAD)),
			List.of("emerald x 8", "rune")),
		new Chapter("road", Role.TOLK, Items.COMPASS, List.of(
			step(Kind.FIND, 1, 0, Items.SPYGLASS),
			new Step(Kind.DO, 3, 0, Set.of(), Trial.Kind.CHEST, Items.CHEST)),
			List.of("emerald x 12", "golden_apple x 2", "rune")),
		new Chapter("hawk", Role.WREN, Items.BOW, List.of(
			step(Kind.FIND, 1, 1, Items.FEATHER),
			step(Kind.BRING, 32, 0, Items.ARROW),
			step(Kind.SLAY, 10, 1, Items.SPIDER_EYE, "spider", "cave_spider", "creeper")),
			List.of("emerald x 16", "spectral_arrow x 32", "rune x 2")),
		new Chapter("healer", Role.MAREN, Items.GLISTERING_MELON_SLICE, List.of(
			step(Kind.FIND, 1, 1, Items.POPPY),
			step(Kind.BRING, 6, 0, Items.GLISTERING_MELON_SLICE),
			step(Kind.SLAY, 16, 1, Items.IRON_SWORD)),
			List.of("emerald x 20", "golden_apple x 4", "rune x 2")),
		new Chapter("drums", null, Items.GOAT_HORN, List.of(
			step(Kind.RECRUIT, 2, 0, Items.IRON_HELMET),
			step(Kind.ARMY, 1, 0, Items.CROSSBOW)),
			List.of("emerald x 32", "diamond x 4", "rune x 3")),
		new Chapter("far", Role.BJORN, Items.IRON_AXE, List.of(
			step(Kind.FIND, 1, 4, Items.FILLED_MAP),
			step(Kind.SLAY, 15, 4, Items.IRON_AXE),
			new Step(Kind.DO, 3, 0, Set.of(), Trial.Kind.CARVE, Items.ENCHANTING_TABLE)),
			List.of("diamond x 8", "rune x 3", "greater")),
		new Chapter("ember", Role.EMBER, Items.BLAZE_POWDER, List.of(
			step(Kind.FIND, 1, 5, Items.CAMPFIRE),
			step(Kind.NETHER, 1, 0, Items.OBSIDIAN),
			step(Kind.BRING, 8, 0, Items.BLAZE_ROD)),
			List.of("diamond x 8", "golden_apple x 6", "greater x 2")),
		new Chapter("warlord", null, Items.NETHERITE_HELMET, List.of(
			step(Kind.RECRUIT, 6, 0, Items.IRON_CHESTPLATE),
			step(Kind.ARMY, 1, 6, Items.NETHERITE_SWORD)),
			List.of("netherite_ingot x 2", "enchanted_golden_apple", "greater x 3")),
		new Chapter("wing", null, Items.DRAGON_HEAD, List.of(
			step(Kind.END, 1, 0, Items.ENDER_EYE),
			step(Kind.DRAGON, 1, 0, Items.DRAGON_EGG)),
			List.of("netherite_ingot x 4", "enchanted_golden_apple x 2", "greater x 4")));

	private StoryBook() {
	}

	private static Step step(Kind kind, int amount, int danger, Item item, String... keys) {
		return new Step(kind, amount, danger, Set.of(keys), null, item);
	}

	public static @Nullable Chapter chapter(int n) {
		return n >= 0 && n < CHAPTERS.size() ? CHAPTERS.get(n) : null;
	}
}
