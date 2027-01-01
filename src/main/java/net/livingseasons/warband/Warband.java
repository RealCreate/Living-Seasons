package net.livingseasons.warband;

import net.livingseasons.bars.Helper;
import net.livingseasons.bars.Helpers;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.band.Bands;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.guards.Guard;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.story.Stories;
import net.livingseasons.together.Owed;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.livingseasons.warband.Marauder.Rank;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** An army on its way to a player or a village: the warning, the waves, the reward. It lasts only while the server runs. */
public final class Warband {
	/** So far away they come out of the land. */
	private static final int FAR = 40;
	/** Everyone this close takes part. */
	private static final int FIELD = 72;
	/** Whoever fought for so many seconds has earned a reward, even if they are dead or gone when the last one falls. */
	private static final int EARNED = 30;
	private static final int BREAK_TICKS = 140;
	private static final int GIVE_UP_TICKS = 20 * 60 * 12;

	private final ServerLevel level;
	private final UUID player;
	private final @Nullable Town town;
	final boolean story;
	private final Clan clan;
	private final boolean warlord;
	private final int danger;
	private double from;
	/** The gate they have to break first, if the village has a wall. */
	private final net.livingseasons.work.Walls.@Nullable Siege siege;
	private boolean broken;
	private final List<List<Rank>> waves = new ArrayList<>();
	private final List<Marauder> alive = new ArrayList<>();
	private final Map<Marauder, Vec3> seen = new HashMap<>();
	private final Map<Marauder, Integer> stuck = new HashMap<>();
	/** Everyone who took part, and for how many seconds. */
	private final Map<UUID, Integer> helpers = new HashMap<>();
	private final ServerBossEvent bar;
	/** Everyone of this wave has a mark below the bar. */
	private final Helpers marks;
	private Vec3 goal;
	private int wave = -1;
	private int count;
	private int wait;
	private final int warning;
	private int age;
	private int left;
	private boolean over;

