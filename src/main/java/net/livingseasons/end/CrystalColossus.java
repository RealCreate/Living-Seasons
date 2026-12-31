package net.livingseasons.end;

import net.livingseasons.bars.Helper;
import net.livingseasons.bars.Helpers;
import net.livingseasons.danger.Fights;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The keeper of the crystal sanctum. All of its blows announce themselves, so it can be learned: it raises its arms before it
 * slams the ground, light runs over the floor before crystals break out of it, and rings show where shards will fall. Twice in
 * the fight it calls shardlings and cannot be hurt until they are gone.
 */
public class CrystalColossus extends Monster {
	public static final int IDLE = 0, SLAM = 1, SPIKES = 2, RAIN = 3, SHIELD = 4;
	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(CrystalColossus.class, EntityDataSerializers.INT);
	private static final int LEASH = 30, LONELY = 1800, LONGEST_SHIELD = 900;

	private final ServerBossEvent bar = new ServerBossEvent(Mth.createInsecureUUID(random), Component.translatable("entity.livingseasons.crystal_colossus"), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_6);
	private final Helpers helpers = new Helpers(bar);
	private final List<Shard> shards = new ArrayList<>();
	private int time, rest = 40, shields, alone;
	private float aim;
	private @Nullable BlockPos home;
	private boolean first = true;
	/** Client: when the current act began. */
	public int actSince;

	private record Shard(double x, double y, double z, int at, float damage, double radius) {
	}

	public CrystalColossus(EntityType<? extends CrystalColossus> type, Level level) {
		super(type, level);
		xpReward = 150;
		setPersistenceRequired();
	}

