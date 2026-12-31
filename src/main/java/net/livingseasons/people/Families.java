package net.livingseasons.people;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.Customs.Day;
import net.livingseasons.people.FamilyPayloads.FamilyAsk;
import net.livingseasons.people.FamilyPayloads.FamilyPage;
import net.livingseasons.people.FamilyPayloads.Pupil;
import net.livingseasons.people.FamilyPayloads.Single;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.work.Job;
import net.livingseasons.work.Rank;
import net.livingseasons.work.Work;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Love, children and free time in the villages where players live. Couples stay together for life, unless a player parts them. How many
 * children they have follows from who they are, how they feel and whether they have a home, and not from beds. All this is only for
 * those on the list of a home village, see {@link HomeVillages}. Everyone else keeps the rules of the game.
 */
public final class Families {
	private static final int LOOK = 200, DAY = 24000;
	/** How likely two people like each other, by how well they suit. */
	private static final float[] LIKELY = {0, 0.2f, 0.55f, 0.9f};
	/** How likely a couple has a baby on an evening, by how they feel. */
	private static final float[] BABY = {0, 0, 0.12f, 0.25f, 0.4f};
	/** What children learn in ten seconds, beside a parent and at school, and the most that they can know before they have a job. */
	private static final int BESIDE = 2, SCHOOL = 4, MOST = 500;
	/** How long a couple has to get to the square, and how long they stand there. */
	private static final int WEDDING = 500, CEREMONY = 160;

	/** Two who are on their way to the square, by their village. */
	private static final class Wedding {
		private final Villager one, other;
		private final BlockPos square;
		private final long since;
		/** When both stood there, or -1. */
		private long there = -1;

		private Wedding(Villager one, Villager other, BlockPos square, long since) {
			this.one = one;
			this.other = other;
			this.square = square;
			this.since = since;
		}
	}

	private static final Map<String, Wedding> WEDDINGS = new HashMap<>();
	private static final Map<Villager, long[]> SHUT_IN = new java.util.WeakHashMap<>();

	/** From where someone was last seen to set out, and when they had come further than any breeder is wide, or -1. */
	private record Roamed(BlockPos from, long when) {
	}

	private static final Map<Villager, Roamed> ROAMED = new java.util.WeakHashMap<>();

	private Families() {
	}

