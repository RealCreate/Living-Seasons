package net.livingseasons.halls;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossProp;
import net.livingseasons.bosses.BossRewards;
import net.livingseasons.compat.Compat;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.SeasonClock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What happens in the halls: guards that wake when someone comes into their room, traps, riddles, and a hall that is full again
 * after a year. The world remembers for each hall what was done in it. Nothing in a hall spawns by itself, so it is no farm.
 */
public final class Halls {
	/**
	 * What was done in one hall. Never changes: every change makes a new one, so that it is saved.
	 *
	 * @param filling how often the hall has been filled, so that coffers know when their time has come again
	 * @param since   the season in which someone first woke something since then, or -1
	 * @param awake   rooms whose guards have come out
	 * @param solved  riddles that are solved
	 * @param won     whether the keeper has fallen since the hall was filled
	 * @param ever    whether it has ever fallen
	 */
	public record State(int filling, int since, List<Integer> awake, List<Integer> solved, boolean won, boolean ever) {
		static final State NEW = new State(0, -1, List.of(), List.of(), false, false);
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("filling", 0).forGetter(State::filling),
			Codec.INT.optionalFieldOf("since", -1).forGetter(State::since),
			Codec.INT.listOf().optionalFieldOf("awake", List.of()).forGetter(State::awake),
			Codec.INT.listOf().optionalFieldOf("solved", List.of()).forGetter(State::solved),
			Codec.BOOL.optionalFieldOf("won", false).forGetter(State::won),
			Codec.BOOL.optionalFieldOf("ever", false).forGetter(State::ever)
		).apply(i, State::new));

		State wake(int room, int season) {
			List<Integer> more = new ArrayList<>(awake);
			more.add(room);
			return new State(filling, since < 0 ? season : since, List.copyOf(more), solved, won, ever);
		}

		State sleep(int room) {
			return new State(filling, since, awake.stream().filter(r -> r != room).toList(), solved, won, ever);
		}

		State solve(int room) {
			List<Integer> more = new ArrayList<>(solved);
			more.add(room);
			return new State(filling, since, awake, List.copyOf(more), won, ever);
		}

		State win() {
			return new State(filling, since, awake, solved, true, true);
		}

		State refill() {
			return new State(filling + 1, -1, List.of(), List.of(), false, ever);
		}
	}

	/** A hall in the world. */
	public record Found(HallStructure.Piece piece, HallPlan plan, String key, State state) {
		BlockPos local(BlockPos pos) {
			return pos.subtract(piece.at);
		}

		BlockPos world(BlockPos spot) {
			return spot.offset(piece.at);
		}

		BoundingBox inside(HallPlan.Room room) {
			return room.inside().moved(piece.at.getX(), piece.at.getY(), piece.at.getZ());
		}

		HallPlan.@Nullable Room room(BlockPos pos) {
			BlockPos p = local(pos);
			for (HallPlan.Room room : plan.rooms) {
				if (room.inside().isInside(p)) {
					return room;
				}
			}
			return null;
		}
	}

	private static final AttachmentType<Map<String, State>> STATES = AttachmentRegistry.create(LivingSeasons.id("halls"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, State.CODEC)));
	/** Ticks from one blow of the traps to the next, and how long before it they can be seen. */
	private static final int BEAT = 66, WARNING = 16;

	/** Someone is at the stones of the second kind of riddle. */
	private static final class Echo {
		/** When it began to show the order, or -1 while it listens. */
		long shows = -1;
		int got;
	}

	private static final Map<String, Echo> ECHOES = new HashMap<>();
	private static final int NOTE = 14;
	private static final float[] PITCH = {0.75f, 1, 1.25f, 1.5f};

	private Halls() {
	}

	public static void init() {
		HallConfig.load();
		HallBlocks.init();
		HallItems.init();
		HallStructure.register();
		FabricDefaultAttributeRegistry.register(HallGuard.TYPE, HallGuard.attributes());
		Keeper.TYPES.values().forEach(type -> FabricDefaultAttributeRegistry.register(type, Keeper.attributes()));
		HallRewards.init();
		Relics.init();
		ServerTickEvents.END_LEVEL_TICK.register(Halls::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ECHOES.clear());
		// Until its keeper has fallen for the first time, nobody digs their way through a hall.
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
			if (player.isCreative() || !(level instanceof ServerLevel server)) {
				return true;
			}
			Found hall = at(server, pos);
			if (hall == null || hall.state.ever || hall.local(pos).getY() > -4) {
				return true;
			}
			BlockState ours = hall.plan.blocks.get(hall.local(pos));
			if (ours == null || ours.isAir() || !ours.is(state.getBlock()) || !state.isCollisionShapeFullBlock(level, pos)) {
				return true;
			}
			if (player instanceof ServerPlayer p) {
				p.sendOverlayMessage(Component.translatable("livingseasons.hall.holds").withColor(hall.plan.house.color));
			}
			return false;
		});
	}

	// ---------------------------------------------------------------- finding them

	/** The hall that this place belongs to, or null. */
	public static @Nullable Found at(ServerLevel level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD) {
			return null;
		}
		for (StructureStart start : Compat.structuresAt(level.structureManager(), ChunkPos.containing(pos))) {
			if (start.getStructure() instanceof HallStructure) {
				for (StructurePiece piece : start.getPieces()) {
					if (piece instanceof HallStructure.Piece hall && piece.getBoundingBox().isInside(pos)) {
						String key = hall.at.getX() + "," + hall.at.getY() + "," + hall.at.getZ();
						return new Found(hall, hall.plan(), key, level.getAttachedOrElse(STATES, Map.of()).getOrDefault(key, State.NEW));
					}
				}
			}
		}
		return null;
	}

	static Found write(ServerLevel level, Found hall, State state) {
		Map<String, State> all = new HashMap<>(level.getAttachedOrElse(STATES, Map.of()));
		all.put(hall.key, state);
		level.setAttached(STATES, Map.copyOf(all));
		return new Found(hall.piece, hall.plan, hall.key, state);
	}

	/** How strong the guards of a hall are: more than what is around it in the season of their house. */
	static int danger(ServerLevel level, Found hall) {
		int danger = Danger.level(level, hall.piece.at);
		return Danger.on() ? Math.min(Danger.MAX, danger + (strong(hall.plan.house) ? 3 : 0) + (hall.plan.house == House.CLOSED ? 3 : 0)) : 0;
	}

	/** Whether this is the season of a house. */
	static boolean strong(House house) {
		return SeasonClock.isActive() && house.season() == SeasonClock.season();
	}

	// ---------------------------------------------------------------- every tick

	private static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.players().isEmpty()) {
			return;
		}
		Map<String, Found> near = new HashMap<>();
		Map<String, Set<Integer>> rooms = new HashMap<>();
		boolean slow = level.getGameTime() % 5 == 0;
		for (ServerPlayer player : List.copyOf(level.players())) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			Found hall = at(level, player.blockPosition());
			if (hall == null) {
				continue;
			}
			hall = near.getOrDefault(hall.key, hall);
			if (slow && due(level, hall)) {
				hall = refill(level, hall);
			}
			HallPlan.Room room = hall.room(player.blockPosition());
			if (room != null) {
				rooms.computeIfAbsent(hall.key, k -> new HashSet<>()).add(room.index());
				if (slow) {
					hall = enter(level, hall, room, player);
				}
			}
			near.put(hall.key, hall);
		}
		for (Found hall : near.values()) {
			traps(level, hall, rooms.getOrDefault(hall.key, Set.of()));
			echo(level, hall);
		}
	}

	private static Found enter(ServerLevel level, Found hall, HallPlan.Room room, ServerPlayer player) {
		if (Deeds.count(player, "hall/" + hall.plan.house.id) == 0) {
			Deeds.event(player, "hall", hall.plan.house.id, 1);
			player.sendOverlayMessage(Component.translatable("structure.livingseasons.hall_" + hall.plan.house.id).withColor(hall.plan.house.color));
		}
		if (player.isCreative() || hall.state.awake.contains(room.index()) || level.getDifficulty() == Difficulty.PEACEFUL) {
			return hall;
		}
		// Not from the doorway: whoever looks in from there may still think it over.
		BoundingBox in = hall.inside(room);
		int deep = room.kind() == HallPlan.Kind.KEEPER ? 4 : 1;
		if (player.getX() < in.minX() + deep || player.getX() > in.maxX() + 1 - deep || player.getZ() < in.minZ() + deep || player.getZ() > in.maxZ() + 1 - deep) {
			return hall;
		}
		hall = write(level, hall, hall.state.wake(room.index(), BossRewards.season(level.getServer())));
		int friends = level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && hallHas(p, in)).size();
		if (room.kind() == HallPlan.Kind.KEEPER) {
			if (!hall.state.won) {
				Keeper.wake(level, hall, room, player);
			}
			return hall;
		}
		int size = hall.plan.size;
		int many = switch (room.kind()) {
			case GUARDS -> 3 + size / 3;
			case PILLARS -> 2 + size / 3;
			case STAIRS, TRAPS -> 1 + size / 4;
			case MURAL, SHRINE, ENTRY -> 1 + size / 6;
			default -> 0;
		};
		if (many > 0) {
			many += Math.min(4, friends - 1);
			boolean champion = room.kind() == HallPlan.Kind.GUARDS && level.getRandom().nextFloat() < 0.35f + 0.05f * size;
			for (int i = 0; i < many; i++) {
				HallGuard.Rank rank = i == 0 && champion ? HallGuard.Rank.CHAMPION : room.kind() == HallPlan.Kind.TRAPS || i % 3 == 2 ? HallGuard.Rank.ARCHER : HallGuard.Rank.BLADE;
				guard(level, hall, room, rank, player);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_STAND_BREAK, SoundSource.HOSTILE, 1, 0.5f);
		}
		return hall;
	}

	private static boolean hallHas(ServerPlayer p, BoundingBox in) {
		return p.getX() > in.minX() - 12 && p.getX() < in.maxX() + 12 && p.getZ() > in.minZ() - 12 && p.getZ() < in.maxZ() + 12 && p.getY() > in.minY() - 3 && p.getY() < in.maxY() + 2;
	}

	/** Puts a guard somewhere in a room, but not next to someone. */
	static @Nullable HallGuard guard(ServerLevel level, Found hall, HallPlan.Room room, HallGuard.Rank rank, ServerPlayer near) {
		RandomSource random = level.getRandom();
		BoundingBox in = hall.inside(room);
		for (int tries = 0; tries < 40; tries++) {
			BlockPos p = new BlockPos(in.minX() + random.nextInt(in.getXSpan()), in.minY(), in.minZ() + random.nextInt(in.getZSpan()));
			boolean free = level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty() && level.getBlockState(p.above(2)).getCollisionShape(level, p.above(2)).isEmpty()
				&& level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP) && level.getFluidState(p).isEmpty();
			if (!free || p.distSqr(near.blockPosition()) < (tries < 25 ? 25 : 9)) {
				continue;
			}
			HallGuard guard = HallGuard.TYPE.create(level, EntitySpawnReason.TRIGGERED);
			if (guard == null) {
				return null;
			}
			guard.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, random.nextFloat() * 360, 0);
			guard.enlist(hall.plan.house, rank, hall.key, hall.state.filling);
			guard.setHomeTo(hall.world(room.middle()), room.half() + 12);
			Fights.setFought(guard, danger(level, hall));
			guard.setTarget(near);
			level.addFreshEntity(guard);
			level.sendParticles(new DustParticleOptions(hall.plan.house.color, 1.5f), p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 24, 0.3, 0.7, 0.3, 0);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(p.below())), p.getX() + 0.5, p.getY() + 0.2, p.getZ() + 0.5, 20, 0.3, 0.1, 0.3, 0.1);
			return guard;
		}
		return null;
	}

	// ---------------------------------------------------------------- traps

	private static void traps(ServerLevel level, Found hall, Set<Integer> rooms) {
		if (hall.state.won || rooms.isEmpty()) {
			return;
		}
		House house = hall.plan.house;
		RandomSource random = level.getRandom();
		for (HallPlan.Trap trap : hall.plan.traps) {
			if (!rooms.contains(trap.room())) {
				continue;
			}
			int time = Math.floorMod((int) (level.getGameTime() % BEAT) - trap.beat() * BEAT / 3, BEAT);
			BlockPos at = hall.world(trap.at());
			if (time >= BEAT - WARNING && time % 4 == 0) {
				level.sendParticles(new DustParticleOptions(house.second, 1), at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 2, 0.3, 0.02, 0.3, 0);
			}
			if (time > 3 || !level.getBlockState(at.below()).is(HallBlocks.VENT)) {
				continue;
			}
			House kind = house == House.CLOSED ? House.FOUR[trap.beat() % 4] : house;
			if (time == 0) {
				switch (kind) {
					case THORN -> level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SWEET_BERRY_BUSH.defaultBlockState()), at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5, 14, 0.2, 0.5, 0.2, 0.1);
					case CINDER -> {
						for (int i = 0; i < 6; i++) {
							level.sendParticles(ParticleTypes.FLAME, at.getX() + 0.2 + 0.6 * random.nextDouble(), at.getY() + 0.1, at.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0, 1, 0, 0.12 + 0.12 * random.nextDouble());
						}
					}
					case HOLLOW -> level.sendParticles(ParticleTypes.SOUL, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 4, 0.2, 0.5, 0.2, 0.03);
					default -> level.sendParticles(ParticleTypes.SNOWFLAKE, at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 0.5, 10, 0.2, 0.6, 0.2, 0.05);
				}
				if (random.nextInt(8) == 0) {
					level.playSound(null, at, kind == House.CINDER ? SoundEvents.FIRECHARGE_USE : kind == House.HOLLOW ? SoundEvents.SOUL_ESCAPE.value() : kind == House.THORN ? SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES : SoundEvents.PLAYER_HURT_FREEZE, SoundSource.BLOCKS, 0.7f, 0.8f);
				}
			}
			for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(at).setMaxY(at.getY() + 1.2), p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
				float damage = (4 + 0.35f * danger(level, hall)) * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1);
				boolean hit = p.hurtServer(level, switch (kind) {
					case THORN -> level.damageSources().sweetBerryBush();
					case CINDER -> level.damageSources().inFire();
					case HOLLOW -> level.damageSources().wither();
					default -> level.damageSources().freeze();
				}, damage);
				if (hit) {
					afflict(p, kind, 60);
				}
			}
		}
	}

	/** What the blows of a house leave behind. */
	static void afflict(net.minecraft.world.entity.LivingEntity who, House house, int ticks) {
		switch (house) {
			case THORN -> who.addEffect(new MobEffectInstance(MobEffects.POISON, ticks));
			case CINDER -> who.igniteForTicks(ticks);
			case HOLLOW -> who.addEffect(new MobEffectInstance(MobEffects.WITHER, ticks));
			default -> {
				who.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 1));
				who.setTicksFrozen(Math.max(who.getTicksFrozen(), who.getTicksRequiredToFreeze() - 20));
			}
		}
	}

	// ---------------------------------------------------------------- riddles

	/** Someone put a hand on one of the four stones. */
	static void touch(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
		Found hall = at(level, pos);
		HallPlan.Room room = hall == null ? null : hall.room(pos);
		if (room == null || !hall.plan.stones.containsKey(room.index())) {
			level.setBlock(pos, state.cycle(HallBlocks.SIGN), Block.UPDATE_ALL); // one that someone placed
			return;
		}
		if (hall.state.solved.contains(room.index())) {
			return;
		}
		List<BlockPos> stones = hall.plan.stones.get(room.index()).stream().map(hall::world).toList();
		int[] answer = hall.plan.answers.get(room.index());
		int which = stones.indexOf(pos);
		if (which < 0) {
			return;
		}
		if (room.kind() == HallPlan.Kind.DIALS) {
			level.setBlock(pos, state.cycle(HallBlocks.SIGN), Block.UPDATE_ALL);
			level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 1, 0.6f);
			for (int i = 0; i < 4; i++) {
				BlockState s = level.getBlockState(stones.get(i));
				if (!s.is(HallBlocks.DIAL) || s.getValue(HallBlocks.SIGN) != answer[i]) {
					return;
				}
			}
			solve(level, hall, room, stones, player);
			return;
		}
		Echo echo = ECHOES.computeIfAbsent(hall.key + "/" + room.index(), k -> new Echo());
		if (echo.shows >= 0) {
			return; // it is still showing
		}
		if (echo.got == 0 && !level.getBlockState(pos).getValue(HallBlocks.LIT) && echo.shows == -1) {
			// The first touch only asks. After that it listens.
			echo.shows = level.getGameTime() + 10;
			player.sendOverlayMessage(Component.translatable("livingseasons.hall.watch"));
			return;
		}
		if (answer[echo.got] != which) {
			echo.got = 0;
			echo.shows = -1;
			for (BlockPos s : stones) {
				light(level, s, false);
			}
			level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1, 0.6f);
			afflict(player, hall.plan.house == House.CLOSED ? House.FOUR[which] : hall.plan.house, 40);
			player.sendOverlayMessage(Component.translatable("livingseasons.hall.wrong"));
			return;
		}
		note(level, pos, which);
		if (++echo.got >= answer.length) {
			ECHOES.remove(hall.key + "/" + room.index());
			solve(level, hall, room, stones, player);
		}
	}

	private static void note(ServerLevel level, BlockPos pos, int which) {
		level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 2, PITCH[which]);
		level.sendParticles(new DustParticleOptions(House.FOUR[which].color, 1.6f), pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 14, 0.3, 0.3, 0.3, 0);
	}

	private static void light(ServerLevel level, BlockPos pos, boolean lit) {
		BlockState s = level.getBlockState(pos);
		if (s.is(HallBlocks.DIAL) && s.getValue(HallBlocks.LIT) != lit) {
			level.setBlock(pos, s.setValue(HallBlocks.LIT, lit), Block.UPDATE_ALL);
		}
	}

	/** Lets the stones light up in their order, and then all of them dimly while it listens. */
	private static void echo(ServerLevel level, Found hall) {
		for (Map.Entry<Integer, List<BlockPos>> e : hall.plan.stones.entrySet()) {
			Echo echo = ECHOES.get(hall.key + "/" + e.getKey());
			if (echo == null || echo.shows < 0) {
				continue;
			}
			long time = level.getGameTime() - echo.shows;
			int[] answer = hall.plan.answers.get(e.getKey());
			if (time < 0) {
				continue;
			}
			int step = (int) (time / NOTE);
			if (step >= answer.length) {
				echo.shows = -1;
				echo.got = 0;
				e.getValue().forEach(p -> light(level, hall.world(p), true));
				continue;
			}
			BlockPos pos = hall.world(e.getValue().get(answer[step]));
			if (time % NOTE == 0) {
				light(level, pos, true);
				note(level, pos, answer[step]);
			} else if (time % NOTE == NOTE - 4) {
				light(level, pos, false);
			}
		}
	}

	private static void solve(ServerLevel level, Found hall, HallPlan.Room room, List<BlockPos> stones, ServerPlayer player) {
		write(level, hall, hall.state.solve(room.index()));
		stones.forEach(p -> light(level, p, true));
		int opens = hall.plan.opens.get(room.index());
		for (HallPlan.Bars bars : hall.plan.bars) {
			if (bars.room() == opens) {
				bars.blocks().forEach(p -> clear(level, hall.world(p)));
				BlockPos first = hall.world(bars.blocks().getFirst());
				level.playSound(null, first, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 2, 0.5f);
			}
		}
		level.playSound(null, player.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 2, 1.2f);
		for (ServerPlayer p : level.getPlayers(p -> !p.isSpectator() && p.distanceToSqr(player) < 24 * 24)) {
			p.sendOverlayMessage(Component.translatable("livingseasons.hall.solved").withColor(hall.plan.house.color));
			Deeds.event(p, "hall_riddle", room.kind() == HallPlan.Kind.DIALS ? "dials" : "echo", 1);
		}
	}

	private static void clear(ServerLevel level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		if (s.is(HallBlocks.BARS) || s.is(HallBlocks.LID)) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.1);
			level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	/** The gate over the last place. It takes the four seals in one, and stays open for good. */
	static void unseal(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
		Found hall = at(level, pos);
		if (hall == null) {
			return;
		}
		if (!stack.is(HallItems.FOURFOLD_SEAL)) {
			player.sendOverlayMessage(Component.translatable("livingseasons.hall.sealed"));
			return;
		}
		stack.consume(1, player);
		for (HallPlan.Bars bars : hall.plan.bars) {
			if (bars.room() == -1) {
				bars.blocks().forEach(p -> clear(level, hall.world(p)));
			}
		}
		level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 1, 0.7f);
		for (ServerPlayer p : level.getPlayers(p -> !p.isSpectator() && p.distanceToSqr(player) < 32 * 32)) {
			p.sendSystemMessage(Component.translatable("livingseasons.hall.unsealed").withStyle(ChatFormatting.GOLD));
			Deeds.add(p, "hall_unsealed", 1);
		}
	}

	// ---------------------------------------------------------------- full again

	private static boolean due(ServerLevel level, Found hall) {
		float years = HallConfig.INSTANCE.refillYears;
		return years > 0 && hall.state.since >= 0 && BossRewards.season(level.getServer()) - hall.state.since >= Math.max(1, Math.round(4 * years))
			&& keepers(level, hall).isEmpty();
	}

	static List<Keeper> keepers(ServerLevel level, Found hall) {
		return level.getEntitiesOfClass(Keeper.class, AABB.of(hall.piece.getBoundingBox()), k -> k.isAlive());
	}

	/** Riddles are closed again and every room is guarded again. What players built or put there stays. */
	static Found refill(ServerLevel level, Found hall) {
		Found full = write(level, hall, hall.state.refill());
		HallPlan plan = hall.plan;
		for (HallPlan.Bars bars : plan.bars) {
			if (bars.room() >= 0) {
				for (BlockPos p : bars.blocks()) {
					put(level, hall.world(p), plan.blocks.get(p));
				}
			}
		}
		plan.stones.forEach((room, stones) -> stones.forEach(p -> {
			BlockPos w = hall.world(p);
			if (level.getBlockState(w).is(HallBlocks.DIAL) || level.getBlockState(w).isAir()) {
				level.setBlock(w, plan.blocks.get(p), Block.UPDATE_ALL);
			}
		}));
		plan.coffers.keySet().forEach(p -> put(level, hall.world(p), plan.blocks.get(p)));
		for (HallPlan.Trap trap : plan.traps) {
			put(level, hall.world(trap.at().below()), HallBlocks.vent(plan.house));
		}
		ECHOES.keySet().removeIf(k -> k.startsWith(hall.key + "/"));
		return full;
	}

	private static void put(ServerLevel level, BlockPos p, BlockState state) {
		if (level.getBlockState(p).isAir() && level.getEntitiesOfClass(ServerPlayer.class, new AABB(p)).isEmpty()) {
			level.setBlock(p, state, Block.UPDATE_ALL);
		}
	}

	/** Something out of the ground or the ceiling, for keepers. */
	static void prop(Keeper keeper, House house, Vec3 at, int wait, float size) {
		switch (house) {
			case THORN -> BossProp.add(keeper, BossProp.Kind.THORN, at, wait, size);
			case CINDER -> BossProp.add(keeper, BossProp.Kind.EMBER_ROCK, at, wait, size);
			case FROST -> BossProp.add(keeper, BossProp.Kind.ICICLE, at, wait, size);
			default -> {
			}
		}
	}

}