	Warband(ServerPlayer player, @Nullable Town town, Clan clan, boolean story, boolean warlord) {
		this.level = player.level();
		this.player = player.getUUID();
		this.town = town;
		this.clan = clan;
		this.story = story;
		this.warlord = warlord;
		danger = Danger.level(level, player.blockPosition());
		from = player.getRandom().nextDouble() * Math.PI * 2;
		goal = player.position();
		siege = net.livingseasons.work.Walls.siege(level, town != null ? town : Towns.at(level, player.blockPosition()), player.getRandom());
		if (siege != null) {
			from = siege.angle();
			goal = siege.before(9);
		}
		warning = wait = BandConfig.INSTANCE.armyWarning * 20;
		helpers.put(this.player, 0);
		plan(player);
		bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("livingseasons.army.coming", clan.title()), clan.bar, BossEvent.BossBarOverlay.NOTCHED_10);
		marks = new Helpers(bar);
		bar.addPlayer(player);
		Stories.news(player, "livingseasons.army.warning", "livingseasons.army.from." + compass(), Component.translatable("livingseasons.army." + clan.id).getString(), Sign.ARMY);
		horn(player, 0.7f);
		net.livingseasons.voice.Voices.moment(player, "army");
	}

	private void plan(ServerPlayer player) {
		int n = 2 + (danger >= 5 ? 1 : 0) + (danger >= 12 ? 1 : 0) + (warlord ? 1 : 0);
		int friends = level.getEntitiesOfClass(ServerPlayer.class, player.getBoundingBox().inflate(FIELD), p -> p != player && !p.isSpectator()).size();
		float size = (6 + danger * 0.5f + Math.min(8, Stories.chaptersDone(player)) * 0.4f + Bands.around(player).size() * 0.5f + friends * 4) * BandConfig.INSTANCE.armySize;
		if (net.livingseasons.config.SeasonsConfig.INSTANCE.cozy()) {
			size *= 0.6f;
		}
		RandomSource random = player.getRandom();
		for (int i = 0; i < n; i++) {
			List<Rank> ranks = new ArrayList<>();
			int many = Math.clamp(Math.round(size * (0.75f + 0.25f * i)), 3, 20);
			for (int k = 0; k < many; k++) {
				float roll = random.nextFloat();
				ranks.add(roll < 0.3f ? Rank.ARCHER : i > 0 && roll > 0.88f - danger * 0.01f ? Rank.BRUTE : Rank.BLADE);
			}
			if (i == n - 1) {
				ranks.add(warlord ? Rank.WARLORD : Rank.CAPTAIN);
			}
			waves.add(ranks);
		}
	}

	private String compass() {
		// 0 is east and it goes round by south.
		return List.of("east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast").get(Math.floorMod((int) Math.round(from / (Math.PI / 4)), 8));
	}

	private void horn(ServerPlayer to, float pitch) {
		to.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(SoundEvents.RAID_HORN, SoundSource.HOSTILE,
			to.getX() + Math.cos(from) * 13, to.getY(), to.getZ() + Math.sin(from) * 13, 64, pitch, level.getRandom().nextLong()));
	}

	boolean isOver() {
		return over;
	}

	ServerLevel level() {
		return level;
	}

	UUID player() {
		return player;
	}

	/** Where they go when they see nobody. */
	Vec3 goal() {
		return goal;
	}

	private @Nullable ServerPlayer leader() {
		return level.getServer().getPlayerList().getPlayer(player);
	}

	/** Those who are here and can fight. */
	private List<ServerPlayer> fighters() {
		return level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && (p.position().distanceToSqr(goal) < FIELD * FIELD || siege != null && siege.covers(p.position()))).toList();
	}

	void tick() {
		if (over) {
			return;
		}
		age++;
		if (age % 20 == 0) {
			second();
		}
		if (wait > 0) {
			if (age % 10 == 0 && wave < 0) {
				bar.setProgress(1 - wait / (float) warning);
			}
			if (--wait == 0) {
				next();
			}
		}
	}

	private void second() {
		ServerPlayer leader = leader();
		boolean there = leader != null && leader.isAlive() && leader.level() == level && !leader.isSpectator();
		if (siege != null) {
			besiege();
		} else if (town != null) {
			net.livingseasons.work.Walls.warn(level, town.id());
			BlockPos center = town.center();
			if (level.isLoaded(center)) {
				goal = Vec3.atBottomCenterOf(level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center));
			}
		} else if (there && leader.position().distanceToSqr(goal) < 160 * 160) {
			goal = leader.position();
		} else if (wave >= 0) {
			// The one they came for is dead or gone. They turn to whoever still fights.
			fighters().stream().min(Comparator.comparingDouble(p -> p.position().distanceToSqr(goal))).ifPresent(p -> goal = p.position());
		}
		List<ServerPlayer> here = fighters();
		for (ServerPlayer p : here) {
			bar.addPlayer(p);
			if (wave >= 0) {
				helpers.merge(p.getUUID(), 1, Integer::sum);
			}
		}
		List.copyOf(bar.getPlayers()).stream().filter(p -> !here.contains(p) && (p != leader || !there)).forEach(bar::removePlayer);
		left = here.isEmpty() ? left + 1 : 0;
		// A minute to come back from one's bed, or to change one's mind.
		if (left > 60 || age > warning + GIVE_UP_TICKS || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
			leave();
			return;
		}
		if (wave < 0 || wait > 0) {
			marks.tell(false);
			return;
		}
		alive.removeIf(m -> !m.isAlive() || m.isRemoved());
		mark();
		seen.keySet().retainAll(alive);
		stuck.keySet().retainAll(alive);
		for (Marauder m : alive) {
			march(m);
		}
		float health = 0;
		for (Marauder m : alive) {
			health += m.getHealth() / m.getMaxHealth() * (m.rank().leads() ? 4 : 1);
		}
		bar.setProgress(Math.clamp(health / Math.max(1, count), 0f, 1f));
		// The last ones hide somewhere: so that nobody has to look for them, they shine.
		if (alive.size() <= 3) {
			alive.forEach(m -> m.setGlowingTag(true));
		}
		if (alive.isEmpty()) {
			if (wave + 1 >= waves.size()) {
				win();
			} else {
				wait = BREAK_TICKS;
				call(Component.translatable("livingseasons.army.next", clan.title()));
				bar.setProgress(1);
			}
		}
	}

	private void mark() {
		for (Rank leader : List.of(Rank.CAPTAIN, Rank.WARLORD)) {
			marks.look(Helper.valueOf(leader.name() + "_" + clan.name()), alive.stream().filter(m -> m.rank() == leader).toList());
		}
		marks.look(Helper.valueOf("RAIDER_" + clan.name()), alive.stream().filter(m -> !m.rank().leads()).toList());
		marks.tell(false);
	}

	/** What the bar says. The game of whoever fights hears from it whether a warlord leads them. */
	private void call(net.minecraft.network.chat.MutableComponent words) {
		bar.setName(warlord ? words.append(Component.translatableWithFallback("livingseasons.army.led", "")) : words);
	}

	/** First to the gate, and then after those who fight. */
	private void besiege() {
		siege.alarm();
		if (siege.holds()) {
			goal = siege.before(3.5);
			if (wave >= 0 && wait == 0) {
				call(Component.translatable("livingseasons.army.gate", clan.title(), wave + 1, waves.size(), Math.round(siege.health() * 100)));
			}
			return;
		}
		if (!broken) {
			broken = true;
			alive.forEach(m -> stuck.put(m, 0));
		}
		Vec3 inside = siege.before(-14);
		goal = fighters().stream().map(ServerPlayer::position).filter(p -> siege.covers(p) && p.distanceTo(inside) < FIELD).min(Comparator.comparingDouble(p -> p.distanceToSqr(inside))).orElse(inside);
		if (wave >= 0 && wait == 0) {
			call(Component.translatable("livingseasons.army.wave", clan.title(), wave + 1, waves.size()));
		}
	}

	/** How near to the goal is near enough: at a gate they come right up to it. */
	double close(Rank rank) {
		// Archers keep back from it: under the arch nobody could shoot at them, nor they at anyone.
		return siege == null || !siege.holds() ? 7 : rank == Rank.ARCHER ? 11 : 2.5;
	}

	/** Whether the wall is between one of them and someone else. */
	boolean isShutOut(Marauder m, net.minecraft.world.entity.LivingEntity target) {
		return siege != null && siege.holds() && siege.isOutside(m.position()) && !siege.isOutside(target.position());
	}

	/** Those who can't get any further find another way. */
	private void march(Marauder m) {
		Vec3 last = seen.put(m, m.position());
		if (siege != null && siege.holds() && siege.isAt(m.position()) && m.rank() != Rank.ARCHER) {
			stuck.put(m, 0);
			if (m.getTarget() == null || m.distanceToSqr(m.getTarget()) > 9) {
				m.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
				siege.strike(switch (m.rank()) {
					case BRUTE -> 4;
					case CAPTAIN -> 5;
					case WARLORD -> 12;
					default -> 1;
				});
			}
			return;
		}
		boolean busy = m.getTarget() != null && m.distanceToSqr(m.getTarget()) < 16 * 16;
		if (last == null || busy || m.position().distanceToSqr(goal) < (siege != null && siege.holds() && m.rank() != Rank.ARCHER ? 5 * 5 : 14 * 14) || last.distanceToSqr(m.position()) > 0.6) {
			stuck.put(m, 0);
			return;
		}
		if (stuck.merge(m, 1, Integer::sum) >= 12) {
			stuck.put(m, 0);
			Vec3 at = place(18);
			if (at != null) {
				m.getNavigation().stop();
				m.teleportTo(at.x, at.y, at.z);
			}
		}
	}

	private void next() {
		wave++;
		marks.clear();
		count = 0;
		for (Rank rank : waves.get(wave)) {
			Vec3 at = place(FAR);
			if (at == null) {
				at = place(22);
			}
			Marauder m = at == null ? null : Marauder.TYPE.create(level, EntitySpawnReason.EVENT);
			if (m == null) {
				continue;
			}
			float yaw = (float) (Mth.atan2(goal.z - at.z, goal.x - at.x) * Mth.RAD_TO_DEG) - 90;
			m.snapTo(at.x, at.y, at.z, yaw, 0);
			m.setYHeadRot(yaw);
			m.enlist(this, clan, rank);
			// They were never in a farm, and are as strong as this land is dangerous.
			Fights.setFought(m, danger);
			if (level.addFreshEntity(m)) {
				alive.add(m);
				count += rank.leads() ? 4 : 1;
			}
		}
		if (alive.isEmpty()) {
			leave(); // nowhere to stand, such as on the open sea
			return;
		}
		call(Component.translatable("livingseasons.army.wave", clan.title(), wave + 1, waves.size()));
		bar.setProgress(1);
		mark();
		fighters().forEach(p -> horn(p, wave + 1 == waves.size() ? 0.8f : 1));
	}

	/** Dry ground in the direction they come from. */
	private @Nullable Vec3 place(int far) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < 40; i++) {
			// First where they were seen coming, then anywhere around.
			double angle = from + (random.nextDouble() - 0.5) * (i < 20 ? 1 : 6.3);
			double away = far + random.nextInt(9) - 4;
			BlockPos column = BlockPos.containing(goal.x + Math.cos(angle) * away, 0, goal.z + Math.sin(angle) * away);
			if (siege != null && siege.holds() && !siege.isOutside(Vec3.atCenterOf(column))) {
				continue;
			}
			if (!level.isLoaded(column) || !level.isPositionEntityTicking(column)) {
				continue;
			}
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
			if (Math.abs(top.getY() - goal.y) > 24 || !level.getFluidState(top.below()).isEmpty()) {
				continue;
			}
			Vec3 at = Guard.placeNear(level, top, 2);
			if (at != null) {
				return at;
			}
		}
		return null;
	}

	// --- The end ---

	private void win() {
		if (siege != null) {
			siege.won();
		}
		List<UUID> here = fighters().stream().map(ServerPlayer::getUUID).toList();
		List<UUID> winners = helpers.entrySet().stream().filter(h -> h.getValue() >= EARNED || h.getValue() > 0 && here.contains(h.getKey())).map(Map.Entry::getKey).toList();
		end();
		CompoundTag about = new CompoundTag();
		about.putInt("danger", danger);
		about.putString("clan", clan.id);
		about.putBoolean("warlord", warlord);
		about.putString("town", town == null ? "" : town.id());
		net.livingseasons.together.Company.won(about, winners.size());
		winners.forEach(id -> Owed.pay(level.getServer(), id, "army", about));
	}

	/** The reward for one of those who beat an army. */
	static void pay(ServerPlayer p, CompoundTag about, boolean late) {
		ServerLevel level = p.level();
		int danger = about.getIntOr("danger", 0);
		boolean warlord = about.getBooleanOr("warlord", false);
		String clan = about.getStringOr("clan", Clan.HOLLOW.id);
		List<String> pay = new ArrayList<>(List.of("emerald x " + (10 + 2 * danger), "rune x " + (1 + danger / 6)));
		if (danger >= 4) {
			pay.add("diamond x " + danger / 4);
		}
		if (danger >= net.livingseasons.carving.RuneConfig.INSTANCE.greaterRunesFromLevel) {
			pay.add("greater");
		}
		pay.forEach(line -> Stories.give(p, Stories.reward(level, p, line)));
		p.giveExperiencePoints(60 + 25 * danger);
		Bands.teach(p, m -> 15 + danger);
		Paths.add(p, Path.FIGHTER, warlord ? 300 : 120);
		Deeds.event(p, "army", clan, 1);
		net.livingseasons.together.Company.paid(p, about, "army");
		if (warlord) {
			Deeds.event(p, "warlord", clan, 1);
		}
		Stories.give(p, List.of(net.livingseasons.bosses.CircleMap.loot(p, warlord)));
		Town town = Towns.get(level.getServer(), about.getStringOr("town", ""));
		if (town != null) {
			Villages.thank(p, town, 150, "army");
		}
		if (late) {
			p.sendSystemMessage(Component.translatable("livingseasons.owed.army").withStyle(ChatFormatting.GOLD));
		}
		Stories.news(p, "livingseasons.army.won", "livingseasons.army.won.text", Component.translatable("livingseasons.army." + clan).getString(), Sign.DONE);
		level.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 0.9f);
		Stories.won(p, warlord);
	}

	/** They have had enough, or nobody is left to fight. */
	void leave() {
		if (!over) {
			for (UUID id : helpers.keySet()) {
				if (level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) {
					p.sendSystemMessage(Component.translatable("livingseasons.army.left", clan.title()).withStyle(ChatFormatting.GRAY));
				}
			}
		}
		end();
	}

	private void end() {
		over = true;
		alive.stream().filter(m -> !m.isRemoved()).forEach(m -> m.vanish(level));
		alive.clear();
		bar.removeAllPlayers();
	}
}
