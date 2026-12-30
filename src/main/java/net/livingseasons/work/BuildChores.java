package net.livingseasons.work;

import net.livingseasons.skills.TreeFelling;
import net.livingseasons.worldgen.villages.Blueprint.Part;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** What a builder does: fetch material from the storehouse, level the ground, and put up one block after the other. */
final class BuildChores {
	private BuildChores() {
	}

	static void look(Site site, Consumer<Chore> found) {
		BlockPos chest = site.post.pos();
		Plot plot = Plot.at(site.level.getServer(), chest);
		if (plot == null) {
			WallChores.look(site, found);
			return;
		}
		// It takes one who knows how. Then everyone can help.
		int needed = plot.spot().print().model().rank;
		Rank from = Builds.rank(site.level, site.town) >= needed ? Rank.APPRENTICE : Rank.values()[needed];
		for (int i = 0; i < 4; i++) {
			found.accept(new Raise(chest, i, from));
			found.accept(new Fetch(chest, i));
		}
		found.accept(new Finish(chest));
	}

	private static @Nullable Plot plot(Hand hand, BlockPos chest) {
		return Plot.at(hand.level.getServer(), chest);
	}

	/** Whether nobody else is putting something up here. */
	private static boolean isAlone(Hand hand, BlockPos chest) {
		return Work.hands().noneMatch(h -> h != hand && h.chore instanceof Raise other && other.chest.equals(chest));
	}

