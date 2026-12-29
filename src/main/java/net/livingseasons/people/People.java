package net.livingseasons.people;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The people of the villages: men, women and children with names, families and moods. Those of our own villages are born with the
 * houses. In all other villages everyone gets a name when a player first comes near. Villagers that players keep somewhere else stay
 * as the game made them, until they are brought into a village.
 */
public final class People {
	public static final AttachmentType<Person> PERSON = AttachmentRegistry.<Person>create(LivingSeasons.id("person"), b -> b
		.persistent(Person.CODEC).copyOnDeath().syncWith(Person.STREAM_CODEC, AttachmentSyncPredicate.all()));
	/** Until when someone lies in bed after a fight that they lost, in game time. */
	public static final AttachmentType<Long> RESTS = AttachmentRegistry.<Long>create(LivingSeasons.id("rests"), b -> b.persistent(Codec.LONG));

	private People() {
	}

	public static void init() {
		HomeVillages.init();
		Talks.init();
		Camps.init();
		Growth.init();
		Growing.init();
		Mayors.init();
		Families.init();
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			Person lost = of(entity);
			if (lost != null && entity.level() instanceof ServerLevel level && lost.partner().isPresent() && level.getEntity(lost.partner().get()) instanceof Villager left && of(left) != null) {
				set(left, of(left).bereaved());
			}
		});
	}

	public static @Nullable Person of(Entity entity) {
		return entity.getAttached(PERSON);
	}

	public static void set(Villager villager, Person person) {
		villager.setAttached(PERSON, person);
	}

	// --- Beginning ---

	private static Person someone(boolean woman, Folk folk, String family, RandomSource random) {
		Trait trait = Trait.values()[random.nextInt(Trait.values().length)];
		return new Person(woman, folk.name(woman, random), family, folk.look(woman, random), trait, Optional.empty(), "", "", "", 50 + random.nextInt(25), Person.Tale.NONE, "");
	}

	/** Those who live in one house: a couple first, if there are two grown-ups, and then their children. Not in the world yet. */
	public static void settle(List<Villager> household, int children, Folk folk, RandomSource random) {
		String family = folk.family(random);
		int grown = household.size() - children;
		for (int i = 0; i < grown; i++) {
			set(household.get(i), someone(grown == 2 ? i == 0 : random.nextBoolean(), folk, family, random));
		}
		if (grown == 2) {
			marry(household.get(0), household.get(1));
		}
		for (int i = grown; i < household.size(); i++) {
			Villager child = household.get(i);
			// From a few days old to nearly grown up.
			child.setAge(-2000 - random.nextInt(22000));
			born(child, household.get(0), grown > 1 ? household.get(1) : household.get(0), household.subList(0, i), random);
		}
	}

	/** Someone who lives alone, from the land that their clothes are from. */
	public static void lone(Villager villager) {
		settle(List.of(villager), 0, folk(villager), villager.getRandom());
	}

	static void marry(Villager one, Villager other) {
		Person a = of(one), b = of(other);
		String family = a.woman() ? b.family() : a.family();
		set(one, a.marry(other.getUUID(), b.name(), family));
		set(other, b.marry(one.getUUID(), a.name(), family));
	}

	private static void born(Villager child, Villager one, Villager other, List<Villager> others, RandomSource random) {
		Person a = of(one), b = of(other);
		if (a == null || b == null) {
			return;
		}
		Person mother = a.woman() || !b.woman() ? a : b, father = mother == a ? b : a;
		boolean girl = random.nextBoolean();
		Person fresh = someone(girl, folk(child), "", random);
		// Everyone in a family has a name of their own.
		java.util.Set<String> names = new java.util.HashSet<>(List.of(a.name(), b.name()));
		others.stream().map(People::of).filter(java.util.Objects::nonNull).forEach(p -> names.add(p.name()));
		for (int i = 0; i < 12 && names.contains(fresh.name()); i++) {
			fresh = someone(girl, folk(child), "", random);
		}
		String home = a.home().equals(b.home()) ? a.home() : "";
		set(child, new Person(girl, fresh.name(), father.family(), Looks.child(mother.look(), father.look(), folk(child).style(girl, random), random), fresh.trait(), Optional.empty(), "", mother.name(), father.name(), 70, Person.Tale.NONE, home));
	}

	/** Two villagers have a baby. */
	public static void baby(Villager child, Villager one, Villager other) {
		String family = of(one) == null ? "" : of(one).family();
		born(child, one, other, one.level().getEntitiesOfClass(Villager.class, one.getBoundingBox().inflate(48), v -> of(v) != null && of(v).family().equals(family)), child.getRandom());
	}

	private static Folk folk(Villager villager) {
		return Folk.of(villager.getVillagerData().type());
	}

	/** Gives a name to someone in a village that is not ours, together with whoever lives closest and has none. */
	private static void introduce(ServerLevel level, Villager villager) {
		if (Towns.at(level, villager.blockPosition()) == null) {
			return;
		}
		RandomSource random = villager.getRandom();
		List<Villager> near = level.getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(24, 8, 24), v -> v != villager && v.isAlive()).stream()
			.sorted(Comparator.comparingDouble(villager::distanceToSqr)).toList();
		if (villager.isBaby()) {
			for (Villager v : near) {
				Person p = of(v);
				if (p != null && p.partner().isPresent() && level.getEntity(p.partner().get()) instanceof Villager w && of(w) != null) {
					baby(villager, v, w);
					return;
				}
			}
			if (near.stream().anyMatch(v -> !v.isBaby() && of(v) == null)) {
				return; // their turn comes first
			}
		}
		Folk folk = folk(villager);
		Villager other = villager.isBaby() ? null : near.stream().filter(v -> !v.isBaby() && of(v) == null).findFirst().orElse(null);
		boolean woman = random.nextBoolean();
		set(villager, someone(woman, folk, folk.family(random), random));
		if (other != null) {
			set(other, someone(!woman, folk, folk.family(random), random));
			marry(villager, other);
		}
	}

	// --- Every day ---

	/** Every tick of every villager on the server. */
	public static void tick(Villager villager) {
		if (villager.tickCount % 20 != villager.getId() % 20 || !(villager.level() instanceof ServerLevel level) || !villager.isAlive()) {
			return;
		}
		Long until = villager.getAttached(RESTS);
		if (until != null && level.getGameTime() >= until) {
			HomeVillages.getUp(villager);
		}
		Person person = of(villager);
		int seconds = villager.tickCount / 20;
		if (person == null) {
			// Far from any village it is enough to ask now and then.
			if (seconds == 2 || seconds % 15 == 0) {
				introduce(level, villager);
			}
			return;
		}
		if (seconds % 5 == 2 && !person.home().equals(HomeVillages.NOWHERE)) {
			HomeVillages.meet(level, villager, person);
		}
		if (seconds % 5 == 4 && !person.home().isEmpty()) {
			Families.stroll(level, villager, person);
			person = of(villager);
		}
		if (villager.getRandom().nextInt(120) == 0) {
			set(villager, person.feels(person.mood() + Integer.signum(Families.usual(level, villager, person) - person.mood())));
		}
	}

	public static void cheer(Villager villager, int by) {
		Person person = of(villager);
		if (person != null) {
			set(villager, person.feels(person.mood() + by));
		}
	}

	/** The children of someone, as far as they are near. */
	static List<String> children(ServerLevel level, Villager parent, Person person) {
		return level.getEntitiesOfClass(Villager.class, parent.getBoundingBox().inflate(64), v -> {
			Person p = of(v);
			return p != null && p.family().equals(person.family()) && (person.woman() ? p.mother() : p.father()).equals(person.name())
				&& (person.partnerName().isEmpty() || (person.woman() ? p.father() : p.mother()).equals(person.partnerName()));
		}).stream().map(v -> of(v).name()).limit(4).toList();
	}

	public static @Nullable Town town(LivingEntity entity) {
		return entity.level() instanceof ServerLevel level ? Towns.at(level, entity.blockPosition()) : null;
	}

	static @Nullable Villager find(ServerLevel level, UUID id) {
		return level.getEntity(id) instanceof Villager v ? v : null;
	}
}
