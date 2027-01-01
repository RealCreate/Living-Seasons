package net.livingseasons.wild;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * One of our animals. They count for no spawn limit of the game (MobCategory.MISC), {@link WildSpawns} brings them and they go when
 * everyone is far away, unless a player fed, named or bred them. What one does right now is its act, a number that every player's game
 * knows, and {@link Motion} turns that and its steps into poses.
 */
public abstract class WildAnimal extends Animal {
	public static final int ACTS = 6;
	/** Where nobody is this close, wild ones leave the world. */
	private static final double GONE = 112;
	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(WildAnimal.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(WildAnimal.class, EntityDataSerializers.INT);

	private static final EntityDataAccessor<Integer> COAT = SynchedEntityData.defineId(WildAnimal.class, EntityDataSerializers.INT);

	/** Only used by a player's own game. */
	public final Motion motion = new Motion();
	/** Ticks until its act is over, and ticks until it may start another. */
	private int actLeft;
	protected int calm = 60;

	protected WildAnimal(EntityType<? extends WildAnimal> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(ACT, 0);
		data.define(KIND, 0);
		data.define(COAT, 0);
	}

	/** Which of the looks that its kind has. */
	public int kind() {
		return entityData.get(KIND);
	}

	public void setKind(int kind) {
		entityData.set(KIND, kind);
	}

	/** Which of its {@link #coats} it wears. */
	public int coat() {
		return entityData.get(COAT);
	}

	public void setCoat(int coat) {
		entityData.set(COAT, coat);
	}

	/** The names of all coats that its kind can have. The first is the common one. */
	public abstract List<String> coats();

	/** How common each coat is in a land. */
	protected abstract int[] odds(Holder<Biome> land);

	public String coatName() {
		return coats().get(Math.clamp(coat(), 0, coats().size() - 1));
	}

	/** Those that hardly anyone ever sees. */
	public boolean isRare() {
		return coatName().equals("white") || coatName().equals("spirit");
	}

	/** A coat by chance, for one that is born or comes where it stands now. */
	public int anyCoat() {
		int[] odds = odds(level().getBiome(blockPosition()));
		int n = random.nextInt(Arrays.stream(odds).sum());
		for (int i = 0; i < odds.length; i++) {
			if ((n -= odds[i]) < 0) {
				return i;
			}
		}
		return 0;
	}

	protected static boolean isCold(Holder<Biome> land) {
		return land.is(BiomeTags.IS_TAIGA) || land.is(ConventionalBiomeTags.IS_COLD_OVERWORLD);
	}

	/** How big it grew, as a part of the usual size. Everyone sees the same, and it stays so for life. */
	public float size() {
		return 0.93f + 0.14f * grown();
	}

	/** The same from 0 to 1. */
	public float grown() {
		return Math.floorMod(getUUID().hashCode() * 0x9E3779B1 >>> 8, 1000) / 1000f;
	}

	/** Counts its look for a player who watches it through a spyglass. */
	public void watched(ServerPlayer player) {
		String look = BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath() + "_" + coatName();
		if (Deeds.count(player, "look/" + look) == 0) {
			Deeds.event(player, "look", look, 1);
			if (isRare()) {
				Deeds.event(player, "rare_look", look, 1);
			}
		}
	}

	/** What it does right now, or 0. */
	public int act() {
		return entityData.get(ACT);
	}

	/** Starts to do something for some ticks. */
	public void act(int act, int ticks) {
		entityData.set(ACT, act);
		actLeft = ticks;
	}

	protected void stopAct() {
		if (act() != 0) {
			actEnded(act());
			entityData.set(ACT, 0);
		}
		actLeft = 0;
	}

	protected void actEnded(int act) {
	}

	/** How much of an act comes in a tick, from 0 to 1. */
	protected float actPace(int act) {
		return 0.1f;
	}

	protected int actLeft() {
		return actLeft;
	}

	protected abstract Gait gait();

	public boolean isFlying() {
		return false;
	}

	/** Whether it has a fish in its mouth or beak. */
	public boolean hasFish() {
		return false;
	}

	/** Swims below the water, and not just on it. */
	public boolean isDiving() {
		return false;
	}

	/** Those from the cold lands do not mind powder snow. */
	@Override
	public boolean canFreeze() {
		return !WildAnimals.COLD.contains(getType()) && super.canFreeze();
	}

	protected static boolean isCoat(EntityDataAccessor<?> data) {
		return COAT.equals(data);
	}

	public boolean isClimbing() {
		return false;
	}

	protected float beatsPerTick() {
		return 0.15f;
	}

	/** How strongly it always beats its wings, from 0 for one that glides a lot. */
	protected float restless() {
		return 0;
	}

	/** Whether a wild one may be here at this time of the year. */
	public boolean belongs(Season season) {
		return true;
	}

	/** Called now and then for a wild one that does not belong here in this season. */
	protected void leave(ServerLevel level) {
		if (level.getNearestPlayer(this, 40) == null) {
			discard();
		}
	}

	public boolean isWild() {
		return !isPersistenceRequired() && !hasCustomName() && !isLeashed();
	}

	/** Idle on the ground, so that it could start something. */
	protected boolean isIdle() {
		return act() == 0 && calm <= 0 && getNavigation().isDone() && onGround() && hurtTime == 0;
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			motion.tick(this);
		} else if (level() instanceof ServerLevel level && isAlive()) {
			if (calm > 0) {
				calm--;
			}
			if (actLeft > 0 && --actLeft == 0) {
				stopAct();
			}
			if (!isNoAi()) {
				live(level);
				if (tickCount % 100 == 50 && isWild() && SeasonClock.isActive() && !belongs(SeasonClock.season())) {
					leave(level);
				}
			}
		}
	}

