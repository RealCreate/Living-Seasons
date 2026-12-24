package net.livingseasons.end;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.InteractGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * One of the people of the End. They trade in star shards, and every deal makes them trust a player a little more, in all of
 * their villages. The elders part with ender amber only for those they trust, and the dragonsmiths teach each player once.
 */
public class Endling extends AbstractVillager {
	/** What one does. The number is saved and picks the skin. */
	public enum Trade {
		FORAGER, DRAGON_KEEPER, CRYSTAL_CARVER, DRAGONSMITH, ELDER
	}

	/** Deals that a player has made with this people. */
	private static final AttachmentType<Integer> DEALS = AttachmentRegistry.create(LivingSeasons.id("end_deals"), b -> b.persistent(Codec.INT).copyOnDeath());
	private static final AttachmentType<Integer> AMBER = AttachmentRegistry.create(LivingSeasons.id("end_amber_bought"), b -> b.persistent(Codec.INT).copyOnDeath());
	private static final AttachmentType<Boolean> SCROLL = AttachmentRegistry.create(LivingSeasons.id("end_scroll_bought"), b -> b.persistent(Codec.BOOL).copyOnDeath());
	/** Deals before the elders sell a player ender amber, and before they do so again. */
	private static final int TRUST = 15;
	private static final int RESTOCK = 12000;
	private static final List<String> MORSELS = List.of("ember_morsel", "frost_morsel", "bloom_morsel", "sun_morsel", "soul_morsel", "tide_morsel");
	private static final EntityDataAccessor<Integer> TRADE = SynchedEntityData.defineId(Endling.class, EntityDataSerializers.INT);

	/** The offers at the end of the list that are only for the player who looks at them now. */
	private int personal;
	private long restocked;
	private int flavor;

	public Endling(EntityType<? extends Endling> type, Level level) {
		super(type, level);
	}

	/** Registers what is remembered about players before the first of them joins. */
	static void init() {
	}

