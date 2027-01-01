package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Zebras graze in herds. When one barks they all look up, and when one runs they all run. Whoever comes from behind gets both hooves. */
public class Zebra extends PlainsAnimal {
	public static final int GRAZE = 1, BARK = 2, KICK = 3;
	/** How long a kick takes, and when it hits. */
	private static final int KICKING = 22, HIT = 11;
	private static final Gait GAIT = new Gait(1.35f, 1, 8.5f, 0.5f);
	public static final List<String> COATS = List.of("striped", "brown", "golden", "dotted");

	private @Nullable LivingEntity behind;

	public Zebra(EntityType<? extends Zebra> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return beast(20, 6, 1.4, 0.2);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{72, 20, 4, 4};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.zebra." + (isBaby() ? "young" : coatName()));
	}

	@Override
	protected double walking() {
		return 0.71;
	}

	@Override
	protected double galloping() {
		return 1.75;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected boolean isBrave() {
		return false;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.WHEAT) || stack.is(Items.CARROT);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (tickCount % 10 == getId() % 10 && !isAfraid()) {
			Lion lion = level.getEntitiesOfClass(Lion.class, around(11, 5), l -> l.isHunting() && distanceToSqr(l) < (l.act() == Lion.STALK ? 6.5 * 6.5 : 11 * 11)).stream().findFirst().orElse(null);
			Player near = lion == null && isWild() ? level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR) : null;
			if (lion != null || near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2.5 : WildAnimals.isLoud(near) ? 9 : 4.5) && !isFood(near.getMainHandItem())) {
				say(WildSounds.ZEBRA_BARK);
				if (near != null && others(Zebra.class, 16).size() >= 2) {
					Deeds.near(level, blockPosition(), 16, "wild/zebra_run");
				}
				alarm(level, (lion != null ? lion : near).position(), 16);
				return;
			}
		}
		if (act() == KICK) {
			if (behind != null && behind.isAlive()) {
				turnTo(position().scale(2).subtract(behind.position()), 0.5f);
				if (KICKING - actLeft() == HIT && distanceToSqr(behind) < 3.2 * 3.2) {
					doHurtTarget(level, behind);
					playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8f, 0.8f);
				}
			}
		} else if (act() == BARK && actLeft() == 32) {
			say(WildSounds.ZEBRA_BARK);
		}
		if (isFree()) {
			if (random.nextInt(1500) == 0) {
				act(BARK, 40);
				calm = 100;
			} else if (random.nextInt(60) == 0) {
				act(GRAZE, 120 + random.nextInt(240));
				calm = 30 + random.nextInt(90);
			}
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		super.frightened(level, by);
		if (by instanceof LivingEntity foe && !isBaby() && distanceToSqr(foe) < 3.5 * 3.5) {
			behind = foe;
			act(KICK, KICKING);
			say(WildSounds.ZEBRA_SNORT);
		}
	}

	@Override
	protected boolean movesWhile(int act) {
		return act == KICK;
	}

	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || act() == KICK;
	}

	@Override
	protected void actEnded(int act) {
		super.actEnded(act);
		if (act == KICK) {
			behind = null;
		}
	}

	@Override
	protected float actPace(int act) {
		return act == GRAZE ? 0.055f : act == KICK ? 0.34f : 0.16f;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return random.nextInt(3) == 0 ? WildSounds.ZEBRA_SNORT : null;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.ZEBRA_SNORT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.ZEBRA_SNORT;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.3f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}

	@Override
	protected void playEatingSound() {
		playSound(SoundEvents.HORSE_EAT, 0.6f, 1);
	}
}