	static void init() {
		Customs.init();
		PayloadTypeRegistry.clientboundPlay().register(FamilyPage.TYPE, FamilyPage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(FamilyAsk.TYPE, FamilyAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(FamilyAsk.TYPE, (payload, context) -> asked(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % LOOK == 133 && VillagerConfig.INSTANCE.families) {
				HomeVillages.all(server).forEach(town -> look(server, town));
			}
			if (server.getTickCount() % 20 == 9 && !WEDDINGS.isEmpty()) {
				WEDDINGS.entrySet().removeIf(e -> celebrate(server, e.getKey(), e.getValue()));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WEDDINGS.clear();
			SHUT_IN.clear();
			ROAMED.clear();
		});
	}

	/** Whether someone follows these rules and not those of the game. */
	public static boolean isOurs(Villager villager) {
		return VillagerConfig.INSTANCE.families && HomeVillages.isCitizen(villager);
	}

	/**
	 * Whether someone can't get away from where they are, as in a breeder. Only asked for those who have food for a child, and looked up
	 * again every half minute, as finding ways takes time.
	 */
	public static boolean isShutIn(Villager v) {
		long now = v.level().getGameTime();
		if (!v.onGround() && !v.isInWater()) {
			return false; // no way is ever found in the air
		}
		Roamed roamed = ROAMED.get(v);
		if (roamed != null && roamed.when >= 0 && now - roamed.when < DAY) {
			return false;
		}
		long[] known = SHUT_IN.get(v);
		if (known != null && now < known[0]) {
			return known[1] == 1;
		}
		boolean shut = true;
		for (int i = 0; i < 8 && shut; i++) {
			double a = i * Math.PI / 4;
			int x = (int) Math.floor(v.getX() + Math.cos(a) * 16), z = (int) Math.floor(v.getZ() + Math.sin(a) * 16);
			BlockPos to = v.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			var path = v.getNavigation().createPath(to, 2);
			// Getting most of the way there is more than any breeder has room for.
			shut = path == null || !path.canReach() && (path.getEndNode() == null || path.getEndNode().distanceTo(v.blockPosition()) < 13);
		}
		SHUT_IN.put(v, new long[] {now + 600 + v.getRandom().nextInt(100), shut ? 1 : 0});
		return shut;
	}

	/** Whether someone grew up in a village of players. They work there for nothing but their meals. */
	public static boolean isRaised(Villager villager) {
		return Kin.of(villager).raised();
	}

	private static void tell(MinecraftServer server, String town, Component what, @Nullable String deed) {
		for (ServerPlayer player : HomeVillages.residents(server, town)) {
			player.sendSystemMessage(what.copy().withStyle(ChatFormatting.GOLD));
			if (deed != null) {
				Deeds.event(player, "family", deed, 1);
			}
		}
	}

	/** Couples of whom both belong to a village, the woman first. */
	private static List<Villager[]> couples(List<Villager> people) {
		Map<UUID, Villager> by = people.stream().collect(Collectors.toMap(Villager::getUUID, Function.identity(), (a, b) -> a));
		List<Villager[]> out = new ArrayList<>();
		for (Villager v : people) {
			Villager other = People.of(v).partner().map(by::get).orElse(null);
			if (other != null && (People.of(v).woman() && !People.of(other).woman() || People.of(v).woman() == People.of(other).woman() && v.getUUID().compareTo(other.getUUID()) < 0)) {
				out.add(new Villager[]{v, other});
			}
		}
		return out;
	}

	/** How many children two people would like to have, from 1 to 5. */
	static int wanted(Villager mother, Villager father) {
		int roll = RandomSource.create(mother.getUUID().getLeastSignificantBits() ^ father.getUUID().getMostSignificantBits()).nextInt(100);
		return roll < 15 ? 1 : roll < 50 ? 2 : roll < 80 ? 3 : roll < 94 ? 4 : 5;
	}

	// --- Now and then ---

	private static void look(MinecraftServer server, String id) {
		Town town = Towns.get(server, id);
		ServerLevel level = town == null || HomeVillages.residents(server, id).isEmpty() ? null : server.getLevel(town.dimension());
		if (level == null || !level.isLoaded(town.center())) {
			return;
		}
		List<Villager> people = HomeVillages.people(server, id);
		Customs customs = Customs.of(server, id);
		long today = Villages.today(server), time = level.getOverworldClockTime() % DAY;
		for (Villager v : people) {
			Kin kin = Kin.of(v);
			if (v.isBaby() != kin.child()) {
				if (v.isBaby()) {
					kin.grows(true).save(v);
				} else {
					grown(server, id, v, kin);
				}
			} else if (kin.promised().isPresent() && people.stream().noneMatch(o -> o.getUUID().equals(kin.promised().get()) && Kin.of(o).promised().filter(v.getUUID()::equals).isPresent())) {
				kin.promises(Optional.empty()).save(v);
			}
		}
		if (customs.day().isWork(time)) {
			lessons(level, id, people);
		}
		List<Villager[]> couples = couples(people);
		int homes = Towns.homes(level, town);
		// A home that stands empty is for those who have waited longest.
		List<Villager[]> waiting = new ArrayList<>(couples.stream().filter(c -> Kin.of(c[0]).waits()).toList());
		while (!waiting.isEmpty() && homes > couples.size() - waiting.size()) {
			settle(server, id, waiting.removeFirst());
		}
		if (!waiting.isEmpty() && customs.told() != today && time > 1500) {
			customs = customs.told(today);
			customs.save(server);
			tell(server, id, waiting.size() == 1 ? Component.translatable("livingseasons.family.waits", People.of(waiting.getFirst()[0]).name(), People.of(waiting.getFirst()[1]).name())
				: Component.translatable("livingseasons.family.wait", waiting.size()), null);
		}
		if (time >= 5200 && time < 5900 && !WEDDINGS.containsKey(id)) {
			for (Villager v : people) {
				Villager other = Kin.of(v).promised().map(who -> People.find(level, who)).orElse(null);
				if (other != null && !v.hasAttached(People.RESTS) && !other.hasAttached(People.RESTS)) {
					BlockPos square = square(level, town);
					WEDDINGS.put(id, new Wedding(v, other, square, level.getGameTime()));
					tell(server, id, Component.translatable("livingseasons.family.wedding_now", People.of(v).name(), People.of(other).name()), null);
					break;
				}
			}
		}
		if (time >= 10000 && time < 12500 && customs.born() != today) {
			customs.born(today).save(server);
			babies(level, id, people, couples, homes, today);
		}
	}

	private static void settle(MinecraftServer server, String town, Villager[] couple) {
		long next = Villages.today(server) + 1;
		for (Villager v : couple) {
			Kin.of(v).lives(false, next).save(v);
			v.getBrain().eraseMemory(MemoryModuleType.HOME);
			People.cheer(v, 15);
		}
		tell(server, town, Component.translatable("livingseasons.family.settled", People.of(couple[0]).name(), People.of(couple[1]).name()), "settled");
	}

	/**
	 * Builders have finished a home. Couples of the village who wait for one come before newcomers.
	 *
	 * @return the name of the family that lives there now, or null if nobody waits
	 */
	public static @Nullable String moveIn(ServerLevel level, String town) {
		if (!VillagerConfig.INSTANCE.families) {
			return null;
		}
		for (Villager[] couple : couples(HomeVillages.people(level.getServer(), town))) {
			if (Kin.of(couple[0]).waits()) {
				settle(level.getServer(), town, couple);
				return People.of(couple[0]).family();
			}
		}
		return null;
	}

	// --- Children ---

	private static void babies(ServerLevel level, String town, List<Villager> people, List<Villager[]> couples, int homes, long today) {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		double mood = people.stream().mapToInt(v -> People.of(v).mood()).average().orElse(0);
		int room = Math.min(Math.max(1, homes / 6), cfg.mostPeople - people.size());
		List<Villager[]> order = new ArrayList<>(couples);
		net.minecraft.util.Util.shuffle(order, level.getRandom());
		for (Villager[] c : order) {
			if (room <= 0) {
				return;
			}
			Kin her = Kin.of(c[0]);
			int feeling = Person.feeling((People.of(c[0]).mood() + People.of(c[1]).mood()) / 2);
			if (her.waits() || today < her.next() || her.babies() >= wanted(c[0], c[1]) || c[0].hasAttached(People.RESTS) || c[1].hasAttached(People.RESTS)
				|| level.getRandom().nextFloat() >= BABY[feeling] * Math.clamp(mood / 70, 0.5, 1.3) * cfg.babies) {
				continue;
			}
			if (born(level, town, c, today) != null) {
				room--;
			}
		}
	}

	/** Two people have a baby. */
	static @Nullable Villager born(ServerLevel level, String town, Villager[] couple, long today) {
		Villager child = couple[0].getBreedOffspring(level, couple[1]);
		if (child == null || People.of(child) == null) {
			return null;
		}
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		child.setAge(-DAY * cfg.childDays);
		child.snapTo(couple[0].getX(), couple[0].getY(), couple[0].getZ(), couple[0].getYRot(), 0);
		child.setPersistenceRequired();
		People.set(child, People.of(child).livesIn(town));
		Kin.NONE.grows(true).save(child);
		level.addFreshEntityWithPassengers(child);
		long next = today + cfg.babyPause + level.getRandom().nextInt(Math.max(1, cfg.babyPause));
		for (Villager v : couple) {
			Kin.of(v).had(next).save(v);
			People.cheer(v, 15);
			level.sendParticles(ParticleTypes.HEART, v.getX(), v.getY(1.1), v.getZ(), 5, 0.4, 0.3, 0.4, 0);
		}
		Person p = People.of(child);
		tell(level.getServer(), town, Component.translatable("livingseasons.family.born." + (p.woman() ? "girl" : "boy"), People.of(couple[0]).name(), People.of(couple[1]).name(), p.name()), "born");
		int children = Kin.of(couple[0]).babies(), all = HomeVillages.people(level.getServer(), town).size();
		HomeVillages.residents(level.getServer(), town).forEach(player -> {
			Deeds.max(player, "max/siblings", children);
			Deeds.max(player, "max/people", all);
			// A baby whose mother or father was a child here themselves.
			if (Kin.of(couple[0]).raised() || Kin.of(couple[1]).raised()) {
				Deeds.event(player, "family", "grandchild", 1);
			}
		});
		return child;
	}

	private static void grown(MinecraftServer server, String town, Villager v, Kin kin) {
		kin.grows(false).save(v);
		Job best = kin.learned().entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
		if (best != null) {
			Work.teach(v, best, kin.learned());
		}
		tell(server, town, best == null ? Component.translatable("livingseasons.family.grown", People.of(v).name())
			: Component.translatable("livingseasons.family.grown.learned", People.of(v).name(), Component.translatable(best.key())), "grown");
		if (best != null && Rank.of(kin.learned().get(best)) != Rank.APPRENTICE) {
			HomeVillages.residents(server, town).forEach(p -> Deeds.event(p, "family", "skilled", 1));
		}
		People.cheer(v, 10);
	}

	static boolean hasSchool(MinecraftServer server, String town) {
		return school(server, town) != null;
	}

	private static @Nullable BoundingBox school(MinecraftServer server, String town) {
		Growth growth = Growth.of(server, town);
		return growth == null ? null : growth.built().stream().filter(b -> b.spot().print().model() == Model.SCHOOL).map(Growth.Built::box).findFirst().orElse(null);
	}

	/** The parents of a child, as far as they are among these people. */
	private static List<Villager> parents(Villager child, List<Villager> people) {
		Person c = People.of(child);
		return people.stream().filter(v -> {
			Person p = People.of(v);
			return !v.isBaby() && (p.woman() && p.name().equals(c.mother()) || !p.woman() && p.name().equals(c.father())) && p.family().equals(c.family());
		}).toList();
	}

	/** What a child learns now: what a player chose if there is a school, and otherwise the job of a parent. */
	private static @Nullable Job lesson(Villager child, List<Villager> people, boolean school) {
		Kin kin = Kin.of(child);
		if (school && kin.wish().isPresent()) {
			return kin.wish().get();
		}
		List<Job> jobs = parents(child, people).stream().map(Work::job).filter(java.util.Objects::nonNull).toList();
		return jobs.isEmpty() ? null : jobs.get(Math.floorMod(child.getUUID().hashCode(), jobs.size()));
	}

	private static void lessons(ServerLevel level, String town, List<Villager> people) {
		boolean school = hasSchool(level.getServer(), town);
		for (Villager v : people) {
			Job job = v.isBaby() && !v.isSleeping() ? lesson(v, people, school) : null;
			if (job != null) {
				Kin.of(v).learns(job, Math.round((school ? SCHOOL : BESIDE) * VillagerConfig.INSTANCE.workLearning), MOST).save(v);
			}
		}
	}

	// --- Where they go ---

	/** Every five seconds, for everyone on the list. */
	static void stroll(ServerLevel level, Villager v, Person person) {
		Roamed roamed = ROAMED.get(v);
		if (v.isPassenger()) {
			ROAMED.remove(v); // brought here, perhaps into a breeder
		} else if (roamed == null || roamed.from.distSqr(v.blockPosition()) > 14 * 14) {
			ROAMED.put(v, new Roamed(v.blockPosition(), roamed == null ? -1 : level.getGameTime()));
		}
		if (v.isSleeping() || v.isTrading() || v.isNoAi() || v.isPassenger() || Work.isWorking(v) || !isOurs(v)) {
			return;
		}
		long time = level.getOverworldClockTime() % DAY;
		Day day = Customs.of(level.getServer(), person.home()).day();
		if (v.isBaby()) {
			if (day.isWork(time)) {
				BoundingBox school = school(level.getServer(), person.home());
				if (school != null) {
					BlockPos in = school.getCenter().atY(school.minY() + 2);
					if (v.blockPosition().distManhattan(in) > 5) {
						walk(v, in, 0.6f, 3);
					}
				} else {
					parents(v, level.getEntitiesOfClass(Villager.class, v.getBoundingBox().inflate(48), o -> People.of(o) != null)).stream().filter(o -> Work.job(o) != null).findFirst()
						.filter(o -> o.distanceTo(v) > 6).ifPresent(o -> walk(v, o.blockPosition(), 0.6f, 3));
				}
			}
			return;
		}
		if (day.isFree(time) && person.partner().isPresent() && !WEDDINGS.containsKey(person.home())) {
			Villager other = People.find(level, person.partner().get());
			double far = other == null || other.isSleeping() ? 1000 : other.distanceTo(v);
			if (far > 5 && far < 48) {
				walk(v, other.blockPosition(), 0.5f, 2);
			} else if (far <= 5 && level.getRandom().nextInt(5) == 0) {
				v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new net.minecraft.world.entity.ai.behavior.EntityTracker(other, true));
				level.sendParticles(ParticleTypes.HEART, v.getX(), v.getY(1.15), v.getZ(), 1, 0.2, 0.1, 0.2, 0);
				if (person.mood() < 85) {
					People.cheer(v, 1);
				}
			}
		}
	}

	/** Stands still and looks at someone. */
	private static void face(Villager v, Villager at) {
		v.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		v.getNavigation().stop();
		v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new net.minecraft.world.entity.ai.behavior.EntityTracker(at, true));
		v.getLookControl().setLookAt(at, 30, 30);
	}

