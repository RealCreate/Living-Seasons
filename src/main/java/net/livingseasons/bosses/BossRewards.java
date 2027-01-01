package net.livingseasons.bosses;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.together.Company;
import net.livingseasons.together.Owed;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who has beaten which season boss how often, and what each win pays. More with every win, and nothing twice in one season. */
public final class BossRewards {
	private static final String KIND = "kind", RANK = "rank", COUNTS = "counts";

	/** @param wins by boss, and the season of the last one, counted from the start of the world */
	private record Wins(Map<String, Integer> wins, Map<String, Integer> last) {
		static final Wins NONE = new Wins(Map.of(), Map.of());
		static final Codec<Wins> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("wins", Map.of()).forGetter(Wins::wins),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("last", Map.of()).forGetter(Wins::last)
		).apply(i, Wins::new));
	}

	/** Kept by the world, so that it also counts for players who are away when the boss falls. */
	private static final AttachmentType<Map<UUID, Wins>> WINS = AttachmentRegistry.create(LivingSeasons.id("boss_wins"),
		b -> b.persistent(Codec.unboundedMap(net.minecraft.core.UUIDUtil.STRING_CODEC, Wins.CODEC)));
	/** How many seasons have begun in this world, times four plus the one that is now. */
	private static final AttachmentType<Integer> SEASONS = AttachmentRegistry.<Integer>create(LivingSeasons.id("boss_seasons"), b -> b.persistent(Codec.INT));

	private BossRewards() {
	}

	static void init() {
		Owed.register("season_boss", BossRewards::pay);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 40 == 11) {
				season(server);
			}
		});
	}

	/** The number of this season. Goes up whenever the season changes. */
	public static int season(MinecraftServer server) {
		ServerLevel level = server.overworld();
		int now = SeasonClock.season().ordinal(), known = level.getAttachedOrElse(SEASONS, -1);
		if (known < 0 || known % 4 != now) {
			known = (known < 0 ? 0 : known / 4 + 1) * 4 + now;
			level.setAttached(SEASONS, known);
		}
		return known;
	}

	private static Wins of(MinecraftServer server, UUID id) {
		return server.overworld().getAttachedOrElse(WINS, Map.of()).getOrDefault(id, Wins.NONE);
	}

	public static int wins(ServerPlayer player, BossKind kind) {
		return of(player.level().getServer(), player.getUUID()).wins.getOrDefault(kind.id, 0);
	}

	/** Whether this player has beaten it this season already. */
	public static boolean done(ServerPlayer player, BossKind kind) {
		MinecraftServer server = player.level().getServer();
		return BossConfig.INSTANCE.oncePerSeason && of(server, player.getUUID()).last.getOrDefault(kind.id, -1) == season(server);
	}

	/** What a player's skill adds to a boss's health: it grows with them. */
	public static float grown(ServerPlayer player) {
		if (!SkillsConfig.INSTANCE.skills) {
			return 1;
		}
		SkillData data = Skills.data(player);
		Skill weapon = MountDemand.bestWeapon(data);
		return 1 + 0.004f * data.bestLevel(weapon) + 0.15f * data.prestige(weapon);
	}

	static void won(ServerLevel level, SeasonBoss boss, List<UUID> fighters) {
		MinecraftServer server = level.getServer();
		int now = season(server);
		Map<UUID, Wins> all = new HashMap<>(level.getServer().overworld().getAttachedOrElse(WINS, Map.of()));
		String id = boss.kind.id;
		MutableComponent names = Component.empty();
		Map<UUID, CompoundTag> owed = new HashMap<>();
		int said = 0;
		for (UUID who : fighters) {
			Wins old = all.getOrDefault(who, Wins.NONE);
			int before = old.wins.getOrDefault(id, 0);
			boolean counts = !BossConfig.INSTANCE.oncePerSeason || old.last.getOrDefault(id, -1) != now;
			CompoundTag about = Company.won(new CompoundTag(), fighters.size());
			about.putString(KIND, id);
			// Whoever helps against a boss that is stronger than their own is paid for what they have earned themselves.
			about.putInt(RANK, Math.min(before, boss.rank()));
			about.putBoolean(COUNTS, counts);
			owed.put(who, about);
			if (counts) {
				Map<String, Integer> wins = new HashMap<>(old.wins), last = new HashMap<>(old.last);
				wins.put(id, before + 1);
				last.put(id, now);
				all.put(who, new Wins(Map.copyOf(wins), Map.copyOf(last)));
			}
			if (server.getPlayerList().getPlayer(who) instanceof ServerPlayer p) {
				names.append(said++ == 0 ? "" : ", ").append(p.getDisplayName());
			}
		}
		server.overworld().setAttached(WINS, Map.copyOf(all));
		owed.forEach((who, about) -> Owed.pay(server, who, "season_boss", about));
		if (said > 0) {
			server.getPlayerList().broadcastSystemMessage(Component.translatable("livingseasons.boss.won", names, boss.getType().getDescription()).withStyle(ChatFormatting.GOLD), false);
		}
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}

	/** How much of its material a boss leaves, and how many hearts, by how often it was beaten before. */
	public static int materials(int rank) {
		return Math.min(32, 6 + 2 * rank);
	}

	public static int hearts(int rank) {
		return Math.min(6, 1 + rank / 2);
	}

	private static void pay(ServerPlayer player, CompoundTag about, boolean late) {
		BossKind kind = null;
		for (BossKind k : BossKind.values()) {
			kind = k.id.equals(about.getStringOr(KIND, "")) ? k : kind;
		}
		if (kind == null) {
			return;
		}
		if (!about.getBooleanOr(COUNTS, true)) {
			player.sendSystemMessage(Component.translatable("livingseasons.boss.helped").withStyle(ChatFormatting.GRAY));
			return;
		}
		int rank = about.getIntOr(RANK, 0);
		give(player, new ItemStack(BossItems.material(kind), materials(rank)));
		give(player, new ItemStack(BossItems.heart(kind), hearts(rank)));
		if (kind == BossKind.HOLLOW_REAPER) {
			Feast.loot(rank).forEach(stack -> give(player, stack));
		}
		if (RuneConfig.INSTANCE.runes) {
			// First the one for weapons, then the one for armor, and from the third win on both.
			for (int i = 0; i < 2; i++) {
				if (rank >= 2 || rank % 2 == i) {
					rune(player, BossPowers.runes(kind).get(i));
				}
			}
		}
		if (SkillsConfig.INSTANCE.skills) {
			int xp = Math.min(3000, 800 + 200 * rank);
			Skills.addXp(player, MountDemand.bestWeapon(Skills.data(player)), xp);
			Skills.addXp(player, Skill.TOUGHNESS, xp);
		}
		player.sendSystemMessage(Component.translatable("livingseasons.boss.paid", new ItemStack(BossItems.heart(kind)).getHoverName()).withColor(kind.color));
		Deeds.event(player, "boss", kind.id, 1);
		Deeds.max(player, "max/boss_rank", rank + 1);
		Company.paid(player, about, "season_boss");
	}

	private static void rune(ServerPlayer player, ResourceKey<Enchantment> key) {
		Holder<Enchantment> rune = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).orElse(null);
		if (rune != null) {
			give(player, Carving.stack(rune, true, 1));
		}
	}
}
