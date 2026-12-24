package net.livingseasons.dragonarmor;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.livingseasons.compat.Compat;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.mixin.DropExperienceBlockAccessor;
import net.livingseasons.skills.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tools and weapons with the dust of dragons forged into them. A weapon strikes harder and with the breath of its dragon, a
 * tool digs in its own way. An axe is both. Two kinds or more in one weapon burst together on every fifth hit. With the scales
 * of the elder dragon a weapon strikes harder still and bursts on every third, and a pickaxe, a shovel or a hoe digs three blocks wide.
 */
public final class DragonTools {
	private static final int HITS_PER_BURST = 5;
	private static final int HITS_PER_ELDER_BURST = 3;
	private static final double BURST = 3.5;
	private static final double ELDER_BURST = 5;
	private static final float ELDER_HARM = 1.25f;
	/** How much harder than the block that was dug the ones around it can be. */
	private static final float HARDER = 4;
	/** Seconds until a tool with the dust of bloom mends a point by itself. */
	private static final int[] MEND = {0, 12, 6, 3};

	/** Hits since the last burst. */
	private static final Map<ServerPlayer, Integer> HITS = new WeakHashMap<>();
	/** True while a burst does its harm, so that it does not set off another. */
	private static boolean bursting;
	/** True while the blocks around another one are dug, so that they do not take more with them. */
	private static boolean widening;

	private DragonTools() {
	}

	public static boolean isWeapon(ItemStack stack) {
		return Skill.forWeapon(stack) != null || stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
	}