	/** Its own ways, every tick on the server. */
	protected void live(ServerLevel level) {
	}

	@Override
	public void checkDespawn() {
		if (!isWild() || requiresCustomPersistence()) {
			return;
		}
		Entity near = level().getNearestPlayer(this, -1);
		if (near != null) {
			double dx = near.getX() - getX(), dz = near.getZ() - getZ();
			if (dx * dx + dz * dz > gone() * gone()) {
				discard();
			}
			noActionTime = 0;
		}
	}

	protected double gone() {
		return GONE;
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData group) {
		// WildSpawns decides by itself who is young.
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, group == null ? new AgeableMob.AgeableMobGroupData(false) : group);
		setCoat(anyCoat());
		if (reason != EntitySpawnReason.NATURAL) {
			setPersistenceRequired(); // someone wanted it here
			setKind(anyKind(level.getLevel()));
		}
		return data;
	}

	/** The look of one that comes out of an egg. */
	protected int anyKind(ServerLevel level) {
		return 0;
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		AgeableMob young = (AgeableMob) getType().create(level, EntitySpawnReason.BREEDING);
		if (young instanceof WildAnimal w) {
			w.setKind(w.anyKind(level));
			w.setCoat(partner instanceof WildAnimal other && random.nextBoolean() ? other.coat() : coat());
			w.setPersistenceRequired();
		}
		return young;
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean food = isFood(stack);
		InteractionResult result = super.mobInteract(player, hand);
		if (food && result.consumesAction()) {
			setPersistenceRequired();
			if (level() instanceof ServerLevel server) {
				server.broadcastEntityEvent(this, EntityEvent.IN_LOVE_HEARTS);
			}
		}
		return result;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return false;
	}

	@Override
	protected void actuallyHurt(ServerLevel level, DamageSource source, float damage) {
		super.actuallyHurt(level, source, damage);
		if (isAlive()) {
			frightened(level, source.getEntity());
		}
	}

	protected void frightened(ServerLevel level, @Nullable Entity by) {
	}

	/** Its next call comes about this many ticks after the last. */
	@Override
	public int getAmbientSoundInterval() {
		return 400;
	}

	protected void say(SoundEvent sound) {
		if (!isSilent()) {
			playSound(sound, 1, getVoicePitch());
		}
	}

	/** The first free block above everything at a place, leaves too. */
	protected static int top(Level level, int x, int z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
	}

	/** Whether it is under a real roof of stone, wood or earth, not only under leaves. */
	static boolean isCovered(Level level, BlockPos pos) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) > pos.getY() + 1;
	}

	protected AABB around(double sides, double up) {
		return getBoundingBox().inflate(sides, up, sides);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("kind", kind());
		output.putInt("coat", coat());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		setKind(input.getIntOr("kind", 0));
		setCoat(input.getIntOr("coat", 0));
	}

	/** A hare or a rabbit out in the open that belongs to nobody and lives in no pen. */
	protected static boolean isFairGame(ServerLevel level, Animal a) {
		if (!(a instanceof ArcticHare h && h.isWild() || a instanceof net.minecraft.world.entity.animal.rabbit.Rabbit && !a.isPersistenceRequired()) || a.hasCustomName() || a.isLeashed() || a.isBaby() || !level.canSeeSky(a.blockPosition())) {
			return false;
		}
		for (BlockPos p : BlockPos.betweenClosed(a.blockPosition().offset(-5, -1, -5), a.blockPosition().offset(5, 1, 5))) {
			var state = level.getBlockState(p);
			if (state.is(net.minecraft.tags.BlockTags.FENCES) || state.is(net.minecraft.tags.BlockTags.WALLS) || state.is(net.minecraft.tags.BlockTags.FENCE_GATES)) {
				return false;
			}
		}
		return true;
	}

	/** Whether the land there is ready. Unlike hasChunkAt it never waits for land that is still being made. */
	static boolean isThere(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
		return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
	}
}
