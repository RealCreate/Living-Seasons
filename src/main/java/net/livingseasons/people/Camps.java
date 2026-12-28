package net.livingseasons.people;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** The banner that begins a village of one's own: a fire, two tents and the first couple. */
public final class Camps {
	/** How far a camp reaches, and how far it has to be from other villages, in blocks. */
	private static final int RADIUS = 40;
	private static final int APART = 160;
	/** How far apart the ground under it may be. */
	private static final int UNEVEN = 3;
	private static final int TENT = 6;

	private static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("settlers_banner"));
	public static final Item BANNER = Registry.register(BuiltInRegistries.ITEM, KEY, new Banner(new Item.Properties().setId(KEY).stacksTo(1).rarity(Rarity.UNCOMMON)));

	private Camps() {
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> output.accept(BANNER));
	}

	private static final class Banner extends Item {
		Banner(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult useOn(UseOnContext context) {
			if (!(context.getPlayer() instanceof ServerPlayer player)) {
				return InteractionResult.SUCCESS;
			}
			BlockPos at = context.getClickedPos().relative(context.getClickedFace());
			String refused = refuse(player, at, context.getHorizontalDirection());
			if (refused != null) {
				player.sendSystemMessage(Component.translatable("livingseasons.camp." + refused).withStyle(ChatFormatting.RED), true);
				return InteractionResult.FAIL;
			}
			context.getItemInHand().consume(1, player);
			build(player.level(), ground(player.level(), at.getX(), at.getZ()), context.getHorizontalDirection(), context.getHorizontalDirection().getClockWise(), player);
			return InteractionResult.SUCCESS_SERVER;
		}
	}

	/** @return why it can't be here, or null if it can */
	static @org.jspecify.annotations.Nullable String refuse(ServerPlayer player, BlockPos at, Direction ahead) {
		ServerLevel level = player.level();
		if (level.dimension() != Level.OVERWORLD) {
			return "overworld";
		}
		if (HomeVillages.of(player) != null) {
			return "has_home";
		}
		BlockPos center = ground(level, at.getX(), at.getZ());
		Direction side = ahead.getClockWise();
		int low = center.getY(), high = low;
		for (int a = -4; a <= 4; a += 2) {
			for (int s = -TENT - 3; s <= TENT + 3; s += 3) {
				BlockPos spot = center.relative(ahead, a).relative(side, s);
				if (!level.isLoaded(spot)) {
					return "uneven";
				}
				BlockPos top = ground(level, spot.getX(), spot.getZ());
				low = Math.min(low, top.getY());
				high = Math.max(high, top.getY());
				BlockState under = level.getBlockState(top.below());
				if (!under.getFluidState().isEmpty()) {
					return "water";
				}
				if (under.is(BlockTags.LOGS)) {
					return "trees";
				}
			}
		}
		if (high - low > UNEVEN || Math.abs(at.getY() - center.getY()) > UNEVEN) {
			return "uneven";
		}
		BlockPos near = level.findNearestMapStructure(StructureTags.VILLAGE, center, 6, false);
		if (near != null && Math.hypot(near.getX() - center.getX(), near.getZ() - center.getZ()) < APART || Towns.isNear(level, center, APART)) {
			return "too_near";
		}
		return null;
	}

	/** The first free block above the ground. Leaves and plants don't count. */
	private static BlockPos ground(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).mutable();
		while (pos.getY() > level.getMinY() && level.getBlockState(pos.below()).canBeReplaced() && level.getBlockState(pos.below()).getFluidState().isEmpty()) {
			pos.move(Direction.DOWN);
		}
		return pos.immutable();
	}

	private static void build(ServerLevel level, BlockPos center, Direction ahead, Direction side, ServerPlayer player) {
		DyeColor[] colors = {DyeColor.RED, DyeColor.BLUE, DyeColor.GREEN, DyeColor.YELLOW, DyeColor.CYAN, DyeColor.ORANGE};
		int color = player.getRandom().nextInt(colors.length);
		put(level, center, Blocks.CAMPFIRE.defaultBlockState());
		tent(level, center.relative(side, TENT), side, ahead, colors[color]);
		tent(level, center.relative(side, -TENT), side.getOpposite(), ahead, colors[(color + 1 + player.getRandom().nextInt(colors.length - 1)) % colors.length]);
		// Seats, stores and light.
		seat(level, center.relative(ahead, 2), side);
		put(level, onGround(level, center.relative(ahead, -4).relative(side, 2)), Blocks.BARREL.defaultBlockState());
		put(level, onGround(level, center.relative(ahead, -4).relative(side, 1)), Blocks.COMPOSTER.defaultBlockState());
		put(level, onGround(level, center.relative(ahead, -4).relative(side, 3)), Blocks.HAY_BLOCK.defaultBlockState());
		for (int s : new int[]{-3, 3}) {
			BlockPos post = onGround(level, center.relative(ahead, 4).relative(side, s));
			put(level, post, Blocks.SPRUCE_FENCE.defaultBlockState());
			put(level, post.above(), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
		}
		Town town = Towns.found(level, center, RADIUS);
		Villages.founder(player, town, VillagerConfig.INSTANCE.friendFrom + 50);
		List<Villager> couple = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			if (EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT) instanceof Villager one) {
				BlockPos spot = onGround(level, center.relative(ahead, -2).relative(side, i == 0 ? -1 : 1));
				one.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, ahead.toYRot(), 0);
				one.setPersistenceRequired();
				one.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.EVENT, null);
				couple.add(one);
			}
		}
		if (couple.size() == 2) {
			People.settle(couple, 0, Folk.of(couple.getFirst().getVillagerData().type()), player.getRandom());
			couple.forEach(level::addFreshEntityWithPassengers);
			Person one = People.of(couple.get(0)), other = People.of(couple.get(1));
			player.sendSystemMessage(Component.translatable("livingseasons.camp.founded", town.name(), one.name(), other.fullName()).withStyle(ChatFormatting.GOLD));
		}
		HomeVillages.moveIn(player, town);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.getX() + 0.5, center.getY() + 1.5, center.getZ() + 0.5, 40, 5, 1.5, 5, 0);
	}

	private static BlockPos onGround(ServerLevel level, BlockPos at) {
		return ground(level, at.getX(), at.getZ());
	}

	private static void seat(ServerLevel level, BlockPos middle, Direction side) {
		for (int s = -1; s <= 1; s++) {
			put(level, onGround(level, middle.relative(side, s)), Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis()));
		}
	}

	/**
	 * A tent of wool with two beds, open toward the fire.
	 *
	 * @param middle the middle of its floor
	 * @param back   away from the fire
	 */
	private static void tent(ServerLevel level, BlockPos middle, Direction back, Direction ahead, DyeColor color) {
		int y = middle.getY();
		for (int a = -3; a <= 3; a++) {
			for (int b = -2; b <= 2; b++) {
				BlockPos top = onGround(level, middle.relative(ahead, a).relative(back, b));
				y = Math.max(y, top.getY());
			}
		}
		BlockPos floor = middle.atY(y);
		// What it stands on looks like the land around it.
		BlockState land = level.getBlockState(onGround(level, middle).below());
		BlockState soil = land.is(Blocks.GRASS_BLOCK) || !land.isCollisionShapeFullBlock(level, middle) || land.hasBlockEntity() || land.is(BlockTags.LEAVES) || land.is(BlockTags.LOGS) ? Blocks.GRASS_BLOCK.defaultBlockState() : land;
		BlockState wool = Blocks.WOOL.pick(color).defaultBlockState(), white = Blocks.WOOL.white().defaultBlockState();
		for (int a = -3; a <= 3; a++) {
			for (int b = -2; b <= 2; b++) {
				BlockPos at = floor.relative(ahead, a).relative(back, b);
				for (BlockPos under = at.below(); under.getY() >= y - UNEVEN - 1 && level.getBlockState(under).canBeReplaced(); under = under.below()) {
					level.setBlock(under, soil.is(Blocks.GRASS_BLOCK) && under.getY() < y - 1 ? Blocks.DIRT.defaultBlockState() : soil, Block.UPDATE_ALL);
				}
				for (int up = 0; up <= 3; up++) {
					// A roof that rises from both sides to a ridge.
					boolean cloth = up == 3 - Math.abs(a) || Math.abs(a) == 3 && up == 0;
					boolean end = b == 2 && up < 3 - Math.abs(a);
					BlockState state = cloth || end ? (end || Math.floorMod(b, 2) == 0 ? wool : white) : Blocks.AIR.defaultBlockState();
					if (!state.isAir() || !level.getBlockState(at.above(up)).isAir() && level.getBlockState(at.above(up)).canBeReplaced()) {
						put(level, at.above(up), state);
					}
				}
			}
		}
		for (int a : new int[]{-1, 1}) {
			BlockPos foot = floor.relative(ahead, a), head = foot.relative(back);
			BlockState bed = Blocks.BED.pick(color).defaultBlockState().setValue(BedBlock.FACING, back);
			put(level, foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
			put(level, head, bed.setValue(BedBlock.PART, BedPart.HEAD));
		}
		put(level, floor.above(2).relative(back, 1), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	/** Never into something that a player or the land has put there, apart from plants and leaves. */
	private static void put(ServerLevel level, BlockPos pos, BlockState state) {
		BlockState there = level.getBlockState(pos);
		if (there.canBeReplaced() || there.is(BlockTags.LEAVES) || there.is(BlockTags.SNOW)) {
			level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}
}
