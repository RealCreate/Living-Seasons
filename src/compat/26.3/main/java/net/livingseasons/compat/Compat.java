package net.livingseasons.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.livingseasons.worldgen.BiomeLookup;
import net.livingseasons.worldgen.TerrainDensity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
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
 * The few things that differ between Minecraft versions, for Minecraft 26.3.
 * Every folder under src/compat has its own copy of this class with the same methods.
 */
public final class Compat {
	/** The Minecraft versions this build is for. */
	public static final String MINECRAFT = "26.3";

	private Compat() {
	}

	// --- Commands ---

	public static ArgumentType<Integer> integer(int min, int max) {
		return IntegerArgumentType.integer(min, max);
	}

	public static int getInteger(CommandContext<CommandSourceStack> context, String name) {
		return IntegerArgumentType.getInteger(context, name);
	}

	public static ArgumentType<Float> floatArg(float min, float max) {
		return FloatArgumentType.floatArg(min, max);
	}

	public static float getFloat(CommandContext<CommandSourceStack> context, String name) {
		return FloatArgumentType.getFloat(context, name);
	}

	/** Operators only (permission level 2). */
	public static Predicate<CommandSourceStack> operators() {
		return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
	}

	// --- Blocks ---

	public static BlockBehaviour.Properties leafLitterSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.LEAF_LITTER);
	}

	public static BlockBehaviour.Properties thinIceSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.GLASS);
	}

	public static BlockBehaviour.Properties rootedDirtSound(BlockBehaviour.Properties properties) {
		return properties.sound(SoundType.ROOTED_DIRT);
	}

	/** The sound of thin ice cracking under you (brittle ice sounds only exist from 26.4 on). */
	public static @Nullable SoundEvent iceCrackSound() {
		return SoundEvents.GLASS_HIT;
	}

	public static void playSnowBreak(ServerLevel level, BlockPos pos, float volume, float pitch) {
		level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, volume, pitch);
	}

	/** Leaf piles pop off when a piston pushes them. */
	public static BlockBehaviour.Properties popsWhenPushed(BlockBehaviour.Properties properties) {
		return properties.pushReaction(PushReaction.POPPED);
	}

	// --- Players ---

	/**
	 * Called once a second while a player stands in a blizzard. Before 26.4 there is no freezing effect,
	 * so this fills the vanilla frost meter (it thaws 2 a tick) until the player is fully frozen and takes damage.
	 */
	public static void freezeInBlizzard(ServerPlayer player) {
		int required = player.getTicksRequiredToFreeze();
		player.setTicksFrozen(Math.min(required + 60, Math.max(player.getTicksFrozen(), 0) + 50));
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
		return (x, y, z) -> density.sampleValue(context.get(), x, y, z);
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
