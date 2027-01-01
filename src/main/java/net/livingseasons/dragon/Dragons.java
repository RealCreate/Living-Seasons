package net.livingseasons.dragon;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Hatching and raising your own dragon. The dragon egg wakes on a warm block, hatches at a touch, and the dragon grows
 * into the variety that its food makes it. Nothing here comes from another mod: shape, textures and code are our own.
 */
public final class Dragons {
	/** Blocks that keep an egg warm from below. */
	public static final TagKey<Block> WARMS_EGGS = TagKey.create(Registries.BLOCK, LivingSeasons.id("warms_dragon_eggs"));

	private static final ResourceKey<EntityType<?>> DRAGON_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("dragon"));
	private static final ResourceKey<Block> EGG_KEY = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("waking_dragon_egg"));
	private static final ResourceKey<Item> EGG_ITEM_KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("waking_dragon_egg"));

	public static final EntityType<Dragon> DRAGON = Registry.register(BuiltInRegistries.ENTITY_TYPE, DRAGON_KEY, EntityType.Builder.of(Dragon::new, MobCategory.CREATURE)
		.sized(2f, 2.2f).eyeHeight(1.9f).fireImmune().noLootTable().clientTrackingRange(16).updateInterval(2).build(DRAGON_KEY));
	public static final DataComponentType<DragonSoul> SOUL = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("dragon"),
		DataComponentType.<DragonSoul>builder().persistent(DragonSoul.CODEC).networkSynchronized(DragonSoul.STREAM_CODEC).build());
	public static final WakingEggBlock EGG = Registry.register(BuiltInRegistries.BLOCK, EGG_KEY, new WakingEggBlock(BlockBehaviour.Properties.of().setId(EGG_KEY)
		.mapColor(MapColor.COLOR_BLACK).strength(3f, 1200f).lightLevel(state -> 1 + 3 * state.getValue(WakingEggBlock.CRACKS)).noOcclusion().sound(BlockSoundSets.STONE)
		.pushReaction(PushReaction.IMMOVEABLE)));
	public static final WakingEggItem EGG_ITEM = Registry.register(BuiltInRegistries.ITEM, EGG_ITEM_KEY,
		new WakingEggItem(EGG, new Item.Properties().setId(EGG_ITEM_KEY).stacksTo(1).rarity(Rarity.EPIC).fireResistant().useBlockDescriptionPrefix()));
	public static final BlockEntityType<WakingEggBlockEntity> EGG_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("waking_dragon_egg"),
		FabricBlockEntityTypeBuilder.create(WakingEggBlockEntity::new, EGG).build());
	public static final Map<DragonKind, MorselItem> MORSELS = new EnumMap<>(DragonKind.class);

	static {
		for (DragonKind kind : DragonKind.values()) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(kind.getSerializedName() + "_morsel"));
			MORSELS.put(kind, Registry.register(BuiltInRegistries.ITEM, key, new MorselItem(kind, new Item.Properties().setId(key).stacksTo(16).rarity(Rarity.UNCOMMON))));
		}
	}

	/** The three layers of a dragon's breath. Drawn by the client, in the colors of the dragon. */
	public static final ParticleType<ColorParticleOption> FIRE = particle("dragon_fire");
	public static final ParticleType<ColorParticleOption> SPARK = particle("dragon_spark");
	public static final ParticleType<ColorParticleOption> SMOKE = particle("dragon_smoke");

	/** Eggs on their way to players who were not in the game when their dragon fell. */
	private static final AttachmentType<List<DragonSoul>> WAITING = AttachmentRegistry.create(LivingSeasons.id("waiting_dragons"),
		b -> b.persistent(DragonSoul.CODEC.listOf()).initializer(List::of));

	/** Client to server: breathe. */
	public record Breathe() implements CustomPacketPayload {
		public static final Type<Breathe> TYPE = new Type<>(LivingSeasons.id("dragon_breathe"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Breathe> CODEC = StreamCodec.unit(new Breathe());

		@Override
		public Type<Breathe> type() {
			return TYPE;
		}
	}

	/** Client to server: let the elder dragon shoot. */
	public record Shoot() implements CustomPacketPayload {
		public static final Type<Shoot> TYPE = new Type<>(LivingSeasons.id("dragon_shoot"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Shoot> CODEC = StreamCodec.unit(new Shoot());

		@Override
		public Type<Shoot> type() {
			return TYPE;
		}
	}

	/** Client to server: the player clicked on a part of this dragon that is outside of the box that the game knows. */
	public record Touch(int dragon, boolean bags) implements CustomPacketPayload {
		public static final Type<Touch> TYPE = new Type<>(LivingSeasons.id("dragon_touch"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Touch> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Touch::dragon, ByteBufCodecs.BOOL, Touch::bags, Touch::new);

		@Override
		public Type<Touch> type() {
			return TYPE;
		}
	}

	private Dragons() {
	}

	private static ParticleType<ColorParticleOption> particle(String id) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id(id), FabricParticleTypes.complex(ColorParticleOption::codec, ColorParticleOption::streamCodec));
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(DRAGON, Dragon.createAttributes());
		for (Species species : Species.values()) {
			FabricDefaultAttributeRegistry.register(species.type(), Dragon.createAttributes());
		}
		ServerTickEvents.END_LEVEL_TICK.register(DrakeSpawns::tick);
		Elder.init();
		DragonSpawnEggItem.init();
		DragonSaddle.init();
		PayloadTypeRegistry.serverboundPlay().register(Breathe.TYPE, Breathe.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Breathe.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof Dragon dragon && dragon.isAlive()) {
				dragon.breatheFor(context.player());
			}
		});
		PayloadTypeRegistry.serverboundPlay().register(Shoot.TYPE, Shoot.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Shoot.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof ElderDragon dragon && dragon.getControllingPassenger() == context.player()) {
				dragon.shoot();
			}
		});
		PayloadTypeRegistry.serverboundPlay().register(Touch.TYPE, Touch.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Touch.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			// The way of the eyes may be a moment old here, so only the distance counts: as far as its head and tail reach, and an arm.
			if (player.level().getEntity(payload.dragon()) instanceof Dragon dragon && dragon.isAlive() && !player.isSpectator() && !player.isPassenger()
				&& player.getEyePosition().distanceTo(dragon.position()) < 6.5 * dragon.size() + dragon.touchReach() + 2) {
				if (payload.bags()) {
					DragonSaddle.open(dragon, player);
				} else {
					player.interactOn(dragon, InteractionHand.MAIN_HAND, dragon.position());
				}
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> deliver(handler.player));
		ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> deliver(player));
		// An egg with a dragon in it outlasts the five minutes that other things lie around, and comes back from the void.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().has(SOUL)) {
				item.setUnlimitedLifetime();
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && entity.getRemovalReason() == Entity.RemovalReason.DISCARDED && entity.getY() < level.getMinY() && item.getItem().has(SOUL)) {
				giveBack(level.getServer(), item.getItem().get(SOUL), null);
			}
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> MORSELS.values().forEach(m -> output.accept(new ItemStack(m))));
	}

	/** An egg that stands on something warm begins to wake. Called when a dragon egg has settled. */
	public static boolean wake(ServerLevel level, BlockPos pos, BlockState state) {
		if (!WakingEggBlock.isWarm(level, pos)) {
			return false;
		}
		level.setBlockAndUpdate(pos, EGG.defaultBlockState());
		return true;
	}

	/** Once in about an hour of flying a grown dragon loses a scale. */
	static void shed(ServerLevel level, Dragon dragon) {
		net.livingseasons.dragonarmor.DragonSpoils.shed(dragon);
	}

	static ItemStack egg(DragonSoul soul) {
		ItemStack stack = new ItemStack(EGG_ITEM);
		stack.set(SOUL, soul);
		return stack;
	}

	/** Hands an egg to the owner of the dragon in it, now or when they come back to the game. */
	static void giveBack(MinecraftServer server, DragonSoul soul, @Nullable Component how) {
		ServerLevel keeper = server.overworld();
		List<DragonSoul> waiting = new ArrayList<>(keeper.getAttachedOrElse(WAITING, List.of()));
		waiting.add(soul);
		keeper.setAttached(WAITING, List.copyOf(waiting));
		ServerPlayer owner = server.getPlayerList().getPlayer(soul.owner());
		if (owner != null) {
			if (how != null) {
				owner.sendSystemMessage(how);
			}
			deliver(owner);
		}
	}

	private static void deliver(ServerPlayer player) {
		ServerLevel keeper = player.level().getServer().overworld();
		List<DragonSoul> waiting = keeper.getAttachedOrElse(WAITING, List.of());
		List<DragonSoul> rest = new ArrayList<>();
		for (DragonSoul soul : waiting) {
			// Someone who lies dead gets it after they have come back.
			if (!soul.owner().equals(player.getUUID()) || !player.isAlive()) {
				rest.add(soul);
				continue;
			}
			ItemStack egg = egg(soul);
			if (!player.getInventory().add(egg)) {
				ItemEntity item = player.drop(egg, false, Prediction.SERVER_ONLY);
				if (item != null) {
					item.setNoPickUpDelay();
				}
			}
			player.sendSystemMessage(Component.translatable("livingseasons.dragon.egg.returned", soul.title()).withStyle(ChatFormatting.GOLD));
		}
		if (rest.size() != waiting.size()) {
			keeper.setAttached(WAITING, List.copyOf(rest));
		}
	}

	/**
	 * A dragon that belongs to nobody and never will. It circles its home, and attacks players who come within the radius
	 * or hurt it. Growth 1 is a grown one, 3 the largest. Give it loot with {@link Dragon#setLootTable}.
	 */
	public static @Nullable Dragon spawnWild(ServerLevel level, Vec3 pos, DragonKind kind, float growth, BlockPos home, int radius) {
		Dragon dragon = Dragon.make(DRAGON, level, pos, level.getRandom().nextFloat() * 360);
		if (dragon == null) {
			return null;
		}
		dragon.setKind(kind);
		dragon.setGrowth(growth);
		dragon.setHealth(dragon.getMaxHealth());
		dragon.setHome(home, radius);
		// In the air it circles at once. On the ground it rests a while first.
		dragon.setFlying(level.noCollision(dragon, dragon.getBoundingBox().expandTowards(0, -2, 0)));
		return level.addFreshEntity(dragon) ? dragon : null;
	}
}
