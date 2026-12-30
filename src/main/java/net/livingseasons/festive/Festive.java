package net.livingseasons.festive;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.VillagerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Wreaths and strings of lights, and what the people of home villages do with them in winter. */
public final class Festive {
	public static final EntityType<Wreath> WREATH = entity("wreath", EntityType.Builder.<Wreath>of(Wreath::new, MobCategory.MISC).sized(0.8f, 0.8f).clientTrackingRange(6));
	public static final EntityType<LightString> LIGHTS = entity("light_string", EntityType.Builder.<LightString>of(LightString::new, MobCategory.MISC).sized(0.26f, 0.26f).clientTrackingRange(8));
	public static final Item WREATH_ITEM = item("wreath", p -> new WreathItem(false, p));
	public static final Item BOW_WREATH_ITEM = item("bow_wreath", p -> new WreathItem(true, p));
	public static final Item WARM_ITEM = item("warm_lights", p -> new LightsItem(false, p));
	public static final Item COLORED_ITEM = item("colored_lights", p -> new LightsItem(true, p));

	/** Doors of a dimension whose wreath a player has taken down. Nobody hangs another there until next winter. */
	private static final AttachmentType<List<BlockPos>> BARE = AttachmentRegistry.create(LivingSeasons.id("bare_doors"), b -> b.persistent(BlockPos.CODEC.listOf()));

	/** How far from someone's bed wreaths and lights please them. */
	private static final int AROUND = 12;
	private static final int WREATH_CHEER = 3, LIGHTS_CHEER = 5;

	private Festive() {
	}

	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> entity(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.noLootTable().updateInterval(Integer.MAX_VALUE).build(key));
	}

	private static Item item(String name, Function<Item.Properties, Item> made) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, made.apply(new Item.Properties().setId(key)));
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(WREATH_ITEM);
			output.accept(BOW_WREATH_ITEM);
			output.accept(WARM_ITEM);
			output.accept(COLORED_ITEM);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LightsItem.forget(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 8 == 0) {
				server.getPlayerList().getPlayers().forEach(LightsItem::tick);
			}
			if (server.getTickCount() % 200 == 57) {
				decorate(server);
			}
		});
	}

	/** Wreaths and lights please people in winter. */
	public static boolean isSeason() {
		return SeasonClock.season() == Season.WINTER;
	}

	static void leaves(ServerLevel level, Vec3 at) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_LEAVES.defaultBlockState()), at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0);
	}

	/** The wreath on one side of a block, or on any side if that is null. */
	static @Nullable Wreath wreath(Level level, BlockPos on, @Nullable Direction side) {
		return level.getEntitiesOfClass(Wreath.class, new AABB(on).inflate(0.5), w -> !w.isRemoved() && w.getPos().equals(on) && (side == null || w.side() == side)).stream().findFirst().orElse(null);
	}

	/** A player has hung something up. */
	static void hung(ServerPlayer player, String what, String kind, BlockPos at) {
		Deeds.event(player, "festive_" + what, kind, 1);
		HomeVillages.Residence lives = HomeVillages.of(player);
		BoundingBox land = lives == null || !isSeason() ? null : HomeVillages.land(player.level().getServer(), lives.town());
		if (land != null && player.level().dimension() == Level.OVERWORLD && at.getX() >= land.minX() - 8 && at.getX() <= land.maxX() + 8 && at.getZ() >= land.minZ() - 8 && at.getZ() <= land.maxZ() + 8) {
			Deeds.event(player, "festive_home", what, 1);
		}
	}

	// --- Home villages ---

	/** How much better someone of a home village feels in winter for what hangs around their bed. */
	public static int cheer(ServerLevel level, Villager v) {
		if (!isSeason()) {
			return 0;
		}
		BlockPos home = v.getBrain().getMemory(MemoryModuleType.HOME).filter(at -> at.dimension() == level.dimension()).map(GlobalPos::pos).orElse(v.blockPosition());
		AABB box = new AABB(home).inflate(AROUND, 8, AROUND);
		return (level.getEntitiesOfClass(Wreath.class, box).isEmpty() ? 0 : WREATH_CHEER) + (level.getEntitiesOfClass(LightString.class, box).isEmpty() ? 0 : LIGHTS_CHEER);
	}

	static void leaveBare(ServerLevel level, BlockPos door) {
		List<BlockPos> bare = new ArrayList<>(level.getAttachedOrElse(BARE, List.of()));
		bare.add(door.immutable());
		level.setAttached(BARE, bare);
	}

	/** On winter days, people of home villages who pass a house door hang a wreath on it. */
	private static void decorate(MinecraftServer server) {
		if (!isSeason()) {
			for (ServerLevel level : server.getAllLevels()) {
				if (level.hasAttached(BARE)) {
					level.removeAttached(BARE);
				}
			}
			return;
		}
		if (!VillagerConfig.INSTANCE.wreaths) {
			return;
		}
		for (String town : HomeVillages.all(server)) {
			if (HomeVillages.residents(server, town).isEmpty()) {
				continue;
			}
			int most = 2;
			for (Villager v : HomeVillages.people(server, town)) {
				if (most > 0 && !v.isBaby() && !v.isSleeping() && !v.isPassenger() && HomeVillages.isCitizen(v) && hang((ServerLevel) v.level(), v)) {
					most--;
					HomeVillages.residents(server, town).forEach(p -> Deeds.event(p, "festive_village", "wreath", 1));
				}
			}
		}
	}

	private static boolean hang(ServerLevel level, Villager v) {
		for (BlockPos at : BlockPos.betweenClosed(v.blockPosition().offset(-3, -1, -3), v.blockPosition().offset(3, 2, 3))) {
			BlockState state = level.getBlockState(at);
			if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER) {
				continue;
			}
			BlockPos door = at.immutable();
			Direction side = outside(level, door, state);
			if (side == null || !Towns.inHouse(level, door) || wreath(level, door, null) != null || level.getAttachedOrElse(BARE, List.of()).contains(door)) {
				continue;
			}
			Wreath wreath = new Wreath(level, door, side, Math.floorMod(door.hashCode(), 3) != 0, true);
			level.addFreshEntity(wreath);
			wreath.playSound(SoundEvents.AZALEA_LEAVES.placeSound().orElseThrow(), 1, 1);
			v.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY(1.2), v.getZ(), 4, 0.3, 0.3, 0.3, 0);
			return true;
		}
		return false;
	}

	/** The side of a closed door that looks to the open sky, or null for doors inside. */
	private static @Nullable Direction outside(ServerLevel level, BlockPos door, BlockState state) {
		Direction in = state.getValue(DoorBlock.FACING);
		for (Direction side : new Direction[]{in.getOpposite(), in}) {
			for (int i = 1; i <= 3; i++) {
				BlockPos next = door.relative(side, i);
				if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty()) {
					break;
				}
				if (level.canSeeSky(next)) {
					return side;
				}
			}
		}
		return null;
	}
}
