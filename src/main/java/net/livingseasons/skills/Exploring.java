package net.livingseasons.skills;

import net.livingseasons.paths.PathGoals;
import net.livingseasons.paths.PathQuests;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Exploration: XP for seeing new things. Every 5 seconds it looks at the biome, the structure and the stretch of land a
 * player stands in, and remembers what each player has seen, so that nothing pays twice.
 */
public final class Exploring {
	public static final AttachmentType<Seen> SEEN = AttachmentRegistry.create(LivingSeasons.id("explored"),
		b -> b.persistent(Seen.CODEC).copyOnDeath().initializer(Seen::new));

	private static final int BIOME_XP = 80;
	private static final int STRUCTURE_XP = 60;
	private static final int NEW_KIND_XP = 90;
	private static final int LAND_XP = 25;
	private static final int FRESH_EYES_TICKS = 6000;

	/** When each player's Fresh Eyes end, in game time. */
	private static final Map<UUID, Long> FRESH_UNTIL = new HashMap<>();

	private Exploring() {
	}

	/**
	 * What one player has seen.
	 *
	 * @param biomes     biome ids. One found outside the Overworld starts with "*"
	 * @param kinds      kinds of structure, such as "minecraft:village"
	 * @param structures each single structure
	 * @param land       each stretch of land, 128 by 128 blocks
	 */
	public record Seen(Set<String> biomes, Set<String> kinds, Set<Long> structures, Set<Long> land) {
		private static <T> Codec<Set<T>> set(Codec<T> codec) {
			return codec.listOf().xmap(HashSet::new, List::copyOf);
		}

		static final Codec<Seen> CODEC = RecordCodecBuilder.create(i -> i.group(
			set(Codec.STRING).optionalFieldOf("biomes", Set.of()).forGetter(Seen::biomes),
			set(Codec.STRING).optionalFieldOf("kinds", Set.of()).forGetter(Seen::kinds),
			set(Codec.LONG).optionalFieldOf("structures", Set.of()).forGetter(Seen::structures),
			set(Codec.LONG).optionalFieldOf("land", Set.of()).forGetter(Seen::land)
		).apply(i, Seen::new));

		public Seen {
			biomes = new HashSet<>(biomes);
			kinds = new HashSet<>(kinds);
			structures = new HashSet<>(structures);
			land = new HashSet<>(land);
		}

		Seen() {
			this(Set.of(), Set.of(), Set.of(), Set.of());
		}
	}

	static void clear() {
		FRESH_UNTIL.clear();
	}

	private static long dimension(ResourceKey<Level> dimension) {
		return dimension.identifier().hashCode() & 0xFFFFL;
	}

	/** The stretch of land that a place lies in, as {@link Seen#land} remembers it. */
	public static long stretch(ResourceKey<Level> dimension, int x, int z) {
		return dimension(dimension) << 48 | (x >> 7 & 0xFFFFFFL) << 24 | z >> 7 & 0xFFFFFFL;
	}

	/** Gives the middle of every stretch of land that a player has been to in a dimension. */
	public static void eachStretch(ServerPlayer player, ResourceKey<Level> dimension, BiConsumer<Integer, Integer> middles) {
		for (long stretch : player.getAttachedOrCreate(SEEN).land) {
			if (stretch >>> 48 == dimension(dimension)) {
				// The sign is in the highest of 24 bits.
				middles.accept(((int) (stretch >> 24) << 8 >> 8) * 128 + 64, ((int) stretch << 8 >> 8) * 128 + 64);
			}
		}
	}

	/** One look around. Public for the tests. */
	public static void look(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		ServerLevel level = player.level();
		BlockPos pos = player.blockPosition();
		Seen seen = player.getAttachedOrCreate(SEEN);
		boolean abroad = level.dimension() != Level.OVERWORLD;
		int xp = 0;
		Component found = null;

		long dimension = dimension(level.dimension());
		if (seen.land.add(stretch(level.dimension(), pos.getX(), pos.getZ()))) {
			xp += LAND_XP;
			PathQuests.happened(player, PathGoals.Event.LAND, "", 1);
		}
		ResourceKey<Biome> biome = level.getBiome(pos).unwrapKey().orElse(null);
		if (biome != null && seen.biomes.add((abroad ? "*" : "") + biome.identifier())) {
			xp += BIOME_XP;
			found = Component.translatable("biome." + biome.identifier().getNamespace() + "." + biome.identifier().getPath().replace('/', '.'));
		}
		StructureStart start = structureAt(level, pos);
		if (start != null) {
			Identifier id = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
			if (id != null && seen.structures.add(dimension << 48 ^ start.getChunkPos().pack() * 31 + id.hashCode())) {
				xp += STRUCTURE_XP;
				String kind = kind(id);
				if (seen.kinds.add(kind)) {
					xp += NEW_KIND_XP;
				}
				found = Component.literal(name(kind));
			}
		}
		if (xp > 0) {
			player.setAttached(SEEN, seen); // marks it for saving
			Skills.addXp(player, Skill.EXPLORATION, xp);
		}
		if (found != null) {
			discovered(player, found);
		}
		replay(player, seen);
	}

