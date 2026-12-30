package net.livingseasons.work;

import com.google.common.collect.ImmutableList;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.Works.Post;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** A worker at work: looks for something to do, walks there, does it, and brings home what comes of it. */
final class Hand {
	/** What their brain does meanwhile: nothing but the basics, which open doors and run from monsters. */
	static final Activity LABOR = new Activity("livingseasons_labor");
	/** Where players may see them, they walk every step. */
	private static final double SEEN = 128;
	/** Blocks in a tick, for the ways that nobody sees. */
	private static final double PACE = 0.13;
	/** What each of so many workers on one task needs, compared with one alone. */
	private static final float[] TOGETHER = {1, 1, 0.9f, 0.85f, 0.8f};

	final Villager self;
	final ServerLevel level;
	Component doing = Component.translatable("livingseasons.doing.rest");
	@Nullable Site site;
	@Nullable Chore chore;
	/** The job that they do right now. It is another one when they help out. */
	Job job;
	private int wait, travel, work, need;
	private double way;
	private boolean there, showing, citizen;
	private long full = -1000, noTool = -10000, brought;
	private @Nullable Watch watch;

	Hand(Villager self, ServerLevel level) {
		this.self = self;
		this.level = level;
		brought = level.getGameTime();
		job = me().job();
		if (ItemStack.isSameItem(self.getMainHandItem(), tool()) && !tool().isEmpty()) {
			self.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
	}

	Worker me() {
		return self.getAttachedOrThrow(Work.WORKER);
	}

	String town() {
		return People.of(self).home();
	}

	Works works() {
		return Works.of(level.getServer(), town());
	}

	@Nullable Store store() {
		return Store.of(level, works());
	}

	Rank rank() {
		return me().rank(job);
	}

	ItemStack tool() {
		return self.getAttachedOrElse(Work.TOOL, ItemStack.EMPTY);
	}

	/** What they work with now, if it is made for this. */
	ItemStack fittingTool() {
		ItemStack tool = tool();
		return job.isTool(tool) ? tool : ItemStack.EMPTY;
	}

	List<ItemStack> bag() {
		return self.getAttachedOrElse(Work.BAG, List.of());
	}

	void carry(ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		List<ItemStack> bag = new ArrayList<>(bag());
		for (int i = 0; i < bag.size() && !stack.isEmpty(); i++) {
			ItemStack there = bag.get(i);
			int n = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
			if (n > 0 && ItemStack.isSameItemSameComponents(there, stack)) {
				bag.set(i, there.copyWithCount(there.getCount() + n));
				stack = stack.copyWithCount(stack.getCount() - n);
			}
		}
		if (!stack.isEmpty()) {
			bag.add(stack.copy());
		}
		self.setAttached(Work.BAG, List.copyOf(bag));
	}

	/** Something that their work brought. Those who know their job bring home a little more. */
	void earn(ItemStack stack) {
		if (!stack.isEmpty() && level.getRandom().nextFloat() < rank().luck) {
			stack = stack.copyWithCount(Math.min(stack.getMaxStackSize(), stack.getCount() + 1));
		}
		carry(stack);
	}

	/** One thing from the bag, or else from the storehouse. */
	ItemStack fetch(Predicate<ItemStack> which) {
		List<ItemStack> bag = new ArrayList<>(bag());
		for (int i = 0; i < bag.size(); i++) {
			if (which.test(bag.get(i))) {
				ItemStack one = bag.get(i).copyWithCount(1), left = bag.get(i).copyWithCount(bag.get(i).getCount() - 1);
				if (left.isEmpty()) {
					bag.remove(i);
				} else {
					bag.set(i, left);
				}
				self.setAttached(Work.BAG, List.copyOf(bag));
				return one;
			}
		}
		Store store = store();
		return store == null ? ItemStack.EMPTY : store.take(which, 1);
	}

	boolean has(Item item) {
		Store store = store();
		return bag().stream().anyMatch(s -> s.is(item)) || store != null && store.count(item) > 0;
	}

	boolean isMissing(@Nullable Item item) {
		if (item == null) {
			return false;
		}
		int want = works().orders().getOrDefault(item, 0);
		Store store = want == 0 ? null : store();
		return store != null && store.count(item) < want || Builds.isMissing(level, town(), item);
	}

	// --- Every tick ---

	/** The working day, as long as the players of the village want it, with a break at noon. */
	private net.livingseasons.people.Customs.Day day() {
		return net.livingseasons.people.Customs.of(level.getServer(), town()).day();
	}

	private boolean isFit() {
		if (self.tickCount % 20 == 0 || self.tickCount < 20) {
			citizen = HomeVillages.isCitizen(self);
		}
		if (!citizen || !self.isAlive() || self.isBaby() || self.isSleeping() && !(me().job() == Job.DEFENDER && Walls.isAlarm(level, town())) || self.isTrading() || self.isNoAi() || self.isPassenger() || self.isLeashed() || self.hasAttached(People.RESTS)) {
			return false;
		}
		Brain<Villager> brain = self.getBrain();
		return !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE) && !brain.isActive(Activity.RAID) && !brain.isActive(Activity.PRE_RAID);
	}

