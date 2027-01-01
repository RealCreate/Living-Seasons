package net.livingseasons.wild;

import net.livingseasons.season.Season;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Mallards, mandarin ducks and teals. They tip over to feed, put their feathers in order, and take off at once when someone comes. */
public class Duck extends Waterfowl {
	public static final int TIP = 1, PREEN = 2, CALL = 3, DRAKE = 0, HEN = 1;
	private static final Gait GAIT = new Gait(0.5f, 0.46f);
	public static final List<String> COATS = List.of("mallard", "mandarin", "teal");

	public Duck(EntityType<? extends Duck> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.12);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{50, 10, 40} : new int[]{50, 25, 25};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected Component getTypeName() {
		return isBaby() ? Component.translatable("entity.livingseasons.duck.young") : Component.translatable("entity.livingseasons.duck." + coatName());
	}

	@Override
	protected int anyKind(ServerLevel level) {
		return random.nextInt(2);
	}

	/** Mallards stay, the others fly south. */
	@Override
	public boolean belongs(Season season) {
		return season != Season.WINTER || coat() == 0;
	}

	@Override
	public boolean canMate(Animal other) {
		return super.canMate(other) && other instanceof Duck d && d.coat() == coat();
	}

	@Override
	protected void leave(ServerLevel level) {
		if (off == null && !level.isDarkOutside()) {
			departs(level, new Vec3(0, 0, 1));
		}
	}

	@Override
	protected double draft() {
		return isBaby() ? 0.1 : 0.16;
	}

	@Override
	protected double shy() {
		return 5;
	}

	@Override
	protected double cruisingPace() {
		return 0.46;
	}

	@Override
	protected float beatsPerTick() {
		return 0.3f;
	}

	@Override
	protected float restless() {
		return 0.9f;
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isResting() && random.nextInt(80) == 0) {
			int what = 1 + random.nextInt(3);
			if (what != TIP || isInWater()) {
				act(what, what == CALL ? 24 : 50 + random.nextInt(60));
				calm = 30 + random.nextInt(90);
				if (what == CALL) {
					say(call());
				}
			}
		}
	}

	@Override
	protected SoundEvent call() {
		return isBaby() ? WildSounds.DUCKLING_PEEP : coat() == 0 || kind() == HEN ? WildSounds.DUCK_QUACK : WildSounds.DUCK_WHISTLE;
	}

	@Override
	protected float actPace(int act) {
		return act == CALL ? 0.25f : 0.09f;
	}

	@Override
	public float getVoicePitch() {
		return (coat() == 0 || isBaby() ? 1 : 1.2f) + (random.nextFloat() - 0.5f) * 0.14f;
	}
}
