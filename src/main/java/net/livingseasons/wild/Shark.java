package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Great whites and hammerheads come for swimmers who are hurt, and for nobody else. Reef sharks and whale sharks bite no one. */
public class Shark extends SeaAnimal {
	public static final int BITE = 1;
	public static final List<String> GREAT_WHITE = List.of("gray", "dark", "bronze"), HAMMERHEAD = List.of("brown", "gray"), REEF = List.of("blacktip", "silver"), WHALE_SHARK = List.of("spotted");

	private @Nullable Player victim;
	private int hunted, rest;

	public Shark(EntityType<? extends Shark> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes(double health, double damage) {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.KNOCKBACK_RESISTANCE, 0.6).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	private boolean isGreat() {
		return getType() == WildAnimals.GREAT_WHITE_SHARK;
	}

	private boolean isReef() {
		return getType() == WildAnimals.REEF_SHARK;
	}

	private boolean isWhaleShark() {
		return getType() == WildAnimals.WHALE_SHARK;
	}

	@Override
	public List<String> coats() {
		return isGreat() ? GREAT_WHITE : isReef() ? REEF : isWhaleShark() ? WHALE_SHARK : HAMMERHEAD;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isGreat() ? new int[]{60, 25, 15} : isReef() ? new int[]{70, 30} : isWhaleShark() ? new int[]{1} : new int[]{65, 35};
	}

	@Override
	protected Component plainName() {
		return isReef() ? Component.translatable("entity.livingseasons.reef_shark." + coatName()) : super.plainName();
	}

	@Override
	protected double pace() {
		return isWhaleShark() ? 0.1 : isReef() ? 0.15 : 0.17;
	}

	@Override
	protected float turning() {
		return isWhaleShark() ? 1.8f : isReef() ? 7 : 4;
	}

	@Override
	protected float beatsPerTick() {
		return isWhaleShark() ? 0.02f : isReef() ? 0.07f : 0.045f;
	}

	@Override
	protected boolean isSocial() {
		return getType() == WildAnimals.HAMMERHEAD_SHARK;
	}

	@Override
	protected boolean eatsFish() {
		return !isWhaleShark();
	}

	@Override
	protected float actPace(int act) {
		return 0.2f;
	}

	@Override
	protected void bite() {
		act(BITE, 12);
	}

	/** Blood in the water: less than half of its health left, or it began. */
	private boolean wants(Player p) {
		return p.isAlive() && p.isInWater() && !p.isCreative() && !p.isSpectator() && !p.isPassenger() && (p.getHealth() < p.getMaxHealth() * 0.5f || p == getLastHurtByMob());
	}

	@Override
	protected void frightened(ServerLevel level, net.minecraft.world.entity.@Nullable Entity by) {
		if (by instanceof Player p && isHunter(level)) {
			victim = p;
			hunted = rest = 0;
		} else {
			super.frightened(level, by);
		}
	}

	private boolean isHunter(ServerLevel level) {
		return !isReef() && !isWhaleShark() && !isBaby() && level.getDifficulty() != Difficulty.PEACEFUL;
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (rest > 0) {
			rest--;
			return false;
		}
		if (victim == null && tickCount % 20 == 0 && isHunter(level)) {
			victim = level.getEntitiesOfClass(Player.class, around(26, 16), p -> wants(p) && hasLineOfSight(p)).stream().findFirst().orElse(null);
			hunted = 0;
		}
		if (victim == null) {
			return false;
		}
		if (!wants(victim) || !isHunter(level) || distanceToSqr(victim) > 36 * 36 || hunted++ > 500) {
			victim = null;
			rest = 200;
			return false;
		}
		// Around in a circle first, so that there is time to get out.
		boolean circles = hunted < 90;
		net.minecraft.world.phys.Vec3 to = victim.position();
		if (circles) {
			double a = Math.atan2(getZ() - victim.getZ(), getX() - victim.getX()) + 0.7;
			to = to.add(Math.cos(a) * 7, 0, Math.sin(a) * 7);
		}
		steer(to, circles ? 1.3 : 1.75);
		if (!circles && getBoundingBox().inflate(1).intersects(victim.getBoundingBox())) {
			act(BITE, 16);
			playSound(SoundEvents.EVOKER_FANGS_ATTACK, 0.8f, 0.7f);
			if (doHurtTarget(level, victim) && victim instanceof ServerPlayer p && p.isAlive()) {
				Deeds.add(p, "wild/shark_bite", 1);
			}
			flee(victim);
			rest = 120;
			victim = null;
		}
		return true;
	}
}