	void tick() {
		if (me().job() == Job.TRADER && chore == null && citizenNow() && isFit() && Errands.waits(this)) {
			take(null, Errands.leave(this));
		}
		if (!isFit()) {
			stop("rest");
			return;
		}
		if (Work.isHeld(self)) {
			Work.stand(self);
			return;
		}
		if (me().job() == Job.DEFENDER) {
			if (chore == null) {
				job = Job.DEFENDER;
				if (watch == null) {
					watch = new Watch(this);
				}
				watch.tick();
				return;
			}
			// On the way to the storehouse for a new weapon.
			if (Walls.isAlarm(level, town())) {
				drop();
				return;
			}
			begin();
			go();
			return;
		}
		long clock = level.getOverworldClockTime() % 24000;
		boolean time = day().isWork(clock);
		if (!time && !(chore != null && chore.must())) {
			// What is still in the bag goes home first.
			boolean late = clock >= day().evening() && clock < 11900;
			// Nobody stays below for the night.
			Mine below = mine(self.position());
			if ((!late || bag().isEmpty() || !take(null, deliver())) && !(below != null && below.isInside(self.position()) && take(null, MineChores.climb(below)))) {
				stop("rest");
				return;
			}
		}
		if (wait > 0) {
			wait--;
			return;
		}
		if (chore == null) {
			eat();
			if (!pick()) {
				wait = 80 + level.getRandom().nextInt(40);
				idle();
				return;
			}
		}
		begin();
		go();
	}

	private boolean citizenNow() {
		return self.tickCount % 10 == 0;
	}

	// --- For those who keep watch ---

	void eatNow() {
		if (self.tickCount % 20 == 0) {
			eat();
		}
	}

	void beginNow() {
		begin();
	}

	void learnNow(int xp) {
		learn(xp);
	}

	void wearNow(int by) {
		wear(by);
	}

	/** Fetches a weapon, if the storehouse has one. */
	void armNow() {
		Store store = store();
		if (store != null && store.stock().stream().anyMatch(s -> Watch.isWeapon(s.one()))) {
			take(null, Chores.fetchTool(store));
		}
	}

	/** They live their own life again. */
	private void idle() {
		drop();
		Brain<Villager> brain = self.getBrain();
		if (brain.isActive(LABOR)) {
			brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			brain.updateActivityFromSchedule(level.environmentAttributes(), level.getGameTime(), self.position());
			if (brain.isActive(LABOR)) {
				brain.useDefaultActivity();
			}
		}
		if (showing) {
			showing = false;
			self.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
	}

	void stop(String why) {
		if (showing || chore != null || site != null || self.getBrain().isActive(LABOR)) {
			idle();
		}
		doing = Component.translatable("livingseasons.doing." + why);
	}

	private void begin() {
		Brain<Villager> brain = self.getBrain();
		if (!brain.isActive(LABOR)) {
			brain.addActivity(LABOR, ImmutableList.of(), Set.of(), Set.of());
			brain.setActiveActivityIfPossible(LABOR);
		}
		// Without a profession they would run to every free barrel they see instead, also to one they can't get to.
		if (brain.hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE)) {
			self.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
			brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
			brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			// So that they are sent to their work again right away.
			travel -= travel % 10;
		}
		ItemStack tool = fittingTool();
		if (!ItemStack.isSameItemSameComponents(self.getMainHandItem(), tool)) {
			self.setItemSlot(EquipmentSlot.MAINHAND, tool.copy());
			self.setDropChance(EquipmentSlot.MAINHAND, 0);
			showing = true;
		}
	}

