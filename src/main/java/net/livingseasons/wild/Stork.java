package net.livingseasons.wild;

import net.livingseasons.season.Season;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Storks live in pairs in a {@link StorkNest} on a village roof. They walk the meadows for food, and greet each other by clattering. */
public class Stork extends WildBird {
	public static final int CLATTER = 1, PECK = 2;
	private static final Gait GAIT = new Gait(0.8f, 1.05f);

	private @Nullable BlockPos nest;
	private int rest = 200;
	private boolean homeward;

	public static final List<String> COATS = List.of("white_stork", "black");

	public Stork(EntityType<? extends Stork> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{5, 1};
	}

	@Override
	protected Component getTypeName() {
		return coat() > 0 ? Component.translatable("entity.livingseasons.stork." + coatName()) : super.getTypeName();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(6, new RandomStrollGoal(this, 0.68, 60) {
			@Override
			public boolean canUse() {
				return !isFlying() && act() == 0 && !isHome() && !isBaby() && super.canUse();
			}
		});
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	void settle(@Nullable BlockPos nest) {
		this.nest = nest;
	}

	@Nullable BlockPos nest() {
		return nest;
	}

	/** Standing in its nest. */
	public boolean isHome() {
		return nest != null && !isFlying() && Math.abs(getX() - nest.getX() - 0.5) < 1.3 && Math.abs(getZ() - nest.getZ() - 0.5) < 1.3 && Math.abs(getY() - nest.getY()) < 1.5;
	}

	@Override
	public boolean belongs(Season season) {
		return season == Season.SPRING || season == Season.SUMMER;
	}

	@Override
	protected void leave(ServerLevel level) {
		if (off == null && !level.isDarkOutside()) {
			nest = null;
			departs(level, new Vec3(0, 0, 1));
		}
	}

	@Override
	protected double cruisingPace() {
		return 0.36;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected float beatsPerTick() {
		return 0.095f;
	}

	@Override
	protected float actPace(int act) {
		return act == CLATTER ? 0.08f : 0.12f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (off != null || isRemoved()) {
			return;
		}
		if (isFlying()) {
			if (!hasGoal()) {
				goHome(level);
			}
			return;
		}
		if (isBaby()) {
			if (nest != null && !isHome()) {
				setPos(nest.getX() + 0.5, nest.getY() + 0.4, nest.getZ() + 0.5); // too young to leave
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0 && !isHome()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && isWild() && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2.5 : 6)) {
				goHome(level);
				return;
			}
		}
		if (isInWater() || !onGround() && getDeltaMovement().y < -0.25) {
			goHome(level);
			return;
		}
		boolean night = level.isDarkOutside();
		if (--rest <= 0) {
			if (!isHome() || night || level.isRaining()) {
				if (!isHome()) {
					goHome(level);
				}
				rest = 300 + random.nextInt(400);
			} else {
				rest = 500 + random.nextInt(900);
				forage(level);
			}
		} else if (!night && isHome() && act() == 0 && random.nextInt(700) == 0) {
			clatter(level);
		} else if (!isHome() && isIdle() && random.nextInt(50) == 0) {
			act(PECK, 26);
		}
	}

	private void clatter(ServerLevel level) {
		say(WildSounds.STORK_CLATTER);
		for (Stork s : level.getEntitiesOfClass(Stork.class, around(3, 2), s -> !s.isFlying() && !s.isBaby())) {
			s.act(CLATTER, 54);
		}
	}

	private void goHome(ServerLevel level) {
		if (nest == null) {
			Vec3 to = perch(8, 24, false);
			if (to != null) {
				flyTo(to, cruisingPace(), true);
			}
			return;
		}
		homeward = true;
		// Two fit side by side.
		boolean left = level.getEntitiesOfClass(Stork.class, new net.minecraft.world.phys.AABB(nest).inflate(1.5), s -> s != this && !s.isBaby()).stream().noneMatch(s -> s.getX() < nest.getX() + 0.5);
		flyTo(new Vec3(nest.getX() + (left ? 0.05 : 0.95), nest.getY() + StorkNest.HIGH, nest.getZ() + 0.5), cruisingPace(), true);
	}

	private void forage(ServerLevel level) {
		homeward = false;
		for (int i = 0; i < 20; i++) {
			int x = getBlockX() + random.nextInt(61) - 30, z = getBlockZ() + random.nextInt(61) - 30;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			BlockPos on = new BlockPos(x, y - 1, z);
			if (level.getBlockState(on).is(net.minecraft.tags.BlockTags.ANIMALS_SPAWNABLE_ON) && level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) == y && Math.abs(y - getY()) < 25) {
				flyTo(new Vec3(x + 0.5, y, z + 0.5), cruisingPace(), true);
				return;
			}
		}
	}

	@Override
	protected void arrived(ServerLevel level) {
		if (homeward && isHome()) {
			homeward = false;
			rest = 300 + random.nextInt(500);
			setYRot(getX() < nest.getX() + 0.5 ? -70 : 70);
			yBodyRot = yHeadRot = getYRot();
			clatter(level);
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		goHome(level);
	}

	@Override
	protected void ageBoundaryReached() {
		super.ageBoundaryReached();
		if (!isBaby() && level() instanceof ServerLevel) {
			nest = null; // grown up, and off to find a roof of its own
			rest = 40;
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying() && !isBaby()) {
			goHome(level);
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.STORK_CLATTER;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return null;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.storeNullable("nest", BlockPos.CODEC, nest);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		nest = input.read("nest", BlockPos.CODEC).orElse(null);
	}
}
