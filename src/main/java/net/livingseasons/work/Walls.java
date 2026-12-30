package net.livingseasons.work;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.band.Band;
import net.livingseasons.band.Bands;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.guards.Guard;
import net.livingseasons.people.Growing;
import net.livingseasons.people.Growth;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.skills.TreeFelling;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.warband.Marauder;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.livingseasons.work.Rampart.Old;
import net.livingseasons.work.Ring.Gate;
import net.livingseasons.work.Ring.Kind;
import net.livingseasons.work.Ring.Part;
import net.livingseasons.work.Ring.Piece;
import net.livingseasons.work.WallPayloads.WallAsk;
import net.livingseasons.work.WallPayloads.WallPage;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Price;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.livingseasons.worldgen.villages.WallStyle;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Walls around home villages: players choose one, builders put it up along the border, gates open and shut, and armies have to break one
 * to get in. When the border moves, the wall moves after it. Nothing of a wall ever takes the place of something that a player has built.
 */
public final class Walls {
	public static final Block GATE = block("village_gate", MapColor.WOOD, BlockSoundSets.WOOD);
	public static final Block PORTCULLIS = block("village_portcullis", MapColor.METAL, BlockSoundSets.IRON);
	/** Villages under attack, and until when. */
	private static final Map<String, Alarm> ALARMS = new HashMap<>();

	/** @param gate the one they attack, or -1 */
	record Alarm(int gate, long until) {
	}

	private Walls() {
	}