	static AttributeSupplier.Builder attributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.5);
	}

	/** Puts one into the world who stays near its home. */
	public static @Nullable Endling settle(ServerLevelAccessor level, BlockPos at, Trade trade, int flavor) {
		Endling endling = EndCreatures.ENDLING.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (endling != null) {
			endling.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
			endling.entityData.set(TRADE, trade.ordinal());
			endling.flavor = flavor;
			endling.setHomeTo(at, 14);
			endling.setPersistenceRequired();
			level.addFreshEntityWithPassengers(endling);
		}
		return endling;
	}

	public Trade trade() {
		return Trade.values()[Math.clamp(entityData.get(TRADE), 0, Trade.values().length - 1)];
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(TRADE, 0);
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData group) {
		entityData.set(TRADE, random.nextInt(Trade.values().length));
		flavor = random.nextInt(1000);
		return super.finalizeSpawn(level, difficulty, reason, group);
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.endling." + trade().name().toLowerCase(Locale.ROOT));
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
		goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
		goalSelector.addGoal(1, new AvoidEntityGoal<>(this, VoidStalker.class, 12, 0.6, 0.6));
		goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Shardling.class, 8, 0.6, 0.6));
		goalSelector.addGoal(1, new PanicGoal(this, 0.6));
		goalSelector.addGoal(3, new OpenDoorGoal(this, true));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.4));
		goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.4));
		goalSelector.addGoal(9, new InteractGoal(this, Player.class, 4, 1));
		goalSelector.addGoal(10, new RandomLookAroundGoal(this));
	}

	// ---------------------------------------------------------------- trade

	private static ItemCost shards(int count) {
		return new ItemCost(EndItems.STAR_SHARD, count);
	}

	private static MerchantOffer sells(int price, ItemLike item, int count, int uses) {
		return new MerchantOffer(shards(price), new ItemStack(item, count), uses, 2, 0);
	}

	private static MerchantOffer buys(ItemLike item, int count, int pays, int uses) {
		return new MerchantOffer(new ItemCost(item, count), new ItemStack(EndItems.STAR_SHARD, pays), uses, 2, 0);
	}

	@Override
	protected void updateTrades(ServerLevel level) {
		MerchantOffers list = getOffers();
		switch (trade()) {
			case FORAGER -> {
				list.add(buys(Items.BREAD, 12, 1, 12));
				list.add(buys(Items.GOLDEN_CARROT, 5, 1, 12));
				list.add(buys(Items.HONEY_BOTTLE, 3, 1, 12));
				list.add(sells(1, EndItems.LUMEN_FRUIT, 3, 16));
				list.add(sells(1, Items.CHORUS_FRUIT, 8, 16));
				list.add(sells(2, EndBlocks.LUMEN_VINES, 1, 8));
				list.add(sells(1, EndBlocks.STARBLOOM, 4, 12));
				list.add(sells(1, EndBlocks.GLOWCAP, 4, 12));
			}
			case DRAGON_KEEPER -> {
				list.add(buys(Items.COOKED_BEEF, 8, 1, 12));
				list.add(buys(Items.COOKED_SALMON, 8, 1, 12));
				// Food for dragons. Everyone has some for the dragons of the End, and each village its own few other kinds.
				List<String> kinds = new ArrayList<>(MORSELS);
				Collections.shuffle(kinds, new Random(flavor));
				kinds = new ArrayList<>(kinds.subList(0, 3));
				kinds.addFirst("void_morsel");
				for (String kind : kinds) {
					Item food = EndItems.byName(kind);
					if (food != null) {
						list.add(sells(kind.equals("void_morsel") ? 6 : 8, food, 2, 6));
					}
				}
				list.add(sells(1, EndItems.LUMEN_FRUIT, 3, 16));
				list.add(sells(6, Items.DRAGON_BREATH, 3, 8));
			}
			case CRYSTAL_CARVER -> {
				list.add(buys(Items.AMETHYST_SHARD, 16, 1, 12));
				list.add(buys(Items.DIAMOND, 1, 2, 12));
				list.add(buys(Items.QUARTZ, 24, 1, 12));
				list.add(sells(2, EndBlocks.STAR_LAMP, 4, 12));
				list.add(sells(1, Items.END_ROD, 4, 12));
				list.add(sells(3, Items.ENDER_PEARL, 4, 12));
				list.add(sells(4, EndBlocks.AZURE_CRYSTAL, 2, 8));
				list.add(sells(4, EndBlocks.ROSE_CRYSTAL, 2, 8));
				list.add(sells(16, Items.SHULKER_SHELL, 1, 4));
			}
			case DRAGONSMITH -> {
				list.add(buys(Items.IRON_INGOT, 12, 1, 12));
				list.add(buys(Items.GOLD_INGOT, 8, 1, 12));
				list.add(buys(Items.BLAZE_ROD, 4, 1, 12));
				list.add(sells(2, Items.OBSIDIAN, 6, 12));
				list.add(sells(3, Items.PHANTOM_MEMBRANE, 3, 8));
				list.add(sells(30, Items.NETHERITE_SCRAP, 1, 1));
			}
			case ELDER -> {
				list.add(buys(Items.BOOK, 6, 1, 12));
				list.add(buys(Items.LAPIS_LAZULI, 24, 1, 12));
				list.add(sells(10, EndItems.STAR_COMPASS, 1, 2));
				list.add(sells(3, Items.EXPERIENCE_BOTTLE, 4, 12));
				list.add(sells(36, EndItems.VOID_CHARM, 1, 1));
			}
		}
	}

	private static int count(Player player, AttachmentType<Integer> what) {
		return player.getAttachedOrElse(what, 0);
	}

	/** Adds what only this player may buy. */
	private void personalOffers(Player player) {
		dropPersonal();
		MerchantOffers list = getOffers();
		if (trade() == Trade.DRAGONSMITH && !player.getAttachedOrElse(SCROLL, false)) {
			Item scroll = EndItems.byName("dragon_scroll");
			if (scroll != null) {
				list.add(new MerchantOffer(shards(24), Optional.of(new ItemCost(EndItems.LUMEN_FRUIT, 8)), new ItemStack(scroll), 1, 10, 0));
				personal++;
			}
		}
		if (trade() == Trade.ELDER && count(player, DEALS) >= TRUST * (1 + count(player, AMBER))) {
			list.add(new MerchantOffer(shards(32), new ItemStack(EndItems.ENDER_AMBER), 1, 10, 0));
			personal++;
		}
	}

	private void dropPersonal() {
		// The client gets here too when it sees one die, and has no offers to look at.
		if (level().isClientSide()) {
			return;
		}
		MerchantOffers list = getOffers();
		for (; personal > 0 && !list.isEmpty(); personal--) {
			list.removeLast();
		}
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!isAlive() || isTrading() || player.isSecondaryUseActive()) {
			return super.mobInteract(player, hand);
		}
		if (!level().isClientSide()) {
			personalOffers(player);
			setTradingPlayer(player);
			openTradingScreen(player, getDisplayName(), 1);
			if (trade() == Trade.ELDER && personal == 0) {
				int more = TRUST * (1 + count(player, AMBER)) - count(player, DEALS);
				player.sendOverlayMessage(Component.translatable("entity.livingseasons.endling.trust", more));
			}
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected void rewardTradeXp(MerchantOffer offer) {
		Player player = getTradingPlayer();
		if (player == null) {
			return;
		}
		player.setAttached(DEALS, count(player, DEALS) + 1);
		if (offer.getResult().is(EndItems.ENDER_AMBER)) {
			player.setAttached(AMBER, count(player, AMBER) + 1);
		}
		Item scroll = EndItems.byName("dragon_scroll");
		if (scroll != null && offer.getResult().is(scroll)) {
			player.setAttached(SCROLL, true);
		}
		if (level() instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 2.2, getZ(), 4, 0.3, 0.2, 0.3, 0.03);
		}
	}

	@Override
	protected void stopTrading() {
		super.stopTrading();
		dropPersonal();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 100 == 0) {
			if (!isTrading()) {
				dropPersonal();
				if (level.getGameTime() - restocked > RESTOCK) {
					restocked = level.getGameTime();
					getOffers().forEach(MerchantOffer::resetUses);
				}
			}
			heal(1);
		}
		// Whoever falls off an island is home again a moment later.
		if (getY() < level.getMinY() + 4 && hasHome()) {
			BlockPos home = getHomePosition();
			teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
			setDeltaMovement(0, 0, 0);
			resetFallDistance();
		}
	}

	@Override
	public boolean showProgressBar() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		return null;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return isTrading() ? SoundEvents.WANDERING_TRADER_TRADE : SoundEvents.WANDERING_TRADER_AMBIENT;
	}

	@Override
	public float getVoicePitch() {
		return 1.45f + random.nextFloat() * 0.1f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WANDERING_TRADER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WANDERING_TRADER_DEATH;
	}

	@Override
	protected SoundEvent getTradeUpdatedSound(boolean valid) {
		return valid ? SoundEvents.WANDERING_TRADER_YES : SoundEvents.WANDERING_TRADER_NO;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		if (!isTrading()) {
			dropPersonal();
		}
		super.addAdditionalSaveData(output);
		output.putInt("trade", trade().ordinal());
		output.putInt("flavor", flavor);
		output.putInt("personal", personal);
		output.putLong("restocked", restocked);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(TRADE, input.getIntOr("trade", 0));
		flavor = input.getIntOr("flavor", 0);
		personal = input.getIntOr("personal", 0);
		restocked = input.getLongOr("restocked", 0);
	}
}
