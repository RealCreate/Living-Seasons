package net.livingseasons.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.compat.Compat;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Elder;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The story of the world: torn pages that come back into a player's book as they play, and one hint about what comes next. Each page
 * waits for something that {@link Deeds} counts, so pages also come back for what was done before there was a story.
 *
 * <p>The texts are livingseasons.lore.&lt;id&gt; (title), .text (paragraphs, split by line breaks) and .lost (where to look for it).
 * docs/lore.md tells the whole story behind them.
 */
public final class Lore {
	/** @param id in the language file, and in the saved game: never rename one */
	public record Page(String id, Item icon) {
		public Component title() {
			return Component.translatable(key(id));
		}

		public Component text() {
			return Component.translatable(key(id) + ".text");
		}

		/** Where to look for it. The first page has none, since nobody ever misses it. */
		public Component lost() {
			return Component.translatable(key(id) + ".lost");
		}
	}

	/** What a player's book holds. Never changes: every change makes a new one, so that it is saved and sent. */
	private record Found(List<String> pages, String hint) {
		static final Found NOTHING = new Found(List.of(), "");
		static final Codec<Found> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.listOf().optionalFieldOf("pages", List.of()).forGetter(Found::pages),
			Codec.STRING.optionalFieldOf("hint", "").forGetter(Found::hint)
		).apply(i, Found::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Found> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Found::pages,
			ByteBufCodecs.STRING_UTF8, Found::hint,
			Found::new);
	}

	private static final AttachmentType<Found> FOUND = AttachmentRegistry.<Found>create(LivingSeasons.id("lore"), b -> b
		.persistent(Found.CODEC).copyOnDeath().initializer(() -> Found.NOTHING).syncWith(Found.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	/** Things that a player has had at some time. */
	private static final String CHART = "have/elder_chart";
	private static final String MEMORY = "have/elder_memory";

	/** What brings each page back: any of these counts. */
	private static final Map<String, List<String>> WAITS = new HashMap<>();

	/** All pages, in the order in which they are read. */
	public static final List<Page> PAGES = List.of(
		page("empty", Items.WRITABLE_BOOK),
		page("fire", Items.CAMPFIRE, "story/fire"),
		page("year", Items.CLOCK, "seasons_passed"),
		page("stones", Items.AMETHYST_SHARD, "runestones_woken"),
		page("road", Items.COMPASS, "story/road"),
		page("mines", Items.RAIL, "sites/mineshaft"),
		page("hawk", Items.ROTTEN_FLESH, "story/hawk"),
		page("healer", Items.WHEAT, "story/healer"),
		page("roost", Items.HAY_BLOCK, "village_dragon"),
		page("drums", Items.GOAT_HORN, "story/drums"),
		page("thorn", Items.BANNER.pick(DyeColor.GREEN), "army/thorn"),
		page("cinder", Items.BANNER.pick(DyeColor.ORANGE), "army/cinder"),
		page("hollow", Items.BANNER.pick(DyeColor.PURPLE), "army/hollow"),
		page("frost", Items.BANNER.pick(DyeColor.LIGHT_BLUE), "army/frost"),
		page("beasts", Items.WITHER_ROSE, "offering", "boss"),
		page("keep", Items.VINE, "keeper/thorn"),
		page("forge", Items.ANVIL, "keeper/cinder"),
		page("crypt", Items.SOUL_LANTERN, "keeper/hollow"),
		page("horn", Items.POWDER_SNOW_BUCKET, "keeper/frost"),
		page("closed", Items.TRIAL_KEY, "keeper/closed"),
		page("far", Items.FILLED_MAP, "story/far"),
		page("doors", Items.CRYING_OBSIDIAN, "sites/ruined_portal"),
		page("ember", Items.BLAZE_POWDER, "story/ember"),
		page("warlord", Items.PAPER, "story/warlord"),
		page("gate", Items.ENDER_EYE, "sites/stronghold"),
		page("sky", Items.END_STONE, "end"),
		page("wing", Items.END_CRYSTAL, "story/wing", "kill/ender_dragon"),
		page("stayed", Items.CHORUS_FLOWER, "sites/end_village", "sites/end_city"),
		page("egg", Items.DRAGON_EGG, "dragon_hatched", "elder/memory"),
		page("seven", Items.ECHO_SHARD, MEMORY, CHART, "elder/memory"),
		page("amber", Items.HONEYCOMB, "elder/recipe"),
		page("sleeper", Items.RECOVERY_COMPASS, "elder/lair"),
		page("first", Items.NETHER_STAR, "elder/won"),
		page("wet", Items.FEATHER, "elder/ridden"));

	/** Who says something about it when a chapter ends, if they are in the band. */
	private static final Map<String, Role> SPEAKERS = Map.of("fire", Role.ROWAN, "road", Role.TOLK, "hawk", Role.WREN, "healer", Role.MAREN,
		"drums", Role.ROWAN, "far", Role.BJORN, "ember", Role.EMBER, "warlord", Role.BJORN, "wing", Role.EMBER);

	private Lore() {
	}

	private static Page page(String id, Item icon, String... stats) {
		WAITS.put(id, List.of(stats));
		return new Page(id, icon);
	}

	private static String key(String id) {
		return "livingseasons.lore." + id;
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount > 100 && (server.getTickCount() + player.getId()) % 20 == 13 && !player.isSpectator() && player.isAlive()) {
					look(player);
				}
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			var find = Commands.literal("find").then(Commands.literal("all").executes(c -> {
				find(EntityArgument.getPlayer(c, "player"), PAGES);
				return PAGES.size();
			}));
			for (Page page : PAGES) {
				find.then(Commands.literal(page.id).executes(c -> {
					find(EntityArgument.getPlayer(c, "player"), List.of(page));
					return 1;
				}));
			}
			dispatcher.register(Commands.literal("lore").requires(Compat.operators()).then(Commands.argument("player", EntityArgument.player())
				.then(find)
				.then(Commands.literal("forget").executes(c -> {
					EntityArgument.getPlayer(c, "player").setAttached(FOUND, Found.NOTHING);
					return 1;
				}))));
		});
	}

	// --- For the book, on both sides ---

	public static boolean has(Player player, Page page) {
		return player.getAttachedOrElse(FOUND, Found.NOTHING).pages.contains(page.id);
	}

	/** One line about what comes next, or null if nothing is known yet, right after joining. */
	public static @Nullable Component hint(Player player) {
		String hint = player.getAttachedOrElse(FOUND, Found.NOTHING).hint;
		return hint.isEmpty() ? null : Component.translatable(key("hint." + hint));
	}

	// --- What happens ---

	private static void look(ServerPlayer player) {
		if (Deeds.count(player, CHART) == 0 && player.getInventory().contains(Elder::isChart)) {
			Deeds.max(player, CHART, 1);
		}
		if (Deeds.count(player, MEMORY) == 0 && player.getInventory().contains(Elder::isMemory)) {
			Deeds.max(player, MEMORY, 1);
		}
		find(player, PAGES.stream().filter(p -> WAITS.get(p.id).isEmpty() || did(player, WAITS.get(p.id).toArray(String[]::new))).toList());
		Found now = player.getAttachedOrElse(FOUND, Found.NOTHING);
		String hint = next(player);
		if (!hint.equals(now.hint)) {
			player.setAttached(FOUND, new Found(now.pages, hint));
		}
	}

	private static void find(ServerPlayer player, List<Page> pages) {
		List<Page> fresh = pages.stream().filter(p -> !has(player, p)).toList();
		if (fresh.isEmpty()) {
			return;
		}
		Found now = player.getAttachedOrElse(FOUND, Found.NOTHING);
		List<String> all = new ArrayList<>(now.pages);
		fresh.forEach(p -> all.add(p.id));
		player.setAttached(FOUND, new Found(List.copyOf(all), now.hint));
		// One card for all of them when someone comes back to a world in which they have done a lot.
		if (fresh.size() > 2) {
			Stories.news(player, key("found.many"), key("found.many.text"), String.valueOf(fresh.size()), Sign.STORY);
		} else {
			fresh.forEach(p -> Stories.news(player, key("found"), key(p.id), "", Sign.STORY));
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 0.8f);
	}

	private static boolean did(ServerPlayer player, String... stats) {
		for (String stat : stats) {
			if (Deeds.count(player, stat) > 0) {
				return true;
			}
		}
		return false;
	}

	/** Which hint fits now: first the chapters of the quest line, then the way to the elder dragon. */
	private static String next(ServerPlayer player) {
		StoryBook.Chapter chapter = BandConfig.INSTANCE.story ? Stories.of(player).now() : null;
		if (chapter != null && !chapter.id().equals("wing")) {
			return chapter.id();
		}
		if (!BandConfig.INSTANCE.story && !did(player, "nether", "end")) {
			return "pages"; // nothing leads them, so the torn pages do
		}
		if (!did(player, "story/wing", "kill/ender_dragon")) {
			return did(player, "end") ? "wing" : did(player, "sites/stronghold") ? "eyes" : "door";
		}
		if (did(player, "elder/ridden")) {
			return PAGES.stream().allMatch(p -> has(player, p)) ? "open" : "pages";
		}
		return did(player, "elder/won") ? "horn"
			: did(player, "elder/lair") ? "first"
			: Elder.knowsRecipe(player) ? "lair"
			: did(player, CHART) ? "back"
			: did(player, MEMORY, "elder/memory") ? "seven"
			: did(player, "dragon_hatched") ? "grow" : "egg";
	}

	/** Someone of the band has thoughts about the chapter that just ended. */
	static void say(ServerPlayer player, StoryBook.Chapter chapter) {
		Role who = SPEAKERS.get(chapter.id());
		if (who != null && Bands.of(player).companion(who) != null) {
			player.sendSystemMessage(net.livingseasons.chat.Voices.say(who, Component.translatable(key("said." + chapter.id()))));
		}
	}
}