	private static Block block(String name, MapColor color, ResourceKey<BlockSoundSet> sound) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new GateBlock(BlockBehaviour.Properties.of().setId(key).mapColor(color).strength(-1, 3600000).sound(sound).noOcclusion().noLootTable()
			.pushReaction(PushReaction.IMMOVEABLE)));
	}

	static void init() {
		Rampart.init();
		PayloadTypeRegistry.clientboundPlay().register(WallPage.TYPE, WallPage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(WallAsk.TYPE, WallAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(WallAsk.TYPE, (payload, context) -> asked(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 5 == 1) {
				for (Rampart wall : List.copyOf(Rampart.all(server))) {
					tick(server, wall);
				}
			}
		});
	}

	static void clear() {
		ALARMS.clear();
	}

	// ---------------------------------------------------------------- blocks

	/** Ground that is there anyway and does as well. */
	private static boolean isFirm(ServerLevel level, BlockPos pos, BlockState there) {
		return !there.is(BlockTags.LOGS) && !there.is(BlockTags.LEAVES) && !there.canBeReplaced() && there.isFaceSturdy(level, pos, Direction.UP);
	}

	/** Whether a block belongs to a wall that is being taken down. */
	private static boolean isOld(Rampart wall, BlockPos pos, BlockState there) {
		return wall.old.stream().anyMatch(o -> o.ring().all().get(pos) instanceof BlockState was && was.getBlock() == there.getBlock());
	}

	/** Whether a block belongs to the wall of any village. */
	public static boolean isPart(ServerLevel level, BlockPos pos, BlockState there) {
		for (Rampart wall : Rampart.all(level.getServer())) {
			for (Ring ring : wall.rings()) {
				BoundingBox b = ring.border;
				if (pos.getX() >= b.minX() - 16 && pos.getX() <= b.maxX() + 16 && pos.getZ() >= b.minZ() - 16 && pos.getZ() <= b.maxZ() + 16 && ring.all().get(pos) instanceof BlockState want && want.getBlock() == there.getBlock()
					&& level(level.getServer(), wall.town) == level) {
					return true;
				}
			}
		}
		return false;
	}

	/** Whether something still has to happen for this. */
	private static boolean isMissing(ServerLevel level, Rampart wall, Part part) {
		BlockState there = level.getBlockState(part.pos()), want = part.state();
		if (want.isAir()) {
			return !there.isAir() && there.getFluidState().isEmpty() && (Blueprint.isLand(level, part.pos()) || isOld(wall, part.pos(), there));
		}
		if (there.getBlock() == want.getBlock()) {
			return want.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && there.getValue(BlockStateProperties.HORIZONTAL_FACING) != want.getValue(BlockStateProperties.HORIZONTAL_FACING);
		}
		if (want.hasProperty(BlockStateProperties.WATERLOGGED) && want.getValue(BlockStateProperties.WATERLOGGED)) {
			return !there.getFluidState().isEmpty() && there.canBeReplaced() || isOld(wall, part.pos(), there);
		}
		if (isOld(wall, part.pos(), there)) {
			return true;
		}
		return Blueprint.isLand(level, part.pos()) && !(want.isSolidRender() && isFirm(level, part.pos(), there));
	}

	/** What still has to be done for a piece. */
	static List<Part> todo(ServerLevel level, Rampart wall, int piece) {
		return wall.ring.parts(piece).stream().filter(p -> isMissing(level, wall, p)).toList();
	}

	static boolean isLoaded(ServerLevel level, Ring ring, int piece) {
		Piece p = ring.pieces.get(piece);
		BlockPos from = middle(ring, p);
		return level.isLoaded(from.offset(-12, 0, -12)) && level.isLoaded(from.offset(12, 0, 12)) && level.isLoaded(from.offset(-12, 0, 12)) && level.isLoaded(from.offset(12, 0, -12));
	}

	/** Somewhere in the middle of a piece, at no certain height. */
	static BlockPos middle(Ring ring, Piece piece) {
		if (piece.type() == Ring.Type.CORNER) {
			BoundingBox b = ring.border;
			int c = piece.side();
			return new BlockPos(c == 0 || c == 3 ? b.minX() - 2 : b.maxX() + 2, 0, c < 2 ? b.minZ() - 2 : b.maxZ() + 2);
		}
		return ring.at(piece.side(), (piece.from() + piece.to()) / 2, 2, 0);
	}

	/** So far before the wall no tree stays, or nobody could see who comes. */
	private static final int CLEAR = 8;

	/** Fells the trees that grow right before a piece of the wall. What they give goes into it. */
	static void clear(ServerLevel level, Rampart wall, int piece) {
		Ring ring = wall.ring;
		Piece p = ring.pieces.get(piece);
		for (int out = 1; out <= CLEAR + 4; out++) {
			for (int k = p.from(); k <= p.to(); k++) {
				if (p.type() != Ring.Type.CORNER) {
					clear(level, wall, ring.at(p.side(), k, out, 0));
				}
			}
			for (int v = 1; v <= CLEAR + 4 && p.type() == Ring.Type.CORNER; v++) {
				clear(level, wall, Ring.corner(ring.border, p.side(), out, v, 0));
			}
		}
	}

	private static void clear(ServerLevel level, Rampart wall, BlockPos column) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(column.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) - 1, column.getZ());
		boolean wood = false;
		for (int i = 0; i < 80; i++, p.move(Direction.DOWN)) {
			BlockState there = level.getBlockState(p);
			if (there.is(BlockTags.LOGS)) {
				wood = true;
			} else if (!there.is(BlockTags.LEAVES) && !there.canBeReplaced()) {
				break;
			} else {
				wood = false;
			}
		}
		if (wood) {
			fell(level, wall, p.above().immutable());
		}
	}

	private static void fell(ServerLevel level, Rampart wall, BlockPos log) {
		long[] logs = TreeFelling.find(level, log, 600).logs();
		if (logs.length > 1) {
			TreeFelling.fellFor(level, logs, ItemStack.EMPTY, stack -> wall.give(Stuff.WOOD, stack.is(ItemTags.LOGS) ? 4 * stack.getCount() : 0));
			if (level.getBlockState(log).is(BlockTags.SAPLINGS)) {
				level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
	}

	/** Puts up one block, and everything that it needs to stand on. */
	static void put(ServerLevel level, Rampart wall, Part part) {
		BlockPos pos = part.pos();
		BlockState want = part.state(), there = level.getBlockState(pos);
		if (isMissing(level, wall, part)) {
			if (there.is(BlockTags.LOGS) && !isOld(wall, pos, there)) {
				// A whole tree goes, and not only the piece of it that is in the way.
				fell(level, wall, pos);
			}
			level.setBlock(pos, want, want.isAir() || want.isSolidRender() ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
		if (!part.down()) {
			return;
		}
		boolean grate = want.hasProperty(BlockStateProperties.WATERLOGGED) && want.getValue(BlockStateProperties.WATERLOGGED);
		WallStyle look = WallStyle.of(wall.ring.style);
		boolean rock = want.equals(look.rock(pos));
		BlockPos.MutableBlockPos p = pos.mutable().move(Direction.DOWN);
		for (int i = 0; i < 24; i++, p.move(Direction.DOWN)) {
			BlockState below = level.getBlockState(p);
			if (grate ? below.getFluidState().isEmpty() || !below.canBeReplaced() : isFirm(level, p, below) || !Blueprint.isLand(level, p)) {
				break;
			}
			level.setBlock(p, rock ? look.rock(p) : want, Block.UPDATE_ALL);
		}
	}

	/** Fences, bars and stairs look at what is beside them, once everything is there. */
	static void settle(ServerLevel level, Ring ring, int piece) {
		for (Part part : ring.parts(piece)) {
			if (part.state().isAir() || part.state().isSolidRender()) {
				continue;
			}
			for (Direction side : new Direction[] {null, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
				BlockPos pos = side == null ? part.pos() : part.pos().relative(side);
				BlockState there = level.getBlockState(pos);
				if (!there.isAir() && !there.isSolidRender() && !(there.getBlock() instanceof GateBlock) && ring.all().get(pos) instanceof BlockState want && want.getBlock() == there.getBlock()) {
					level.setBlock(pos, Block.updateFromNeighbourShapes(there, level, pos), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** Takes a piece of an old wall away, except for what the new one needs too. The material is used again. */
	static void remove(ServerLevel level, Rampart wall, Old old, int piece) {
		Map<BlockPos, BlockState> now = wall.ring == null ? Map.of() : wall.ring.all();
		List<Part> parts = old.ring().parts(piece);
		WallStyle look = WallStyle.of(old.ring().style);
		for (int i = parts.size() - 1; i >= 0; i--) {
			Part part = parts.get(i);
			BlockState there = level.getBlockState(part.pos());
			if (part.state().isAir() || there.getBlock() != part.state().getBlock() || now.get(part.pos()) instanceof BlockState want && want.getBlock() == there.getBlock()) {
				continue;
			}
			boolean rock = part.state().equals(look.rock(part.pos()));
			back(wall, there);
			level.setBlock(part.pos(), there.getFluidState().is(Fluids.WATER) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			BlockPos.MutableBlockPos p = part.pos().mutable().move(Direction.DOWN);
			for (int k = 0; part.down() && k < 24; k++, p.move(Direction.DOWN)) {
				BlockState below = level.getBlockState(p);
				if (below.getBlock() != (rock ? look.rock(p) : part.state()).getBlock() || now.containsKey(p) || !rock && !below.is(BlockTags.LOGS) && !below.is(BlockTags.FENCES) && !below.is(BlockTags.PLANKS) && !below.is(Blocks.IRON_BARS)) {
					break;
				}
				// Stone in the ground stays there: nobody can tell it from what was there before.
				if (rock && !level.getBlockState(p.north()).canBeReplaced() && !level.getBlockState(p.south()).canBeReplaced() && !level.getBlockState(p.east()).canBeReplaced() && !level.getBlockState(p.west()).canBeReplaced()) {
					break;
				}
				level.setBlock(p, below.getFluidState().is(Fluids.WATER) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		old.left().remove(piece);
		wall.old.removeIf(o -> o.left().isEmpty());
	}

	private static void back(Rampart wall, BlockState state) {
		float[] one = new float[Stuff.values().length];
		add(one, state);
		for (Stuff stuff : Stuff.values()) {
			if (one[stuff.ordinal()] > 0) {
				wall.give(stuff, one[stuff.ordinal()]);
			}
		}
	}

	private static void add(float[] sum, BlockState state) {
		if (state.getBlock() instanceof GateBlock) {
			sum[(state.is(PORTCULLIS) ? Stuff.IRON : Stuff.WOOD).ordinal()] += 0.5f * VillagerConfig.INSTANCE.wallCost;
			return;
		}
		Price price = Blueprint.priceOf(state.getBlock());
		if (price.stuff() != null) {
			// Trunks are split for a palisade, so they go further than in a house.
			sum[price.stuff().ordinal()] += (state.is(BlockTags.LOGS) ? 2 : price.much()) * VillagerConfig.INSTANCE.wallCost;
		}
	}

	/** What so many blocks take, in the order of {@link Stuff}. */
	static float[] cost(List<Part> parts) {
		float[] sum = new float[Stuff.values().length];
		parts.stream().filter(p -> !p.state().isAir()).forEach(p -> add(sum, p.state()));
		return sum;
	}

	/** What everything that is not done yet takes, less what has been brought and what comes from the old wall. */
	static int lacks(Rampart wall, Stuff stuff) {
		if (wall.ring == null) {
			return 0;
		}
		float need = -wall.given.get(stuff.ordinal());
		for (int i = 0; i < wall.ring.pieces.size(); i++) {
			if (!wall.done.contains(i)) {
				need += price(wall.ring, i)[stuff.ordinal()];
			}
		}
		for (Old old : wall.old) {
			for (int i : old.left()) {
				need -= price(old.ring(), i)[stuff.ordinal()];
			}
		}
		if (need <= 0) {
			for (int hole : wall.holes) {
				need = Math.max(need, price(wall.ring, hole)[stuff.ordinal()] / 4 - wall.given.get(stuff.ordinal()));
			}
			for (int gate = 0; gate < wall.health.size(); gate++) {
				if (wall.done.contains(gate) && wall.health.get(gate) < most(wall.ring)) {
					need = Math.max(need, WallChores.repair(wall.ring, stuff) - wall.given.get(stuff.ordinal()));
				}
			}
		}
		return Math.max(0, (int) Math.ceil(need));
	}

	private static final Map<Ring, float[][]> PRICES = new java.util.WeakHashMap<>();

	private static float[] price(Ring ring, int piece) {
		return PRICES.computeIfAbsent(ring, r -> {
			float[][] all = new float[r.pieces.size()][];
			for (int i = 0; i < all.length; i++) {
				all[i] = cost(r.parts(i));
			}
			return all;
		})[piece];
	}

	// ---------------------------------------------------------------- gates

	/** How much a gate endures. */
	static int most(Ring ring) {
		return Math.max(1, Math.round(ring.kind.strength * VillagerConfig.INSTANCE.gateStrength));
	}

	private static @Nullable ServerLevel level(MinecraftServer server, String town) {
		Growth growth = Growth.of(server, town);
		return growth == null ? null : server.getLevel(growth.dimension());
	}

	private static void tick(MinecraftServer server, Rampart wall) {
		Ring ring = wall.ring;
		ServerLevel level = ring == null ? null : level(server, wall.town);
		if (level == null) {
			return;
		}
		if (wall.moves == null || wall.moves.length != ring.gates.size()) {
			wall.moves = new long[ring.gates.size()];
		}
		for (int i = 0; i < ring.gates.size(); i++) {
			Gate gate = ring.gates.get(i);
			BlockPos first = ring.panes(gate).getFirst();
			if (wall.isStanding(i) && level.isLoaded(first) && level.isPositionEntityTicking(first)) {
				watch(level, wall, i, gate);
			}
		}
		// Now and then someone looks whether the wall still has no holes.
		if (server.getTickCount() % 40 == 1 && !wall.done.isEmpty()) {
			wall.looked = (wall.looked + 1) % ring.pieces.size();
			int piece = wall.looked;
			if (wall.done.contains(piece) && isLoaded(level, ring, piece) && todo(level, wall, piece).stream().anyMatch(p -> !p.state().isAir() && !(p.state().getBlock() instanceof GateBlock))) {
				wall.holes.add(piece);
			} else {
				wall.holes.remove(piece);
			}
		}
	}

	private static boolean isFriend(Entity e) {
		return e instanceof AbstractVillager v && !(v instanceof Villager one && one.isSleeping()) || e instanceof Guard || e instanceof Ally || e instanceof TraderLlama || e instanceof net.livingseasons.carts.Cart;
	}

	/** Whether a gate should be open now, and moves it. */
	private static void watch(ServerLevel level, Rampart wall, int i, Gate gate) {
		Ring ring = wall.ring;
		long now = level.getGameTime();
		if (wall.moves[i] > now) {
			return;
		}
		List<BlockPos> panes = ring.panes(gate);
		// The ground may hide some of the grate, so all of it counts.
		boolean open = panes.stream().map(level::getBlockState).anyMatch(s -> s.getBlock() instanceof GateBlock && s.getValue(GateBlock.OPEN));
		boolean want = !VillagerConfig.INSTANCE.gatesShut;
		AABB way = AABB.encapsulatingFullBlocks(panes.getFirst(), panes.getLast());
		if (!want) {
			boolean alarm = isAlarm(level, wall.town), player = false, close = false, friend = false, foe = false, within = false;
			for (Entity e : level.getEntities((Entity) null, way.inflate(8, 4, 8), e -> e.isAlive() && !e.isSpectator() && (e instanceof ServerPlayer || e instanceof Mob || isFriend(e)))) {
				double far = Math.sqrt(way.distanceToSqr(e.position()));
				player |= e instanceof ServerPlayer && far < 4.5;
				close |= e instanceof ServerPlayer && far < 1.8;
				// Those who guard it from within want nowhere, while an army is near.
				friend |= isFriend(e) && far < 3.5 && e.getY() < way.maxY - 0.5 && (!alarm || ring.isOutside(e.position()));
				foe |= e instanceof Enemy && e instanceof Mob mob && !Ally.isKept(mob) && (ring.isOutside(e.getX(), e.getZ()) || mob instanceof Marauder);
				within |= way.intersects(e.getBoundingBox());
			}
			long clock = level.getOverworldClockTime() % 24000;
			boolean day = clock < 12600 || clock > 23300;
			// With enemies before it, it opens only for someone who walks right up to it.
			want = close || player && !foe || !foe && (day && !alarm || friend) || open && within && !foe;
		}
		if (want != open) {
			move(level, panes, want);
			wall.moves[i] = now + 20;
		}
	}

	private static void move(ServerLevel level, List<BlockPos> panes, boolean open) {
		for (BlockPos pos : panes) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof GateBlock) {
				level.setBlock(pos, state.setValue(GateBlock.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		BlockPos middle = panes.get(panes.size() / 2);
		level.playSound(null, middle, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.2f, 0.6f);
		SoundEvents.CHAIN.placeSound().ifPresent(sound -> level.playSound(null, middle, sound.value(), SoundSource.BLOCKS, 1.2f, open ? 0.8f : 0.6f));
	}

	/** Puts the grate of a gate back, shut as it is at first. */
	static void hang(ServerLevel level, Rampart wall, int gate) {
		for (Part part : wall.ring.parts(gate)) {
			if (part.state().getBlock() instanceof GateBlock && level.getBlockState(part.pos()).getBlock() != part.state().getBlock() && (Blueprint.isLand(level, part.pos()) || isOld(wall, part.pos(), level.getBlockState(part.pos())))) {
				level.setBlock(part.pos(), part.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		wall.health.set(gate, most(wall.ring));
	}

	// ---------------------------------------------------------------- under attack

	/** What an army comes to: the gate of a village that has a whole wall. Lasts as long as the army does. */
	public static final class Siege {
		private final ServerLevel level;
		private final Rampart wall;
		private final Ring ring;
		private final int gate;

		private Siege(ServerLevel level, Rampart wall, int gate) {
			this.level = level;
			this.wall = wall;
			this.ring = wall.ring;
			this.gate = gate;
		}

		private Gate gate() {
			return ring.gates.get(gate);
		}

		/** Whether the gate still keeps them out. */
		public boolean holds() {
			return wall.ring == ring && wall.isStanding(gate);
		}

		/** From 0 to 1. */
		public float health() {
			return holds() ? wall.health.get(gate) / (float) most(ring) : 0;
		}

		/** So far before the gate. Negative numbers are behind it. */
		public Vec3 before(double out) {
			return ring.before(gate(), out);
		}

		/** Which way the gate looks, as an angle: 0 is east and it goes round by south. */
		public double angle() {
			Direction out = Ring.SIDES[gate().side()];
			return Math.atan2(out.getStepZ(), out.getStepX());
		}

		public boolean isOutside(Vec3 pos) {
			return ring.isOutside(pos);
		}

		/** Whether a place belongs to the village, on the wall or within. */
		public boolean covers(Vec3 pos) {
			return !ring.isOutside(pos);
		}

		/** Close enough to strike the gate. */
		public boolean isAt(Vec3 pos) {
			Vec3 middle = before(2.5);
			return isOutside(pos) && Math.abs(pos.y - middle.y) < 6.5 && (Ring.SIDES[gate().side()].getAxis() == Direction.Axis.Z ? Math.abs(pos.x - middle.x) < 5 && Math.abs(pos.z - middle.z) < 5.5 : Math.abs(pos.z - middle.z) < 5 && Math.abs(pos.x - middle.x) < 5.5);
		}

		/** Everyone knows where they come. */
		public void alarm() {
			ALARMS.put(wall.town, new Alarm(gate, level.getGameTime() + 100));
		}

		/** @return whether it breaks now */
		public boolean strike(int damage) {
			if (!holds() || damage <= 0) {
				return false;
			}
			int before = wall.health.get(gate), after = Math.max(0, before - damage), most = most(ring);
			wall.health.set(gate, after);
			wall.save(level.getServer());
			List<BlockPos> panes = ring.panes(gate());
			BlockPos hit = panes.get(level.getRandom().nextInt(panes.size()));
			BlockState state = level.getBlockState(hit);
			if (state.getBlock() instanceof GateBlock) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), hit.getX() + 0.5, hit.getY() + 0.5, hit.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0);
				level.playSound(null, hit, ring.kind.isStone() ? SoundEvents.ZOMBIE_ATTACK_IRON_DOOR : SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.4f, 0.7f);
			}
			String word = after == 0 ? "broken" : before * 2 >= most && after * 2 < most ? "half" : before == most ? "hit" : "";
			if (!word.isEmpty()) {
				HomeVillages.residents(level.getServer(), wall.town).forEach(p -> p.sendSystemMessage(Component.translatable("livingseasons.wall.gate." + word).withStyle(after == 0 ? ChatFormatting.RED : ChatFormatting.GOLD)));
			}
			if (after > 0) {
				return false;
			}
			for (BlockPos pane : panes) {
				BlockState there = level.getBlockState(pane);
				if (there.getBlock() instanceof GateBlock) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, there), pane.getX() + 0.5, pane.getY() + 0.5, pane.getZ() + 0.5, 8, 0.4, 0.4, 0.4, 0.05);
					level.setBlock(pane, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
			level.playSound(null, hit, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 3, 0.5f);
			HomeVillages.residents(level.getServer(), wall.town).forEach(p -> Deeds.event(p, "wall", "broken", 1));
			return true;
		}

		/** They are beaten. */
		public void won() {
			boolean held = holds();
			HomeVillages.residents(level.getServer(), wall.town).forEach(p -> {
				Deeds.event(p, "wall", "siege", 1);
				if (held) {
					Deeds.event(p, "wall", "held", 1);
				}
			});
		}
	}

	/** The gate that an army goes to, or null if this village has no whole wall. */
	public static @Nullable Siege siege(ServerLevel level, @Nullable Town town, net.minecraft.util.RandomSource random) {
		Rampart wall = town == null ? null : Rampart.of(level.getServer(), town.id());
		if (wall == null || !wall.isWhole() || wall.health.stream().anyMatch(h -> h <= 0)) {
			return null;
		}
		return new Siege(level, wall, random.nextInt(wall.ring.gates.size()));
	}

	static @Nullable Alarm alarm(ServerLevel level, String town) {
		Alarm alarm = ALARMS.get(town);
		return alarm != null && alarm.until > level.getGameTime() ? alarm : null;
	}

	static boolean isAlarm(ServerLevel level, String town) {
		return alarm(level, town) != null;
	}

	/** An army is near a village, wherever its people should look. */
	public static void warn(ServerLevel level, String town) {
		ALARMS.put(town, new Alarm(-1, level.getGameTime() + 100));
	}

	// ---------------------------------------------------------------- choosing

	private static @Nullable String refuse(ServerPlayer player, Rampart wall, Growth growth, Kind kind, int rank) {
		if (!VillagerConfig.INSTANCE.walls) {
			return "off";
		}
		if (wall.ring != null && wall.ring.kind == kind && wall.ring.border.equals(growth.border())) {
			return "there";
		}
		if (player.isCreative()) {
			return null;
		}
		return growth.step().compareTo(kind.from) < 0 ? "step" : rank < 0 ? "no_builder" : rank < kind.rank ? "rank" : null;
	}

	/** Gates where the roads come in. Without roads, one in the middle of each of two sides. */
	private static List<Gate> gates(ServerLevel level, BoundingBox border, int[] ground, @Nullable Ring before) {
		List<Gate> out = new ArrayList<>();
		if (before != null) {
			// The gates that the players know stay where they are, as well as they can.
			for (Gate g : before.gates) {
				BlockPos p = before.at(g.side(), g.at(), 0, 0);
				join(out, Ring.fit(border, g.side(), g.side() % 2 == 0 ? p.getX() - border.minX() : p.getZ() - border.minZ()));
			}
			return out;
		}
		for (BlockPos crossing : RoadTrips.crossings(level, border)) {
			int[] at = Ring.nearest(border, Math.clamp(crossing.getX(), border.minX(), border.maxX()), Math.clamp(crossing.getZ(), border.minZ(), border.maxZ()));
			if (at != null) {
				join(out, Ring.fit(border, at[0], at[1]));
			}
		}
		if (out.isEmpty()) {
			List<Gate> best = new ArrayList<>();
			for (int side = 0; side < 4; side++) {
				best.add(even(border, ground, side));
			}
			best.sort(Comparator.comparingInt(g -> Ring.uneven(ground, border, g)));
			out.addAll(best.subList(0, 2));
		}
		return out;
	}

	/** The most even place for a gate on a side, as close to its middle as may be. */
	private static Gate even(BoundingBox border, int[] ground, int side) {
		int length = side % 2 == 0 ? border.getXSpan() : border.getZSpan();
		Gate best = null;
		double least = Double.MAX_VALUE;
		for (int s = 0; s < length; s++) {
			Gate gate = Ring.fit(border, side, s);
			double worth = Ring.uneven(ground, border, gate) * 8 + Math.abs(gate.at() - length / 2);
			if (worth < least) {
				least = worth;
				best = gate;
			}
		}
		return best;
	}

	/** Two gates side by side are one. */
	private static void join(List<Gate> gates, Gate gate) {
		if (gates.size() < 8 && gates.stream().noneMatch(g -> g.side() == gate.side() && Math.abs(g.at() - gate.at()) < 40)) {
			gates.add(gate);
		}
	}

	/** Begins a wall along the border. @return why not, or null */
	static @Nullable String begin(ServerLevel level, Town town, Growth growth, Kind kind, boolean keep, @Nullable List<Gate> gates) {
		MinecraftServer server = level.getServer();
		Rampart wall = Rampart.make(server, town.id());
		Ring before = wall.ring;
		List<Ring> known = new ArrayList<>();
		if (before != null) {
			known.add(before);
		}
		wall.old.forEach(o -> known.add(o.ring()));
		wall.inner.forEach(o -> known.add(o.ring()));
		int[] ground = Ring.measure(level, growth.border(), kind, known);
		if (ground == null) {
			return "far";
		}
		List<Gate> ways = gates != null ? gates : gates(level, growth.border(), ground, before);
		Ring ring = new Ring(kind, Blueprint.style(level, town), growth.border(), ways, ground, Ring.ways(level, growth.border(), kind, ways, known));
		if (before != null && !wall.done.isEmpty()) {
			Old old = new Old(before, new TreeSet<>(wall.done));
			if (keep && !before.border.equals(ring.border)) {
				wall.inner.add(old);
				for (int i = 0; i < before.gates.size(); i++) {
					move(level, before.panes(before.gates.get(i)), true);
				}
			} else {
				wall.old.add(old);
			}
		}
		List<Integer> health = List.copyOf(wall.health);
		wall.turn(ring);
		// What the old wall has in the same place is there already.
		for (int i = 0; i < ring.pieces.size(); i++) {
			Piece piece = ring.pieces.get(i);
			int was = before == null ? -1 : before.pieces.indexOf(piece);
			if (before != null && before.border.equals(ring.border) && before.kind == kind && was >= 0 && !wall.old.isEmpty() && wall.old.getLast().left().contains(was) && before.parts(was).equals(ring.parts(i))) {
				wall.done.add(i);
				wall.old.getLast().left().remove(was);
				if (piece.type() == Ring.Type.GATE) {
					wall.health.set(i, health.get(was));
				}
			}
		}
		wall.old.removeIf(o -> o.left().isEmpty());
		wall.save(server);
		return null;
	}

	// ---------------------------------------------------------------- finished

	/** A piece of the wall stands. */
	static void finished(ServerLevel level, Rampart wall, int piece, @Nullable Hand by) {
		if (wall.ring.pieces.get(piece).type() == Ring.Type.GATE) {
			hang(level, wall, piece);
		}
		wall.done.add(piece);
		wall.holes.remove(piece);
		MinecraftServer server = level.getServer();
		if (wall.isWhole() && !wall.praised) {
			wall.praised = true;
			for (ServerPlayer player : HomeVillages.residents(server, wall.town)) {
				player.sendSystemMessage(Component.translatable("livingseasons.wall.done", Component.translatable("livingseasons.wall." + wall.ring.kind.getSerializedName())).withStyle(ChatFormatting.GOLD));
				Deeds.event(player, "walled", wall.ring.kind.getSerializedName(), 1);
				if (!wall.inner.isEmpty()) {
					Deeds.event(player, "wall", "inner", 1);
				}
				Deeds.max(player, "max/wall", (wall.ring.border.getXSpan() + wall.ring.border.getZSpan()) * 2);
			}
			for (Villager v : HomeVillages.people(server, wall.town)) {
				People.cheer(v, 6);
			}
		}
		wall.save(server);
	}

	// ---------------------------------------------------------------- the page

	static List<ItemStack> useUp(ServerLevel level, String town, List<ItemStack> bag) {
		Rampart wall = Rampart.of(level.getServer(), town);
		if (wall == null || wall.ring == null) {
			return bag;
		}
		boolean any = false;
		for (Stuff stuff : Stuff.values()) {
			for (ItemStack stack : bag) {
				int lacks = lacks(wall, stuff), worth = lacks > 0 ? Builds.worth(stack, stuff) : 0;
				if (worth > 0) {
					int n = Math.min(stack.getCount(), (lacks + worth - 1) / worth);
					stack.shrink(n);
					wall.give(stuff, n * worth);
					any = true;
				}
			}
		}
		if (any) {
			wall.save(level.getServer());
		}
		return bag.stream().filter(s -> !s.isEmpty()).toList();
	}

	private static void asked(ServerPlayer player, WallAsk ask) {
		MinecraftServer server = player.level().getServer();
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null || !player.isAlive() ? null : Towns.get(server, lives.town());
		Growth growth = town == null ? null : Growth.of(server, town.id());
		ServerLevel level = growth == null ? null : server.getLevel(town.dimension());
		if (level == null) {
			return;
		}
		Rampart wall = Rampart.make(server, town.id());
		String why = null;
		switch (ask.wish()) {
			case BUILD, KEEP -> {
				Kind kind = Kind.values()[Math.clamp(ask.kind(), 0, Kind.values().length - 1)];
				why = refuse(player, wall, growth, kind, Builds.rank(level, town.id()));
				boolean moved = wall.ring != null && !wall.ring.border.equals(growth.border());
				why = why != null ? why : begin(level, town, growth, kind, ask.wish() == WallAsk.Wish.KEEP, null);
				if (why == null) {
					Deeds.event(player, "wall", "begin", 1);
					if (moved) {
						Deeds.event(player, "wall", "moved", 1);
					}
					player.sendSystemMessage(Component.translatable("livingseasons.wall.begun", Component.translatable("livingseasons.wall." + kind.getSerializedName())).withStyle(ChatFormatting.GOLD));
					level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_WORK_MASON, SoundSource.PLAYERS, 1, 0.8f);
				}
			}
			case GATE -> why = wall.ring == null ? null : toggle(player, level, town, growth, wall, ask.x(), ask.z());
			case DOWN -> {
				if (wall.ring != null && !wall.done.isEmpty()) {
					wall.old.add(new Old(wall.ring, new TreeSet<>(wall.done)));
				}
				wall.old.addAll(wall.inner);
				wall.inner.clear();
				wall.turn(null);
				wall.save(server);
			}
			case GIVE -> {
				Inventory bag = player.getInventory();
				int all = 0;
				for (Stuff stuff : Stuff.values()) {
					for (int i = Inventory.INVENTORY_SIZE - 1; i >= Inventory.getSelectionSize(); i--) {
						int lacks = lacks(wall, stuff), worth = lacks <= 0 ? 0 : Builds.worth(bag.getItem(i), stuff);
						if (worth > 0) {
							int n = Math.min(bag.getItem(i).getCount(), (lacks + worth - 1) / worth);
							bag.getItem(i).shrink(n);
							wall.give(stuff, n * worth);
							all += n;
						}
					}
				}
				if (all > 0) {
					bag.setChanged();
					wall.save(server);
					level.playSound(null, player.blockPosition(), SoundEvents.CHEST_CLOSE, SoundSource.PLAYERS, 0.6f, 1);
				}
			}
			case SOLDIERS -> post(player, level, wall);
			default -> {
			}
		}
		if (why != null) {
			Kind kind = Kind.values()[Math.clamp(ask.kind(), 0, Kind.values().length - 1)];
			player.sendSystemMessage(Component.translatable("livingseasons.wall.refuse." + why, Component.translatable(kind.from.key()), Component.translatable(Rank.values()[kind.rank].key())).withStyle(ChatFormatting.RED), true);
		}
		Work.send(player, page(player, level, town, growth));
	}

	/** One more gate at a place, or one less. */
	private static @Nullable String toggle(ServerPlayer player, ServerLevel level, Town town, Growth growth, Rampart wall, int x, int z) {
		Ring ring = wall.ring;
		if (!ring.border.equals(growth.border())) {
			return "moved";
		}
		int[] at = Ring.nearest(ring.border, x, z);
		if (at == null) {
			return null;
		}
		Gate gate = Ring.fit(ring.border, at[0], at[1]);
		List<Gate> gates = new ArrayList<>(ring.gates);
		if (gates.removeIf(g -> g.side() == gate.side() && Math.abs(g.at() - at[1]) <= 12)) {
			if (gates.isEmpty()) {
				return "last_gate";
			}
		} else {
			int before = gates.size();
			join(gates, gate);
			if (gates.size() == before) {
				return "gate_near";
			}
			int[] ground = Ring.measure(level, ring.border, ring.kind, List.of(ring));
			if (ground == null) {
				return "far";
			}
			if (Ring.uneven(ground, ring.border, gate) >= 100) {
				return "gate_water";
			}
			Deeds.event(player, "wall", "gate", 1);
		}
		return begin(level, town, growth, ring.kind, false, gates);
	}

	/** Sends the soldiers of a player to the wall: archers on top of it and the others behind the gates. If they are there already, they come back. */
	private static void post(ServerPlayer player, ServerLevel level, Rampart wall) {
		if (wall.ring == null || player.level() != level) {
			return;
		}
		Band band = Bands.of(player);
		boolean there = band.members().stream().anyMatch(m -> !m.role().companion && m.order() == net.livingseasons.band.Member.Order.HOLD && m.post().isPresent() && isPost(wall, m.post().get().pos()));
		Map<Integer, GlobalPos> posts = new HashMap<>();
		if (!there) {
			List<Vec3> high = Watch.spots(wall, true, -1), low = Watch.spots(wall, false, -1);
			int h = 0, l = 0;
			for (var m : band.members()) {
				if (m.role().companion) {
					continue;
				}
				boolean archer = m.role() == net.livingseasons.band.Role.ARCHER && !high.isEmpty();
				Vec3 spot = archer ? high.get(h++ % high.size()) : low.get(l++ % low.size());
				posts.put(m.id(), GlobalPos.of(level.dimension(), BlockPos.containing(spot)));
			}
		}
		Bands.post(player, posts);
		if (!posts.isEmpty()) {
			Deeds.event(player, "wall", "soldiers", 1);
		}
	}

	private static boolean isPost(Rampart wall, BlockPos pos) {
		return java.util.stream.Stream.concat(Watch.spots(wall, true, -1).stream(), Watch.spots(wall, false, -1).stream()).anyMatch(s -> pos.closerToCenterThan(s, 3));
	}

	/** About what a wall of a kind takes for every block of its length: wood in planks, and stone. */
	private static final float[][] ABOUT = {{4, 0}, {13, 0}, {1.5f, 16}, {2.5f, 18}};

	private static WallPage page(ServerPlayer player, ServerLevel level, Town town, Growth growth) {
		Rampart wall = Rampart.make(level.getServer(), town.id());
		GrowPage grow = Growing.page(level, town, growth, true);
		int rank = Builds.rank(level, town.id()), around = (growth.border().getXSpan() + growth.border().getZSpan()) * 2;
		List<WallPage.Choice> choices = new ArrayList<>();
		for (Kind kind : Kind.values()) {
			String why = refuse(player, wall, growth, kind, rank);
			float[] about = ABOUT[kind.ordinal()];
			choices.add(new WallPage.Choice(kind.getSerializedName(), kind.from.ordinal(), kind.rank, Math.round(around * about[0] * VillagerConfig.INSTANCE.wallCost), Math.round(around * about[1] * VillagerConfig.INSTANCE.wallCost), why == null ? "" : why));
		}
		List<WallPage.GateInfo> gates = new ArrayList<>();
		List<WallPage.Need> waits = new ArrayList<>();
		Ring ring = wall.ring;
		if (ring != null) {
			for (int i = 0; i < ring.gates.size(); i++) {
				BlockPos at = ring.at(ring.gates.get(i).side(), ring.gates.get(i).at(), 2, 0);
				gates.add(new WallPage.GateInfo(at.getX(), at.getZ(), !wall.done.contains(i) ? -1 : Math.clamp(wall.health.get(i) * 100L / most(ring), wall.health.get(i) > 0 ? 1 : 0, 100)));
			}
			for (Stuff stuff : Stuff.values()) {
				if (lacks(wall, stuff) > 0) {
					waits.add(new WallPage.Need(stuff.ordinal(), lacks(wall, stuff)));
				}
			}
		}
		int bows = 0, swords = 0;
		for (Villager v : Work.workers(level, town.id())) {
			if (v.getAttachedOrThrow(Work.WORKER).job() == Job.DEFENDER) {
				if (Watch.isBow(v.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY))) {
					bows++;
				} else {
					swords++;
				}
			}
		}
		return new WallPage(grow, ring == null ? -1 : ring.kind.ordinal(), ring == null ? 0 : wall.done.size() * 100 / ring.pieces.size(), ring != null && !ring.border.equals(growth.border()),
			ring == null ? growth.border() : ring.border, gates, choices, rank, waits, bows, swords, (int) Bands.of(player).members().stream().filter(m -> !m.role().companion).count());
	}

	/** Where builders work on it, as if there was a post: one place for each village. */
	static @Nullable BlockPos site(ServerLevel level, String town) {
		Rampart wall = Rampart.of(level.getServer(), town);
		if (wall == null) {
			return null;
		}
		Ring ring = wall.ring != null ? wall.ring : wall.old.isEmpty() ? null : wall.old.getFirst().ring();
		return ring == null ? null : BlockPos.containing(ring.before(ring.gates.getFirst(), -4));
	}

	/** The ground beside a piece, inside the wall. */
	static Vec3 beside(ServerLevel level, Ring ring, int piece) {
		Piece p = ring.pieces.get(piece);
		BoundingBox b = ring.border;
		BlockPos at = p.type() == Ring.Type.CORNER ? new BlockPos(p.side() == 0 || p.side() == 3 ? b.minX() + 1 : b.maxX() - 1, 0, p.side() < 2 ? b.minZ() + 1 : b.maxZ() - 1) : ring.at(p.side(), (p.from() + p.to()) / 2, -1, 0);
		return Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at));
	}
}
