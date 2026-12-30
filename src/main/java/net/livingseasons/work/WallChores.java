package net.livingseasons.work;

import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.work.Rampart.Old;
import net.livingseasons.work.Ring.Part;
import net.livingseasons.work.Ring.Piece;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** What builders do for the wall of a village: put up one piece after the other from the gates on, take an old wall down, and mend what is broken. */
final class WallChores {
	/** So many pieces are offered at a time, so that the wall grows in one place and not everywhere. */
	private static final int OPEN = 8;

	private WallChores() {
	}

	static void look(Site site, Consumer<Chore> found) {
		Rampart wall = Rampart.of(site.level.getServer(), site.town);
		if (wall == null || !site.post.pos().equals(Walls.site(site.level, site.town))) {
			return;
		}
		Ring ring = wall.ring;
		Rank from = ring == null || Builds.rank(site.level, site.town) >= ring.kind.rank ? Rank.APPRENTICE : Rank.values()[ring.kind.rank];
		if (ring != null) {
			for (int gate = 0; gate < ring.gates.size(); gate++) {
				if (wall.done.contains(gate) && wall.health.get(gate) < Walls.most(ring)) {
					found.accept(new Repair(site, wall, gate));
				}
			}
			wall.holes.stream().filter(wall.done::contains).limit(OPEN).forEach(i -> found.accept(new Raise(site, wall, i, from, true)));
			int gates = ring.gates.size();
			List<BlockPos> doors = IntStream.range(0, gates).mapToObj(i -> Walls.middle(ring, ring.pieces.get(i))).toList();
			IntStream.range(0, ring.pieces.size()).filter(i -> !wall.done.contains(i)).boxed()
				.sorted(Comparator.comparingDouble((Integer i) -> i < gates ? i - 1000 : doors.stream().mapToDouble(d -> Math.sqrt(d.distSqr(Walls.middle(ring, ring.pieces.get(i))))).min().orElse(0)))
				.limit(OPEN).forEach(i -> found.accept(new Raise(site, wall, i, from, false)));
			for (int i = 0; i < 4; i++) {
				found.accept(new Fetch(site, i));
			}
		}
		int n = 0;
		for (Old old : wall.old) {
			for (int piece : old.left()) {
				if (n++ < OPEN) {
					found.accept(new TakeDown(site, wall, old, piece));
				}
			}
		}
	}

	private static boolean isPaid(Rampart wall, float[] cost) {
		for (Stuff stuff : Stuff.values()) {
			if (cost[stuff.ordinal()] > wall.given.get(stuff.ordinal()) + 0.01f) {
				return false;
			}
		}
		return true;
	}

	private static void pay(Rampart wall, float[] cost) {
		for (Stuff stuff : Stuff.values()) {
			wall.give(stuff, -cost[stuff.ordinal()]);
		}
	}

	/** Above the piece, high in the air: a name for the work there that nothing else has. */
	private static BlockPos name(Ring ring, int piece, int what) {
		Piece p = ring.pieces.get(piece);
		return Walls.middle(ring, p).atY(2000 + what * 200 + ring.kind.ordinal() * 10 + p.type().ordinal());
	}

	/** Puts up a piece, or what is missing of it. */
	private static final class Raise extends Chore {
		private final Rampart wall;
		private final Ring ring;
		private final int piece;
		private final Vec3 stand;
		private final boolean again;
		private List<Part> todo = new ArrayList<>();
		private int placed;
		private float @Nullable [] cost;

		Raise(Site site, Rampart wall, int piece, Rank from, boolean again) {
			super("wall", name(wall.ring, piece, again ? 1 : 0), 60, 0, 1, null);
			this.wall = wall;
			this.piece = piece;
			this.from = from;
			this.again = again;
			ring = wall.ring;
			stand = Walls.beside(site.level, ring, piece);
			reach = 4;
			later = again ? 0 : -16;
		}

		@Override
		boolean ready(Hand hand) {
			if (hand.chore == this) {
				return wall.ring == ring;
			}
			if (wall.ring != ring || wall.done.contains(piece) != again || wall.busy.getOrDefault(piece, 0L) > hand.level.getGameTime() || !Walls.isLoaded(hand.level, ring, piece) || Walls.isAlarm(hand.level, wall.town)) {
				return false;
			}
			if (cost == null) {
				cost = Walls.cost(Walls.todo(hand.level, wall, piece));
			}
			return isPaid(wall, cost);
		}