	private void drop() {
		if (site != null) {
			if (chore != null) {
				site.taken.remove(chore.at);
			}
			site.crew.remove(this);
			site = null;
		}
		chore = null;
	}

	/** Once a day, from the storehouse. Without one they eat at home, as all others do. */
	private void eat() {
		long today = Villages.today(level.getServer());
		Worker me = me();
		if (me.ate() == today) {
			// Someone hungry asks again when there is food.
			Store store = me.hungry() && self.tickCount % 40 == 0 ? store() : null;
			if (store != null && store.eat()) {
				self.setAttached(Work.WORKER, me.eats(false, today));
			}
			return;
		}
		Store store = store();
		boolean hungry = VillagerConfig.INSTANCE.workersEat && store != null && !store.eat();
		self.setAttached(Work.WORKER, me.eats(hungry, today));
		People.cheer(self, hungry ? -8 : 2);
	}

	// --- Looking for work ---

	private boolean take(@Nullable Site where, @Nullable Chore what) {
		if (what == null) {
			return false;
		}
		drop();
		if (!what.begin(this)) {
			if (where != null) {
				where.leave(what.at, what.stays() ? 60 : 6000);
				where.done(what);
			}
			return false;
		}
		site = where;
		chore = what;
		if (where != null) {
			where.taken.add(what.at);
			where.crew.add(this);
			last = where.post.pos();
		}
		there = false;
		travel = work = 0;
		way = distance(what.where());
		doing = what.doing();
		return true;
	}

	private @Nullable Chore deliver() {
		Store store = store();
		return store == null || level.getGameTime() - full < 600 ? null : Chores.deliver(store, () -> full = level.getGameTime());
	}

	/** The post where they worked last. */
	private @Nullable BlockPos last;

	private boolean pick() {
		Worker me = me();
		job = me.job();
		Store store = store();
		// Now and then also with a bag that is not full.
		boolean late = !bag().isEmpty() && level.getGameTime() - brought > 2400;
		if (late || bag().size() >= rank().bag) {
			brought = level.getGameTime();
			if (take(null, deliver())) {
				return true;
			}
		}
		if (job == Job.BUILDER && store == null && !bag().isEmpty()) {
			// A camp has no storehouse yet: the trees in the way go into the house, and what is too much stays at the site.
			List<ItemStack> left = Builds.useUp(level, town(), bag());
			if (left.size() >= rank().bag) {
				left.forEach(stack -> self.spawnAtLocation(level, stack));
				left = List.of();
			}
			self.setAttached(Work.BAG, List.copyOf(left));
		}
		if (bag().size() >= rank().bag) {
			doing = Component.translatable("livingseasons.doing." + (store == null ? "no_store" : "full")).withStyle(net.minecraft.ChatFormatting.RED);
			return false;
		}
		if (job.usesTool() && fittingTool().isEmpty() && store != null && level.getGameTime() - noTool > 400) {
			noTool = level.getGameTime();
			if (store.stock().stream().anyMatch(s -> job.isTool(s.one()))) {
				return take(null, Chores.fetchTool(store));
			}
		}
		if (job == Job.STOREKEEPER) {
			if (store == null) {
				doing = Component.translatable("livingseasons.doing.no_store").withStyle(net.minecraft.ChatFormatting.RED);
				return false;
			}
			return take(null, Chores.keep(this, store));
		}
		Works works = works();
		if (pickAt(works, job)) {
			return true;
		}
		// Nothing left to do, so whatever there is goes home, and then they help with what is missing.
		if (!bag().isEmpty() && take(null, deliver())) {
			return true;
		}
		if (store != null) {
			for (Map.Entry<Item, Integer> order : works.orders().entrySet()) {
				Job other = Goods.bringer(order.getKey());
				// Mining and smithing is nothing to do on the side.
				if (other != null && other != job && other != Job.STOREKEEPER && other != Job.MINER && other != Job.SMITH && other != Job.BUILDER && other != Job.DEFENDER && store.count(order.getKey()) < order.getValue()) {
					job = other;
					if (pickAt(works, other)) {
						return true;
					}
					job = me.job();
				}
			}
		}
		if (me.job() == Job.TRADER && works.posts().stream().anyMatch(p -> p.job() == Job.TRADER)) {
			doing = TradeChores.idle(this);
			return false;
		}
		if (job == Job.BUILDER && helps(works)) {
			return true;
		}
		Component waits = job == Job.BUILDER ? Builds.waits(level, town()) : null;
		doing = waits != null ? Component.translatable("livingseasons.doing.waits", waits).withStyle(net.minecraft.ChatFormatting.RED)
			: job == Job.BUILDER ? Component.translatable("livingseasons.doing.no_plan")
			: works.posts().stream().noneMatch(p -> p.job() == me.job()) ? Component.translatable("livingseasons.doing.no_post").withStyle(net.minecraft.ChatFormatting.RED)
			: Component.translatable("livingseasons.doing.nothing");
		return false;
	}

