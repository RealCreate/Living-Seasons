package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Rays fly through the water. Mantas turn somersaults, and stingrays lie in the sand. */
public class Ray extends SeaAnimal {
	public static final int LOOP = 1, HIDE = 2, STING = 3;
	/** Ticks for one somersault. */
	public static final int LOOP_TICKS = 70;
	public static final List<String> MANTA = List.of("pale", "black"), EAGLE = List.of("spotted"), STINGRAY = List.of("sandy", "blue");

	private int next = 200 + random.nextInt(400), loop;

	public Ray(EntityType<? extends Ray> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes(double health) {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	boolean isManta() {
		return getType() == WildAnimals.MANTA_RAY;
	}

	boolean isStingray() {
		return getType() == WildAnimals.STINGRAY;
	}

	@Override
	public List<String> coats() {
		return isManta() ? MANTA : isStingray() ? STINGRAY : EAGLE;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isManta() ? new int[]{72, 28} : isStingray() ? new int[]{65, 35} : new int[]{1};
	}

	@Override
	protected Component plainName() {
		return isStingray() && coat() == 1 ? Component.translatable("entity.livingseasons.stingray." + coatName()) : super.plainName();
	}

	@Override
	protected double pace() {
		return isManta() ? 0.14 : isStingray() ? 0.09 : 0.16;
	}

	@Override
	protected float turning() {
		return isManta() ? 3 : 6;
	}

	@Override
	protected double room() {
		return isManta() ? 6 : 2;
	}

	@Override
	protected float beatsPerTick() {
		return isManta() ? 0.024f : 0.036f;
	}

	@Override
	protected boolean isSocial() {
		return !isStingray();
	}

	@Override
	protected float actPace(int act) {
		return act == LOOP ? 0.2f : act == STING ? 0.25f : 0.05f;
	}

	@Override
	protected double depth(Water w) {
		return isStingray() ? w.bottom() + 0.25 : super.depth(w);
	}

	/** Soft ground that it can dig itself into. */
	private BlockState sand() {
		return level().getBlockState(BlockPos.containing(getX(), getY() - 0.6, getZ()));
	}

	private boolean isSand(BlockState s) {
		return s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.MUD) || s.is(BlockTags.DIRT);
	}

	@Override
	protected void frightened(ServerLevel level, net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity by) {
		loop = 0;
		super.frightened(level, by);
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (isStingray()) {
			return stingray(level);
		}
		if (!isManta()) {
			return false;
		}
		if (loop > 0) {
			// Up, over on its back and around.
			double k = (LOOP_TICKS - loop--) * Math.PI * 2 / LOOP_TICKS;
			setDeltaMovement(forward().scale(Math.cos(k) * 0.15).add(0, Math.sin(k) * 0.15, 0));
			if (loop == 0) {
				stopAct();
			}
			return true;
		}
		if (--next < 0) {
			next = 300 + random.nextInt(700);
			Water w = here();
			if (w != null && w.surface() - getY() > 6 && getY() - w.bottom() > 1 && Math.abs(steep) < 12) {
				loop = LOOP_TICKS;
				act(LOOP, LOOP_TICKS + 5);
				Deeds.near(level, blockPosition(), 40, "wild/manta_loop");
				return true;
			}
		}
		return false;
	}

	private boolean stingray(ServerLevel level) {
		if (act() == STING) {
			return false;
		}
		for (Player p : tickCount % 4 == 0 ? level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(0.15, 0.1, 0.15), q -> !q.isCreative() && !q.isSpectator() && q.isAlive()) : List.<Player>of()) {
			act(STING, 14);
			flee(p);
			if (doHurtTarget(level, p)) {
				p.addEffect(new MobEffectInstance(MobEffects.POISON, 80), this);
				if (p instanceof ServerPlayer s) {
					Deeds.add(s, "wild/stung", 1);
				}
			}
			return false;
		}
		if (act() == HIDE) {
			setDeltaMovement(getDeltaMovement().x * 0.5, -0.03, getDeltaMovement().z * 0.5);
			speed = 0;
			return true;
		}
		BlockState ground = sand();
		if (--next < 0 && isSand(ground)) {
			next = 300 + random.nextInt(500);
			act(HIDE, 500 + random.nextInt(900));
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.15, getZ(), 40, 0.6, 0.05, 0.6, 0.02);
			playSound(net.minecraft.sounds.SoundEvents.BRUSH_SAND, 0.6f, 0.9f);
			return true;
		}
		// Stays close above the ground.
		Water w = here();
		if (w != null && getY() > w.bottom() + 0.7 && steep > -10) {
			Vec3 f = forward().scale(5);
			steer(new Vec3(getX() + f.x, w.bottom() - 1, getZ() + f.z), 1);
			return true;
		}
		return false;
	}
}