	static AttributeSupplier.Builder attributes() {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 320).add(Attributes.ATTACK_DAMAGE, 14).add(Attributes.MOVEMENT_SPEED, 0.23).add(Attributes.FOLLOW_RANGE, 48)
			.add(Attributes.ARMOR, 10).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.2).add(Attributes.ATTACK_KNOCKBACK, 1.2);
	}

	/** Wakes one at an altar. Only the first one of each altar carries ender amber. */
	static @Nullable CrystalColossus wake(ServerLevel level, BlockPos altar, boolean first) {
		CrystalColossus colossus = EndCreatures.CRYSTAL_COLOSSUS.create(level, EntitySpawnReason.TRIGGERED);
		if (colossus == null) {
			return null;
		}
		colossus.home = altar;
		colossus.first = first;
		colossus.snapTo(altar.getX() + 0.5, altar.getY() + 1, altar.getZ() + 0.5, 0, 0);
		Fights.setFought(colossus, 12);
		level.addFreshEntity(colossus);
		return colossus;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ACT, IDLE);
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

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new MeleeAttackGoal(this, 1, true) {
			@Override
			public boolean canUse() {
				return act() == IDLE && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return act() == IDLE && super.canContinueToUse();
			}
		});
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 20));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		bar.setProgress(getHealth() / getMaxHealth());
		if (tickCount % 10 == 0) {
			helpers.look(Helper.SHARDLING, shields == 0 ? List.of() : level.getEntitiesOfClass(Shardling.class, getBoundingBox().inflate(40), Shardling::isAlive));
			helpers.tell(act() == SHIELD);
		}
		shards.removeIf(shard -> fall(level, shard));
		if (home == null) {
			home = blockPosition();
		}
		boolean near = !level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(48), p -> p.isAlive() && !p.isSpectator()).isEmpty();
		alone = near ? 0 : alone + 1;
		if (alone > LONELY) {
			// Nobody is left to fight: it goes back to sleep, together with its treasure.
			if (first && level.getBlockState(home).is(EndBlocks.STAR_ALTAR)) {
				level.setBlockAndUpdate(home, EndBlocks.STAR_ALTAR.defaultBlockState());
			}
			discard();
			return;
		}
		if (distanceToSqr(Vec3.atCenterOf(home)) > LEASH * LEASH || getY() < home.getY() - 12) {
			level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 2, getZ(), 120, 1, 2, 1, 0.1);
			teleportTo(home.getX() + 0.5, home.getY() + 1, home.getZ() + 0.5);
			playSound(SoundEvents.ENDERMAN_TELEPORT, 2, 0.5f);
		}
		time++;
		LivingEntity target = getTarget();
		switch (act()) {
			case IDLE -> {
				float left = getHealth() / getMaxHealth();
				if (shields == 0 && left < 0.66f || shields == 1 && left < 0.33f) {
					shield(level);
				} else if (target != null && --rest <= 0) {
					double far = distanceTo(target);
					begin(far < 7 && random.nextInt(3) > 0 ? SLAM : random.nextBoolean() ? SPIKES : RAIN);
					getNavigation().stop();
					aim = (float) Mth.atan2(target.getZ() - getZ(), target.getX() - getX());
				}
			}
			case SLAM -> slam(level);
			case SPIKES -> spikes(level);
			case RAIN -> {
				if (time % 6 == 1 && time < 50) {
					for (ServerPlayer player : level.players()) {
						if (player.distanceToSqr(this) < 40 * 40 && !player.isSpectator()) {
							Vec3 v = player.getDeltaMovement();
							shards.add(new Shard(player.getX() + v.x * 8 + random.nextGaussian() * 1.8, player.getY(), player.getZ() + v.z * 8 + random.nextGaussian() * 1.8, tickCount + 22, 7, 1.7));
						}
					}
				}
				if (time > 70) {
					end();
				}
			}
			case SHIELD -> {
				if (time % 5 == 0) {
					level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.2, getZ(), 12, 1.6, 1.8, 1.6, 0.02);
				}
				if (time > 40 && time % 20 == 0 && (time > LONGEST_SHIELD || level.getEntitiesOfClass(Shardling.class, getBoundingBox().inflate(40)).isEmpty())) {
					playSound(SoundEvents.SHIELD_BREAK.value(), 2, 0.6f);
					end();
				}
			}
		}
	}

	private void begin(int act) {
		time = 0;
		entityData.set(ACT, act);
		playSound(act == SLAM ? SoundEvents.WARDEN_ATTACK_IMPACT : SoundEvents.EVOKER_PREPARE_ATTACK, 2, 0.6f);
	}

	private void end() {
		entityData.set(ACT, IDLE);
		rest = (getHealth() < getMaxHealth() * 0.33f ? 25 : 45) + random.nextInt(30);
	}

	private void slam(ServerLevel level) {
		if (time == 22) {
			playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.4f, 0.7f);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, EndBlocks.VOIDSTONE.defaultBlockState()), getX(), getY() + 0.2, getZ(), 220, 4, 0.2, 4, 0.3);
			for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(6, 1, 6))) {
				// Who jumps at the right moment gets away with half of it.
				double far = Math.sqrt(player.distanceToSqr(getX(), player.getY(), getZ()));
				if (far < 7 && player.hurtServer(level, damageSources().mobAttack(this), player.onGround() ? 13 : 6)) {
					Vec3 away = player.position().subtract(position()).multiply(1, 0, 1).normalize().scale(1.1);
					player.push(away.x, 0.65, away.z);
					player.syncVelocity = true;
				}
			}
		} else if (time > 40) {
			end();
		}
	}

	private void spikes(ServerLevel level) {
		// Three lines that spread out, the middle one towards the target.
		if (time >= 12 && time < 12 + 18) {
			int step = time - 11;
			for (int line = -1; line <= 1; line++) {
				double a = aim + line * 0.42, x = getX() + Math.cos(a) * (1.5 + step * 1.25), z = getZ() + Math.sin(a) * (1.5 + step * 1.25);
				shards.add(new Shard(x, floor(level, x, z), z, tickCount + 12, 9, 1.1));
			}
		} else if (time > 50) {
			end();
		}
	}

	private double floor(ServerLevel level, double x, double z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(getY()) + 3, Mth.floor(z));
		for (int i = 0; i < 8; i++) {
			p.move(0, -1, 0);
			if (level.getBlockState(p).isSolidRender()) {
				return p.getY() + 1;
			}
		}
		return getY();
	}

	/** Shows where a crystal will strike, and later lets it. True once it is over. */
	private boolean fall(ServerLevel level, Shard shard) {
		int left = shard.at - tickCount;
		if (left > 0) {
			if (left % 4 == 0) {
				for (int i = 0; i < 10; i++) {
					double a = i * Math.PI / 5;
					level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, shard.x + Math.cos(a) * shard.radius, shard.y + 0.15, shard.z + Math.sin(a) * shard.radius, 1, 0, 0, 0, 0);
				}
			}
			return false;
		}
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, EndBlocks.AZURE_CRYSTAL.defaultBlockState()), shard.x, shard.y + 0.8, shard.z, 45, shard.radius * 0.35, 0.9, shard.radius * 0.35, 0.1);
		level.playSound(null, shard.x, shard.y, shard.z, SoundEvents.PLAYER_HURT_FREEZE, getSoundSource(), 1, 0.7f);
		for (Player player : level.getEntitiesOfClass(Player.class, new AABB(shard.x - shard.radius, shard.y - 1, shard.z - shard.radius, shard.x + shard.radius, shard.y + 2.6, shard.z + shard.radius))) {
			if (player.hurtServer(level, damageSources().indirectMagic(this, this), shard.damage)) {
				player.push(0, 0.35, 0);
				player.syncVelocity = true;
			}
		}
		return true;
	}

	private void shield(ServerLevel level) {
		shields++;
		begin(SHIELD);
		playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2, 0.6f);
		int count = 3 + shields + Math.min(4, level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(40)).size());
		for (int i = 0; i < count; i++) {
			double a = i * Math.PI * 2 / count, x = getX() + Math.cos(a) * 5, z = getZ() + Math.sin(a) * 5;
			Shardling shardling = EndCreatures.SHARDLING.create(level, EntitySpawnReason.MOB_SUMMONED);
			if (shardling != null) {
				shardling.snapTo(x, floor(level, x, z), z, random.nextFloat() * 360, 0);
				shardling.setTarget(getTarget());
				level.addFreshEntity(shardling);
				level.sendParticles(ParticleTypes.POOF, x, shardling.getY() + 0.5, z, 12, 0.3, 0.3, 0.3, 0.02);
			}
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (act() == SHIELD && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			if (source.getEntity() instanceof Player) {
				playSound(SoundEvents.SHIELD_BLOCK.value(), 1, 1.4f);
			}
			return false;
		}
		return super.hurtServer(level, source, damage);
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);
		drop(level, EndItems.STAR_SHARD, 10 + random.nextInt(9));
		if (first) {
			drop(level, EndItems.ENDER_AMBER, 2 + random.nextInt(2));
			drop(level, EndItems.GALE_HEART, 1);
		} else if (random.nextInt(8) == 0) {
			drop(level, EndItems.GALE_HEART, 1);
		}
	}

	private void drop(ServerLevel level, Item item, int count) {
		var dropped = spawnAtLocation(level, new ItemStack(item, count));
		if (dropped != null) {
			dropped.setExtendedLifetime();
			dropped.setGlowingTag(true);
		}
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		bar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		bar.removePlayer(player);
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.IRON_GOLEM_STEP, 1, 0.5f);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.AMETHYST_BLOCK_RESONATE;
	}

	@Override
	public float getVoicePitch() {
		return 0.45f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.IRON_GOLEM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.IRON_GOLEM_DEATH;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("shields", shields);
		output.putBoolean("first", first);
		output.storeNullable("home", BlockPos.CODEC, home);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		shields = input.getIntOr("shields", 0);
		first = input.getBooleanOr("first", false);
		home = input.read("home", BlockPos.CODEC).orElse(null);
	}
}