	/** A builder who waits for wood or wool fetches it with the others. */
	private boolean helps(Works works) {
		for (Builds.Help help : Builds.HELP) {
			if (Builds.isMissing(level, town(), help.stuff())) {
				job = help.job();
				if (pickAt(works, job)) {
					return true;
				}
				job = me().job();
			}
		}
		return false;
	}

	private boolean pickAt(Works works, Job what) {
		List<Post> posts = what == Job.BUILDER ? Builds.posts(level, works.town()) : works.posts();
		// A few tries: some things only turn out to be impossible on a closer look.
		for (int tries = 0; tries < 4; tries++) {
			Site where = null;
			Chore best = null;
			double least = Double.MAX_VALUE;
			for (Post post : posts) {
				if (post.job() != what || !level.isLoaded(post.pos())) {
					continue;
				}
				Site at = Site.of(level, post, works.town());
				long others = at.crew.stream().filter(h -> h != this).count();
				for (Chore c : at.chores()) {
					double far = Math.sqrt(self.distanceToSqr(c.where())) + others * 12 + c.later;
					// Builders finish what they have begun, and don't run from house to house.
					if (what == Job.BUILDER && post.pos().equals(last)) {
						far -= 24;
					}
					if (isMissing(c.yield)) {
						far = far * 0.25 - 30;
					}
					if (far < least && rank().compareTo(c.from) >= 0 && !at.taken.contains(c.at) && !at.isLater(c.at) && c.ready(this)) {
						least = far;
						best = c;
						where = at;
					}
				}
			}
			if (best == null) {
				return false;
			}
			if (take(where, best)) {
				return true;
			}
		}
		return false;
	}

	// --- Doing it ---

