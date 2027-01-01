package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Jellyfish go where the water takes them. Moon jellies are harmless, the others sting, and one kind glows at night. */
public class Jellyfish extends SeaAnimal {
	public static final List<String> MOON = List.of("clear", "blue"), LION = List.of("red", "gold"), NIGHT = List.of("violet", "amber");
	private double high = random.nextDouble(), way = random.nextDouble() * Math.PI * 2;

	public Jellyfish(EntityType<? extends Jellyfish> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes(double health) {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, 1).add(Attributes.MOVEMENT_SPEED, 0.1);
	}

	@Override
	public List<String> coats() {
		return getType() == WildAnimals.MOON_JELLYFISH ? MOON : getType() == WildAnimals.LIONS_MANE_JELLYFISH ? LION : NIGHT;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{65, 35};
	}

	public boolean glows() {
		return getType() == WildAnimals.NIGHT_LIGHT_JELLYFISH;
	}

	@Override
	protected double pace() {
		return 0.02;
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		Water w = here();
		if (w == null) {
			return false;
		}
		if (random.nextInt(300) == 0) {
			high = random.nextDouble();
		}
		if (horizontalCollision || tickCount % 40 == 0 && !(water(level, Mth.floor(getX() + Math.cos(way) * 3), Mth.floor(getZ() + Math.sin(way) * 3)) instanceof Water n && n.deep() > 2)) {
			way += 1.5 + random.nextDouble();
		}
		way += (random.nextDouble() - 0.5) * 0.06;
		// At night they come up.
		double low = w.bottom() + 1, top = Math.max(low, w.surface() - getBbHeight() - 0.6), want = level.isDarkOutside() && glows() ? top - high * Math.min(3, top - low) : low + (top - low) * high;
		double pulse = Math.max(0, Math.sin((tickCount + getId() * 13) * 0.136)); // about once in 46 ticks
		Vec3 v = getDeltaMovement();
		setDeltaMovement(v.x + (Math.cos(way) * 0.018 - v.x) * 0.05, v.y * 0.92 + (want > getY() ? 0.007 * pulse : -0.0016), v.z + (Math.sin(way) * 0.018 - v.z) * 0.05);
		if (tickCount % 10 == getId() % 10 && getType() != WildAnimals.MOON_JELLYFISH) {
			sting(level);
		}
		return true;
	}

	private void sting(ServerLevel level) {
		boolean lion = !glows();
		for (Player p : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.15, lion ? 0.6 : 0.3, 0.15), q -> !q.isCreative() && !q.isSpectator() && q.isAlive() && q.isInWater() && !q.hasEffect(MobEffects.POISON))) {
			if (doHurtTarget(level, p)) {
				p.addEffect(new MobEffectInstance(MobEffects.POISON, lion ? 120 : 60), this);
				if (p instanceof ServerPlayer s) {
					Deeds.add(s, "wild/stung", 1);
				}
			}
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.SLIME_HURT_SMALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.SLIME_DEATH_SMALL;
	}
}
