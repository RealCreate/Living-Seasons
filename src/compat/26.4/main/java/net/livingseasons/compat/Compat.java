package net.livingseasons.compat;

import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.livingseasons.worldgen.rivers.RiverNetwork;
import net.livingseasons.worldgen.rivers.RiverCaves;
import java.util.Set;
import java.util.IdentityHashMap;
import java.util.Collections;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.commands.CommandPermissionLevels;
import net.livingseasons.worldgen.BiomeLookup;
import net.livingseasons.worldgen.TerrainDensity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootContext;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * The few things that differ between Minecraft versions, for Minecraft 26.4.1.
 * Every folder under src/compat has its own copy of this class with the same methods.
 */
public final class Compat {
	/** The Minecraft versions this build is for. */
	public static final String MINECRAFT = "26.4.1";

	private Compat() {
	}

	// --- Commands ---

	public static ArgumentType<Integer> integer(int min, int max) {
		return IntegerArgument.integer(min, max);
	}

	public static int getInteger(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgument.getInteger(context, name);
	}

	public static ArgumentType<Float> floatArg(float min, float max) {
		return FloatArgument.floatArg(min, max);
	}

	public static float getFloat(CommandContext<CommandSourceStack> context, String name) {
		return FloatArgument.getFloat(context, name);
	}

	/** Operators only (permission level 2). */
	public static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);
	}

	// --- Blocks ---

	public static BlockBehaviour.Properties leafLitterSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.LEAF_LITTER);
	}

	public static BlockBehaviour.Properties thinIceSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.BRITTLE_ICE);
	}

	public static BlockBehaviour.Properties rootedDirtSound(BlockBehaviour.Properties properties) {
		return properties.sound(BlockSoundSets.ROOTED_DIRT);
	}

	/** The sound of thin ice cracking under you. */
	public static @Nullable SoundEvent iceCrackSound() {
		return SoundEvents.BRITTLE_ICE_CRACK;
	}

	public static void playSnowBreak(ServerLevel level, BlockPos pos, float volume, float pitch) {
		SoundEvents.SNOW.breakSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, volume, pitch));
	}

	/** Leaf piles pop off when a piston pushes them. */
	public static BlockBehaviour.Properties popsWhenPushed(BlockBehaviour.Properties properties) {
		return properties.pushReaction(PushReaction.POPPED);
	}

	// --- Players ---

	/** Called once a second while a player stands in a blizzard. */
	public static void freezeInBlizzard(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.FREEZING, 50, 0, true, false, true));
	}

	// --- World generation ---

	/** What a structure needs to work out whether and where it would generate in a chunk. */
	public static Structure.GenerationContext structureContext(ServerLevel level, ChunkGenerator generator, ChunkGeneratorStructureState state,
			Structure structure, ChunkPos chunk) {
		return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
			state.randomState().createClimateSampler(SamplerContext.builder().enableCaches().build()), state.randomState(),
			level.getStructureTemplateManager(), state.getLevelSeed(), chunk, level, structure.biomes()::contains);
	}

	/** Biomes as the generator places them, without generating chunks. */
	public static BiomeLookup biomeLookup(ChunkGenerator generator, RandomState random) {
		return generator.getBiomeSource().createResolver(random.createClimateSampler(SamplerContext.builder().enableCaches().build()))::getNoiseBiome;
	}

	/** The generator's terrain density, or null for generators that do not use noise, like superflat. */
	public static @Nullable TerrainDensity terrainDensity(ChunkGenerator generator, RandomState random) {
		if (!(generator instanceof NoiseBasedChunkGenerator noise)) {
			return null;
		}
		var density = random.getSampler(noise.generatorSettings().value().noiseRouter().finalDensity());
		// The caches keep what is the same all the way up a column, such as the continents. They are not safe to share between threads.
		ThreadLocal<SamplerContext> context = ThreadLocal.withInitial(() -> SamplerContext.builder().enableCaches().build());
		RiverCaves caves = RiverCaves.of(generator, random);
		return (x, y, z) -> caves != null && caves.isOpen(x, y, z) ? -1 : density.sampleValue(context.get(), x, y, z);
	}

	/** The rivers of our terrain, or null in a world without them. */
	public static @Nullable RiverNetwork rivers(ChunkGenerator generator, RandomState random) {
		if (!(generator instanceof NoiseBasedChunkGenerator noise)) {
			return null;
		}
		RiverFunction[] found = new RiverFunction[1];
		Set<DensityFunction> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		new DfRewriteRule() {
			@Override
			public DensityFunction rewrite(DensityFunction function) {
				DensityFunction inner = INLINE_REFERENCE.rewrite(function);
				if (inner instanceof RiverFunction rivers) {
					found[0] = rivers;
				} else if (found[0] == null && seen.add(inner)) {
					inner.rewriteChildren(this);
				}
				return function;
			}
		}.rewrite(noise.generatorSettings().value().noiseRouter().finalDensity());
		return found[0] != null && random.getSampler(found[0].forLookup()) instanceof RiverFunction.Sampler s ? s.rivers() : null;
	}

	/** Every structure that reaches into a chunk. */
	public static List<StructureStart> structuresAt(StructureManager structures, ChunkPos chunk) {
		return structures.startsForStructure(chunk.x(), chunk.z(), structure -> true);
	}

	/** Lets a fence or wall connect to its neighbours once the chunk is finished. */
	public static void finishShapeLater(ChunkAccess chunk, BlockPos pos) {
		chunk.markPosForPostProcessing(pos);
	}

	/** An entity that takes part in a loot roll, or null. */
	public static @Nullable Entity lootEntity(LootContext context, ContextKey<Entity> key) {
		return context.getOptional(key);
	}

	// --- Advancements ---

	public static Component title(DisplayInfo display) {
		return display.title();
	}

	public static Component description(DisplayInfo display) {
		return display.description();
	}

	public static AdvancementType frame(DisplayInfo display) {
		return display.type();
	}

	public static ItemStack icon(DisplayInfo display) {
		return display.icon().create();
	}
}
