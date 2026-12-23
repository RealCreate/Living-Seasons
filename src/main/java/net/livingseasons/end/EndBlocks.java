package net.livingseasons.end;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.NetherRootsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.UntintedParticleLeavesBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour.OffsetType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/** The blocks of our End. Their looks, drops, recipes and tags are written by tools/end/build_end.py. */
public final class EndBlocks {
	/** Ground that the plants of the End stand on. */
	public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, LivingSeasons.id("end_ground"));
	/** Everything with an item, in the order of the creative menu. */
	static final List<Block> WITH_ITEM = new ArrayList<>();

	public static final Block VOIDSTONE = register("voidstone", Block::new, stone(MapColor.TERRACOTTA_BLUE).strength(2.5f, 8));
	public static final Block VOIDSTONE_BRICKS = register("voidstone_bricks", Block::new, stone(MapColor.TERRACOTTA_BLUE).strength(3, 9).sound(BlockSoundSets.DEEPSLATE_BRICKS));
	public static final Block VOIDSTONE_BRICK_STAIRS = register("voidstone_brick_stairs", p -> new StairBlock(VOIDSTONE_BRICKS.defaultBlockState(), p), stone(MapColor.TERRACOTTA_BLUE).strength(3, 9).sound(BlockSoundSets.DEEPSLATE_BRICKS));
	public static final Block VOIDSTONE_BRICK_SLAB = register("voidstone_brick_slab", SlabBlock::new, stone(MapColor.TERRACOTTA_BLUE).strength(3, 9).sound(BlockSoundSets.DEEPSLATE_BRICKS));
	public static final Block CHISELED_VOIDSTONE = register("chiseled_voidstone", Block::new, stone(MapColor.TERRACOTTA_BLUE).strength(3, 9).sound(BlockSoundSets.DEEPSLATE_BRICKS).lightLevel(s -> 9));

	public static final Block CHORUS_MOSS = turf("chorus_moss", MapColor.COLOR_MAGENTA);
	public static final Block STARLIT_TURF = turf("starlit_turf", MapColor.TERRACOTTA_CYAN);
	public static final Block AMBER_TURF = turf("amber_turf", MapColor.COLOR_ORANGE);

	public static final Wood DUSKWOOD = new Wood("duskwood", MapColor.COLOR_PURPLE, MapColor.COLOR_MAGENTA);
	public static final Wood AMBERWOOD = new Wood("amberwood", MapColor.COLOR_ORANGE, MapColor.COLOR_YELLOW);
	/** Old wood that amber runs out of. Nothing brings the amber back once it is taken. */
	public static final Block WEEPING_AMBERWOOD_LOG = register("weeping_amberwood_log", RotatedPillarBlock::new, wood(MapColor.COLOR_ORANGE).strength(3).lightLevel(s -> 10));

	public static final Block DUSK_SPROUTS = register("dusk_sprouts", EndBlocks::plant, plant(MapColor.COLOR_MAGENTA).replaceable());
	public static final Block STARLIT_GRASS = register("starlit_grass", EndBlocks::plant, plant(MapColor.COLOR_CYAN).replaceable());
	public static final Block AMBER_FERN = register("amber_fern", EndBlocks::plant, plant(MapColor.COLOR_ORANGE).replaceable());
	public static final Block STARBLOOM = register("starbloom", EndBlocks::plant, plant(MapColor.COLOR_LIGHT_BLUE).lightLevel(s -> 9));
	public static final Block GLOWCAP = register("glowcap", EndBlocks::plant, plant(MapColor.COLOR_PINK).lightLevel(s -> 10));
	public static final Block LUMEN_VINES = register("lumen_vines", LumenVinesBlock::new, Properties.of().mapColor(MapColor.PLANT).noCollision().instabreak()
		.sound(BlockSoundSets.CAVE_VINES).pushReaction(PushReaction.POPPED).lightLevel(s -> s.getValue(BlockStateProperties.BERRIES) ? 13 : 2));

	public static final Block AZURE_CRYSTAL = register("azure_crystal", Block::new, crystal(MapColor.COLOR_LIGHT_BLUE).sound(BlockSoundSets.AMETHYST_BLOCK).lightLevel(s -> 9));
	public static final Block AZURE_CRYSTAL_CLUSTER = register("azure_crystal_cluster", p -> new AmethystClusterBlock(12, 13, p), cluster(MapColor.COLOR_LIGHT_BLUE));
	public static final Block ROSE_CRYSTAL = register("rose_crystal", Block::new, crystal(MapColor.COLOR_PINK).sound(BlockSoundSets.AMETHYST_BLOCK).lightLevel(s -> 9));
	public static final Block ROSE_CRYSTAL_CLUSTER = register("rose_crystal_cluster", p -> new AmethystClusterBlock(12, 13, p), cluster(MapColor.COLOR_PINK));

	public static final Block GALE_VENT = register("gale_vent", GaleVentBlock::new, stone(MapColor.SAND).strength(2, 9).lightLevel(s -> 7));
	public static final Block STAR_LAMP = register("star_lamp", Block::new, Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.6f).sound(BlockSoundSets.LANTERN).lightLevel(s -> 15));
	public static final Block STAR_ALTAR = register("star_altar", StarAltarBlock::new, Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1, 3600000).noLootTable().lightLevel(s -> 12));

	/** Everything that is made of one kind of tree. */
	public static final class Wood {
		public final Block stripped, strippedWood, log, wood, planks, stairs, slab, fence, gate, door, trapdoor, leaves;

		Wood(String name, MapColor color, MapColor leafColor) {
			stripped = register("stripped_" + name + "_log", RotatedPillarBlock::new, wood(color).strength(2));
			strippedWood = register("stripped_" + name + "_wood", RotatedPillarBlock::new, wood(color).strength(2));
			log = register(name + "_log", p -> new BarkBlock(stripped, p), wood(color).strength(2));
			wood = register(name + "_wood", p -> new BarkBlock(strippedWood, p), wood(color).strength(2));
			Supplier<Properties> cut = () -> Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASS).strength(2, 3).sound(BlockSoundSets.NETHER_WOOD);
			planks = register(name + "_planks", Block::new, cut.get());
			stairs = register(name + "_stairs", p -> new StairBlock(planks.defaultBlockState(), p), cut.get());
			slab = register(name + "_slab", SlabBlock::new, cut.get());
			fence = register(name + "_fence", FenceBlock::new, cut.get());
			gate = register(name + "_fence_gate", p -> new FenceGateBlock(WoodType.WARPED, p), cut.get().forceSolidOn());
			door = register(name + "_door", p -> new DoorBlock(BlockSetType.WARPED, p), cut.get().strength(3).noOcclusion().pushReaction(PushReaction.POPPED));
			trapdoor = register(name + "_trapdoor", p -> new TrapDoorBlock(BlockSetType.WARPED, p), cut.get().strength(3).noOcclusion().isValidSpawn((s, l, at, type) -> false));
			leaves = register(name + "_leaves", p -> new UntintedParticleLeavesBlock(0.02f, name.equals("duskwood") ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.WAX_ON, Optional.empty(), p),
				Properties.of().mapColor(leafColor).strength(0.2f).randomTicks().sound(BlockSoundSets.CHERRY_LEAVES).noOcclusion().lightLevel(s -> 7).isValidSpawn((s, l, at, type) -> false)
					.isSuffocating((s, l, at) -> false).isRedstoneConductor((s, l, at) -> false).pushReaction(PushReaction.POPPED));
		}
	}

	private EndBlocks() {
	}

	private static Properties stone(MapColor color) {
		return Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops();
	}

	private static Properties wood(MapColor color) {
		return Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASS).sound(BlockSoundSets.STEM);
	}

	private static Properties crystal(MapColor color) {
		return Properties.of().mapColor(color).strength(1.5f).requiresCorrectToolForDrops();
	}

	private static Properties cluster(MapColor color) {
		return crystal(color).forceSolidOn().noOcclusion().sound(BlockSoundSets.AMETHYST_CLUSTER).lightLevel(s -> 10).pushReaction(PushReaction.POPPED);
	}

	private static Properties plant(MapColor color) {
		return Properties.of().mapColor(color).noCollision().instabreak().sound(BlockSoundSets.ROOTS).offsetType(OffsetType.XZ).pushReaction(PushReaction.POPPED);
	}

	private static Block plant(Properties properties) {
		return new NetherRootsBlock(GROUND, properties);
	}

	private static Block turf(String name, MapColor color) {
		return register(name, Block::new, stone(color).strength(3, 9).sound(BlockSoundSets.NYLIUM));
	}

	private static Block register(String name, Function<Properties, Block> factory, Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		WITH_ITEM.add(block);
		return block;
	}

	static void init() {
	}
}
