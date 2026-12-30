package net.livingseasons.work;

import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SmokerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** What a smith does: turn ore into metal, and make and mend the tools of the other workers. It is all for the village, players don't get tools from here. */
final class SmithChores {
	/** @param always whether it is done without an order */
	private record Melt(Predicate<ItemStack> from, Item to, boolean always) {
	}

	private static final List<Melt> MELTS = List.of(new Melt(s -> s.is(Items.RAW_IRON), Items.IRON_INGOT, true), new Melt(s -> s.is(Items.RAW_COPPER), Items.COPPER_INGOT, true),
		new Melt(s -> s.is(Items.RAW_GOLD), Items.GOLD_INGOT, true), new Melt(s -> s.is(ItemTags.LOGS_THAT_BURN), Items.CHARCOAL, false), new Melt(s -> s.is(Items.COBBLESTONE), Items.STONE, false),
		new Melt(s -> s.is(ItemTags.SAND), Items.GLASS, false), new Melt(s -> s.is(Items.CLAY_BALL), Items.BRICK, false));

	private SmithChores() {
	}

	static void look(Site site, Consumer<Chore> found) {
		int r = site.post.radius();
		BlockPos at = site.post.pos();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -3, -r), at.offset(r, 4, r))) {
			if (!site.level.isLoaded(p)) {
				continue;
			}
			BlockState state = site.level.getBlockState(p);
			if (state.getBlock() instanceof AbstractFurnaceBlock && !(state.getBlock() instanceof SmokerBlock)) {
				found.accept(new Smelt(p));
			} else if (state.is(BlockTags.ANVIL)) {
				found.accept(new Forge(p));
			}
		}
	}

	private static int count(Store store, Predicate<ItemStack> which) {
		return store.count(which);
	}

	private static boolean use(Store store, Predicate<ItemStack> which, int count) {
		if (count(store, which) < count) {
			return false;
		}
		while (count > 0) {
			ItemStack got = store.take(which, count);
			if (got.isEmpty()) {
				return false;
			}
			count -= got.getCount();
		}
		return true;
	}

	/** The nearest free place next to a furnace or an anvil, so that nobody climbs on top. */
	private static Vec3 beside(Hand hand, BlockPos at) {
		Vec3 best = Vec3.atBottomCenterOf(at);
		double least = Double.MAX_VALUE;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos p = at.relative(d);
			Vec3 there = Vec3.atBottomCenterOf(p);
			double far = there.distanceToSqr(hand.self.position());
			if (far < least && hand.level.getBlockState(p).getCollisionShape(hand.level, p).isEmpty() && hand.level.getBlockState(p.above()).getCollisionShape(hand.level, p.above()).isEmpty()
				&& hand.level.getBlockState(p.below()).isFaceSturdy(hand.level, p.below(), Direction.UP)) {
				least = far;
				best = there;
			}
		}
		return best;
	}

	// --- Metal ---

	private static final Predicate<ItemStack> COAL = s -> s.is(Items.COAL) || s.is(Items.CHARCOAL), LOG = s -> s.is(ItemTags.LOGS_THAT_BURN);

	private static final class Smelt extends Chore {
		Smelt(BlockPos at) {
			super("smelt", at, 260, 8, 0, null);
			reach = 1.8;
		}

		/** What to put in: first what someone asked for, then the metal there is most of. */
		private static @Nullable Melt choose(Hand hand, Store store) {
			Melt best = null;
			int most = 0;
			for (Melt melt : MELTS) {
				boolean asked = hand.isMissing(melt.to);
				int there = asked || melt.always ? count(store, melt.from) : 0;
				if (asked && there > 0) {
					there += 100000;
				}
				if (there > most) {
					most = there;
					best = melt;
				}
			}
			return best;
		}

		@Override
		boolean ready(Hand hand) {
			Store store = hand.store();
			return store != null && hand.level.getBlockState(at).getBlock() instanceof AbstractFurnaceBlock && (count(store, COAL) > 0 || count(store, LOG) > 1) && choose(hand, store) != null;
		}

		@Override
		Vec3 way(Hand hand) {
			return hand.way(beside(hand, at));
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 6 == 0) {
				BlockState state = hand.level.getBlockState(at);
				Vec3 front = state.hasProperty(AbstractFurnaceBlock.FACING) ? Vec3.atCenterOf(at).add(state.getValue(AbstractFurnaceBlock.FACING).getUnitVec3().scale(0.55)) : Vec3.atCenterOf(at);
				hand.level.sendParticles(ParticleTypes.FLAME, front.x, front.y - 0.15, front.z, 1, 0.12, 0.08, 0.12, 0);
				hand.level.sendParticles(ParticleTypes.SMOKE, at.getX() + 0.5, at.getY() + 1.05, at.getZ() + 0.5, 1, 0.15, 0, 0.15, 0.01);
			}
			if (tick % 40 == 1) {
				hand.level.playSound(null, at, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.8f, 1);
			}
		}

		@Override
		void finish(Hand hand) {
			Store store = hand.store();
			Melt melt = store == null ? null : choose(hand, store);
			if (melt == null) {
				return;
			}
			int most = Math.min(8 * (1 + hand.rank().ordinal()), count(store, melt.from));
			int coal = count(store, COAL);
			if (coal > 0) {
				most = Math.min(most, coal * 8);
				use(store, COAL, (most + 7) / 8);
			} else {
				// Wood burns too, but it takes a lot of it.
				int logs = count(store, LOG);
				most = Math.min(most, melt.to == Items.CHARCOAL ? logs / 2 : logs);
				if (most < 1) {
					return;
				}
				use(store, LOG, most);
			}
			if (use(store, melt.from, most)) {
				hand.carry(new ItemStack(melt.to, most));
			}
		}
	}

	// --- Tools ---

	/** What a smith can make for a job with what is there. @param metal how many of the main thing it takes */
	private record Plan(Item tool, Predicate<ItemStack> main, int metal, int sticks) {
		boolean isThere(Store store) {
			return count(store, main) >= metal && (sticks == 0 || count(store, s -> s.is(Items.STICK)) >= sticks || count(store, s -> s.is(ItemTags.LOGS)) > 0);
		}

		void pay(Store store) {
			use(store, main, metal);
			if (sticks > 0 && !use(store, s -> s.is(Items.STICK), sticks) && use(store, s -> s.is(ItemTags.LOGS), 1)) {
				store.put(new ItemStack(Items.STICK, 8 - sticks));
			}
		}
	}

	private static final Predicate<ItemStack> IRON = s -> s.is(Items.IRON_INGOT), STONE = s -> s.is(ItemTags.STONE_TOOL_MATERIALS);

	private static @Nullable Plan plan(Job job, Rank rank, Store store) {
		List<Plan> all = switch (job) {
			case FARMER -> List.of(new Plan(Items.IRON_HOE, IRON, 2, 2), new Plan(Items.STONE_HOE, STONE, 2, 2));
			case WOODCUTTER, BUILDER -> List.of(new Plan(Items.IRON_AXE, IRON, 3, 2), new Plan(Items.STONE_AXE, STONE, 3, 2));
			case MINER -> List.of(new Plan(Items.IRON_PICKAXE, IRON, 3, 2), new Plan(Items.STONE_PICKAXE, STONE, 3, 2));
			case FISHER -> List.of(new Plan(Items.FISHING_ROD, s -> s.is(Items.STRING), 2, 3));
			case DRAGON_KEEPER -> List.of(new Plan(Items.BRUSH, s -> s.is(Items.COPPER_INGOT), 1, 1));
			case GATHERER, HERDER -> List.of(new Plan(Items.SHEARS, IRON, 2, 0));
			default -> List.of();
		};
		// Apprentices work in stone. Shears are simple enough for them.
		return all.stream().filter(p -> rank != Rank.APPRENTICE || p.main != IRON || p.tool == Items.SHEARS).filter(p -> p.isThere(store)).findFirst().orElse(null);
	}

	/** What mends a tool. Diamonds stay yours: good iron will do. */
	private static Predicate<ItemStack> patch(ItemStack tool) {
		return tool.is(Items.BRUSH) ? s -> s.is(Items.COPPER_INGOT) : tool.getItem() instanceof FishingRodItem ? s -> s.is(Items.STRING) || s.is(Items.STICK) : tool.is(Items.STONE_HOE) || tool.is(Items.STONE_AXE) || tool.is(Items.STONE_PICKAXE) || tool.is(Items.WOODEN_HOE)
			|| tool.is(Items.WOODEN_AXE) || tool.is(Items.WOODEN_PICKAXE) ? STONE : IRON;
	}

	/** @param plan a new tool to make, or null to mend the old one */
	private record Task(Villager who, @Nullable Plan plan) {
	}

	private static @Nullable Task task(Hand hand, Store store) {
		Task best = null;
		int urgent = 0;
		for (Villager who : Work.workers(hand.level, hand.town())) {
			Job job = who.getAttachedOrThrow(Work.WORKER).job();
			if (!job.usesTool()) {
				continue;
			}
			ItemStack tool = who.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY);
			boolean fits = job.isTool(tool);
			Plan plan = plan(job, hand.rank(), store);
			float worn = fits && tool.isDamageableItem() ? tool.getDamageValue() / (float) tool.getMaxDamage() : 0;
			int need = !fits ? plan == null ? 0 : 1000 : worn > 0.5f && count(store, patch(tool)) > 0 ? 100 + (int) (worn * 100)
				: plan != null && job.speed(new ItemStack(plan.tool)) > job.speed(tool) + 0.01f ? 50 : 0;
			if (need > urgent) {
				urgent = need;
				best = new Task(who, need >= 100 && need < 1000 ? null : plan);
			}
		}
		return best;
	}

	private static final class Forge extends Chore {
		private @Nullable Task task;

		Forge(BlockPos at) {
			super("forge", at, 240, 14, 0, null);
			reach = 1.8;
		}

		@Override
		boolean ready(Hand hand) {
			Store store = hand.store();
			return store != null && hand.level.getBlockState(at).is(BlockTags.ANVIL) && (hand.chore == this || task(hand, store) != null);
		}

		@Override
		Vec3 way(Hand hand) {
			return hand.way(beside(hand, at));
		}

		@Override
		boolean begin(Hand hand) {
			Store store = hand.store();
			task = store == null ? null : task(hand, store);
			return task != null;
		}

		@Override
		Component doing() {
			if (task == null || People.of(task.who) == null) {
				return super.doing();
			}
			Item tool = task.plan != null ? task.plan.tool : task.who.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY).getItem();
			return Component.translatable("livingseasons.doing." + (task.plan != null ? "make" : "mend"), tool.getName(new ItemStack(tool)), People.of(task.who).name());
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 16 == 8) {
				hand.level.playSound(null, at, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.NEUTRAL, 0.6f, 0.9f + hand.level.getRandom().nextFloat() * 0.2f);
				hand.level.sendParticles(ParticleTypes.CRIT, at.getX() + 0.5, at.getY() + 1.05, at.getZ() + 0.5, 6, 0.15, 0.05, 0.15, 0.15);
			}
		}

		@Override
		void finish(Hand hand) {
			Store store = hand.store();
			Villager who = task.who;
			if (store == null || !who.isAlive() || !who.hasAttached(Work.WORKER) || !HomeVillages.isCitizen(who)) {
				return;
			}
			ItemStack old = who.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY).copy();
			if (task.plan != null) {
				if (!who.getAttachedOrThrow(Work.WORKER).job().isTool(new ItemStack(task.plan.tool)) || !task.plan.isThere(store)) {
					return;
				}
				task.plan.pay(store);
				who.setAttached(Work.TOOL, new ItemStack(task.plan.tool));
				store.put(old);
				Work.smith(hand, "forged");
			} else if (old.isDamageableItem() && use(store, patch(old), 1)) {
				old.setDamageValue(Math.max(0, Math.round(old.getDamageValue() - old.getMaxDamage() * (0.4f + 0.2f * hand.rank().ordinal()))));
				who.setAttached(Work.TOOL, old);
				Work.smith(hand, "mended");
			}
		}
	}
}
