package net.livingseasons.halls;

import net.livingseasons.bars.Helper;
import net.livingseasons.bars.Helpers;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossRewards;
import net.livingseasons.bosses.Bosses;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The last one of a house, at the bottom of its hall. Each has a blow of its own that shows itself first, and a way to be thrown off
 * balance: that is when it can be hurt most. The one who closed the stones has the blows of all four.
 */
public class Keeper extends Monster {
	public static final int IDLE = 0, RISE = 1, ROAR = 2, STUN = 3, SMASH = 4, SPREAD = 5, OWN = 6;
	public static final int RISING = 60, DYING = 60;
	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(Keeper.class, EntityDataSerializers.INT);
	/** Whose blows it uses. Only the last keeper changes it. */
	private static final EntityDataAccessor<Integer> FORM = SynchedEntityData.defineId(Keeper.class, EntityDataSerializers.INT);
	private static final float MOST_PER_BLOW = 0.04f;
	private static final int LONELY = 200;

	public static final Map<House, EntityType<Keeper>> TYPES = new EnumMap<>(House.class);

	static {
		for (House house : House.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("keeper_" + house.id));
			TYPES.put(house, Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Keeper>of((type, level) -> new Keeper(type, level, house), MobCategory.MONSTER)
				.sized(house == House.CLOSED ? 1.8f : 1.5f, house == House.CLOSED ? 4.3f : 3.6f).eyeHeight(house == House.CLOSED ? 3.8f : 3.1f).fireImmune().clientTrackingRange(10).build(key)));
		}
	}

	private record Mark(Vec3 at, double radius, int from, int until, float damage) {
	}

	private static final class Wave {
		final Vec3 middle;
		final int from;
		final Set<UUID> hit = new HashSet<>();
		double radius = 1.5;

		Wave(Vec3 middle, int from) {
			this.middle = middle;
			this.from = from;
		}
	}

	public final House house;
	private final ServerBossEvent bar;
	private final Helpers helpers;
	private final Set<UUID> fighters = new LinkedHashSet<>();
	private final Map<UUID, Long> struck = new HashMap<>();
	private final List<Mark> marks = new ArrayList<>();
	private final List<Wave> waves = new ArrayList<>();
	private @Nullable BlockPos home;
	private int danger, group = 1, alone, lastAct, stunned, stage, time, rest = 25;
	private float grown = 1;
	private boolean caught;
	/** Client: when the current act began. */
	public int actSince;

	public Keeper(EntityType<? extends Keeper> type, Level level, House house) {
		super(type, level);
		this.house = house;
		bar = new ServerBossEvent(Mth.createInsecureUUID(random), type.getDescription(), switch (house) {
			case THORN -> BossEvent.BossBarColor.GREEN;
			case CINDER -> BossEvent.BossBarColor.RED;
			case HOLLOW -> BossEvent.BossBarColor.PURPLE;
			case FROST -> BossEvent.BossBarColor.BLUE;
			case CLOSED -> BossEvent.BossBarColor.YELLOW;
		}, house == House.CLOSED ? BossEvent.BossBarOverlay.NOTCHED_12 : BossEvent.BossBarOverlay.NOTCHED_6);
		helpers = new Helpers(bar);
		xpReward = house == House.CLOSED ? 300 : 120;
		setPersistenceRequired();
		entityData.set(FORM, house == House.CLOSED ? 0 : house.ordinal());
	}

	static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 600).add(Attributes.ATTACK_DAMAGE, 10).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 48)
			.add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1);
	}

	/** Someone has come into its room. */
	static @Nullable Keeper wake(ServerLevel level, Halls.Found hall, HallPlan.Room room, ServerPlayer player) {
		Keeper keeper = TYPES.get(hall.plan().house).create(level, EntitySpawnReason.TRIGGERED);
		if (keeper == null) {
			return null;
		}
		BlockPos middle = hall.world(room.middle());
		keeper.home = middle;
		keeper.danger = Halls.danger(level, hall);
		keeper.grown = BossRewards.grown(player);
		Vec3 at = Vec3.atBottomCenterOf(middle);
		float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - at.z, player.getX() - at.x)) - 90;
		keeper.snapTo(at.x, at.y, at.z, yaw, 0);
		keeper.setYHeadRot(yaw);
		keeper.yBodyRot = yaw;
		keeper.entityData.set(ACT, RISE);
		Fights.setFought(keeper, keeper.danger);
		level.addFreshEntity(keeper);
		return keeper;
	}

	// --- State ---

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ACT, IDLE).define(FORM, 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (ACT.equals(data)) {
			actSince = tickCount;
		}
	}

	public int act() {
		return entityData.get(ACT);
	}

	public House form() {
		return House.FOUR[Math.clamp(entityData.get(FORM), 0, 3)];
	}

	/** Hidden in the dark, except for what burns in its lantern. */
	public boolean hidden() {
		return act() == OWN && form() == House.HOLLOW && isInvisible();
	}

	void begin(int act) {
		time = 0;
		lastAct = act;
		caught = false;
		entityData.set(ACT, act);
		getNavigation().stop();
	}

	private void end() {
		entityData.set(ACT, IDLE);
		setInvisible(false);
		time = 0;
		rest = 28 - 6 * stage + random.nextInt(14);
	}

	private void stun(int ticks, boolean clever) {
		setInvisible(false);
		begin(STUN);
		stunned = ticks;
		playSound(SoundEvents.SHIELD_BREAK.value(), 2, 0.6f);
		if (clever) {
			players().forEach(p -> Deeds.event(p, "keeper_trick", house.id, 1));
			say("stunned");
		}
	}

	private Vec3 middle() {
		return home == null ? position() : Vec3.atBottomCenterOf(home);
	}

	private boolean here(Entity e) {
		Vec3 m = middle();
		return Math.max(Math.abs(e.getX() - m.x), Math.abs(e.getZ() - m.z)) < HallPlan.ARENA + 2 && e.getY() > m.y - 3 && e.getY() < m.y + HallPlan.ARENA_HIGH;
	}

	List<ServerPlayer> players() {
		return level() instanceof ServerLevel level ? level.getPlayers(p -> p.isAlive() && !p.isSpectator() && !p.isCreative() && here(p)) : List.of();
	}

	@Override
	protected void registerGoals() {
	}

	// --- Every tick ---

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (home == null) {
			home = blockPosition();
		}
		List<ServerPlayer> players = players();
		alone = players.isEmpty() ? alone + 1 : 0;
		if (alone > LONELY) {
			leave(level);
			return;
		}
		if (tickCount % 10 == 0) {
			group = Math.clamp(players.size(), Math.max(1, group - (tickCount % 1200 == 0 ? 1 : 0)), 8);
			bar.setProgress(Math.clamp(getHealth() / getMaxHealth(), 0, 1));
			for (ServerPlayer p : List.copyOf(bar.getPlayers())) {
				if (!players.contains(p)) {
					bar.removePlayer(p);
				}
			}
			players.forEach(bar::addPlayer);
			Halls.Found hall = Halls.at(level, blockPosition());
			helpers.look(Helper.guard(house), hall == null ? List.of()
				: level.getEntitiesOfClass(HallGuard.class, net.minecraft.world.phys.AABB.of(hall.inside(hall.plan().keeper())).inflate(2), Entity::isAlive));
			helpers.tell(false);
		}
		if (!(getTarget() instanceof ServerPlayer now) || !players.contains(now) || tickCount % 160 == 0) {
			setTarget(players.isEmpty() ? null : players.get(random.nextInt(players.size())));
		}
		marks(level);
		waves(level);
		if (!here(this)) {
			Vec3 m = middle();
			teleportTo(m.x, m.y, m.z);
		}
		time++;
		ServerPlayer target = getTarget() instanceof ServerPlayer p ? p : null;
		switch (act()) {
			case IDLE -> idle(level, target);
			case RISE -> rise(level, players);
			case ROAR -> {
				if (time == 12) {
					playSound(voice(), 5, 0.6f);
					for (ServerPlayer p : players) {
						if (distanceTo(p) < 8) {
							push(p, p.getX() - getX(), p.getZ() - getZ(), 1, 0.4);
						}
					}
					ring(level, position().add(0, 0.6, 0), 2.5, form().color);
					if (house != House.CLOSED && stage == 1 || house == House.CLOSED && stage % 2 == 0) {
						call(level, players);
					}
				}
				if (time > 34) {
					end();
				}
			}
			case STUN -> {
				if (time % 6 == 0) {
					level.sendParticles(ParticleTypes.CRIT, getX(), getY(0.95), getZ(), 6, 0.6, 0.2, 0.6, 0.1);
				}
				if (time > stunned) {
					end();
				}
			}
			case SMASH -> smash(target);
			case SPREAD -> spread();
			default -> own(level, target);
		}
	}

	private void idle(ServerLevel level, @Nullable ServerPlayer target) {
		int stages = house == House.CLOSED ? 4 : 3;
		if (getHealth() < getMaxHealth() * (stages - 1 - stage) / stages) {
			stage++;
			if (house == House.CLOSED) {
				entityData.set(FORM, stage % 4);
			}
			say("stage" + stage);
			begin(ROAR);
			return;
		}
		if (target == null) {
			return;
		}
		if (tickCount % 5 == 0) {
			getNavigation().moveTo(target, 1 + 0.08 * stage);
		}
		getLookControl().setLookAt(target, 15, 20);
		if (--rest <= 0) {
			double far = distanceTo(target);
			int next = far < 5 ? random.nextInt(5) < 3 ? SMASH : random.nextBoolean() ? OWN : SPREAD : random.nextInt(5) < 3 ? OWN : SPREAD;
			begin(next == lastAct && next != SMASH ? next == OWN ? SPREAD : OWN : next);
		}
	}

	private void rise(ServerLevel level, List<ServerPlayer> players) {
		if (time == 1) {
			level.playSound(null, blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 3, 0.8f);
		}
		if (time % 2 == 0 && time < RISING - 15) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), getX(), getY() + 0.2, getZ(), 20, 0.9, 0.1, 0.9, 0.1);
			ring(level, position().add(0, 0.2, 0), 5 - time * 0.07, house.color);
		}
		if (time == RISING - 15) {
			playSound(voice(), 5, 0.6f);
			for (ServerPlayer p : players) {
				p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 45, 15));
				p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("livingseasons.keeper." + house.id + ".title").withColor(house.second)));
				p.connection.send(new ClientboundSetTitleTextPacket(getType().getDescription().copy().withColor(house.color).withStyle(ChatFormatting.BOLD)));
			}
		}
		if (time >= RISING) {
			end();
		}
	}

	/** Some of the others come to help. */
	private void call(ServerLevel level, List<ServerPlayer> players) {
		Halls.Found hall = Halls.at(level, blockPosition());
		if (hall == null || players.isEmpty()) {
			return;
		}
		for (int i = 0; i < 2 + (players.size() - 1) / 2; i++) {
			Halls.guard(level, hall, hall.plan().keeper(), i % 2 == 0 ? HallGuard.Rank.BLADE : HallGuard.Rank.ARCHER, players.get(random.nextInt(players.size())));
		}
	}

	private void leave(ServerLevel level) {
		level.sendParticles(ParticleTypes.POOF, getX(), getY(0.5), getZ(), 40, 0.6, 1, 0.6, 0.05);
		Halls.Found hall = Halls.at(level, blockPosition());
		if (hall != null) {
			// It waits for whoever comes next, whole again.
			Halls.write(level, hall, hall.state().sleep(hall.plan().keeper().index()));
			level.getEntitiesOfClass(HallGuard.class, net.minecraft.world.phys.AABB.of(hall.inside(hall.plan().keeper())).inflate(2)).forEach(Entity::discard);
		}
		discard();
	}

	private void say(String what) {
		players().forEach(p -> p.sendOverlayMessage(Component.translatable("livingseasons.keeper." + house.id + "." + what).withColor(form().color)));
	}

	// --- What it does ---

	/** A heavy blow in front of it, and a wave to jump over. */
	private void smash(@Nullable ServerPlayer target) {
		if (time < 14 && target != null) {
			face(target.position(), 14);
		}
		if (time == 2) {
			Vec3 at = floor(position().add(ahead().scale(2.6)));
			mark(at, 2.9, 0, 20, 11);
		}
		if (time == 22) {
			playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.7f);
			if (stage > 0) {
				waves.add(new Wave(position(), tickCount));
			}
		}
		if (time > 38) {
			end();
		}
	}

	/** Several places at once: under everyone, and around them. */
	private void spread() {
		if (time == 10) {
			playSound(form() == House.FROST ? SoundEvents.GLASS.breakSound().get().value() : SoundEvents.EVOKER_PREPARE_ATTACK, 3, 0.7f);
			for (ServerPlayer p : players()) {
				for (int i = 0; i < 4 + stage; i++) {
					double a = random.nextDouble() * Mth.TWO_PI, r = i == 0 ? 0 : 2 + 3.5 * random.nextDouble();
					Vec3 at = floor(p.position().add(Math.cos(a) * r, 0, Math.sin(a) * r));
					int delay = i * 6;
					mark(at, 1.8, delay, 26, 8);
					Halls.prop(this, form(), at, delay + 26, 1.4f);
				}
			}
		}
		if (time > 48) {
			end();
		}
	}

	/** The blow that only its house has. */
	private void own(ServerLevel level, @Nullable ServerPlayer target) {
		switch (form()) {
			case THORN -> hook(level, target);
			case CINDER -> hammer(level, target);
			case HOLLOW -> dark(level, target);
			default -> horn(level);
		}
	}

	/** Throws a vine and pulls someone in. Behind a column it catches the column, and pulls itself off its feet. */
	private void hook(ServerLevel level, @Nullable ServerPlayer target) {
		if (target == null) {
			end();
			return;
		}
		if (time < 24) {
			face(target.position(), 20);
			if (time % 3 == 0) {
				Vec3 from = hand(), to = target.position().add(0, 1, 0).subtract(from);
				for (int i = 1; i < 14; i++) {
					Vec3 at = from.add(to.scale(i / 14.0));
					level.sendParticles(new DustParticleOptions(House.THORN.second, 0.7f), at.x, at.y, at.z, 1, 0, 0, 0, 0);
				}
			}
		} else if (time == 24) {
			playSound(SoundEvents.FISHING_BOBBER_THROW, 3, 0.5f);
			caught = hasLineOfSight(target) && distanceTo(target) < 26;
			if (!caught) {
				vine(level, target.position().add(0, 1, 0));
				stun(70, true);
			}
		} else if (time < 44 && caught) {
			vine(level, target.position().add(0, 1, 0));
			Vec3 to = position().add(ahead().scale(1.8)).subtract(target.position());
			if (to.length() > 2) {
				Vec3 v = to.normalize().scale(Math.min(1.1, to.length() * 0.3));
				target.setDeltaMovement(v.x, Math.max(0.12, v.y), v.z);
				target.connection.send(new ClientboundSetEntityMotionPacket(target));
				target.resetFallDistance();
			} else {
				time = 44;
			}
		} else if (time >= 44) {
			begin(SMASH);
		}
	}

	private void vine(ServerLevel level, Vec3 end) {
		Vec3 from = hand(), to = end.subtract(from);
		int n = (int) (to.length() * 3);
		for (int i = 0; i < n; i++) {
			Vec3 at = from.add(to.scale((double) i / n));
			level.sendParticles(new DustParticleOptions(i % 4 == 0 ? House.THORN.second : 0x3F7430, 1.1f), at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
		}
	}

	/** Three blows of a glowing hammer, each with a wave. The last one gets stuck in the floor. */
	private void hammer(ServerLevel level, @Nullable ServerPlayer target) {
		int beat = time % 26;
		if (target != null && beat < 14) {
			face(target.position(), 16);
			if (distanceTo(target) > 3.5) {
				Vec3 run = ahead().scale(0.32);
				setDeltaMovement(run.x, getDeltaMovement().y, run.z);
			}
		}
		if (beat == 4) {
			mark(floor(position().add(ahead().scale(3))), 2.4, 0, 16, 9);
		}
		if (beat == 20) {
			playSound(SoundEvents.ANVIL_LAND, 2, 0.5f);
			Vec3 at = position().add(ahead().scale(2.5));
			level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 16, 0.6, 0.2, 0.6, 0);
			waves.add(new Wave(at, tickCount));
		}
		if (time >= 26 * 3 - 4) {
			stun(56, false);
		}
	}

	/** Its light goes out, and it comes back behind someone. Whoever finds it by its lantern and strikes first throws it off. */
	private void dark(ServerLevel level, @Nullable ServerPlayer target) {
		if (time == 8) {
			playSound(SoundEvents.SOUL_ESCAPE.value(), 4, 0.5f);
			players().forEach(p -> p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 110)));
			level.sendParticles(ParticleTypes.SOUL, getX(), getY(0.5), getZ(), 30, 0.6, 1.2, 0.6, 0.04);
			setInvisible(true);
		}
		if (time > 8 && time < 60 && target != null) {
			double a = time * 0.11 + getId();
			Vec3 to = target.position().add(Math.cos(a) * 6, 0, Math.sin(a) * 6);
			if (time % 4 == 0) {
				getNavigation().moveTo(to.x, to.y, to.z, 1.5);
			}
			// The lantern in its hand never goes out.
			Vec3 lamp = hand();
			level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, lamp.x, lamp.y, lamp.z, 1, 0.05, 0.05, 0.05, 0);
			if (time % 14 == 0) {
				playSound(SoundEvents.CHAIN.stepSound().get().value(), 2, 0.6f);
			}
		}
		if (time == 60 && target != null) {
			Vec3 back = floor(target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(3)));
			if (level.noCollision(this, getBoundingBox().move(back.subtract(position())))) {
				teleportTo(back.x, back.y, back.z);
			}
			setInvisible(false);
			face(target.position(), 360);
			playSound(voice(), 3, 1);
			mark(floor(target.position()), 2.6, 0, 18, 13);
		}
		if (time > 90) {
			end();
		}
	}

	/** Blows a horn that freezes everyone it can see in front of it. If nobody is caught, it is out of breath. */
	private void horn(ServerLevel level) {
		if (time < 34) {
			if (getTarget() != null && time < 26) {
				face(getTarget().position(), 9);
			}
			if (time % 3 == 0) {
				double turn = Math.toRadians(getYRot() + 90);
				for (int i = -4; i <= 4; i++) {
					double a = turn + i * 0.17, r = 3 + (time % 12);
					level.sendParticles(ParticleTypes.SNOWFLAKE, getX() + Math.cos(a) * r, getY() + 0.4, getZ() + Math.sin(a) * r, 1, 0.1, 0.1, 0.1, 0);
				}
			}
			if (time == 4) {
				playSound(SoundEvents.WARDEN_SONIC_CHARGE, 3, 0.7f);
			}
			return;
		}
		if (time == 34) {
			playSound(SoundEvents.RAID_HORN.value(), 6, 0.6f);
			Vec3 ahead = ahead();
			for (int i = 0; i < 90; i++) {
				double a = Math.toRadians(getYRot() + 90) + (random.nextDouble() - 0.5) * 1.6;
				level.sendParticles(i % 2 == 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD, getX() + Math.cos(a), getY() + 1 + random.nextDouble(), getZ() + Math.sin(a), 0, Math.cos(a), 0, Math.sin(a), 0.9);
			}
			for (ServerPlayer p : players()) {
				Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
				if (to.length() < 17 && (to.length() < 1.5 || to.normalize().dot(ahead) > 0.68) && hasLineOfSight(p) && hurt(level, p, 5)) {
					caught = true;
					p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 45, 5));
					p.setTicksFrozen(p.getTicksRequiredToFreeze() + 60);
					mark(floor(p.position()), 1.9, 8, 34, 10);
					Halls.prop(this, House.FROST, floor(p.position()), 42, 1.6f);
				}
			}
			if (!caught) {
				stun(70, true);
			}
		}
		if (time > 70) {
			end();
		}
	}

	// --- Blows ---

	private void face(Vec3 to, float fast) {
		float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z - getZ(), to.x - getX()) * Mth.RAD_TO_DEG) - 90, fast);
		setYRot(yaw);
		setYHeadRot(yaw);
		yBodyRot = yaw;
	}

	private Vec3 ahead() {
		return Vec3.directionFromRotation(0, getYRot());
	}

	/** Its left hand, where it holds what it is known for. */
	private Vec3 hand() {
		Vec3 a = ahead();
		return position().add(a.scale(1.1)).add(a.z * 0.9, getBbHeight() * 0.5, -a.x * 0.9);
	}

	private Vec3 floor(Vec3 at) {
		HitResult hit = level().clip(new ClipContext(at.add(0, 2, 0), at.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	private void mark(Vec3 at, double radius, int delay, int warning, float damage) {
		marks.add(new Mark(at, radius, tickCount + delay, tickCount + delay + warning, damage));
	}

	private static void ring(ServerLevel level, Vec3 at, double radius, int color) {
		int n = (int) (6 + radius * 5);
		for (int i = 0; i < n; i++) {
			double a = Mth.TWO_PI * i / n;
			level.sendParticles(new DustParticleOptions(color, 1.3f), true, true, at.x + Math.cos(a) * radius, at.y + 0.12, at.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
		}
	}

	private ParticleOptions spark() {
		return switch (form()) {
			case THORN -> ParticleTypes.CHERRY_LEAVES;
			case CINDER -> ParticleTypes.FLAME;
			case HOLLOW -> ParticleTypes.SOUL;
			default -> ParticleTypes.SNOWFLAKE;
		};
	}

	private void marks(ServerLevel level) {
		for (Mark m : List.copyOf(marks)) {
			int left = m.until - tickCount;
			if (tickCount < m.from) {
				continue;
			}
			if (left > 0) {
				if (left % 3 == 0) {
					ring(level, m.at, m.radius, form().color);
					ring(level, m.at, m.radius * left / (m.until - m.from), form().second);
				}
				continue;
			}
			marks.remove(m);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(m.at).below())), m.at.x, m.at.y + 0.2, m.at.z, 24, m.radius * 0.4, 0.2, m.radius * 0.4, 0.2);
			level.sendParticles(spark(), m.at.x, m.at.y + 0.5, m.at.z, 14, m.radius * 0.4, 0.5, m.radius * 0.4, 0.05);
			level.playSound(null, m.at.x, m.at.y, m.at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8f, 1.2f);
			for (ServerPlayer p : players()) {
				double dx = p.getX() - m.at.x, dz = p.getZ() - m.at.z, dy = p.getY() - m.at.y;
				if (dx * dx + dz * dz <= m.radius * m.radius && dy > -2 && dy < 2.5 && hurt(level, p, m.damage)) {
					push(p, dx, dz, 0.45, 0.4);
				}
			}
		}
	}

	private void waves(ServerLevel level) {
		waves.removeIf(w -> {
			w.radius += 0.42;
			int points = (int) (w.radius * 4);
			for (int i = 0; i < points; i++) {
				double a = Mth.TWO_PI * (i + 0.5 * (tickCount % 2)) / points;
				level.sendParticles(i % 3 == 0 ? spark() : new DustParticleOptions(i % 3 == 1 ? form().color : form().second, 1.4f), w.middle.x + Math.cos(a) * w.radius, w.middle.y + 0.25, w.middle.z + Math.sin(a) * w.radius, 1, 0, 0.05, 0, 0);
			}
			for (ServerPlayer p : players()) {
				double dx = p.getX() - w.middle.x, dz = p.getZ() - w.middle.z;
				if (Math.abs(Math.hypot(dx, dz) - w.radius) < 0.7 && Math.abs(p.getY() - w.middle.y) < 0.6 && w.hit.add(p.getUUID()) && hurt(level, p, 7)) {
					push(p, dx, dz, 0.7, 0.4);
				}
			}
			return w.radius > HallPlan.ARENA + 2;
		});
	}

	private void push(ServerPlayer p, double dx, double dz, double strength, double up) {
		double far = Math.max(0.01, Math.hypot(dx, dz));
		p.push(dx / far * strength, up, dz / far * strength);
		p.connection.send(new ClientboundSetEntityMotionPacket(p));
	}

	/** Armor does not help against it, Protection does. */
	private boolean hurt(ServerLevel level, ServerPlayer p, float damage) {
		float power = (1 + 0.045f * danger) * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1) * HallConfig.INSTANCE.keeperPower * (house == House.CLOSED ? 1.15f : 1);
		if (p.hurtServer(level, level.damageSources().source(Bosses.WRATH, this), damage * power)) {
			if (random.nextInt(3) == 0) {
				Halls.afflict(p, form(), 50);
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, damage);
		}
		if (act() == RISE || !(source.getEntity() instanceof ServerPlayer player)) {
			return false; // no fall, no fire, no golem: only players
		}
		if (!player.isCreative()) {
			if (!here(player)) {
				return false;
			}
			fighters.add(player.getUUID());
			// Everyone's blows count, not only two a second.
			long now = level.getGameTime();
			Long last = struck.get(player.getUUID());
			if (last == null || now - last >= 10) {
				damageCooldownTime = Math.min(damageCooldownTime, 10);
				struck.put(player.getUUID(), now);
			}
			float tough = (1 + 0.65f * (group - 1)) * (1 + 0.09f * danger) * grown * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1) * HallConfig.INSTANCE.keeperToughness * (house == House.CLOSED ? 1.8f : 1);
			damage = Math.min(MOST_PER_BLOW * getMaxHealth(), damage * (act() == STUN ? 1.6f : 1) * (source.is(DamageTypeTags.IS_EXPLOSION) ? 0.4f : 1) / tough);
		}
		boolean hit = super.hurtServer(level, source, damage);
		if (hit && isAlive() && act() == OWN && form() == House.HOLLOW && time > 14 && time < 60) {
			stun(70, true);
		}
		return hit;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (level() instanceof ServerLevel level) {
			marks.clear();
			waves.clear();
			setInvisible(false);
			bar.removeAllPlayers();
			playSound(voice(), 5, 0.45f);
			Halls.Found hall = Halls.at(level, blockPosition());
			if (hall != null && !fighters.isEmpty()) {
				Halls.write(level, hall, hall.state().win());
				level.getEntitiesOfClass(HallGuard.class, net.minecraft.world.phys.AABB.of(hall.inside(hall.plan().keeper())).inflate(3)).forEach(g -> g.kill(level));
				HallRewards.won(level, this, danger, List.copyOf(fighters));
			}
		}
	}

	@Override
	protected void tickDeath() {
		deathTime++;
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		setDeltaMovement(Vec3.ZERO);
		if (deathTime % 3 == 0) {
			level.sendParticles(spark(), getX(), getY(0.5), getZ(), 14, 0.6, 1.2, 0.6, 0.06);
			ring(level, position().add(0, deathTime * 0.05, 0), 1.6, house.color);
		}
		if (deathTime >= DYING) {
			level.sendParticles(ParticleTypes.POOF, getX(), getY(0.4), getZ(), 50, 0.7, 1.2, 0.7, 0.05);
			playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 3, 0.9f);
			remove(RemovalReason.KILLED);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		bar.removeAllPlayers();
		super.remove(reason);
	}

	private SoundEvent voice() {
		return switch (form()) {
			case THORN -> SoundEvents.CREAKING_ACTIVATE;
			case CINDER -> SoundEvents.RAVAGER_ROAR;
			case HOLLOW -> SoundEvents.WARDEN_ANGRY;
			default -> SoundEvents.ELDER_GUARDIAN_AMBIENT_LAND;
		};
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return form() == House.THORN ? SoundEvents.CREAKING_SWAY : form() == House.FROST ? SoundEvents.GLASS.hitSound().get().value() : SoundEvents.WITHER_SKELETON_HURT;
	}

	@Override
	public float getVoicePitch() {
		return 0.6f;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("danger", danger);
		output.putFloat("grown", grown);
		output.putInt("stage", stage);
		output.putInt("form", entityData.get(FORM));
		output.storeNullable("home", BlockPos.CODEC, home);
		output.store("fighters", UUIDUtil.CODEC.listOf(), List.copyOf(fighters));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		danger = input.getIntOr("danger", 0);
		grown = input.getFloatOr("grown", 1);
		stage = input.getIntOr("stage", 0);
		entityData.set(FORM, input.getIntOr("form", house == House.CLOSED ? 0 : house.ordinal()));
		home = input.read("home", BlockPos.CODEC).orElse(null);
		fighters.addAll(input.read("fighters", UUIDUtil.CODEC.listOf()).orElse(List.of()));
		setInvisible(false);
	}
}
