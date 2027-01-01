package net.livingseasons.wild;

import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The nest of a pair of storks on a roof. It stays there all year, and the storks come back to it every spring. */
public class StorkNest extends Entity {
	static final double HIGH = 0.38;
	/** Ticks until another stork finds the nest. */
	private int next = 100;
	/** The year in which the last young ones hatched here. */
	private long hatched = -1;

	public StorkNest(EntityType<? extends StorkNest> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level) || tickCount % 20 != 0) {
			return;
		}
		BlockPos below = blockPosition().below();
		if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
			fall(level);
			return;
		}
		next -= 20;
		if (next > 0 || !WildSpawns.isOn(level) || !isTheirTime() || level.isDarkOutside()) {
			return;
		}
		next = 600;
		List<Stork> pair = level.getEntitiesOfClass(Stork.class, getBoundingBox().inflate(100, 60, 100), s -> blockPosition().equals(s.nest()));
		long grown = pair.stream().filter(s -> !s.isBaby()).count();
		if (grown < 2) {
			if (level.getNearestPlayer(this, 90) != null) {
				arrive(level);
			}
		} else if (hatched != year() && (SeasonClock.season() == Season.SPRING ? SeasonClock.seasonProgress() > 0.4f : SeasonClock.seasonProgress() < 0.3f) && pair.stream().anyMatch(Stork::isHome)) {
			hatched = year();
			for (int i = 0; i <= random.nextInt(2); i++) {
				Stork young = WildAnimals.STORK.create(level, EntitySpawnReason.BREEDING);
				if (young != null) {
					young.setAge(-(int) Math.min(SeasonClock.yearLength() / 8, 72000));
					young.setCoat(coat());
					young.settle(blockPosition());
					young.snapTo(getX(), getY() + HIGH, getZ() + 0.3 - 0.6 * i, random.nextFloat() * 360, 0);
					level.addFreshEntity(young);
				}
			}
		}
	}

	static boolean isTheirTime() {
		return SeasonClock.isActive() && (SeasonClock.season() == Season.SPRING && SeasonClock.seasonProgress() > 0.08f || SeasonClock.season() == Season.SUMMER);
	}

	private static long year() {
		return SeasonClock.yearTicks() / Math.max(1, SeasonClock.yearLength());
	}

	/** The same family comes back every year. A few are black storks. */
	private int coat() {
		return Math.floorMod(blockPosition().getX() * 31 + blockPosition().getZ() * 17 + blockPosition().getY(), 5) == 0 ? 1 : 0;
	}

	/** A stork comes in from the south. */
	private void arrive(ServerLevel level) {
		Stork stork = WildAnimals.STORK.create(level, EntitySpawnReason.EVENT);
		Vec3 from = position().add(random.nextInt(31) - 15, 18, 48);
		if (stork == null || !WildAnimal.isThere(level, BlockPos.containing(from))) {
			return;
		}
		stork.setCoat(coat());
		stork.settle(blockPosition());
		stork.snapTo(from.x, Math.max(from.y, WildAnimal.top(level, BlockPos.containing(from).getX(), BlockPos.containing(from).getZ()) + 6), from.z, 180, 0);
		level.addFreshEntity(stork);
		stork.setFlying(true);
	}

	private void fall(ServerLevel level) {
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			spawnAtLocation(level, new net.minecraft.world.item.ItemStack(Items.STICK, 2 + random.nextInt(3)));
		}
		playSound(net.minecraft.sounds.SoundEvents.AZALEA_LEAVES.breakSound().orElseThrow(), 1, 0.8f);
		discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isRemoved() || isInvulnerableToBase(source)) {
			return false;
		}
		fall(level);
		return true;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean canBeCollidedWith(@org.jspecify.annotations.Nullable Entity other) {
		return isAlive();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putLong("hatched", hatched);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		hatched = input.getLongOr("hatched", -1);
	}
}
