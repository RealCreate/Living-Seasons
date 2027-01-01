package net.livingseasons.dragon;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A lizard of the embers. It cracks its burning tail all around it, walks over lava as if it were land, and melts ore for whoever holds it out. */
public class Emberlash extends Drake {
	private static final byte LASH = 93;
	/** How long the tail swings, and when it hits. */
	private static final int SWINGS = 16, HITS = 7;
	private static final int MELTS = 16, COOLS = 200;

	private static final VoxelShape ON_LAVA = Block.column(16, 0, 8);

	private int lash;
	private int hot;
	/** On the client: how far the tail is on its way round, from 0 to 1. */
	public float whip, whipO;

	Emberlash(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	public boolean canStandOnFluid(FluidState fluid) {
		return fluid.is(FluidTags.LAVA);
	}

	/** What its feet find on lava. */
	@Override
	public VoxelShape getLiquidCollisionShape() {
		return ON_LAVA;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		// It would hop all the time on lava.
		goalSelector.removeAllGoals(goal -> goal instanceof FloatGoal);
		goalSelector.addGoal(0, new FloatGoal(this) {
			@Override
			public boolean canUse() {
				return !isInLava() && super.canUse();
			}
		});
	}

	@Override
	public void tick() {
		super.tick();
		if (isInLava() && !isFlying()) {
			if (CollisionContext.of(this).isAbove(ON_LAVA, blockPosition(), true) && !level().getFluidState(blockPosition().above()).is(FluidTags.LAVA)) {
				setOnGround(true);
			} else {
				// Below the surface: up again.
				setDeltaMovement(getDeltaMovement().scale(0.5).add(0, 0.1, 0));
			}
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (isTame() && isOwnedBy(player) && isGrown() && (stack.is(ConventionalItemTags.RAW_MATERIALS) || stack.is(ConventionalItemTags.ORES))) {
			if (!(level() instanceof ServerLevel level)) {
				return InteractionResult.SUCCESS;
			}
			if (hot > 0) {
				return say(player, "wild.hot");
			}
			SingleRecipeInput input = new SingleRecipeInput(stack);
			var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
			if (recipe.isPresent()) {
				ItemStack made = recipe.get().value().assemble(input);
				int count = Math.min(MELTS, stack.getCount());
				if (!made.isEmpty()) {
					stack.consume(count, player);
					player.getInventory().placeItemBackInInventory(made.copyWithCount(made.getCount() * count), net.minecraft.util.Prediction.SERVER_ONLY);
					hot = COOLS;
					if (player instanceof ServerPlayer server) {
						Deeds.add(server, "emberlash_melted", count);
					}
					jawSnap();
					Vec3 mouth = mouth();
					level.sendParticles(ParticleTypes.FLAME, mouth.x, mouth.y, mouth.z, 20, 0.2, 0.2, 0.2, 0.03);
					playSound(SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 2, 0.8f);
					return InteractionResult.SUCCESS;
				}
			}
		}
		return super.mobInteract(player, hand);
	}

	@Override
	protected void live(ServerLevel level) {
		if (hot > 0) {
			hot--;
		}
		if (lash > 0 && --lash == SWINGS - HITS) {
			crack(level);
		}
		if (tickCount % 20 == 0) {
			for (Entity rider : getPassengers()) {
				if (rider instanceof LivingEntity living) {
					living.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100, 0, true, false, true));
					if (rider == getControllingPassenger() && rider instanceof ServerPlayer player && isInLava()) {
						Deeds.add(player, "emberlash_lava", 1);
					}
				}
			}
		}
	}

	@Override
	public boolean breathe() {
		if (breathRest > 0 || !isYoung() || !isAlive() || level().isClientSide()) {
			return false;
		}
		breathRest = 60;
		lash = SWINGS;
		level().broadcastEntityEvent(this, LASH);
		playSound(shout(), 1.2f, getVoicePitch());
		return true;
	}

	/** On its own it swings the tail when it is close enough to bite. */
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		breathe();
		return super.doHurtTarget(level, target);
	}

	/** The tail is longer than the rest of it, so it reaches everyone around. */
	private void crack(ServerLevel level) {
		double wide = 2.5 + 4.5 * size();
		playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.6f);
		playSound(SoundEvents.FIRECHARGE_USE, 1.2f, 1.2f);
		double y = getY() + build().middle() * size();
		for (int i = 0; i < 40; i++) {
			double a = i * Math.PI / 20;
			level.sendParticles(ParticleTypes.FLAME, getX() + Math.cos(a) * wide * 0.85, y, getZ() + Math.sin(a) * wide * 0.85, 2, 0.15, 0.15, 0.15, 0.02);
		}
		Entity rider = getControllingPassenger();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(wide, 2.5, wide), this::mayBurn)) {
			if (distanceToSqr(target) < wide * wide && hasLineOfSight(target) && target.hurtServer(level, rider instanceof Player player ? damageSources().mobProjectile(this, player) : damageSources().mobAttack(this),
				(float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.1f)) {
				target.igniteForSeconds(6);
				target.knockback(0.9, getX() - target.getX(), getZ() - target.getZ(), damageSources().mobAttack(this), 0f, true);
			}
		}
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == LASH) {
			whip = whipO = 0.001f;
		} else {
			super.handleEntityEvent(id);
		}
	}

	@Override
	protected void look() {
		super.look();
		whipO = whip;
		if (whip >= 1) {
			whip = whipO = 0;
		} else if (whip > 0) {
			whip = Math.min(1, whip + 1f / SWINGS);
		}
	}

	@Override
	protected Fire fire() {
		return new Fire(0xffe89c, 0xff8a2c, 0xb83a10, 0x2a2220, ParticleTypes.FLAME, SoundEvents.FIRECHARGE_USE);
	}
}