		@Override
		boolean begin(Hand hand) {
			if (!again) {
				Walls.clear(hand.level, wall, piece);
			}
			todo = new ArrayList<>(Walls.todo(hand.level, wall, piece));
			cost = Walls.cost(todo);
			if (!isPaid(wall, cost)) {
				return false;
			}
			pay(wall, cost);
			wall.busy.put(piece, hand.level.getGameTime() + 60);
			wall.save(hand.level.getServer());
			placed = 0;
			ticks = 10 + 4 * todo.size();
			xp = 2 + todo.size() / 5;
			return true;
		}

		@Override
		boolean must() {
			return true;
		}

		@Override
		Vec3 where() {
			return stand;
		}

		@Override
		Component doing() {
			return Component.translatable("livingseasons.doing.wall", Component.translatable("livingseasons.wall." + ring.kind.getSerializedName()));
		}

		@Override
		void during(Hand hand, int tick, int all) {
			boolean show = true;
			wall.busy.put(piece, hand.level.getGameTime() + 60);
			while (placed < todo.size() && tick * todo.size() >= (placed + 1) * all) {
				one(hand, show && placed % 3 == 0);
				show = false;
			}
		}

		private void one(Hand hand, boolean show) {
			Part part = todo.get(placed++);
			if (part.state().getBlock() instanceof GateBlock) {
				return; // hung up when all the rest is there
			}
			Walls.put(hand.level, wall, part);
			if (show && !part.state().isAir()) {
				BlockPos at = part.pos();
				BlockState state = part.state();
				hand.self.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
				hand.self.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at));
				var sounds = state.getSounds(hand.level);
				sounds.placeSound().ifPresent(sound -> hand.level.playSound(null, at, sound.value(), SoundSource.BLOCKS, (sounds.volume() + 1) / 3, sounds.pitch() * 0.8f));
				hand.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 4, 0.35, 0.35, 0.35, 0);
			}
		}

		@Override
		void finish(Hand hand) {
			while (placed < todo.size()) {
				one(hand, false);
			}
			wall.busy.remove(piece);
			if (wall.ring == ring) {
				Walls.settle(hand.level, ring, piece);
				Walls.finished(hand.level, wall, piece, hand);
			}
		}
	}

	/** Takes a piece of an old wall down. */
	private static final class TakeDown extends Chore {
		private final Rampart wall;
		private final Old old;
		private final int piece;
		private final Vec3 stand;

		TakeDown(Site site, Rampart wall, Old old, int piece) {
			super("take_down", name(old.ring(), piece, 2 + wall.old.indexOf(old)), 140, 4, 0, null);
			this.wall = wall;
			this.old = old;
			this.piece = piece;
			stand = Walls.beside(site.level, old.ring(), piece);
			reach = 4;
			// The new wall comes first, as long as there is material for it.
			later = wall.isWhole() ? 0 : 40;
		}

		@Override
		boolean ready(Hand hand) {
			return wall.old.contains(old) && old.left().contains(piece) && Walls.isLoaded(hand.level, old.ring(), piece) && !Walls.isAlarm(hand.level, wall.town);
		}

		@Override
		boolean must() {
			return true;
		}

		@Override
		Vec3 where() {
			return stand;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 12 == 1) {
				hand.self.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
			}
		}

		@Override
		void finish(Hand hand) {
			Walls.remove(hand.level, wall, old, piece);
			if (wall.ring != null) {
				Walls.settle(hand.level, wall.ring, Math.min(piece, wall.ring.pieces.size() - 1));
			}
			wall.save(hand.level.getServer());
			if (wall.old.isEmpty()) {
				rest(hand);
			}
		}

		/** What the new wall doesn't need goes to the storehouse. */
		private void rest(Hand hand) {
			Store store = hand.store();
			for (Stuff stuff : Stuff.values()) {
				int much = store == null || wall.ring != null && !wall.isWhole() ? 0 : (int) (wall.given.get(stuff.ordinal()) - (wall.ring == null ? 0 : 64)) / (stuff == Stuff.WOOD ? 4 : 1);
				while (much > 0) {
					net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(stuff.icon, Math.min(64, much));
					int n = stack.getCount();
					store.put(stack);
					n -= stack.getCount();
					if (n <= 0) {
						break;
					}
					wall.give(stuff, -n * (stuff == Stuff.WOOD ? 4 : 1));
					much -= n;
				}
			}
		}
	}

	/** What it takes to mend a gate. */
	static float repair(Ring ring, Stuff stuff) {
		return (stuff == Stuff.WOOD ? ring.kind.isStone() ? 4 : 16 : stuff == Stuff.IRON && ring.kind.isStone() ? 6 : 0) * 2 * VillagerConfig.INSTANCE.wallCost;
	}

	/** Mends a gate, or hangs a new one where it is broken. */
	private static final class Repair extends Chore {
		private final Rampart wall;
		private final Ring ring;
		private final int gate;
		private final Vec3 stand;

		Repair(Site site, Rampart wall, int gate) {
			super("mend_gate", name(wall.ring, gate, 5), 200, 12, 1, null);
			this.wall = wall;
			this.gate = gate;
			ring = wall.ring;
			stand = ring.before(ring.gates.get(gate), 0.5);
			reach = 4;
			// Before everything else.
			later = -60;
		}

		private float[] cost() {
			float[] cost = new float[Stuff.values().length];
			for (Stuff stuff : Stuff.values()) {
				cost[stuff.ordinal()] = repair(ring, stuff);
			}
			return cost;
		}

		@Override
		boolean ready(Hand hand) {
			return wall.ring == ring && wall.done.contains(gate) && wall.health.get(gate) < Walls.most(ring) && Walls.isLoaded(hand.level, ring, gate) && !Walls.isAlarm(hand.level, wall.town) && isPaid(wall, cost());
		}

		@Override
		boolean must() {
			return true;
		}

		@Override
		Vec3 where() {
			return stand;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 14 == 1) {
				hand.self.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
				hand.level.playSound(null, BlockPos.containing(stand), net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6f, 0.9f);
			}
		}

		@Override
		void finish(Hand hand) {
			boolean broken = wall.health.get(gate) <= 0;
			pay(wall, cost());
			Walls.hang(hand.level, wall, gate);
			wall.save(hand.level.getServer());
			for (var player : net.livingseasons.people.HomeVillages.residents(hand.level.getServer(), wall.town)) {
				net.livingseasons.deeds.Deeds.event(player, "wall", "mended", 1);
				if (broken) {
					player.sendSystemMessage(Component.translatable("livingseasons.wall.gate.mended", net.livingseasons.people.People.of(hand.self).fullName()).withStyle(net.minecraft.ChatFormatting.GOLD));
				}
			}
		}
	}

	/** Goes to the storehouse for what the wall still needs. */
	private static final class Fetch extends Chore {
		private final Site site;
		private @Nullable Vec3 desk;

		Fetch(Site site, int number) {
			super("fetch_stuff", site.post.pos().atY(3000 + number), 30, 1, 0, null);
			this.site = site;
			reach = 4.5;
			later = 24;
		}

		/** What there is of something that is missing. Never everything at once is brought to the wall: enough for the next few pieces. */
		private static @Nullable Stuff what(Rampart wall, Store store) {
			for (Stuff stuff : Stuff.values()) {
				if (wall.given.get(stuff.ordinal()) < 256 && Walls.lacks(wall, stuff) > 0 && Builds.count(store, stuff) > 0) {
					return stuff;
				}
			}
			return null;
		}

		@Override
		boolean ready(Hand hand) {
			Rampart wall = Rampart.of(hand.level.getServer(), site.town);
			Store store = hand.store();
			return wall != null && wall.ring != null && store != null && what(wall, store) != null;
		}

		@Override
		boolean begin(Hand hand) {
			Store store = hand.store();
			desk = store == null ? null : Vec3.atBottomCenterOf(store.desk);
			return desk != null;
		}

		@Override
		boolean stays() {
			return true;
		}

		@Override
		boolean must() {
			return true;
		}

		@Override
		Vec3 where() {
			return desk == null ? super.where() : desk;
		}

		@Override
		void finish(Hand hand) {
			int room = 192 * (1 + hand.rank().ordinal());
			Rampart wall = Rampart.of(hand.level.getServer(), site.town);
			Store store = hand.store();
			for (int i = 0; i < Stuff.values().length && room > 0 && wall != null && store != null; i++) {
				Stuff stuff = what(wall, store);
				int got = stuff == null ? 0 : Builds.take(store, stuff, Math.min(Walls.lacks(wall, stuff), Math.min(room, 256)));
				if (got <= 0) {
					break;
				}
				room -= got;
				wall.give(stuff, got);
			}
			if (wall != null) {
				wall.save(hand.level.getServer());
			}
		}
	}
}
