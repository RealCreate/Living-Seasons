package net.livingseasons.dragon;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;

/** The varieties of a hatched dragon. What it eats while it grows decides which one it becomes. The order is saved, so new ones go last. */
public enum DragonKind implements StringRepresentable {
	VOID("void", 0xb23cf5, ParticleTypes.REVERSE_PORTAL),
	EMBER("ember", 0xff6a12, ParticleTypes.FLAME),
	FROST("frost", 0x66ccff, ParticleTypes.SNOWFLAKE),
	BLOOM("bloom", 0xff6cb4, ParticleTypes.CHERRY_LEAVES),
	SUN("sun", 0xffc83a, ParticleTypes.END_ROD),
	SOUL("soul", 0x24dccb, ParticleTypes.SOUL_FIRE_FLAME),
	TIDE("tide", 0x1cc4ff, ParticleTypes.SPLASH);

	public static final Codec<DragonKind> CODEC = StringRepresentable.fromEnum(DragonKind::values);
	public static final StreamCodec<ByteBuf, DragonKind> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(DragonKind::of, DragonKind::ordinal);

	private final String id;
	/** The color of its glow. */
	public final int color;
	final ParticleOptions breath;
	/** Ordinary food that draws a growing dragon to this kind. */
	public final TagKey<Item> food;

	DragonKind(String id, int color, ParticleOptions breath) {
		this.id = id;
		this.color = color;
		this.breath = breath;
		this.food = TagKey.create(Registries.ITEM, LivingSeasons.id("dragon_food/" + id));
	}

	public static DragonKind of(int ordinal) {
		return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : VOID;
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	public MutableComponent title() {
		return Component.translatable("livingseasons.dragon.kind." + id).withColor(color);
	}

	/** What its breath does besides the damage. */
	void touch(ServerLevel level, LivingEntity target, LivingEntity dragon) {
		switch (this) {
			case VOID -> give(target, dragon, MobEffects.LEVITATION, 30, 1);
			case EMBER -> target.igniteForSeconds(6);
			case FROST -> {
				target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + 60));
				give(target, dragon, MobEffects.SLOWNESS, 80, 2);
			}
			case BLOOM -> {
				give(target, dragon, MobEffects.POISON, 100, 1);
				if (dragon.getControllingPassenger() instanceof LivingEntity rider) {
					rider.heal(0.5f);
				}
			}
			case SUN -> {
				give(target, dragon, MobEffects.GLOWING, 200, 0);
				give(target, dragon, MobEffects.WEAKNESS, 120, 1);
			}
			case SOUL -> give(target, dragon, MobEffects.WITHER, 100, 1);
			case TIDE -> {
				target.clearFire();
				target.knockback(0.9, dragon.getX() - target.getX(), dragon.getZ() - target.getZ(), dragon.damageSources().mobAttack(dragon), 0);
			}
		}
	}

	private static void give(LivingEntity target, LivingEntity dragon, Holder<MobEffect> effect, int ticks, int level) {
		target.addEffect(new MobEffectInstance(effect, ticks, level), dragon);
	}
}
