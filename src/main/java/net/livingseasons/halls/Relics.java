package net.livingseasons.halls;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.runes.Runestones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** What the keepers used against you, now in your own hands. None of it wears out, and none of it makes you stronger: it opens other ways. */
public final class Relics {
	/** Bosses and others that nothing holds. */
	private static final TagKey<EntityType<?>> STRONG = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("keeps_own_strength"));

	/** Someone, or something, on its way along a vine. */
	private record Pull(ServerPlayer owner, Entity who, @Nullable Vec3 to, int until) {
	}

	private static final Map<UUID, Pull> PULLS = new HashMap<>();
	/** The lights that show chests through walls, and when they go out. */
	private static final Map<Entity, Integer> SHOWN = new HashMap<>();
	private static final int HOOK_REACH = 28, SEES = 24, SEES_CHESTS = 18, SHOWS = 200, FREEZES = 9;

	private Relics() {
	}

	static void init() {
		WayDoor.init();
		ServerTickEvents.END_SERVER_TICK.register(Relics::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			PULLS.clear();
			SHOWN.keySet().forEach(Entity::discard);
			SHOWN.clear();
		});
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			ItemStack tool = context.getOptional(LootContextParams.TOOL) instanceof ItemStack stack ? stack : ItemStack.EMPTY;
			if (!tool.is(HallItems.HAMMER) || !context.hasParameter(LootContextParams.BLOCK_STATE)) {
				return;
			}
			ServerLevel level = context.getLevel();
			for (int i = 0; i < drops.size(); i++) {
				ItemStack raw = drops.get(i);
				ItemStack done = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(raw), level).map(r -> r.value().assemble(new SingleRecipeInput(raw))).orElse(ItemStack.EMPTY);
				if (!done.isEmpty()) {
					drops.set(i, done.copyWithCount(Math.min(done.getMaxStackSize(), raw.getCount() * done.getCount())));
				}
			}
		});
	}

	private static void tick(MinecraftServer server) {
		for (Iterator<Pull> all = PULLS.values().iterator(); all.hasNext(); ) {
			Pull p = all.next();
			Vec3 to = p.to != null ? p.to : p.owner.position().add(p.owner.getLookAngle().multiply(1.5, 0, 1.5));
			Vec3 way = to.subtract(p.who.position());
			boolean own = p.who == p.owner;
			if (server.getTickCount() > p.until || !p.who.isAlive() || p.owner.isRemoved() || p.who.level() != p.owner.level() || way.length() < 1.8 || own && p.owner.isShiftKeyDown() || !p.owner.isHolding(HallItems.HOOK)) {
				if (own) {
					// A little push, so that one gets over the edge.
					Vec3 v = p.who.getDeltaMovement();
					push(p.who, new Vec3(v.x * 0.6, Math.max(0.42, v.y * 0.5), v.z * 0.6));
				}
				all.remove();
				continue;
			}
			push(p.who, way.normalize().scale(own ? Math.min(1.25, 0.35 + way.length() * 0.12) : Math.min(1, way.length() * 0.2)));
			p.who.resetFallDistance();
			p.owner.resetFallDistance();
			vine((ServerLevel) p.owner.level(), p.owner, own ? to : p.who.getBoundingBox().getCenter());
		}
		SHOWN.entrySet().removeIf(e -> {
			if (server.getTickCount() > e.getValue() || e.getKey().isRemoved()) {
				e.getKey().discard();
				return true;
			}
			return false;
		});
	}

	private static void push(Entity who, Vec3 v) {
		who.setDeltaMovement(v);
		who.syncVelocity = true;
		if (who instanceof ServerPlayer p) {
			p.connection.send(new ClientboundSetEntityMotionPacket(p));
		}
	}

	private static void vine(ServerLevel level, Player from, Vec3 to) {
		Vec3 hand = from.getEyePosition().add(0, -0.5, 0).add(from.getLookAngle().scale(0.6)), way = to.subtract(hand);
		int n = Math.max(2, (int) (way.length() * 2.5));
		for (int i = 0; i <= n; i++) {
			Vec3 at = hand.add(way.scale((double) i / n));
			level.sendParticles(new DustParticleOptions(i % 5 == 0 ? House.THORN.second : 0x3F7430, 0.9f), at.x, at.y, at.z, 1, 0.01, 0.01, 0.01, 0);
		}
	}

	private abstract static class Relic extends Item {
		Relic(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult use(Level level, Player player, InteractionHand hand) {
			if (player instanceof ServerPlayer p) {
				int rest = use(p.level(), p);
				if (rest > 0) {
					p.getCooldowns().addCooldown(p.getItemInHand(hand), rest);
				}
			}
			return InteractionResult.SUCCESS;
		}

		/** Does what it can. Gives how long it has to rest. */
		abstract int use(ServerLevel level, ServerPlayer player);

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<net.minecraft.network.chat.Component> lines, TooltipFlag flag) {
			HallItems.tip(this, lines);
		}
	}

	/** Pulls its owner to a wall, or a creature to its owner. Sneaking lets go. */
	static final class Hook extends Relic {
		Hook(Properties properties) {
			super(properties);
		}

		@Override
		int use(ServerLevel level, ServerPlayer player) {
			Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(HOOK_REACH));
			BlockHitResult wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			Vec3 far = wall.getType() == HitResult.Type.MISS ? end : wall.getLocation();
			EntityHitResult who = ProjectileUtil.getEntityHitResult(level, player, eye, far, new AABB(eye, far).inflate(1), e -> e instanceof LivingEntity && e.isPickable() && !(e instanceof Player), 0.4f);
			level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 1, 0.7f);
			if (who != null) {
				boolean heavy = who.getEntity().is(STRONG) || who.getEntity().getBbWidth() > 2;
				// What is too heavy pulls you instead.
				PULLS.put(player.getUUID(), heavy ? new Pull(player, player, who.getEntity().getBoundingBox().getCenter(), level.getServer().getTickCount() + 30) : new Pull(player, who.getEntity(), null, level.getServer().getTickCount() + 24));
				Deeds.add(player, "relic/hook_mob", 1);
				return 30;
			}
			if (wall.getType() == HitResult.Type.MISS) {
				vine(level, player, far);
				return 10;
			}
			// To the top of the edge if it is close, or else just before the wall.
			Vec3 to = far.add(Vec3.atLowerCornerOf(wall.getDirection().getUnitVec3i()).scale(0.6)).subtract(0, player.getBbHeight() * 0.5, 0);
			BlockPos top = wall.getBlockPos();
			for (int i = 0; i < 2; i++) {
				if (level.getBlockState(top.above()).getCollisionShape(level, top.above()).isEmpty() && level.getBlockState(top.above(2)).getCollisionShape(level, top.above(2)).isEmpty()) {
					to = Vec3.atBottomCenterOf(top.above()).add(0, 0.6, 0);
					break;
				}
				top = top.above();
			}
			PULLS.put(player.getUUID(), new Pull(player, player, to, level.getServer().getTickCount() + 45));
			level.playSound(null, wall.getBlockPos(), SoundEvents.CREAKING_SWAY, SoundSource.PLAYERS, 1, 0.8f);
			Deeds.add(player, "relic/hook", 1);
			return 24;
		}
	}

	/** Mines like netherite, and what it breaks comes out smelted. */
	static final class Hammer extends Item {
		Hammer(Properties properties) {
			super(properties);
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<net.minecraft.network.chat.Component> lines, TooltipFlag flag) {
			HallItems.tip(this, lines);
		}
	}

	/** Shows monsters and chests through walls for ten seconds. */
	static final class Lantern extends Relic {
		Lantern(Properties properties) {
			super(properties);
		}

		@Override
		int use(ServerLevel level, ServerPlayer player) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SEES), m -> m instanceof Enemy)) {
				mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, SHOWS, 0, false, false));
			}
			BlockPos at = player.blockPosition();
			int found = 0;
			for (int cx = at.getX() - SEES_CHESTS >> 4; cx <= at.getX() + SEES_CHESTS >> 4; cx++) {
				for (int cz = at.getZ() - SEES_CHESTS >> 4; cz <= at.getZ() + SEES_CHESTS >> 4; cz++) {
					if (!level.hasChunk(cx, cz)) {
						continue;
					}
					for (BlockEntity e : level.getChunk(cx, cz).getBlockEntities().values()) {
						if ((e instanceof RandomizableContainer || e instanceof CofferEntity) && e.getBlockPos().closerThan(at, SEES_CHESTS) && found++ < 40) {
							Display.BlockDisplay show = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
							show.setBlockState(net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
							show.setGlowColorOverride(House.HOLLOW.second);
							show.setGlowingTag(true);
							show.snapTo(e.getBlockPos().getX(), e.getBlockPos().getY(), e.getBlockPos().getZ(), 0, 0);
							level.addFreshEntity(show);
							SHOWN.put(show, level.getServer().getTickCount() + SHOWS);
						}
					}
				}
			}
			level.playSound(null, at, SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2, 1.2f);
			for (int i = 0; i < 40; i++) {
				double a = i * Math.PI / 20;
				level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.5, player.getZ(), 0, Math.cos(a), 0, Math.sin(a), 0.5);
			}
			Deeds.add(player, "relic/lantern", 1);
			return 500;
		}
	}

	/** Freezes the monsters around for some seconds. */
	static final class Horn extends Relic {
		Horn(Properties properties) {
			super(properties);
		}

		@Override
		int use(ServerLevel level, ServerPlayer player) {
			int many = 0;
			for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FREEZES), m -> m instanceof Enemy)) {
				boolean strong = mob.is(STRONG);
				mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, strong ? 40 : 110, strong ? 0 : 9));
				if (!strong) {
					mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 110, 9));
					mob.setDeltaMovement(0, Math.min(0, mob.getDeltaMovement().y), 0);
					many++;
				}
				mob.setTicksFrozen(mob.getTicksRequiredToFreeze() + 100);
				level.sendParticles(ParticleTypes.SNOWFLAKE, mob.getX(), mob.getY(0.5), mob.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 3, 1.3f);
			for (int i = 0; i < 80; i++) {
				double a = i * Math.PI / 40;
				level.sendParticles(i % 2 == 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD, player.getX(), player.getY() + 0.6, player.getZ(), 0, Math.cos(a), 0, Math.sin(a), 0.7);
			}
			Deeds.add(player, "relic/horn", 1);
			Deeds.max(player, "max/relic_frozen", many);
			return 700;
		}
	}

	/** Opens a door to any runestone that its owner has woken, in every dimension. */
	static final class Key extends Relic {
		Key(Properties properties) {
			super(properties);
		}

		@Override
		int use(ServerLevel level, ServerPlayer player) {
			Runestones.openKey(player);
			return 0;
		}
	}
}