	private static void walk(Villager v, BlockPos to, float speed, int near) {
		BlockPosTracker tracker = new BlockPosTracker(to);
		v.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, tracker);
		v.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(tracker, speed, near));
	}

	/** The mood that someone comes back to in time. */
	static int usual(ServerLevel level, Villager v, Person person) {
		if (person.home().isEmpty() || person.home().equals(HomeVillages.NOWHERE) || !VillagerConfig.INSTANCE.families) {
			return Person.USUAL_MOOD;
		}
		int mood = Work.job(v) == null ? Person.USUAL_MOOD : Customs.of(level.getServer(), person.home()).day().mood;
		return mood + (person.partner().isPresent() ? 4 : 0) - (Kin.of(v).waits() ? 8 : 0) + net.livingseasons.festive.Festive.cheer(level, v)
			+ net.livingseasons.wild.WildSpawns.cheer(level, v);
	}

	// --- Love ---

	private static boolean isFree(Villager v) {
		return !v.isBaby() && People.of(v).partner().isEmpty();
	}

	/** Whether two people may marry: a man and a woman who are not of one family. */
	private static boolean may(Villager one, Villager other) {
		Person a = People.of(one), b = People.of(other);
		boolean siblings = !a.mother().isEmpty() && a.mother().equals(b.mother()) && a.father().equals(b.father());
		return one != other && isFree(one) && isFree(other) && a.woman() != b.woman() && !a.family().equals(b.family()) && !siblings;
	}

	/** How well two people suit each other, from 1 to 3. It never changes, but their mood does. */
	private static int fits(Villager one, Villager other) {
		Person a = People.of(one), b = People.of(other);
		int score = RandomSource.create(one.getUUID().getLeastSignificantBits() ^ other.getUUID().getLeastSignificantBits()).nextInt(100);
		score += (a.trait() == b.trait() ? 15 : 0) + (Person.feeling(a.mood()) + Person.feeling(b.mood()) - 4) * 6;
		return score >= 62 ? 3 : score >= 28 ? 2 : 1;
	}

	private static Component introduce(ServerPlayer player, Town town, Villager one, Villager other) {
		ServerLevel level = (ServerLevel) one.level();
		long today = Villages.today(level.getServer());
		Kin a = Kin.of(one), b = Kin.of(other);
		String x = People.of(one).name(), y = People.of(other).name();
		if (!may(one, other) || a.promised().isPresent() || b.promised().isPresent()) {
			return Component.translatable("livingseasons.family.cannot", x, y);
		}
		if (a.again() > today || b.again() > today) {
			return Component.translatable("livingseasons.family.tired", a.again() > today ? x : y);
		}
		Deeds.event(player, "family", "met", 1);
		int fits = fits(one, other);
		if (level.getRandom().nextFloat() >= LIKELY[fits]) {
			a.tired(today + 2).save(one);
			b.tired(today + 2).save(other);
			People.cheer(one, -6);
			People.cheer(other, -6);
			Deeds.event(player, "family", "no_spark", 1);
			return Component.translatable("livingseasons.family.no_spark." + (1 + level.getRandom().nextInt(3)), x, y);
		}
		a.promises(Optional.of(other.getUUID())).save(one);
		b.promises(Optional.of(one.getUUID())).save(other);
		for (Villager v : List.of(one, other)) {
			People.cheer(v, 12);
			level.sendParticles(ParticleTypes.HEART, v.getX(), v.getY(1.1), v.getZ(), 6, 0.4, 0.3, 0.4, 0);
			v.playSound(SoundEvents.VILLAGER_CELEBRATE, 1, v.getVoicePitch());
		}
		Villages.thank(player, town, 20, "match");
		Deeds.event(player, "family", "match", 1);
		if (fits == 1) {
			Deeds.event(player, "family", "against_odds", 1);
		}
		return Component.translatable("livingseasons.family.spark", x, y);
	}

	private static boolean isRoof(net.minecraft.world.level.block.state.BlockState state) {
		return state.is(net.minecraft.tags.BlockTags.STAIRS) || state.is(net.minecraft.tags.BlockTags.SLABS) || state.is(net.minecraft.tags.BlockTags.PLANKS) || state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.WOOL);
	}

	/** Where people marry: the most open and even place near the middle of the village. */
	static BlockPos square(ServerLevel level, Town town) {
		BlockPos best = null;
		double least = Double.MAX_VALUE;
		for (int dx = -14; dx <= 14; dx += 2) {
			for (int dz = -14; dz <= 14; dz += 2) {
				BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center().offset(dx, 0, dz));
				double bad = Math.hypot(dx, dz) * 1.5;
				for (int x = -4; x <= 5; x++) {
					for (int z = -6; z <= 4; z++) {
						int off = Math.abs(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() + x, at.getZ() + z) - at.getY());
						bad += Math.min(off, 4) * (Math.abs(x) < 3 && Math.abs(z) < 3 ? 3 : 1);
					}
				}
				if (bad < least && level.getFluidState(at.below()).isEmpty() && !isRoof(level.getBlockState(at.below()))) {
					least = bad;
					best = at;
				}
			}
		}
		return best == null ? level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, town.center().offset(2, 0, 2)) : best;
	}

	/** @return whether it is over */
	private static boolean celebrate(MinecraftServer server, String id, Wedding w) {
		if (!w.one.isAlive() || !w.other.isAlive() || !(w.one.level() instanceof ServerLevel level) || !may(w.one, w.other)) {
			return true;
		}
		long now = level.getGameTime(), since = now - w.since;
		net.minecraft.world.phys.Vec3 middle = net.minecraft.world.phys.Vec3.atCenterOf(w.square);
		if (w.there < 0 && (since >= WEDDING || w.one.distanceToSqr(middle) < 7 && w.other.distanceToSqr(middle.add(1, 0, 0)) < 7)) {
			w.there = now;
		}
		if (w.there < 0 || now - w.there < CEREMONY) {
			if (w.there < 0) {
				walk(w.one, w.square, 0.65f, 0);
				walk(w.other, w.square.east(), 0.65f, 0);
			} else {
				// Eye to eye, while petals fall.
				face(w.one, w.other);
				face(w.other, w.one);
				level.sendParticles(ParticleTypes.CHERRY_LEAVES, middle.x + 0.5, middle.y + 3.5, middle.z, 14, 1.8, 0.4, 1.8, 0);
			}
			List<Villager> guests = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(w.square).inflate(48), v -> v != w.one && v != w.other && !v.isSleeping() && !Work.isWorking(v) && isOurs(v)).stream()
				.sorted(Comparator.comparingDouble(v -> v.distanceToSqr(middle))).limit(16).toList();
			for (int i = 0; i < guests.size(); i++) {
				// The mayor stands behind the couple, and the others in half a circle that is open to the north.
				Villager guest = guests.get(i);
				double a = -0.35 + (Math.PI + 0.7) * i / Math.max(1, guests.size() - 1), far = 3.6 + i % 2 * 1.2;
				net.minecraft.world.phys.Vec3 at = Mayors.isMayor(guest) ? middle.add(0.5, 0, 1.8) : middle.add(0.5 + Math.cos(a) * far, 0, Math.sin(a) * far);
				BlockPos place = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
				double off = Math.hypot(guest.getX() - at.x, guest.getZ() - at.z);
				if (Math.abs(place.getY() - w.square.getY()) <= 3 && off > 1.6 && (off > 5 || guest.distanceToSqr(middle) < 9)) {
					walk(guest, place, 0.6f, 0);
				} else {
					face(guest, i % 2 == 0 ? w.one : w.other);
				}
			}
			return false;
		}
		People.marry(w.one, w.other);
		Town town = Towns.get(server, id);
		List<Villager> people = HomeVillages.people(server, id);
		boolean waits = town != null && Towns.homes(level, town) < couples(people).stream().filter(c -> !Kin.of(c[0]).waits()).count();
		for (Villager v : List.of(w.one, w.other)) {
			Kin.of(v).lives(waits, Villages.today(server) + 1).save(v);
			People.cheer(v, 25);
			level.sendParticles(ParticleTypes.HEART, v.getX(), v.getY(1.2), v.getZ(), 12, 0.6, 0.5, 0.6, 0);
		}
		people.forEach(v -> People.cheer(v, 5));
		level.playSound(null, w.square, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3, 1);
		for (int i = 0; i < 3; i++) {
			level.addFreshEntity(new net.minecraft.world.entity.projectile.FireworkRocketEntity(level, w.square.getX() + 0.5 + (i - 1) * 3, w.square.getY() + 1, w.square.getZ() + 0.5, rocket(level.getRandom())));
		}
		tell(server, id, Component.translatable("livingseasons.family.wedding", People.of(w.one).name(), People.of(w.other).name(), People.of(w.one).family()), "wedding");
		return true;
	}

	private static net.minecraft.world.item.ItemStack rocket(RandomSource random) {
		int[] colors = {0xF2C14E, 0xD9577B, 0xF7F1E1};
		var burst = new net.minecraft.world.item.component.FireworkExplosion(net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
			it.unimi.dsi.fastutil.ints.IntList.of(colors[random.nextInt(3)], colors[random.nextInt(3)]), it.unimi.dsi.fastutil.ints.IntList.of(), true, false);
		var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET);
		stack.set(net.minecraft.core.component.DataComponents.FIREWORKS, new net.minecraft.world.item.component.Fireworks(1, List.of(burst)));
		return stack;
	}

	/** A player parts two who live together. It hurts everyone. @return the last part of the key of what they say */
	static String split(ServerPlayer player, Villager villager, Town town) {
		Person person = People.of(villager);
		Villager other = person.partner().map(who -> People.find(player.level(), who)).orElse(null);
		if (other == null || People.of(other) == null) {
			return "away";
		}
		if (villager.hasAttached(Mayors.OFFICE) || other.hasAttached(Mayors.OFFICE)) {
			return "mayor";
		}
		for (Villager v : List.of(villager, other)) {
			People.set(v, People.of(v).single());
			Kin.of(v).lives(false, -1).tired(Villages.today(player.level().getServer()) + 2).save(v);
		}
		Villages.thank(player, town, -60, "split");
		Deeds.event(player, "family", "split", 1);
		return "done";
	}

	// --- The page ---

	private static void asked(ServerPlayer player, FamilyAsk ask) {
		MinecraftServer server = player.level().getServer();
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null || !player.isAlive() || !VillagerConfig.INSTANCE.families ? null : Towns.get(server, lives.town());
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		if (level == null || !ServerPlayNetworking.canSend(player, FamilyPage.TYPE)) {
			return;
		}
		List<Villager> people = HomeVillages.people(server, town.id());
		Map<Integer, Villager> by = people.stream().collect(Collectors.toMap(Villager::getId, Function.identity(), (a, b) -> a));
		Villager one = by.get(ask.one()), other = by.get(ask.other()), picked = null;
		Component news = Component.empty();
		switch (ask.wish()) {
			case PICK -> picked = one != null && isFree(one) ? one : null;
			case INTRODUCE -> {
				if (one != null && other != null) {
					news = introduce(player, town, one, other);
				}
			}
			case DAY -> {
				if (ask.one() >= 0 && ask.one() < Day.values().length) {
					Day day = Day.values()[ask.one()];
					Customs.of(server, town.id()).with(day).save(server);
					Deeds.event(player, "family", "day_" + day.getSerializedName(), 1);
				}
			}
			case LEARN -> {
				if (one != null && one.isBaby() && hasSchool(server, town.id())) {
					Kin.of(one).wishes(ask.other() < 0 || ask.other() >= Job.values().length ? Optional.empty() : Optional.of(Job.values()[ask.other()])).save(one);
					Deeds.event(player, "family", "taught", 1);
				}
			}
			default -> {
			}
		}
		ServerPlayNetworking.send(player, page(level, town, people, picked, news));
	}

	private static FamilyPage page(ServerLevel level, Town town, List<Villager> people, @Nullable Villager picked, Component news) {
		MinecraftServer server = level.getServer();
		boolean school = hasSchool(server, town.id());
		long today = Villages.today(server);
		List<Villager[]> couples = couples(people);
		Comparator<Villager> names = Comparator.comparing(v -> People.of(v).name());
		List<Single> singles = people.stream().filter(Families::isFree).sorted(picked == null ? names : Comparator.<Villager>comparingInt(v -> v == picked ? -9 : may(picked, v) ? -fits(picked, v) : 1).thenComparing(names)).limit(100).map(v -> {
			Person p = People.of(v);
			Kin kin = Kin.of(v);
			String promised = kin.promised().map(who -> People.find(level, who)).map(o -> People.of(o).name()).orElse("");
			return new Single(v.getId(), p.woman(), p.name(), p.family(), p.trait(), p.look(), p.mood(), picked != null && may(picked, v) ? fits(picked, v) : 0, promised, kin.again() > today);
		}).toList();
		List<Pupil> pupils = people.stream().filter(Villager::isBaby).sorted(names).limit(100).map(v -> {
			Person p = People.of(v);
			Job job = lesson(v, people, school);
			return new Pupil(v.getId(), p.woman(), p.name(), p.family(), p.look(), job == null ? -1 : job.ordinal(), job == null ? 0 : Kin.of(v).learned().getOrDefault(job, 0), Math.max(1, -v.getAge() * 10 / DAY));
		}).toList();
		return new FamilyPage(town.name(), Customs.of(server, town.id()).day(), (int) Math.round(people.stream().mapToInt(v -> People.of(v).mood()).average().orElse(0)), couples.size(),
			(int) couples.stream().filter(c -> Kin.of(c[0]).waits()).count(), school, picked == null ? -1 : picked.getId(), news, singles, pupils);
	}
}
