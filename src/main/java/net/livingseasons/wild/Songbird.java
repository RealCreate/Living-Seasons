package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Sun;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Small birds that hop, peck and sing from the treetops. Most stay all year, bullfinches come with the cold, swallows with the summer. */
public class Songbird extends WildBird {
	public enum Kind {
		ROBIN("robin"), BLUE_TIT("blue_tit"), BULLFINCH("bullfinch"), SWALLOW("swallow"), GREAT_TIT("great_tit"), CHAFFINCH("chaffinch"), BLACKBIRD("blackbird"), GOLDFINCH("goldfinch"), CARDINAL("cardinal"), SPARROW("sparrow");

		public final String id;
		public final SoundEvent song;
		/** Whether the female has another look. */
		public final boolean female;

		Kind(String id) {
			this.id = id;
			song = WildSounds.sound(id + ".sing", id.length() == 5 || id.equals("blue_tit") ? 32 : 28);
			female = List.of("bullfinch", "chaffinch", "blackbird", "cardinal", "sparrow").contains(id);
		}

		/** Whether it is in the land at this time of the year. */
		public boolean stays(Season season) {
			return switch (this) {
				case ROBIN, BLUE_TIT, GREAT_TIT, BLACKBIRD, CARDINAL, SPARROW -> true;
				case BULLFINCH -> season == Season.WINTER || season == Season.FALL;
				case CHAFFINCH, GOLDFINCH -> season != Season.WINTER;
				case SWALLOW -> season == Season.SUMMER || season == Season.SPRING;
			};
		}

		public boolean sings(Season season) {
			return stays(season) && !((this == BLACKBIRD || this == CHAFFINCH) && (season == Season.FALL || season == Season.WINTER));
		}

		/** Whether one hears it from the trees. Swallows sing on the wing, and sparrows chatter on the roofs. */
		public boolean isInTrees() {
			return this != SWALLOW && this != SPARROW;
		}
	}

	public static final int SING = 1, PECK = 2;
	private static final Gait GAIT = new Gait(1, 0.3f);

	private int rest = 60;

	public static final List<String> COATS = List.of("male", "female");

