package net.livingseasons.dragon;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.Locale;

/** A walking hill. Its back bears a garden that changes with the seasons and can be cut, and plants grow faster around it. It does not breathe fire: it stamps. */
public class Mossback extends Drake {
	private static final EntityDataAccessor<Boolean> GARDEN = SynchedEntityData.defineId(Mossback.class, EntityDataSerializers.BOOLEAN);
	/** Until the garden has grown again. */
	private static final int REGROWS = 18000;
	private static final byte STAMP = 92;
	/** Ticks from rising up to coming down. */
	private static final int RISES = 12;

	private int bare;
	private int stamps;
	/** On the client: how high it has risen to stamp. */
	public float rear, rearO;
	private int rears;

	Mossback(EntityType<? extends Drake> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(GARDEN, true);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("bare", bare);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		bare = input.getIntOr("bare", 0);
		entityData.set(GARDEN, bare <= 0);
	}

	/** Whether there is something to cut on its back. */
	public boolean hasGarden() {
		return entityData.get(GARDEN);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(Items.SHEARS) && isTame() && isGrown() && !player.isSecondaryUseActive()) {
			if (!hasGarden()) {
				return say(player, "wild.bare");
			}
			if (player instanceof ServerPlayer server) {
				cut(server, (ServerLevel) level());
				stack.hurtAndBreak(3, player, hand.asEquipmentSlot());
			}
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	private void cut(ServerPlayer player, ServerLevel level) {
		Season season = SeasonClock.isActive() ? SeasonClock.season() : Season.SUMMER;
		String name = season.name().toLowerCase(Locale.ROOT);
		ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("gameplay/mossback_garden/" + name));
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, position()).withParameter(LootContextParams.THIS_ENTITY, this).create(LootContextParamSets.GIFT);
		level.getServer().reloadableRegistries().getLootTable(key).getRandomItems(params).forEach(item -> spawnAtLocation(level, item, getBbHeight()));
		bare = REGROWS;
		entityData.set(GARDEN, false);
		playSound(SoundEvents.SHEEP_SHEAR, 1, 0.8f);
		playSound(net.livingseasons.wild.WildSounds.LEAVES, 1.5f, 0.8f);
		Deeds.event(player, "mossback_garden", name, 1);
	}

	@Override
	protected void live(ServerLevel level) {
		if (bare > 0 && --bare == 0) {
			entityData.set(GARDEN, true);
		}
		if (stamps > 0 && --stamps == 0) {
			comeDown(level);
		}
		if (isTame() && isGrown() && tickCount % 160 == 0) {
			grow(level);
		}
	}

	/** One plant near it grows a little. */
	private void grow(ServerLevel level) {
		for (int i = 0; i < 24; i++) {
			BlockPos pos = blockPosition().offset(random.nextInt(15) - 7, random.nextInt(4) - 2, random.nextInt(15) - 7);
			BlockState state = level.getBlockState(pos);
			if ((state.is(BlockTags.CROPS) || state.is(BlockTags.SAPLINGS)) && state.getBlock() instanceof BonemealableBlock && state.isRandomlyTicking()) {
				state.randomTick(level, pos, random);
				state = level.getBlockState(pos);
				if (state.isRandomlyTicking()) {
					state.randomTick(level, pos, random);
				}
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
				return;
			}
		}
	}

	@Override
	public boolean breathe() {
		if (breathRest > 0 || !isYoung() || !isAlive() || level().isClientSide() || !onGround() && !isInWater()) {
			return false;
		}
		breathRest = 110;
		stamps = RISES;
		level().broadcastEntityEvent(this, STAMP);
		playSound(shout(), 1.5f, getVoicePitch());
		return true;
	}

	private void comeDown(ServerLevel level) {
		double wide = 3 + 3.5 * size();
		playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.6f, 0.7f);
		BlockState ground = getBlockStateOn();
		for (int i = 0; i < 48 && !ground.isAir(); i++) {
			double a = i * Math.PI / 12, far = wide * (i % 2 == 0 ? 0.55 : 0.95);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX() + Math.cos(a) * far, getY() + 0.1, getZ() + Math.sin(a) * far, 4, 0.3, 0.1, 0.3, 0.2);
		}
		LivingEntity rider = getControllingPassenger();
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(wide, 2, wide), this::mayBurn)) {
			if (distanceToSqr(target) < wide * wide && target.hurtServer(level, rider instanceof Player player ? damageSources().mobProjectile(this, player) : damageSources().mobAttack(this),
				(float) getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 1.2f)) {
				target.push(0, 0.55, 0);
				target.needsSync = true;
				give(target, this, MobEffects.SLOWNESS, 100, 3);
			}
		}
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == STAMP) {
			rears = RISES + 2;
		} else {
			super.handleEntityEvent(id);
		}
	}

	@Override
	protected void look() {
		super.look();
		rearO = rear;
		if (rears > 0) {
			rears--;
		}
		// Slowly up and quickly down.
		rear += ((rears > 3 ? 1 : 0) - rear) * (rears > 3 ? 0.3f : 0.65f);
	}
}