	private void go() {
		Chore what = chore;
		if (!what.ready(this)) {
			if (site != null) {
				site.done(what);
			}
			drop();
			return;
		}
		Vec3 to = what.where();
		Brain<Villager> brain = self.getBrain();
		if (!there) {
			travel++;
			double far = Math.hypot(to.x - self.getX(), to.z - self.getZ());
			if (far <= what.reach && Math.abs(to.y - self.getY()) <= 4) {
				arrive();
			} else if (!level.hasNearbyAlivePlayer(self.getX(), self.getY(), self.getZ(), SEEN)) {
				if (travel >= way / PACE) {
					appear(to);
					arrive();
				}
			} else if (travel > 200 + way * 22) {
				// What is done in the storehouse belongs to no post, and never fails for a chest in the way.
				if (what.must() || site == null || mine(to) != null) {
					// Down in a mine a bad corner must not stop all the work.
					if (mine(to) != null) {
						appear(to);
					}
					arrive();
				} else {
					site.leave(what.at, 4000);
					site.done(what);
					drop();
				}
			} else if (travel % 10 == 1) {
				BlockPosTracker tracker = new BlockPosTracker(BlockPos.containing(what.way(this)));
				brain.setMemory(MemoryModuleType.LOOK_TARGET, tracker);
				brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(tracker, 0.6f, 1));
			}
			return;
		}
		if (work % 10 == 0) {
			brain.eraseMemory(MemoryModuleType.WALK_TARGET);
			brain.setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(BlockPos.containing(to)));
		}
		work++;
		what.during(this, work, need);
		if (work >= need) {
			if (site != null) {
				site.done(what);
			}
			what.finish(this);
			learn(what.xp);
			wear(what.wear);
			drop();
			wait = 3;
		}
	}

	private void arrive() {
		there = true;
		need = Math.max(4, Math.round(chore.ticks * pace()));
		self.getNavigation().stop();
	}

	/** The mine that someone is in or on the way to, or null. */
	private @Nullable Mine mine(Vec3 to) {
		for (Mine mine : works().mines()) {
			if (mine.isInside(self.position()) || mine.isInside(to)) {
				return mine;
			}
		}
		return null;
	}

	Vec3 way(Vec3 to) {
		Mine mine = mine(to);
		return mine == null ? to : mine.way(self.position(), to);
	}

	private double distance(Vec3 to) {
		Mine mine = mine(to);
		return mine == null ? self.position().distanceTo(to) : mine.distance(self.position(), to);
	}

	/** Out of sight they don't walk, they are just there after a while. */
	private void appear(Vec3 to) {
		BlockPos at = BlockPos.containing(to);
		for (BlockPos p : BlockPos.withinBoxByManhattanDistance(at, 2, 2, 2)) {
			BlockState under = level.getBlockState(p.below());
			if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty() && level.getFluidState(p).isEmpty()
				&& under.isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP) && !under.hasBlockEntity()) {
				self.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
				return;
			}
		}
	}

	/** Those who do the same here now, up to four. */
	private int crew() {
		return site == null ? 1 : Math.clamp(site.crew.size(), 1, 4);
	}

	private boolean besideMaster() {
		return site != null && site.crew.stream().anyMatch(h -> h != this && h.job == job && h.rank() == Rank.MASTER);
	}

	/** How long everything takes, compared with an apprentice on their own with a tool of wood. */
	private float pace() {
		float time = rank().time * TOGETHER[crew()] / job.speed(fittingTool()) / VillagerConfig.INSTANCE.workSpeed;
		if (besideMaster()) {
			time *= 0.95f;
		}
		if (me().hungry()) {
			time *= 2;
		}
		Person person = People.of(self);
		int feeling = person == null ? 2 : Person.feeling(person.mood());
		return feeling < 2 ? time * 1.3f : feeling == 4 ? time * 0.9f : time;
	}

	private void learn(int xp) {
		if (xp <= 0) {
			return;
		}
		// A master teaches those beside them.
		int learned = Math.round(xp * (besideMaster() ? 1.5f : 1) * VillagerConfig.INSTANCE.workLearning);
		Rank before = rank();
		self.setAttached(Work.WORKER, me().learns(job, learned));
		if (rank() != before) {
			for (ServerPlayer player : HomeVillages.residents(level.getServer(), town())) {
				player.sendSystemMessage(Component.translatable("livingseasons.work.ranked", People.of(self).fullName(), Component.translatable(rank().key()), Component.translatable(job.key()))
					.withStyle(net.minecraft.ChatFormatting.GOLD));
				net.livingseasons.deeds.Deeds.event(player, "work_rank", rank().name().toLowerCase(java.util.Locale.ROOT), 1);
			}
			level.playSound(null, self, net.minecraft.sounds.SoundEvents.VILLAGER_CELEBRATE, net.minecraft.sounds.SoundSource.NEUTRAL, 1, self.getVoicePitch());
			People.cheer(self, 10);
		}
		if (crew() == 4) {
			HomeVillages.residents(level.getServer(), town()).forEach(p -> net.livingseasons.deeds.Deeds.event(p, "work", "team", 1));
		}
	}

	private void wear(int by) {
		ItemStack tool = fittingTool();
		if (by <= 0 || tool.isEmpty() || !tool.isDamageableItem()) {
			return;
		}
		ItemStack used = tool.copy();
		used.hurtAndBreak(by, level, null, broken -> self.playSound(net.minecraft.sounds.SoundEvents.ITEM_BREAK.value(), 0.8f, 1));
		self.setAttached(Work.TOOL, used);
		if (used.isEmpty()) {
			noTool = -10000;
			begin();
		}
	}
}