	public Songbird(EntityType<? extends Songbird> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 4).add(Attributes.MOVEMENT_SPEED, 0.15);
	}

	public Kind bird() {
		return Kind.values()[Math.clamp(kind(), 0, Kind.values().length - 1)];
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{1, 1};
	}

	@Override
	public void watched(ServerPlayer player) {
		if (Deeds.count(player, "songbird/" + bird().id) == 0) {
			Deeds.event(player, "songbird", bird().id, 1);
		}
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.songbird." + bird().id);
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(Kind.values().length);
	}

	@Override
	public boolean belongs(Season season) {
		return bird().stays(season);
	}

	@Override
	protected void leave(ServerLevel level) {
		if (off == null && Sun.isDay(level)) {
			departs(level, new Vec3(0, 0, bird() == Kind.SWALLOW ? 1 : -1));
		}
	}

	@Override
	protected double cruisingPace() {
		return bird() == Kind.SWALLOW ? 0.5 : 0.36;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected float beatsPerTick() {
		return bird() == Kind.SWALLOW ? 0.33f : 0.5f;
	}

	@Override
	protected float restless() {
		return bird() == Kind.SWALLOW ? 0 : 0.7f;
	}

	@Override
	protected float actPace(int act) {
		return 0.25f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (off != null || isRemoved()) {
			return;
		}
		boolean day = Sun.isDay(level);
		if (!isFlying()) {
			if ((tickCount + getId()) % 4 == 0) {
				Entity scare = scare(level);
				if (scare != null) {
					flee(scare.position());
					return;
				}
			}
			if (!onGround() && !isInWater() && getDeltaMovement().y < -0.25 || isInWater()) {
				flee(position().add(random.nextFloat() - 0.5, 0, random.nextFloat() - 0.5));
				return;
			}
			if (!day && !level.canSeeSky(blockPosition().above())) {
				return; // asleep
			}
			if (--rest <= 0) {
				next(level);
			} else if (onGround() && act() == 0 && day) {
				if (random.nextInt(160) == 0 && bird().sings(SeasonClock.isActive() ? SeasonClock.season() : Season.SUMMER)) {
					sing(level);
				} else if (random.nextInt(50) == 0) {
					act(PECK, 14);
				} else if (random.nextInt(40) == 0) {
					hop(level);
				} else if (random.nextInt(30) == 0) {
					setYRot(getYRot() + random.nextInt(140) - 70);
					yBodyRot = getYRot();
				}
				yHeadRot = yBodyRot;
			}
		} else if (!hasGoal()) {
			next(level);
		}
	}

	private void sing(ServerLevel level) {
		if (level.isRaining() && random.nextInt(3) != 0) {
			return;
		}
		act(SING, bird() == Kind.SWALLOW ? 80 : bird() == Kind.BULLFINCH ? 16 : 40);
		say(bird().song);
	}

	/** One small jump forward, if there is ground. */
	private void hop(ServerLevel level) {
		Vec3 to = position().add(Vec3.directionFromRotation(0, yBodyRot).scale(0.6));
		BlockPos p = BlockPos.containing(to.x, getY() - 0.3, to.z);
		if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
			Vec3 d = to.subtract(position()).scale(0.22);
			setDeltaMovement(d.x, 0.19, d.z);
		}
	}

	private void next(ServerLevel level) {
		rest = 100 + random.nextInt(bird() == Kind.SWALLOW ? 200 : 260);
		if (bird() == Kind.SWALLOW && Sun.isDay(level) && !level.isRaining() && (isFlying() ? random.nextInt(14) != 0 : true)) {
			// Hunts for flies in wide curves over the ground.
			double a = (getYRot() + 90 + random.nextInt(120) - 60) * Mth.DEG_TO_RAD, r = 10 + random.nextInt(10);
			int x = Mth.floor(getX() + Math.cos(a) * r), z = Mth.floor(getZ() + Math.sin(a) * r);
			if (WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				flyTo(new Vec3(x + 0.5, top(level, x, z) + 2 + random.nextInt(9), z + 0.5), 0.5, false);
				return;
			}
		}
		// In the evening up into a tree, by day sometimes down to feed.
		Vec3 to = perch(4, 16, !Sun.isDay(level) || random.nextInt(3) != 0);
		if (to != null) {
			flyTo(to, cruisingPace(), true);
		}
	}

	private void flee(Vec3 from) {
		Vec3 away = awayFrom(from, position());
		Vec3 to = position().add(away.scale(12 + random.nextInt(8))).add(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
		int x = Mth.floor(to.x), z = Mth.floor(to.z);
		rest = 120 + random.nextInt(100);
		if (WildAnimal.isThere(level(), new BlockPos(x, 0, z))) {
			playSound(SoundEvents.PARROT_FLY, 0.4f, 1.6f);
			flyTo(new Vec3(x + 0.5, top(level(), x, z) + (level().getFluidState(new BlockPos(x, top(level(), x, z) - 1, z)).isEmpty() ? 0 : 5), z + 0.5), cruisingPace() * 1.15, true);
		}
	}

	@Override
	protected void lost(ServerLevel level) {
		next(level);
	}

	private @Nullable Entity scare(ServerLevel level) {
		Player player = level.getNearestPlayer(getX(), getY(), getZ(), 7, false);
		if (player != null && distanceToSqr(player) < Mth.square(player.isDiscrete() ? 1.8 : player.isSprinting() ? 7 : 4.2)) {
			return player;
		}
		return level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, around(4, 3), a -> a instanceof Cat || a instanceof Ocelot).stream().findFirst().orElse(null);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isFlying()) {
			flee(by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PARROT_FLY;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return null;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
