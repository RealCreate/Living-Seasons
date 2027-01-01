package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Automatic crafting: works out what an order takes, sets it aside, and hands it to the craft pipes step by step. */
final class Crafts {
	private static final int DEEP = 24, STEPS = 200, THOUGHTS = 4000, JOBS = 32;
	static final long MOST = 1 << 20;
	/** How long an order that gets nowhere keeps the land awake. */
	private static final int PATIENCE = 1200;

	/** One recipe, so many times over. */
	static final class Step {
		static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
			Pattern.CODEC.fieldOf("pattern").forGetter(s -> s.pattern), Codec.LONG.fieldOf("left").forGetter(s -> s.left), Codec.LONG.optionalFieldOf("cooking", 0L).forGetter(s -> s.cooking)
		).apply(i, Step::new));

		final Pattern pattern;
		/** How many rounds are not started yet, and how many lie in furnaces. */
		long left, cooking;

		Step(Pattern pattern, long left, long cooking) {
			this.pattern = pattern;
			this.left = left;
			this.cooking = cooking;
		}

		boolean done() {
			return left <= 0 && cooking <= 0;
		}
	}

	/** An order. Everything it needs is taken out of the storage at once and kept here, so that no two orders fight about it. */
	static final class Job {
		static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(j -> j.id), UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(j -> java.util.Optional.ofNullable(j.owner)),
			ItemVariant.CODEC.fieldOf("what").forGetter(j -> j.what), Codec.LONG.fieldOf("count").forGetter(j -> j.count), Codec.BOOL.fieldOf("quiet").forGetter(j -> j.quiet),
			Step.CODEC.listOf().fieldOf("steps").forGetter(j -> j.steps), Held.CODEC.listOf().fieldOf("held").forGetter(Job::heldList)
		).apply(i, (id, owner, what, count, quiet, steps, held) -> {
			Job job = new Job(id, owner.orElse(null), what, count, quiet, new ArrayList<>(steps));
			held.forEach(h -> job.held.merge(h.what, h.count, Long::sum));
			return job;
		}));

		private record Held(ItemVariant what, long count) {
			static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
				ItemVariant.CODEC.fieldOf("what").forGetter(Held::what), Codec.LONG.fieldOf("count").forGetter(Held::count)).apply(i, Held::new));
		}

		final UUID id;
		final @Nullable UUID owner;
		final ItemVariant what;
		final long count;
		/** Whether a stock pipe asked for it. Then nobody needs to be told. */
		final boolean quiet;
		final List<Step> steps;
		final Map<ItemVariant, Long> held = new LinkedHashMap<>();
		private long moved;

		Job(UUID id, @Nullable UUID owner, ItemVariant what, long count, boolean quiet, List<Step> steps) {
			this.id = id;
			this.owner = owner;
			this.what = what;
			this.count = count;
			this.quiet = quiet;
			this.steps = steps;
		}

		private List<Held> heldList() {
			return held.entrySet().stream().map(e -> new Held(e.getKey(), e.getValue())).toList();
		}

		long holds(ItemVariant what) {
			return held.getOrDefault(what, 0L);
		}

		void add(ItemVariant what, long n) {
			held.merge(what, n, (a, b) -> a + b == 0 ? null : a + b);
		}

		/** How many rounds of a step could start now. */
		long ready(Step step) {
			long n = step.left;
			for (Map.Entry<ItemVariant, Long> need : step.pattern.needs().entrySet()) {
				n = Math.min(n, holds(need.getKey()) / need.getValue());
			}
			return n;
		}

		long left() {
			return steps.stream().mapToLong(s -> s.left + s.cooking).sum();
		}

		boolean done() {
			return steps.stream().allMatch(Step::done);
		}

		void moved(MinecraftServer server) {
			moved = server.overworld().getGameTime();
			book(server).setDirty();
		}
	}

	private static final class Book extends SavedData {
		private static final SavedDataType<Book> TYPE = new SavedDataType<>(LivingSeasons.id("storage_orders"), Book::new,
			Job.CODEC.listOf().fieldOf("jobs").codec().xmap(Book::new, b -> b.jobs), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

		private final List<Job> jobs = new ArrayList<>();

		private Book() {
		}

		private Book(List<Job> jobs) {
			this.jobs.addAll(jobs);
		}
	}

	/**
	 * What an order would take.
	 *
	 * @param uses  what is taken from the storage
	 * @param lacks what is not there and can't be made
	 * @param steps what is made, in this order
	 */
	record Plan(Map<ItemVariant, Long> uses, Map<ItemVariant, Long> lacks, List<Step> steps) {
		boolean works() {
			return lacks.isEmpty() && !steps.isEmpty();
		}
	}

	private Crafts() {
	}

	private static Book book(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(Book.TYPE);
	}

	static List<Job> jobs(Net net) {
		return book(net.server).jobs.stream().filter(j -> java.util.Objects.equals(j.owner, net.owner)).toList();
	}

	// --- Planning ---

	private static final class Planner {
		private final Net net;
		private final Map<ItemVariant, Long> uses = new LinkedHashMap<>(), lacks = new LinkedHashMap<>(), spare = new HashMap<>();
		private final List<Step> steps = new ArrayList<>();
		private final Set<ItemVariant> making = new HashSet<>();
		private int thoughts;

		private Planner(Net net) {
			this.net = net;
		}

		/** Gets hold of something: from what an earlier step left over, from the storage, or by making it. */
		private void need(ItemVariant what, long n, boolean fresh, int depth) {
			long left = n;
			if (!fresh) {
				long over = Math.min(left, spare.getOrDefault(what, 0L));
				if (over > 0) {
					spare.merge(what, -over, Long::sum);
					left -= over;
				}
				long used = uses.getOrDefault(what, 0L), there = Math.min(left, net.count(what) - used);
				if (there > 0) {
					uses.put(what, used + there);
					left -= there;
				}
			}
			if (left <= 0) {
				return;
			}
			Net.Skill skill = net.skills.get(what);
			if (skill == null || ++thoughts > THOUGHTS || depth > DEEP || steps.size() >= STEPS || !making.add(what)) {
				lacks.merge(what, left, Long::sum);
				return;
			}
			Pattern pattern = skill.pattern();
			long rounds = (left + pattern.count() - 1) / pattern.count();
			for (Map.Entry<ItemVariant, Long> e : pattern.needs().entrySet()) {
				need(e.getKey(), e.getValue() * rounds, false, depth + 1);
			}
			making.remove(what);
			steps.add(new Step(pattern, rounds, 0));
			spare.merge(what, rounds * pattern.count() - left, Long::sum);
		}
	}

	/** Works out how to make so many new ones of something. */
	static Plan plan(Net net, ItemVariant what, long n) {
		Planner planner = new Planner(net);
		planner.need(what, Math.clamp(n, 1, MOST), true, 0);
		return new Plan(planner.uses, planner.lacks, planner.steps);
	}

	/** Starts an order. Null if something is missing after all. */
	static @Nullable Job order(Net net, ItemVariant what, long n, boolean quiet) {
		if (jobs(net).size() >= JOBS) {
			return null;
		}
		Plan plan = plan(net, what, n);
		if (!plan.works()) {
			return null;
		}
		Job job = new Job(UUID.randomUUID(), net.owner, what, n, quiet, plan.steps);
		for (Map.Entry<ItemVariant, Long> use : plan.uses.entrySet()) {
			long got = net.take(use.getKey(), use.getValue());
			if (got > 0) {
				job.add(use.getKey(), got);
			}
			if (got < use.getValue()) {
				// Someone was faster. What there was goes back.
				job.held.forEach((v, c) -> give(net, v, c));
				return null;
			}
		}
		book(net.server).jobs.add(job);
		job.moved(net.server);
		return job;
	}

	/** For stock pipes: has something made unless that is being done already. */
	static void keep(Net net, ItemVariant what, long n) {
		if (net.skills.containsKey(what) && jobs(net).stream().noneMatch(j -> j.what.equals(what))) {
			order(net, what, n, true);
		}
	}

	private static void give(Net net, ItemVariant what, long n) {
		long in = net.put(what, n);
		if (in < n && !net.ledgers.isEmpty() && net.server.getLevel(net.ledgers.getFirst().dimension()) instanceof ServerLevel level) {
			LedgerMenu.drop(level, net.ledgers.getFirst().pos().above(), what, n - in);
		}
	}

	/** Puts back what an order holds. What lies in furnaces stays there. False if there is no room for all of it. */
	static boolean cancel(Net net, UUID id) {
		Book book = book(net.server);
		for (Job job : jobs(net)) {
			if (job.id.equals(id)) {
				if (empty(net, job)) {
					book.jobs.remove(job);
				} else {
					job.steps.clear();
				}
				book.setDirty();
				return job.held.isEmpty();
			}
		}
		return true;
	}

	private static boolean empty(Net net, Job job) {
		for (Map.Entry<ItemVariant, Long> e : List.copyOf(job.held.entrySet())) {
			long in = net.put(e.getKey(), e.getValue());
			if (in > 0) {
				job.add(e.getKey(), -in);
			}
		}
		return job.held.isEmpty();
	}

	/** Once a second at every ledger: orders that are done go into the storage. */
	static void finish(LedgerEntity ledger) {
		if (!(ledger.getLevel() instanceof ServerLevel level) || book(level.getServer()).jobs.isEmpty()) {
			return;
		}
		Net net = ledger.net();
		if (net == null) {
			return;
		}
		Book book = book(net.server);
		long now = net.server.overworld().getGameTime();
		boolean busy = false;
		for (Job job : jobs(net)) {
			if (!job.done()) {
				if (job.moved == 0) {
					job.moved = now;
				}
				busy |= now - job.moved < PATIENCE;
				continue;
			}
			boolean over = job.held.containsKey(job.what);
			if (empty(net, job)) {
				book.jobs.remove(job);
				ServerPlayer player = job.owner == null ? null : net.server.getPlayerList().getPlayer(job.owner);
				if (player != null && over) {
					Deeds.add(player, "storage_made", (int) Math.min(Integer.MAX_VALUE, job.count));
					Deeds.event(player, "storage", job.quiet ? "kept" : "ordered", 1);
					if (!job.quiet) {
						player.sendSystemMessage(Component.translatable("livingseasons.storage.made", job.count, job.what.toStack().getHoverName()).withStyle(ChatFormatting.GOLD), true);
						player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.4f, 1.4f);
					}
				}
			}
			book.setDirty();
		}
		if (busy) {
			net.stayAwake();
		}
	}
}
