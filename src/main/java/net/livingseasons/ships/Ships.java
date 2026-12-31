package net.livingseasons.ships;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.Cage;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Cargo;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Ships in six levels, for people, animals and a big load. They are built and painted in their own book, like the carts. */
public final class Ships {
	private static final ResourceKey<EntityType<?>> SHIP_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("ship"));
	private static final ResourceKey<EntityType<?>> BALL_KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("cannonball"));
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("ship"));

	public static final EntityType<Ship> SHIP = Registry.register(BuiltInRegistries.ENTITY_TYPE, SHIP_KEY, EntityType.Builder.<Ship>of(Ship::new, MobCategory.MISC)
		.noLootTable().fireImmune().sized(1.5f, 1f).clientTrackingRange(12).updateInterval(2).build(SHIP_KEY));
	public static final EntityType<Cannonball> CANNONBALL = Registry.register(BuiltInRegistries.ENTITY_TYPE, BALL_KEY, EntityType.Builder.<Cannonball>of(Cannonball::new, MobCategory.MISC)
		.noLootTable().fireImmune().sized(0.4f, 0.4f).clientTrackingRange(6).updateInterval(2).build(BALL_KEY));
	public static final DataComponentType<ShipLook> LOOK = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("ship"),
		DataComponentType.<ShipLook>builder().persistent(ShipLook.CODEC).networkSynchronized(ShipLook.STREAM_CODEC).build());
	public static final ShipItem ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, new ShipItem(new Item.Properties().setId(ITEM_KEY).stacksTo(1)));
	public static final MenuType<ShipMenu> MENU = Registry.register(BuiltInRegistries.MENU, LivingSeasons.id("ship"),
		new ExtendedMenuType<>(ShipMenu::new, ShipMenu.Opening.CODEC));

	private Ships() {
	}

	/** Before the first ship is made. */
	public static void init() {
		FabricEntityDataRegistry.register(LivingSeasons.id("ship_look"), Ship.LOOK_SERIALIZER);
		FabricEntityDataRegistry.register(LivingSeasons.id("ship_crew"), Ship.CREW_SERIALIZER);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Work.TYPE, ShipPayloads.Work.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Paint.TYPE, ShipPayloads.Paint.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Rename.TYPE, ShipPayloads.Rename.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Enlist.TYPE, ShipPayloads.Enlist.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Touch.TYPE, ShipPayloads.Touch.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ShipPayloads.Fire.TYPE, ShipPayloads.Fire.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Work.TYPE, (payload, context) -> {
			Ship ship = open(context.player());
			if (ship == null) {
				return;
			}
			if (payload.ask() == ShipPayloads.Ask.UPGRADE.ordinal()) {
				upgrade(context.player(), ship);
			} else if (payload.ask() == ShipPayloads.Ask.UNLOAD.ordinal() && !ship.unload()) {
				Ship.say(context.player(), "no_land");
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Paint.TYPE, (payload, context) -> {
			Ship ship = open(context.player());
			if (ship != null && payload.look().tier() == ship.tier() && payload.look().allowed()) {
				ship.setLook(payload.look());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Rename.TYPE, (payload, context) -> {
			Ship ship = open(context.player());
			if (ship != null) {
				String name = StringUtil.filterText(payload.name()).trim();
				ship.setCustomName(name.isEmpty() ? null : Component.literal(name));
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Enlist.TYPE, (payload, context) -> {
			Ship ship = open(context.player());
			if (ship != null) {
				enlist(context.player(), ship, payload.who());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Touch.TYPE, (payload, context) -> touch(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(ShipPayloads.Fire.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof Ship ship) {
				ship.fire(context.player());
			}
		});
		// A click on an animal on deck is meant for the ship. Food, name tags and the like still reach the animal.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player.isSpectator() || entity instanceof Cage || !(entity.getVehicle() instanceof Ship ship) || !Cargo.isStowed(entity)) {
				return InteractionResult.PASS;
			}
			if (hand != InteractionHand.MAIN_HAND) {
				return InteractionResult.FAIL;
			}
			if (!player.getItemInHand(hand).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (!player.isSecondaryUseActive()) {
				return ship.interact(player, hand, entity.position());
			}
			if (!level.isClientSide()) {
				setDown(player, ship, entity);
			}
			return InteractionResult.SUCCESS;
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			ShipLook look = ShipLook.DEFAULT;
			for (ShipTier tier : ShipTier.values()) {
				look = look.withTier(tier);
				ItemStack stack = new ItemStack(ITEM);
				stack.set(LOOK, look);
				output.accept(stack);
			}
		});
	}

	private static void setDown(net.minecraft.world.entity.player.Player player, Ship ship, Entity who) {
		if (!ship.crew().allows(player)) {
			Ship.say(player, "not_yours");
		} else if (!ship.land(who)) {
			Ship.say(player, "no_land");
		}
	}

	/** The ship whose book this player has open. */
	private static @Nullable Ship open(ServerPlayer player) {
		return player.containerMenu instanceof ShipMenu menu && menu.ship != null && menu.stillValid(player) && !player.isSpectator() ? menu.ship : null;
	}

	/** Only the owner chooses the crew. Someone new has to be in the game, so that the name is a real one. */
	static void enlist(ServerPlayer owner, Ship ship, UUID who) {
		if (!ship.crew().isOwner(owner)) {
			return;
		}
		ServerPlayer there = owner.level().getServer().getPlayerList().getPlayer(who);
		if (there != null || ship.crew().has(who)) {
			ship.setCrew(ship.crew().toggle(new Crew.Mate(who, there == null ? "" : there.getPlainTextName())));
		}
	}

	private static void touch(ServerPlayer player, ShipPayloads.Touch touch) {
		if (player.isSpectator() || !player.isAlive() || !(player.level().getEntity(touch.ship()) instanceof Ship ship) || player.getVehicle() == ship
			|| ship.distanceFromHull(player.getEyePosition()) > player.entityInteractionRange() + 1.5) {
			return;
		}
		if (touch.hit()) {
			player.attack(ship);
		} else {
			ship.interact(player, InteractionHand.MAIN_HAND, ship.position());
		}
	}

	/** Takes the materials and brings the ship up a level. What it carries stays where it is. */
	static boolean upgrade(ServerPlayer player, Ship ship) {
		ShipTier next = ship.tier().next();
		if (next == null) {
			return false;
		}
		ShipLook before = ship.look();
		if (!player.isCreative()) {
			for (CartTier.Cost cost : next.costs) {
				if (cost.owned(player) < cost.count()) {
					return false;
				}
			}
		}
		ship.setLook(before.withTier(next));
		if (!ship.launches(ship.position(), ship.getYRot())) {
			// The longer hull would stand in the bank.
			ship.setLook(before);
			Ship.say(player, "no_room");
			return false;
		}
		if (!player.isCreative()) {
			next.costs.forEach(cost -> cost.take(player));
		}
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, ship.getX(), ship.getY() + 1, ship.getZ(), 40, next.beam / 2, 0.6, next.beam / 2, 0);
		ship.playSound(SoundEvents.SMITHING_TABLE_USE, 1, 0.9f);
		// The new level has more slots, so the book opens anew.
		ship.openCustomInventoryScreen(player);
		return true;
	}

	/** Puts a ship into the world. */
	public static @Nullable Ship spawn(ServerLevel level, Vec3 pos, float yaw, ShipLook look) {
		Ship ship = SHIP.create(level, EntitySpawnReason.EVENT);
		if (ship == null) {
			return null;
		}
		ship.setLook(look);
		ship.snapTo(pos.x, pos.y, pos.z, yaw, 0);
		return level.addFreshEntity(ship) ? ship : null;
	}
}