	public static boolean isTool(ItemStack stack) {
		return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES);
	}

	/** Whether dust can be forged into this. */
	public static boolean fits(ItemStack stack) {
		return stack.getCount() == 1 && (isWeapon(stack) || isTool(stack));
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (!blocked && taken > 0) {
				struck(entity, source);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			struck(entity, source);
			reap(entity, source);
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer digger && !digger.isCreative()) {
				dug(digger, pos, state);
			}
		});
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (drops.isEmpty() || !table.unwrapKey().map(k -> k.identifier().getPath()).orElse("").startsWith("blocks/")
				|| !(Compat.lootEntity(context, LootContextParams.THIS_ENTITY) instanceof ServerPlayer player) || !(context.getOptional(LootContextParams.TOOL) instanceof ItemStack tool)) {
				return;
			}
			DragonEssence essence = DragonEssence.of(tool);
			BlockState state = context.getOptional(LootContextParams.BLOCK_STATE);
			if (essence.isEmpty() || state == null || !isTool(tool)) {
				return;
			}
			if (essence.has(DragonKind.EMBER) && (state.is(ConventionalBlockTags.ORES) || state.is(BlockTags.SAND)) && !isSilky(player, tool)
				&& context.getRandom().nextInt(DragonEssence.MAX) < essence.level(DragonKind.EMBER)) {
				melt(player.level(), drops);
			}
			if (essence.has(DragonKind.VOID)) {
				// What does not fit falls down as always.
				drops.removeIf(stack -> player.getInventory().add(stack) || stack.isEmpty());
			}
		});
	}

	// --- Weapons ---

	/** Harm that a weapon adds to a hit. A quick tap adds little: never more than the hit itself. */
	public static float modifyDealt(LivingEntity target, DamageSource source, float damage) {
		if (bursting || damage <= 0 || !(source.getEntity() instanceof ServerPlayer) || !(source.getWeaponItem() instanceof ItemStack weapon)) {
			return damage;
		}
		DragonEssence essence = DragonEssence.of(weapon);
		if (essence.isEmpty() || !isWeapon(weapon)) {
			return damage;
		}
		float more = 0;
		for (DragonKind kind : essence.kinds()) {
			boolean twice = switch (kind) {
				case VOID -> true;
				case SUN -> target.is(EntityTypeTags.UNDEAD);
				case TIDE -> target.isInWaterOrRain() || target.fireImmune();
				case FROST -> target.is(EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES);
				default -> false;
			};
			more += essence.level(kind) * (twice ? 2 : 1);
		}
		return (damage + Math.min(more, damage)) * (essence.elder() ? ELDER_HARM : 1);
	}

	private static void struck(LivingEntity target, DamageSource source) {
		if (bursting || !(source.getEntity() instanceof ServerPlayer player) || target == player || !(source.getWeaponItem() instanceof ItemStack weapon)) {
			return;
		}
		DragonEssence essence = DragonEssence.of(weapon);
		if (essence.isEmpty() || !isWeapon(weapon)) {
			return;
		}
		List<DragonKind> kinds = essence.kinds();
		for (DragonKind kind : kinds) {
			touch(player, target, kind, essence.level(kind));
			DragonElements.sparks(player.level(), target, kind, 4 + 3 * essence.level(kind));
		}
		if (kinds.size() > 1 && HITS.merge(player, 1, Integer::sum) >= (essence.elder() ? HITS_PER_ELDER_BURST : HITS_PER_BURST)) {
			HITS.put(player, 0);
			burst(player, target, essence);
		}
	}

	private static void touch(ServerPlayer player, LivingEntity target, DragonKind kind, int level) {
		if (!target.isAlive()) {
			return;
		}
		switch (kind) {
			case EMBER -> target.igniteForSeconds(2 * level);
			case FROST -> target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40 * level, level - 1), player);
			case BLOOM -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 40 * level, level >= 3 ? 1 : 0), player);
			case SUN -> {
				target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60 * level, 0), player);
				target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40 * level, 0), player);
			}
			case SOUL -> target.addEffect(new MobEffectInstance(MobEffects.WITHER, 40 * level, level >= 3 ? 1 : 0), player);
			case TIDE -> target.knockback(0.25 * level, player.getX() - target.getX(), player.getZ() - target.getZ(), player.damageSources().playerAttack(player), 0f, true);
			case VOID -> {
			}
		}
	}

	/** Several dragons in one blow: it goes over to every monster around. */
	private static void burst(ServerPlayer player, LivingEntity target, DragonEssence essence) {
		ServerLevel level = player.level();
		List<DragonKind> kinds = essence.kinds();
		float harm = 0;
		for (DragonKind kind : kinds) {
			harm += 2 * essence.level(kind);
		}
		// Each kind after the second adds less.
		harm = Math.min(harm, 8 + 2 * kinds.size()) * (essence.elder() ? ELDER_HARM : 1);
		double wide = essence.elder() ? ELDER_BURST : BURST;
		bursting = true;
		try {
			for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(wide), e -> e instanceof Enemy && e.isAlive())) {
				if (mob != target) {
					mob.hurtServer(level, player.damageSources().indirectMagic(player, player), harm);
				}
				for (DragonKind kind : kinds) {
					touch(player, mob, kind, essence.level(kind));
				}
			}
		} finally {
			bursting = false;
		}
		// A ring in all their colors.
		for (int i = 0; i < 48; i++) {
			double angle = i * Math.PI / 24;
			DragonKind kind = kinds.get(i / 4 % kinds.size());
			level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(kind.color, 1.8f), target.getX() + Math.cos(angle) * wide * 0.75, target.getY(0.4), target.getZ() + Math.sin(angle) * wide * 0.75, 2, 0.15, 0.1, 0.15, 0);
		}
		level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY(0.5), target.getZ(), 16, 0.1, 0.1, 0.1, 0.25);
		level.playSound(null, target.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.7f, 0.7f);
		level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f, 1.3f);
	}

	/** The dust of soul draws more experience from what you kill. */
	private static void reap(LivingEntity killed, DamageSource source) {
		if (killed instanceof Enemy && killed.level() instanceof ServerLevel level && source.getEntity() instanceof ServerPlayer player && source.getWeaponItem() instanceof ItemStack weapon && isWeapon(weapon)) {
			int soul = DragonEssence.of(weapon).level(DragonKind.SOUL);
			int more = soul == 0 ? 0 : Math.round(killed.getExperienceReward(level, player) * 0.25f * soul);
			if (more > 0) {
				ExperienceOrb.award(level, killed.position(), more);
			}
		}
	}

	// --- Tools ---

	private static boolean isSilky(ServerPlayer player, ItemStack tool) {
		return EnchantmentHelper.getItemEnchantmentLevel(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), tool) > 0;
	}

	private static void melt(ServerLevel level, List<ItemStack> drops) {
		for (int i = 0; i < drops.size(); i++) {
			ItemStack stack = drops.get(i);
			SingleRecipeInput input = new SingleRecipeInput(stack);
			var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
			if (recipe.isPresent()) {
				ItemStack made = recipe.get().value().assemble(input);
				if (!made.isEmpty()) {
					drops.set(i, made.copyWithCount(made.getCount() * stack.getCount()));
				}
			}
		}
	}

	private static void dug(ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack tool = player.getMainHandItem();
		DragonEssence essence = DragonEssence.of(tool);
		if (essence.isEmpty() || !isTool(tool)) {
			return;
		}
		ServerLevel level = player.level();
		int frost = essence.level(DragonKind.FROST);
		if (frost > 0) {
			boolean any = false;
			for (BlockPos at : BlockPos.betweenClosed(pos.offset(-frost, -frost, -frost), pos.offset(frost, frost, frost))) {
				var fluid = level.getFluidState(at);
				if (fluid.is(FluidTags.LAVA) && level.getBlockState(at).is(Blocks.LAVA)) {
					level.setBlockAndUpdate(at, (fluid.isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState());
					any = true;
				}
			}
			if (any) {
				level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 1.4f);
			}
		}
		if (essence.elder() && !widening && !tool.is(ItemTags.AXES) && !player.isShiftKeyDown()) {
			widen(player, level, pos, state, tool);
		}
		int soul = essence.level(DragonKind.SOUL);
		if (soul > 0 && state.getBlock() instanceof DropExperienceBlock ore && player.hasCorrectToolForDrops(state) && !isSilky(player, tool)) {
			int more = Math.round(((DropExperienceBlockAccessor) ore).livingseasons$xp().sample(level.getRandom()) * 0.5f * soul);
			if (more > 0) {
				ExperienceOrb.award(level, Vec3.atCenterOf(pos), more);
			}
		}
	}

	/** Digs the eight blocks around another one, across the way the player looks. Each is dug as if by hand, so whoever guards it can. */
	private static void widen(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState dug, ItemStack tool) {
		if (tool.getDestroySpeed(dug) <= 1) {
			return; // a torch, or something else that needs no tool
		}
		float most = dug.getDestroySpeed(level, pos) + HARDER;
		Direction.Axis way = Direction.getApproximateNearest(player.getLookAngle()).getAxis();
		widening = true;
		try {
			for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
				BlockState state = level.getBlockState(at);
				float hard = state.getDestroySpeed(level, at);
				if (at.get(way) == pos.get(way) && !at.equals(pos) && hard >= 0 && hard <= most && !state.hasBlockEntity() && tool.getDestroySpeed(state) > 1
					&& player.hasCorrectToolForDrops(state)) {
					player.gameMode.destroyBlock(at.immutable());
				}
			}
		} finally {
			widening = false;
		}
	}

	/** Every tick: what a tool in the hand gives its holder, and the slow healing of bloom. */
	static void tick(ServerPlayer player) {
		ItemStack held = player.getMainHandItem();
		DragonEssence essence = isTool(held) ? DragonEssence.of(held) : DragonEssence.NONE;
		DragonPowers.modify(player, Attributes.BLOCK_BREAK_SPEED, 0.15 * essence.level(DragonKind.SUN) + (essence.elder() ? 0.55 : 0), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		DragonPowers.modify(player, Attributes.SUBMERGED_MINING_SPEED, 0.27 * essence.level(DragonKind.TIDE), AttributeModifier.Operation.ADD_VALUE);
		DragonPowers.modify(player, Attributes.BLOCK_INTERACTION_RANGE, Math.max(0, essence.level(DragonKind.VOID) - 1), AttributeModifier.Operation.ADD_VALUE);
		if (player.tickCount % 60 == 0) {
			Inventory inventory = player.getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) {
				ItemStack stack = inventory.getItem(i);
				int bloom = stack.isDamaged() && fits(stack) ? DragonEssence.of(stack).level(DragonKind.BLOOM) : 0;
				if (bloom > 0 && player.tickCount % (MEND[bloom] * 20) == 0) {
					stack.setDamageValue(stack.getDamageValue() - 1);
				}
			}
		}
	}

	/** What a kind of dust does in this item, as the name of a text: one for weapons, one for tools, and both for an axe. */
	public static List<String> uses(ItemStack stack, @Nullable DragonKind kind) {
		if (kind == null) {
			return List.of();
		}
		String id = kind.getSerializedName();
		return isWeapon(stack) && isTool(stack) ? List.of("weapon." + id, "tool." + id) : List.of((isTool(stack) ? "tool." : "weapon.") + id);
	}

	/** What the scales of the elder dragon do in this item, as the names of texts. */
	public static List<String> elderUses(ItemStack stack) {
		if (!isTool(stack)) {
			return List.of("elder.weapon", "elder.forever");
		}
		return stack.is(ItemTags.AXES) ? List.of("elder.weapon", "elder.fast", "elder.forever") : List.of("elder.wide", "elder.fast", "elder.forever");
	}
}