	/**
	 * The structure a player is in, or null. A village or a temple counts anywhere in its bounds, also in the
	 * street, but one below ground only counts inside its rooms, or a mineshaft would be found from above.
	 */
	private static @Nullable StructureStart structureAt(ServerLevel level, BlockPos pos) {
		for (StructureStart start : Compat.structuresAt(level.structureManager(), new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4))) {
			if (start.getBoundingBox().isInside(pos) && (start.getStructure().step() == GenerationStep.Decoration.SURFACE_STRUCTURES
				|| start.getPieces().stream().anyMatch(piece -> piece.getBoundingBox().isInside(pos)))) {
				return start;
			}
		}
		return null;
	}

	/** Trials count everything a player has ever seen, also from before the trial began. */
	private static void replay(ServerPlayer player, Seen seen) {
		SkillData data = Skills.data(player);
		int passed = data.passed(Skill.EXPLORATION);
		if (passed >= Skill.EXPLORATION.trials.size()) {
			return;
		}
		Trial trial = Skill.EXPLORATION.trials.get(passed);
		if (data.trialCount(trial) >= trial.goal()) {
			return;
		}
		if (trial.kind() == Trial.Kind.BIOME) {
			for (String b : seen.biomes) {
				Skills.trialEvent(player, Skill.EXPLORATION, Trial.Kind.BIOME, b, 1, b.startsWith("*") ? 1 : 0);
			}
		} else {
			for (String k : seen.kinds) {
				Skills.trialEvent(player, Skill.EXPLORATION, Trial.Kind.STRUCTURE, k, 1, 0);
			}
		}
	}

	private static void discovered(ServerPlayer player, Component what) {
		player.sendSystemMessage(Component.literal("Discovered: ").withStyle(ChatFormatting.GOLD).append(Component.empty().withStyle(ChatFormatting.WHITE).append(what)));
		player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1f);
		SkillData data = Skills.data(player);
		if (data.has(Perk.FRESH_EYES)) {
			FRESH_UNTIL.put(player.getUUID(), player.level().getServer().overworld().getGameTime() + FRESH_EYES_TICKS);
		}
		if (data.rank(Upgrade.TALES) > 0) {
			player.giveExperiencePoints(Math.round(data.value(Upgrade.TALES)));
		}
		if (data.has(Perk.TRAILBLAZER)) {
			player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, true, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.SPEED, 1200, 0, true, false, true));
		}
	}

	/** "minecraft:village_plains" and "minecraft:village_desert" are both villages. */
	static String kind(Identifier id) {
		String path = id.getPath();
		for (String kind : new String[]{"village", "mineshaft", "shipwreck", "ocean_ruin", "ruined_portal"}) {
			if (path.startsWith(kind)) {
				return id.getNamespace() + ":" + kind;
			}
		}
		return id.toString();
	}

	private static String name(String kind) {
		StringBuilder out = new StringBuilder();
		for (String word : kind.substring(Math.max(kind.indexOf(':'), kind.lastIndexOf('/')) + 1).split("_")) {
			if (!word.isEmpty()) {
				out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
		}
		return out.toString();
	}

	/** Fresh Eyes: more XP in every skill for a while after a discovery. */
	static boolean freshEyes(ServerPlayer player) {
		Long until = FRESH_UNTIL.get(player.getUUID());
		return until != null && player.level().getServer().overworld().getGameTime() < until && Skills.data(player).has(Perk.FRESH_EYES);
	}

	// --- Movement and sight ---

	/** Four times a second. */
	static void onRoad(ServerPlayer player, boolean perk) {
		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed == null) {
			return;
		}
		var id = LivingSeasons.id("road");
		boolean on = perk && player.onGround() && isRoad(player.level().getBlockState(player.getOnPos()));
		// In the air it stays as it was, so that jumping along a road does not stutter.
		if (on && !speed.hasModifier(id)) {
			speed.addTransientModifier(new AttributeModifier(id, 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		} else if (!on && speed.hasModifier(id) && (!perk || player.onGround())) {
			speed.removeModifier(id);
		}
	}

	private static boolean isRoad(BlockState state) {
		return state.is(Blocks.DIRT_PATH) || state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)
			|| state.is(Blocks.STONE_BRICKS) || state.is(Blocks.PACKED_MUD) || state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.SMOOTH_RED_SANDSTONE)
			|| state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS);
	}

	/** Every 5 seconds: night vision wherever no daylight ever comes. */
	static void caveEyes(ServerPlayer player, SkillData data) {
		if (data.has(Perk.CAVE_EYES) && player.level().dimension() == Level.OVERWORLD
			&& player.level().getBrightness(net.minecraft.world.level.LightLayer.SKY, player.blockPosition()) == 0) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true));
		}
	}
}
