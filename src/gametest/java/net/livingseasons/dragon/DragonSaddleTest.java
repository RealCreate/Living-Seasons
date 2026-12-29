package net.livingseasons.dragon;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.band.Ally;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Role;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.Bot;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static net.livingseasons.test.DragonTest.on;

/** The saddles made for dragons: LS_ONLY=DragonSaddleTest. LS_PART=acts (the default) checks them, LS_PART=looks takes pictures, LS_SCENES picks from each|fit|colors|pair|ride, and LS_GROWTH=1 to 3 is the size of the dragon for the pair. */
public class DragonSaddleTest implements FabricClientGameTest {
	private static final int Y = 191;
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", "each|colors|pair|ride");
	private static final String PART = System.getenv().getOrDefault("LS_PART", "acts");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000", "weather clear", "season set summer",
				"forceload add -48 -48 48 64"}) {
				server.runCommand(c);
			}
			on(server, p -> {
				for (BlockPos b : BlockPos.betweenClosed(-40, Y - 4, -40, 40, Y + 14, 60)) {
					p.level().setBlock(b, (b.getY() < Y ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
				}
				p.teleportTo(0.5, Y, 0.5);
				Skills.set(p, DragonTest.skilled());
				p.getInventory().clearContent();
				return 0;
			});
			context.waitTicks(20);
			if (PART.equals("looks")) {
				looks(context, server);
			} else {
				crafting(server);
				acts(context, server);
				friend(context, server);
			}
		}
	}

	private static Dragon make(ServerPlayer p, DragonKind kind, float growth, double x, double z, float yaw) {
		Dragon d = Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
		d.setKind(kind);
		d.snapTo(x, Y, z, yaw, 0);
		d.setGrowth(growth);
		d.tame(p);
		p.level().addFreshEntity(d);
		return d;
	}

	private static ItemStack saddle(DragonSaddle.Look look) {
		return new ItemStack(DragonSaddle.ITEMS.get(look));
	}

	private static ItemStack item(String name) {
		return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name)));
	}

	// --- Recipes ---

	private static ItemStack craft(ServerPlayer p, int wide, ItemStack... in) {
		CraftingInput input = CraftingInput.of(wide, in.length / wide, List.of(in));
		return p.level().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, p.level()).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	private static void crafting(TestServerContext server) {
		on(server, p -> {
			ItemStack l = new ItemStack(Items.LEATHER), w = item("white_wool"), c = new ItemStack(Items.CHEST), s = new ItemStack(net.livingseasons.dragonarmor.DragonArmor.SCALE);
			ItemStack first = craft(p, 3, l, w, l, c, new ItemStack(Items.SADDLE), c, s, l, s);
			check(DragonSaddle.look(first) == DragonSaddle.Look.TRAVELER, "a saddle, chests and scales make the first one");
			ItemStack red = craft(p, 2, first, item("red_dye"));
			check(red.has(DataComponents.DYED_COLOR), "it can be dyed");
			red.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 7))));
			ItemStack last = red;
			for (Object[] turn : new Object[][]{{Items.IRON_BLOCK, DragonSaddle.Look.NORTHERN}, {Items.GOLD_BLOCK, DragonSaddle.Look.ROYAL}, {net.livingseasons.dragonarmor.DragonArmor.glue(), DragonSaddle.Look.VOIDFORGED}, {Items.LEATHER, DragonSaddle.Look.TRAVELER}}) {
				last = craft(p, 2, last, new ItemStack((net.minecraft.world.item.Item) turn[0]));
				check(DragonSaddle.look(last) == turn[1] && red.get(DataComponents.DYED_COLOR).equals(last.get(DataComponents.DYED_COLOR))
					&& red.get(DataComponents.CONTAINER).equals(last.get(DataComponents.CONTAINER)), turn[1] + ": keeps its color and what is in the bags");
			}
			check(!DragonSaddle.fits(first) && !DragonSaddle.fits(new ItemStack(Items.SHULKER_BOX)) && DragonSaddle.fits(l), "the bags take no other bags");
			return 0;
		});
	}

	// --- On a dragon ---

	private static void acts(ClientGameTestContext context, TestServerContext server) {
		Dragon d = on(server, p -> {
			Dragon small = make(p, DragonKind.TIDE, 0.5f, -14, 10, 0);
			ItemStack traveler = saddle(DragonSaddle.Look.TRAVELER);
			p.setItemInHand(InteractionHand.MAIN_HAND, traveler);
			small.interact(p, InteractionHand.MAIN_HAND, small.position());
			check(!small.hasDragonSaddle() && p.getMainHandItem() == traveler, "a young one can't wear it");
			small.discard();
			Dragon big = make(p, DragonKind.EMBER, 1.4f, 0.5, 7, 0);
			big.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			check(!big.opensBags(p), "a plain saddle has no bags");
			big.interact(p, InteractionHand.MAIN_HAND, big.position());
			check(big.hasDragonSaddle() && big.isSaddled() && p.getInventory().countItem(Items.SADDLE) == 1 && p.getInventory().countItem(DragonSaddle.ITEMS.get(DragonSaddle.Look.TRAVELER)) == 0,
				"it goes on, and the old saddle comes back");
			p.getInventory().clearContent();
			Bands.join(p, Role.WREN, null);
			return big;
		});
		context.waitTicks(60);
		on(server, p -> {
			d.setOrderedToSit(false);
			d.snapTo(p.getX(), Y, p.getZ() + 4, 0, 0);
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			check(!p.level().getEntitiesOfClass(Ally.class, p.getBoundingBox().inflate(16)).isEmpty(), "Wren is here");
			d.interact(p, InteractionHand.MAIN_HAND, d.position());
			check(p.getVehicle() == d && d.getPassengers().size() == 2 && d.getPassengers().get(1) instanceof Ally && d.getControllingPassenger() == p, "a companion takes the second seat");
			check(d.getPassengerRidingPosition(d.getPassengers().get(1)).distanceTo(d.getPassengerRidingPosition(p)) > 0.6, "behind you and not in you");
			return 0;
		});
		context.waitTicks(15);
		// The inventory key, as a player presses it.
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitForScreen(ContainerScreen.class);
		on(server, p -> {
			p.getInventory().setItem(9, new ItemStack(Items.SPONGE, 5));
			p.getInventory().setItem(10, new ItemStack(Items.SHULKER_BOX));
			p.containerMenu.clicked(27, 0, ContainerInput.QUICK_MOVE, p);
			p.containerMenu.clicked(28, 0, ContainerInput.QUICK_MOVE, p);
			check(p.getInventory().countItem(Items.SPONGE) == 0 && p.getInventory().countItem(Items.SHULKER_BOX) == 1, "sponges go in, a shulker box does not: " + p.getInventory().countItem(Items.SPONGE) + ", " + p.getInventory().countItem(Items.SHULKER_BOX) + ", " + p.containerMenu.getClass() + inside(d));
			check(inside(d) == 5, "the saddle holds them at once");
			return 0;
		});
		context.waitTicks(5);
		context.takeScreenshot("saddle_bags_open");
		on(server, p -> {
			// It loses the saddle while the bags are open: nothing may be there twice.
			var menu = p.containerMenu;
			ItemStack worn = d.getItemBySlot(EquipmentSlot.SADDLE);
			d.setItemSlot(EquipmentSlot.SADDLE, ItemStack.EMPTY);
			check(!menu.stillValid(p), "no saddle, no bags");
			menu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
			check(p.getInventory().countItem(Items.SPONGE) == 0, "nothing can be taken out any more");
			d.setItemSlot(EquipmentSlot.SADDLE, worn);
			check(inside(d) == 5, "it is all still in the saddle");
			return 0;
		});
		context.waitTicks(5);
		context.setScreen(() -> null);
		on(server, p -> {
			p.closeContainer();
			p.stopRiding();
			return 0;
		});
		context.waitTicks(15);
		on(server, p -> {
			check(d.getPassengers().isEmpty(), "the companion gets off with you");
			d.setOrderedToSit(false);
			d.setNoAi(true);
			d.snapTo(0.5, Y, 7, 0, 0);
			d.setYBodyRot(0);
			d.setYHeadRot(0);
			// Beside the bags, looking at them.
			p.teleportTo(p.level(), 4.2, Y, 5.2, java.util.Set.of(), 0, 0, true);
			return 0;
		});
		context.waitTicks(30);
		on(server, p -> {
			float s = d.size();
			Vec3 way = new Vec3(0.5, Y + (1.69 - 0.25 + 0.75) * s, 7 - 0.6 * s).subtract(p.getEyePosition());
			p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
			return 0;
		});
		context.waitTicks(12);
		context.takeScreenshot("saddle_bags_card");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitForScreen(ContainerScreen.class);
		context.setScreen(() -> null);
		on(server, p -> {
			p.closeContainer();
			check(!p.isPassenger(), "a click on the bags opens them");
			// It falls, and comes back with all of it.
			DragonSoul soul = d.soul();
			ItemStack egg = new ItemStack(Dragons.EGG_ITEM);
			egg.set(Dragons.SOUL, soul);
			check(!DragonSaddle.fits(egg), "an egg with a dragon in it does not go into bags");
			var ops = p.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
			DragonSoul read = DragonSoul.CODEC.parse(ops, DragonSoul.CODEC.encodeStart(ops, soul).getOrThrow()).getOrThrow();
			check(read.equals(soul), "a soul is read as it was written");
			Dragon again = make(p, DragonKind.VOID, 0.1f, -12, 12, 0);
			again.take(read);
			check(again.hasDragonSaddle() && inside(again) == 5, "the saddle and its bags come back with the dragon");
			again.discard();
			// Shears take it off with everything in it, but not for others.
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
			d.interact(p, InteractionHand.MAIN_HAND, d.position());
			List<net.minecraft.world.entity.item.ItemEntity> lying = p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(d.blockPosition()).inflate(8), i -> DragonSaddle.look(i.getItem()) != null);
			check(!d.hasDragonSaddle() && lying.size() == 1 && lying.getFirst().getItem().get(DataComponents.CONTAINER).nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum() == 5, "shears take it off, with what is in it");
			check(Deeds.count(p, "dragon_saddle") == 1 && Deeds.count(p, "dragon_companion") == 1 && Deeds.count(p, "max/saddlebags") >= 1, "all of it counts");
			return 0;
		});
		context.waitTicks(5);
	}

	/** A friend on the second seat aims the breath. */
	private static void friend(ClientGameTestContext context, TestServerContext server) {
		Bot anna = on(server, p -> {
			clean(p);
			Bot bot = Bot.join(p.level().getServer(), "Anna");
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			p.teleportTo(0.5, Y, 0.5);
			bot.player().teleportTo(3.5, Y, 0.5);
			bot.player().getInventory().clearContent();
			Dragon d = make(p, DragonKind.SOUL, 1.4f, 0.5, 5, 0);
			d.setItemSlot(EquipmentSlot.SADDLE, saddle(DragonSaddle.Look.NORTHERN));
			d.interact(bot.player(), InteractionHand.MAIN_HAND, d.position());
			check(!bot.player().isPassenger() && !d.opensBags(bot.player()), "a friend can't take it or open the bags");
			d.interact(p, InteractionHand.MAIN_HAND, d.position());
			check(d.getPassengers().size() == 2, "the companion is on it");
			d.interact(bot.player(), InteractionHand.MAIN_HAND, d.position());
			check(d.getPassengers().size() == 2 && bot.player().getVehicle() == d && d.getControllingPassenger() == p, "and makes room for a friend");
			bot.player().setYRot(90);
			bot.player().setXRot(0);
			d.breatheFor(bot.player());
			check(d.isBreathing() && d.aim().distanceTo(bot.player().getLookAngle()) < 0.01 && Deeds.count(bot.player(), "together/gunner") == 1, "the friend aims the breath");
			return bot;
		});
		context.waitTicks(10);
		on(server, p -> {
			p.stopRiding();
			Dragon d = (Dragon) anna.player().getVehicle();
			check(d.aim().distanceTo(anna.player().getLookAngle()) < 0.01, "to the end");
			anna.leave();
			return 0;
		});
	}

	private static int inside(Dragon d) {
		return d.getItemBySlot(EquipmentSlot.SADDLE).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum();
	}

	// --- Pictures ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(6);
			mc.options.fov().set(38);
		});
		ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
		DragonKind[] kinds = {DragonKind.TIDE, DragonKind.FROST, DragonKind.SUN, DragonKind.VOID};
		for (DragonSaddle.Look look : SCENES.contains("each") ? DragonSaddle.Look.values() : new DragonSaddle.Look[0]) {
			on(server, p -> {
				clean(p);
				p.setGameMode(GameType.SPECTATOR);
				p.teleportTo(0.5, Y + 8, -10);
				Dragon d = make(p, kinds[look.ordinal()], 1.4f, 0.5, 0.5, 0);
				d.setItemSlot(EquipmentSlot.SADDLE, saddle(look));
				DragonTest.still(d, 0);
				return 0;
			});
			context.waitTicks(25);
			view(context, look.id + "_side", 75, 7, 4.6, -0.4);
			view(context, look.id + "_behind", 145, 7.5, 6, -0.5);
			view(context, look.id + "_front", 45, 8, 5.4, 0);
			view(context, look.id + "_whole", 60, 15, 6, 0);
			on(server, p -> {
				p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40)).forEach(d -> {
					d.snapTo(0.5, Y + 5, 0.5, 0, 0);
					d.setFlying(true);
				});
				return 0;
			});
			context.waitTicks(30);
			view(context, look.id + "_air", 130, 12, 6, 0);
		}
		if (SCENES.contains("fit")) {
			fit(context, server);
		}
		if (SCENES.contains("pair")) {
			pair(context, server, Float.parseFloat(System.getenv().getOrDefault("LS_GROWTH", "1.4")));
		}
		context.getInput().pressKey(o -> o.keyToggleGui);
		if (SCENES.contains("colors")) {
			// A row of colors.
			DragonTest.look = null;
			on(server, p -> {
				clean(p);
				DyeColor[] dyes = {DyeColor.LIME, DyeColor.ORANGE, DyeColor.WHITE, DyeColor.CYAN};
				for (DragonSaddle.Look look : DragonSaddle.Look.values()) {
					int i = look.ordinal();
					Dragon d = make(p, kinds[3 - i], 1, -9 + 6 * i, 6, 200);
					ItemStack saddle = DyedItemColor.applyDyes(saddle(look), List.of(dyes[i]));
					d.setItemSlot(EquipmentSlot.SADDLE, saddle);
					DragonTest.still(d, 235);
				}
				p.teleportTo(p.level(), 0, Y + 5.5, -11, java.util.Set.of(), 0, 15, true);
				return 0;
			});
			context.waitTicks(30);
			context.takeScreenshot("saddles_colors");
		}
		if (!SCENES.contains("ride")) {
			return;
		}
		// Two in the air.
		context.runOnClient(mc -> mc.options.fov().set(70));
		on(server, p -> {
			clean(p);
			p.setGameMode(GameType.SURVIVAL);
			p.teleportTo(0.5, Y, -3);
			Dragon d = make(p, DragonKind.TIDE, 1.4f, 0.5, 0.5, 0);
			d.setItemSlot(EquipmentSlot.SADDLE, saddle(DragonSaddle.Look.TRAVELER));
			Bands.join(p, Role.WREN, null);
			return 0;
		});
		for (int i = 0; i < 20 && on(server, p -> p.level().getEntitiesOfClass(Ally.class, p.getBoundingBox().inflate(14)).isEmpty()); i++) {
			context.waitTicks(20);
		}
		on(server, p -> {
			Dragon d = p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40)).getFirst();
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			d.interact(p, InteractionHand.MAIN_HAND, d.position());
			check(d.getPassengers().size() == 2, "two on it: " + d.getPassengers() + p.level().getEntitiesOfClass(Ally.class, p.getBoundingBox().inflate(30)));
			return 0;
		});
		context.waitTicks(10);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(10);
		context.takeScreenshot("saddle_two_ground");
		context.getInput().holdKeyFor(o -> o.keyJump, 30);
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(25);
		context.takeScreenshot("saddle_two_air");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		context.waitTicks(4);
		context.takeScreenshot("saddle_two_front");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		context.waitTicks(4);
		context.takeScreenshot("saddle_two_first");
		context.getInput().releaseKey(o -> o.keyUp);
	}

	/** Two riders seen from the side. */
	/** Whether a saddle keeps out of the way of the wings: folded, and at every part of a beat, on the smallest and the largest dragon that wears one. */
	private static void fit(ClientGameTestContext context, TestServerContext server) {
		DragonSaddle.Look[] looks = DragonSaddle.Look.values();
		for (int i = 0; i < 5; i++) {
			DragonSaddle.Look look = looks[i % 4];
			float growth = i == 4 ? 3 : i == 1 ? 1 : 1.4f;
			on(server, p -> {
				clean(p);
				p.setGameMode(GameType.SPECTATOR);
				p.teleportTo(0.5, Y + 8, -10);
				Dragon d = make(p, DragonKind.FROST, growth, 0.5, 0.5, 0);
				d.setItemSlot(EquipmentSlot.SADDLE, saddle(look));
				DragonTest.still(d, 0);
				return 0;
			});
			context.waitTicks(25);
			String name = "fit_" + look.id + (i == 4 ? "_ancient" : "");
			double far = i == 4 ? 1.6 : 1;
			view(context, name + "_side", 90, 9 * far, 3.4 * far, 0.2);
			view(context, name + "_top", 90, 0.6, 11 * far, 0.2);
			on(server, p -> {
				p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40)).forEach(d -> {
					d.snapTo(0.5, Y + 5, 0.5, 0, 0);
					d.setFlying(true);
				});
				return 0;
			});
			context.waitTicks(30);
			for (int beat = 0; beat < 5; beat++) {
				view(context, name + "_air" + beat, beat % 2 == 0 ? 90 : 150, 9 * far, 5.5 * far, 0.2);
				context.waitTicks(3);
			}
			view(context, name + "_airtop", 90, 0.6, 12 * far, 0.2);
		}
	}

	private static void pair(ClientGameTestContext context, TestServerContext server, float growth) {
		DragonTest.look = null;
		String name = "pair" + (growth == 1 ? "_young" : growth == 3 ? "_ancient" : "");
		double far = growth == 3 ? 1.5 : 1;
		Bot[] pilot = new Bot[1];
		on(server, p -> {
			clean(p);
			pilot[0] = Bot.join(p.level().getServer(), "Anna");
			ServerPlayer anna = pilot[0].player();
			Skills.set(anna, DragonTest.skilled());
			anna.teleportTo(0.5, Y, -3);
			p.setGameMode(GameType.SPECTATOR);
			Dragon d = make(anna, DragonKind.TIDE, growth, 0.5, 0.5, 0);
			d.setItemSlot(EquipmentSlot.SADDLE, saddle(DragonSaddle.Look.TRAVELER));
			DragonTest.still(d, 0);
			Bands.join(anna, Role.WREN, null);
			return 0;
		});
		for (int i = 0; i < 20 && on(server, p -> p.level().getEntitiesOfClass(Ally.class, pilot[0].player().getBoundingBox().inflate(14)).isEmpty()); i++) {
			on(server, p -> {
				pilot[0].player().setOnGround(true); // a bot does not feel the ground
				return 0;
			});
			context.waitTicks(20);
		}
		on(server, p -> {
			Dragon d = p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40)).getFirst();
			pilot[0].player().getInventory().clearContent();
			d.interact(pilot[0].player(), InteractionHand.MAIN_HAND, d.position());
			check(d.getPassengers().size() == 2, "Anna and Wren");
			return 0;
		});
		context.waitTicks(20);
		context.runOnClient(mc -> mc.options.fov().set(38));
		view(context, name + "_side", 80, 7.5 * far, 4.4 * far, -0.2);
		view(context, name + "_front", 40, 8 * far, 5.2 * far, 0);
		view(context, name + "_top", 90, 0.6 * far, 11 * far, 0.2);
		on(server, p -> {
			Dragon d = p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40)).getFirst();
			d.snapTo(0.5, Y + 5, 0.5, 0, 0);
			d.setFlying(true);
			return 0;
		});
		context.waitTicks(30);
		for (int beat = 0; beat < 4; beat++) {
			view(context, name + "_air" + beat, beat % 2 == 0 ? 90 : 140, 9 * far, 5 * far, 0);
			context.waitTicks(3);
		}
		on(server, p -> {
			pilot[0].leave();
			return 0;
		});
		DragonTest.look = null;
	}

	private static void view(ClientGameTestContext context, String name, double turn, double far, double high, double ahead) {
		DragonTest.look = new double[]{turn, far, high, 0, ahead};
		context.waitTicks(10);
		DragonTest.clear(context, "saddle_" + name);
	}

	private static void clean(ServerPlayer p) {
		p.stopRiding();
		p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(60)).forEach(Dragon::discard);
	}

	private static void check(boolean ok, String what) {
		System.out.println("[DragonSaddleTest] " + (ok ? "ok: " : "FAILED: ") + what);
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