	/** On the ground next to the building, as close to a place in it as one gets. */
	private static Vec3 beside(Hand hand, BoundingBox box, double x, double z) {
		double[][] sides = {{x, box.minZ() - 1.5}, {x, box.maxZ() + 2.5}, {box.minX() - 1.5, z}, {box.maxX() + 2.5, z}};
		Vec3 best = null;
		double least = Double.MAX_VALUE;
		for (double[] side : sides) {
			double sx = Math.floor(side[0]) + 0.5, sz = Math.floor(side[1]) + 0.5;
			int y = hand.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(sx), Mth.floor(sz));
			double far = Math.hypot(sx - x, sz - z) + Math.abs(y - box.minY()) * 2 + Math.hypot(sx - hand.self.getX(), sz - hand.self.getZ()) * 0.7;
			if (far < least && hand.level.getFluidState(new BlockPos(Mth.floor(sx), y - 1, Mth.floor(sz))).isEmpty()) {
				least = far;
				best = new Vec3(sx, y, sz);
			}
		}
		return best == null ? new Vec3(x, box.minY(), box.minZ() - 1.5) : best;
	}

	private static final class Raise extends Chore {
		final BlockPos chest;
		private final List<BlockPos> columns = new ArrayList<>();
		private final List<Part> parts = new ArrayList<>();
		private int placed;
		private @Nullable Vec3 stand;
		private Component doing = Component.empty();

		Raise(BlockPos chest, int number, Rank from) {
			super("build", chest.above(number), 60, 0, 1, null);
			this.chest = chest;
			this.from = from;
		}

		/** Where the next few blocks end. Air costs nothing and no time. */
		private static int next(Plot plot, int most) {
			List<Part> all = plot.drawing().parts();
			int real = 0, i = plot.parts();
			BlockPos first = null;
			for (; i < all.size() && real < most; i++) {
				Part part = all.get(i);
				if (!part.state().isAir()) {
					if (first == null) {
						first = part.pos();
					} else if (part.pos().distManhattan(first) > 9) {
						break;
					}
					real++;
				}
			}
			return i;
		}

		private static int most(Hand hand) {
			return 6 + 2 * hand.rank().ordinal();
		}

		@Override
		boolean ready(Hand hand) {
			Plot plot = plot(hand, chest);
			if (plot == null) {
				return false;
			}
			return hand.chore == this || plot.isGround() || !plot.isUp() && plot.lacks(next(plot, most(hand))) == null;
		}

		@Override
		boolean begin(Hand hand) {
			Plot plot = plot(hand, chest);
			if (plot == null || !hand.level.isLoaded(chest)) {
				return false;
			}
			columns.clear();
			parts.clear();
			placed = 0;
			double x = 0, z = 0;
			if (plot.isGround()) {
				List<BlockPos> feet = plot.drawing().feet();
				for (int i = plot.columns(); i < feet.size() && columns.size() < 10; i++) {
					columns.add(feet.get(i));
				}
				plot.at(plot.columns() + columns.size(), 0).save(hand.level.getServer());
			} else {
				int end = next(plot, most(hand));
				if (plot.isUp() || plot.lacks(end) != null) {
					return false;
				}
				parts.addAll(plot.drawing().parts().subList(plot.parts(), end));
				plot.at(plot.columns(), end).save(hand.level.getServer());
			}
			List<BlockPos> all = columns.isEmpty() ? parts.stream().filter(p -> !p.state().isAir()).map(Part::pos).toList() : columns;
			for (BlockPos pos : all) {
				BlockPos at = plot.spot().turned(pos);
				x += (at.getX() + 0.5) / all.size();
				z += (at.getZ() + 0.5) / all.size();
			}
			int count = Math.max(1, all.size());
			ticks = 10 + 11 * count;
			xp = (count + 1) / 2;
			stand = all.isEmpty() ? Vec3.atBottomCenterOf(chest) : beside(hand, plot.box(), x, z);
			doing = Component.translatable("livingseasons.doing." + (columns.isEmpty() ? "build" : "level"), Component.translatable(plot.spot().print().model().key()));
			reach = 3;
			return true;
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
			return stand == null ? super.where() : stand;
		}

		@Override
		Component doing() {
			return doing;
		}

		@Override
		void during(Hand hand, int tick, int all) {
			int size = columns.size() + parts.size();
			while (placed < size && tick * size >= (placed + 1) * all) {
				one(hand, true);
			}
		}

		private void one(Hand hand, boolean show) {
			Plot plot = plot(hand, chest);
			int i = placed++;
			if (plot == null) {
				return;
			}
			if (i < columns.size()) {
				BlockPos foot = columns.get(i), at = plot.spot().turned(foot);
				// A whole tree goes, and not only the piece of it that is in the way.
				for (int y = 0; y < 12; y++) {
					if (hand.level.getBlockState(at.above(y)).is(BlockTags.LOGS)) {
						long[] logs = TreeFelling.find(hand.level, at.above(y), 600).logs();
						if (logs.length > 1) {
							TreeFelling.fellFor(hand.level, logs, hand.fittingTool(), hand::earn);
						}
					}
				}
				plot.spot().ground(hand.level, foot);
				if (show && i % 2 == 0) {
					hand.self.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
					hand.level.playSound(null, at, SoundEvents.SHOVEL_FLATTEN, SoundSource.NEUTRAL, 0.6f, 0.9f);
				}
				if (!plot.isGround() && i == columns.size() - 1) {
					plot.spot().posts(hand.level);
				}
				return;
			}
			Part part = parts.get(i - columns.size());
			if (!part.state().getFluidState().isEmpty()) {
				return; // water comes when everything is tight
			}
			plot.spot().put(hand.level, part);
			if (show && !part.state().isAir()) {
				BlockPos at = plot.spot().turned(part.pos());
				BlockState state = hand.level.getBlockState(at);
				hand.self.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				hand.self.getLookControl().setLookAt(Vec3.atCenterOf(at));
				var sounds = state.getSounds(hand.level);
				sounds.placeSound().ifPresent(sound -> hand.level.playSound(null, at, sound.value(), SoundSource.BLOCKS, (sounds.volume() + 1) / 3, sounds.pitch() * 0.8f));
				if (!state.isAir()) {
					hand.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 4, 0.35, 0.35, 0.35, 0);
				}
				Builds.scaffold(hand.level, plot, at.getY());
			}
		}

		@Override
		void finish(Hand hand) {
			while (placed < columns.size() + parts.size()) {
				one(hand, false);
			}
		}
	}

	/** Goes to the storehouse for what the building still needs. */
	private static final class Fetch extends Chore {
		private final BlockPos chest;
		private @Nullable Vec3 desk;

		Fetch(BlockPos chest, int number) {
			super("fetch_stuff", chest.above(10 + number), 30, 1, 0, null);
			this.chest = chest;
			reach = 4.5;
			// Only when there is nothing to put up, or on the way.
			later = 24;
		}

		private static @Nullable Stuff what(Plot plot, Store store) {
			Stuff first = plot.lacks(Math.min(plot.drawing().parts().size(), plot.parts() + 60));
			if (first != null && Builds.count(store, first) > 0) {
				return first;
			}
			for (Stuff stuff : Stuff.values()) {
				if (plot.lacks(stuff) > 0 && Builds.count(store, stuff) > 0) {
					return stuff;
				}
			}
			return null;
		}

		@Override
		boolean ready(Hand hand) {
			Plot plot = plot(hand, chest);
			Store store = hand.store();
			return plot != null && store != null && !plot.isUp() && what(plot, store) != null;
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
			// As much as fits on their back, of whatever is needed first.
			int room = 128 * (1 + hand.rank().ordinal());
			for (int i = 0; i < Stuff.values().length && room > 0; i++) {
				Plot plot = plot(hand, chest);
				Store store = hand.store();
				Stuff stuff = plot == null || store == null ? null : what(plot, store);
				if (stuff == null) {
					return;
				}
				int got = Builds.take(store, stuff, Math.min(plot.lacks(stuff), room));
				if (got <= 0) {
					return;
				}
				room -= got;
				plot.give(stuff, got).save(hand.level.getServer());
			}
		}
	}

	/** Takes the scaffolding down and hands over the keys. */
	private static final class Finish extends Chore {
		private final BlockPos chest;

		Finish(BlockPos chest) {
			super("finish_building", chest.above(20), 60, 10, 0, null);
			this.chest = chest;
		}

		@Override
		Vec3 where() {
			return Vec3.atBottomCenterOf(chest);
		}

		@Override
		boolean ready(Hand hand) {
			Plot plot = plot(hand, chest);
			return plot != null && plot.isUp() && isAlone(hand, chest);
		}

		@Override
		boolean must() {
			return true;
		}

		@Override
		void finish(Hand hand) {
			Plot plot = plot(hand, chest);
			if (plot != null) {
				Builds.complete(hand.level, plot, hand);
			}
		}
	}
}
