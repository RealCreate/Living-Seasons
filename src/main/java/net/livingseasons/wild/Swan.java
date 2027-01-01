package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.List;

/** Swans glide in pairs with their cygnets behind them. Whoever comes too close to those is hissed at, with raised wings. */
public class Swan extends Waterfowl {
	public static final int PROUD = 1, DIP = 2, CALL = 3;
	private static final Gait GAIT = new Gait(0.6f, 0.78f);
	public static final List<String> COATS = List.of("mute", "black", "necked");

	public Swan(EntityType<? extends Swan> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, 0.13);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{90, 5, 5} : new int[]{64, 20, 16};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.swan." + (isBaby() ? "young" : coatName()));
	}

	@Override
	public boolean canMate(Animal other) {
		return super.canMate(other) && other instanceof Swan s && s.coat() == coat();
	}

	@Override
	protected double draft() {
		return isBaby() ? 0.12 : 0.24;
	}

	@Override
	protected double shy() {
		return 0;
	}

	@Override
	protected double cruisingPace() {
		return 0.42;
	}

	@Override
	protected float beatsPerTick() {
		return 0.115f;
	}

	@Override
	protected float restless() {
		return 0.85f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isFlying()) {
			if (tickCount % 34 == 0) {
				say(WildSounds.SWAN_WINGS);
			}
			return;
		}
		if (!isBaby() && tickCount % 10 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 7, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && !isFood(near.getMainHandItem()) && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 3.5 : 7) && !level.getEntitiesOfClass(Swan.class, around(8, 3), Swan::isBaby).isEmpty()) {
				if (act() != PROUD) {
					stopAct();
					say(WildSounds.SWAN_HISS);
					Deeds.near(level, blockPosition(), 8, "wild/swan_hiss");
				}
				act(PROUD, 30);
				setYRot((float) (Mth.atan2(near.getZ() - getZ(), near.getX() - getX()) * Mth.RAD_TO_DEG) - 90);
				yBodyRot = yHeadRot = getYRot();
				return;
			}
		}
		if (isResting() && random.nextInt(110) == 0) {
			int what = 1 + random.nextInt(3);
			if (what == DIP && !isInWater() || isBaby() && what == PROUD) {
				return;
			}
			act(what, what == CALL ? 30 : 60 + random.nextInt(80));
			calm = 60 + random.nextInt(160);
			if (what == CALL) {
				say(call());
			}
		}
	}

	@Override
	protected SoundEvent call() {
		return isBaby() ? WildSounds.DUCKLING_PEEP : WildSounds.SWAN_TRUMPET;
	}

	@Override
	protected float actPace(int act) {
		return 0.07f;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 0.85f : 1) + (random.nextFloat() - 0.5f) * 0.1f;
	}
}
