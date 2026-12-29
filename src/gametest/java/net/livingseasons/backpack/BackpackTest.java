package net.livingseasons.backpack;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.backpack.PackPayloads.Ask;
import net.livingseasons.client.backpack.PackScreen;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.Bot;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static net.livingseasons.test.DragonTest.on;

/** Backpacks: LS_ONLY=BackpackTest. LS_PART=acts (the default) checks them, LS_PART=looks takes pictures, LS_SCENES picks from row|armor|wings|pages. */
public class BackpackTest implements FabricClientGameTest {
	private static final int Y = 191;
	private static final String PART = System.getenv().getOrDefault("LS_PART", "acts");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", "row|armor|wings|pages");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000", "weather clear", "season set summer",
				"forceload add -32 -32 32 32"}) {
				server.runCommand(c);
			}
			on(server, p -> {
				for (BlockPos b : BlockPos.betweenClosed(-24, Y - 4, -24, 24, Y + 10, 24)) {
					p.level().setBlock(b, (b.getY() < Y ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
				}
				p.teleportTo(0.5, Y, 0.5);
				p.getInventory().clearContent();
				return 0;
			});
			context.waitTicks(20);
			if (PART.equals("looks")) {
				looks(context, server);
			} else {
				crafting(server);
				wearing(context, server);
				climbing(context, server);
				powers(context, server);
				dying(context, server);
			}
		}
	}

	private static ItemStack pack(PackTier tier) {
		return new ItemStack(Backpacks.ITEMS.get(tier));
	}

	private static int inside(ItemStack pack, Item item) {
		return pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static void fill(ServerPlayer p, ItemStack... stacks) {
		p.getInventory().clearContent();
		for (ItemStack stack : stacks) {
			p.getInventory().add(stack);
		}
	}

	private static ItemStack craft(ServerPlayer p, int wide, ItemStack... in) {
		CraftingInput input = CraftingInput.of(wide, in.length / wide, List.of(in));
		return p.level().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, p.level()).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	private static void ask(ClientGameTestContext context, PackPayloads.Do what) {
		context.runOnClient(mc -> ClientPlayNetworking.send(what));
		context.waitTicks(3);
	}

	private static void crafting(TestServerContext server) {
		on(server, p -> {
			ItemStack l = new ItemStack(Items.LEATHER), s = new ItemStack(Items.STRING), w = new ItemStack(Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE));
			ItemStack made = craft(p, 3, s, w, s, l, new ItemStack(Items.CHEST), l, l, l, l);
			check(Backpacks.tier(made) == PackTier.TRAVELER, "leather, string, wool and a chest make the first one: " + made);
			check(Backpacks.insert(made, new ItemStack(Items.DIAMOND, 7)).isEmpty() && inside(made, Items.DIAMOND) == 7, "things go in");
			ItemStack red = craft(p, 2, made, new ItemStack(Items.DYE.pick(net.minecraft.world.item.DyeColor.RED)));
			check(red.has(DataComponents.DYED_COLOR) && inside(red, Items.DIAMOND) == 7, "it can be dyed and keeps what is in it");
			check(Backpacks.insert(made, pack(PackTier.ROYAL)).getCount() == 1 && !Backpacks.fits(new ItemStack(Items.SHULKER_BOX)), "no backpack in a backpack");
			ItemStack left = Backpacks.insert(made, new ItemStack(Items.DIRT, 64));
			for (int i = 1; i < PackTier.TRAVELER.slots; i++) {
				left = Backpacks.insert(made, new ItemStack(Items.DIRT, 64));
			}
			check(left.getCount() == 64 && inside(made, Items.DIRT) == (PackTier.TRAVELER.slots - 1) * 64, "what does not fit comes back");
			return 0;
		});
	}

	// --- Wearing it ---

	private static void wearing(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			ItemStack first = pack(PackTier.TRAVELER);
			Backpacks.insert(first, new ItemStack(Items.APPLE, 3));
			p.setItemInHand(InteractionHand.MAIN_HAND, first);
			p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
			return 0;
		});
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(5);
		on(server, p -> {
			check(Backpacks.tier(p.getMainHandItem()) == null && inside(Backpacks.worn(p), Items.APPLE) == 3 && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "a click puts it on, over the armor");
			return 0;
		});
		check(context.computeOnClient(mc -> Backpacks.look(mc.player) != null && Backpacks.look(mc.player).tier() == PackTier.TRAVELER), "the client sees it");
		context.getInput().pressKey(InputConstants.KEY_N);
		context.waitForScreen(PackScreen.class);
		on(server, p -> {
			p.getInventory().setItem(9, new ItemStack(Items.STONE, 40));
			p.getInventory().setItem(10, new ItemStack(Items.SHULKER_BOX));
			p.getInventory().setItem(11, new ItemStack(Items.APPLE, 5));
			for (int i = 0; i < 3; i++) {
				p.containerMenu.clicked(PackTier.TRAVELER.slots + i, 0, ContainerInput.QUICK_MOVE, p);
			}
			check(inside(Backpacks.worn(p), Items.STONE) == 40 && inside(Backpacks.worn(p), Items.APPLE) == 8 && p.getInventory().countItem(Items.SHULKER_BOX) == 1, "things go in by hand, a shulker box does not");
			// Spread them, so that there is something to sort.
			p.containerMenu.clicked(0, 1, ContainerInput.PICKUP, p);
			p.containerMenu.clicked(5, 0, ContainerInput.PICKUP, p);
			return 0;
		});
		context.waitTicks(3);
		context.takeScreenshot("backpack_load_first");
		ask(context, PackPayloads.Do.of(Ask.SORT));
		on(server, p -> {
			check(p.containerMenu.getSlot(0).getItem().is(Items.STONE) && p.containerMenu.getSlot(1).getItem().getCount() == 8 && p.containerMenu.getSlot(2).getItem().isEmpty(), "sorted");
			// It goes while the page is open: nothing may be there twice.
			var menu = p.containerMenu;
			ItemStack worn = Backpacks.worn(p);
			Backpacks.wear(p, ItemStack.EMPTY);
			check(!menu.stillValid(p), "no backpack, no page");
			menu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
			check(p.getInventory().countItem(Items.STONE) == 0 && inside(worn, Items.STONE) == 40, "nothing can be taken out any more");
			Backpacks.wear(p, worn);
			return 0;
		});
		context.waitTicks(5);
		context.setScreen(() -> null);
		context.waitTicks(3);
		// The button in the inventory.
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitTicks(5);
		context.takeScreenshot("backpack_button");
		context.setScreen(() -> null);
		ask(context, PackPayloads.Do.of(Ask.OPEN));
		context.waitForScreen(PackScreen.class);
		ask(context, PackPayloads.Do.of(Ask.TAKE_OFF));
		on(server, p -> {
			check(Backpacks.worn(p).isEmpty() && p.getInventory().countItem(Backpacks.ITEMS.get(PackTier.TRAVELER)) == 1 && !(p.containerMenu instanceof PackMenu), "it comes off");
			return 0;
		});
		check(context.computeOnClient(mc -> Backpacks.look(mc.player) == null), "the client sees that too");
	}

	// --- Up to the top ---

	private static void climbing(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			ItemStack first = pack(PackTier.TRAVELER);
			Backpacks.insert(first, new ItemStack(Items.SPONGE, 9));
			Backpacks.wear(p, first);
			return 0;
		});
		ask(context, PackPayloads.Do.of(Ask.OPEN));
		context.waitForScreen(PackScreen.class);
		step(context, server, PackTier.IRONBOUND, false);
		on(server, p -> {
			fill(p, new ItemStack(Items.IRON_BLOCK, 3), new ItemStack(Items.LEATHER, 20), new ItemStack(Items.CHEST));
			return 0;
		});
		step(context, server, PackTier.ROYAL, false);
		step(context, server, PackTier.IRONBOUND, true);
		on(server, p -> {
			check(p.getInventory().countItem(Items.IRON_BLOCK) == 1 && p.getInventory().countItem(Items.LEATHER) == 12 && p.getInventory().countItem(Items.CHEST) == 0, "it takes what it says");
			fill(p, new ItemStack(Items.GOLD_BLOCK, 2), new ItemStack(Items.DIAMOND, 6), new ItemStack(Items.LEATHER, 12));
			return 0;
		});
		step(context, server, PackTier.ROYAL, true);
		on(server, p -> {
			fill(p, new ItemStack(Items.NETHERITE_INGOT, 2), new ItemStack(Items.BLAZE_ROD, 8), new ItemStack(Items.LEATHER, 16));
			return 0;
		});
		step(context, server, PackTier.BLACKFORGED, true);
		on(server, p -> {
			fill(p, new ItemStack(DragonArmor.SCALE, 8), new ItemStack(DragonArmor.glue(), 2), new ItemStack(Items.LEATHER, 16));
			p.setExperienceLevels(200);
			p.level().setBlock(new BlockPos(2, Y, 2), DragonArmor.FORGE.defaultBlockState(), 3);
			return 0;
		});
		step(context, server, PackTier.DRAGONSCALE, false); // knows nothing of dragons yet
		on(server, p -> {
			Skills.set(p, Dragoncraft.learned(Skills.data(p)).withPassed(Skill.DRAGONCRAFT, 5).withXp(Skill.DRAGONCRAFT, Leveling.totalXpFor(95)));
			p.level().setBlock(new BlockPos(2, Y, 2), Blocks.AIR.defaultBlockState(), 3);
			return 0;
		});
		step(context, server, PackTier.DRAGONSCALE, false); // no forge
		on(server, p -> {
			p.level().setBlock(new BlockPos(2, Y, 2), DragonArmor.FORGE.defaultBlockState(), 3);
			return 0;
		});
		step(context, server, PackTier.DRAGONSCALE, true);
		on(server, p -> {
			check(p.experienceLevel < 200 && p.getInventory().countItem(DragonArmor.SCALE) < 8, "levels and scales are paid: " + p.experienceLevel);
			fill(p, new ItemStack(DragonArmor.ELDER_SCALE, 16), new ItemStack(DragonArmor.glue(), 64));
			return 0;
		});
		step(context, server, PackTier.ELDER, false); // not all seven yet
		ask(context, PackPayloads.Do.of(Ask.SEW, DragonKind.TIDE));
		on(server, p -> {
			check(scales(p).size() == 0, "no scales, nothing to sew on");
			for (DragonKind kind : DragonKind.values()) {
				p.getInventory().add(new ItemStack(DragonArmor.SCALES.get(kind), 8));
			}
			p.setExperienceLevels(300);
			return 0;
		});
		for (DragonKind kind : DragonKind.values()) {
			ask(context, PackPayloads.Do.of(Ask.SEW, kind));
			ask(context, PackPayloads.Do.of(Ask.SEW, kind));
		}
		ask(context, PackPayloads.Do.of(Ask.TURN, DragonKind.VOID));
		on(server, p -> {
			check(scales(p).whole() && !scales(p).works(DragonKind.VOID) && scales(p).works(DragonKind.SOUL), "all seven are on it, and one rests");
			check(Deeds.count(p, "backpack_scale") == 7, "each only once: " + Deeds.count(p, "backpack_scale"));
			return 0;
		});
		step(context, server, PackTier.ELDER, true);
		on(server, p -> {
			check(scales(p).whole() && Deeds.count(p, "max/backpack") == 6 && p.getInventory().countItem(DragonArmor.ELDER_SCALE) < 16, "it is the best there is, and keeps its scales");
			p.containerMenu.getSlot(107).set(new ItemStack(Items.BRICK, 3));
			check(p.containerMenu.getSlot(108).container == p.getInventory() && inside(Backpacks.worn(p), Items.BRICK) == 3, "the last of 108 slots holds something too");
			return 0;
		});
		check(context.computeOnClient(mc -> Backpacks.look(mc.player).tier() == PackTier.ELDER && Backpacks.look(mc.player).scales().whole()), "and looks like it");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	private static PackScales scales(ServerPlayer p) {
		return Backpacks.worn(p).getOrDefault(Backpacks.SCALES, PackScales.NONE);
	}

	private static void step(ClientGameTestContext context, TestServerContext server, PackTier to, boolean works) {
		ask(context, new PackPayloads.Do(Ask.UPGRADE, to.level()));
		context.waitTicks(3);
		on(server, p -> {
			PackTier now = Backpacks.tier(Backpacks.worn(p));
			check((now == to) == works && inside(Backpacks.worn(p), Items.SPONGE) == 9, to + (works ? " is made, with all that was in it" : " can't be made yet"));
			check(p.containerMenu instanceof PackMenu menu && menu.size == now.slots, "its page is open, with " + now.slots + " slots");
			return 0;
		});
	}

	// --- What it does ---

	private static void powers(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(30)).forEach(ItemEntity::discard);
			p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
			p.teleportTo(p.level(), 0.5, Y, 0.5, Set.of(), 0, 0, true);
			ItemStack pack = pack(PackTier.DRAGONSCALE);
			pack.set(Backpacks.SCALES, new PackScales(127, 0));
			Backpacks.wear(p, pack);
			Mob front = zombie(p, 4), back = zombie(p, -4);
			DamageSource a = p.damageSources().mobAttack(front), b = p.damageSources().mobAttack(back);
			check(Math.abs(PackPowers.soften(p, a, 10) - 8.8f) < 0.01 && Math.abs(PackPowers.soften(p, b, 10) - 7.6f) < 0.01, "it guards, and twice as well from behind");
			check(Math.abs(PackPowers.soften(p, p.damageSources().fellOutOfWorld(), 10) - 10) < 0.01, "not against the void");
			check(Math.abs(PackPowers.soften(p, p.damageSources().lava(), 10) - 4.4f) < 0.01, "fire hurts half as much");
			front.discard();
			back.discard();
			check(Math.abs(PackPowers.feels(p, -1) + 0.5f) < 0.01 && Math.abs(PackPowers.feels(p, 1) - 0.5f) < 0.01, "ember warms and frost cools");
			// A full inventory, something to eat, something to mend and something on the ground.
			p.getInventory().clearContent();
			for (int i = 0; i < 36; i++) {
				p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
			}
			ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
			pick.setDamageValue(100);
			Backpacks.insert(pack, pick);
			Backpacks.insert(pack, new ItemStack(Items.GOLDEN_APPLE));
			Backpacks.insert(pack, new ItemStack(Items.ROTTEN_FLESH, 2));
			Backpacks.insert(pack, new ItemStack(Items.MUSHROOM_STEW));
			p.getFoodData().setFoodLevel(12);
			ItemEntity far = new ItemEntity(p.level(), 4.5, Y + 0.2, 0.5, new ItemStack(Items.PRISMARINE_SHARD, 5));
			far.setNoPickUpDelay();
			p.level().addFreshEntity(far);
			return 0;
		});
		context.waitTicks(210);
		on(server, p -> {
			ItemStack pack = Backpacks.worn(p);
			check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED) / p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) - 1.11) < 0.005 && p.getAttributeValue(Attributes.STEP_HEIGHT) > 1
				&& p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) > 0.29 && p.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER) == 1, "faster, up whole blocks and hard to push, but falls hurt: " + p.getAttributeValue(Attributes.MOVEMENT_SPEED));
			check(inside(pack, Items.PRISMARINE_SHARD) == 5, "what lies around comes along, and into the backpack when there is no room; free slot " + p.getInventory().getFreeSlot() + ", in it " + pack.get(DataComponents.CONTAINER).nonEmptyItemCopyStream().toList());
			check(inside(pack, Items.MUSHROOM_STEW) == 0 && inside(pack, Items.BOWL) == 1 && inside(pack, Items.GOLDEN_APPLE) == 1 && inside(pack, Items.ROTTEN_FLESH) == 2 && p.getFoodData().getFoodLevel() >= 17,
				"plain food is eaten, the bowl stays: " + p.getFoodData().getFoodLevel());
			int damage = pack.get(DataComponents.CONTAINER).nonEmptyItemCopyStream().filter(s -> s.is(Items.IRON_PICKAXE)).findFirst().orElseThrow().getDamageValue();
			check(damage < 100, "gear in it is mended: " + damage);
			p.getInventory().clearContent();
			// Under water.
			for (BlockPos b : BlockPos.betweenClosed(-2, Y, -2, 2, Y + 4, 2)) {
				p.level().setBlock(b, Blocks.WATER.defaultBlockState(), 2);
			}
			p.setAirSupply(200);
			return 0;
		});
		context.waitTicks(40);
		on(server, p -> {
			check(p.getAirSupply() >= 185 && p.getAirSupply() < 200, "breath lasts longer: " + p.getAirSupply());
			for (BlockPos b : BlockPos.betweenClosed(-6, Y, -6, 6, Y + 5, 6)) {
				p.level().setBlock(b, Blocks.AIR.defaultBlockState(), 2);
			}
			return 0;
		});
	}

	private static Mob zombie(ServerPlayer p, double z) {
		Mob mob = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
		mob.snapTo(p.getX(), p.getY(), p.getZ() + z, 0, 0);
		return mob;
	}

	// --- Dying, leaving, and other players ---

	private static void dying(ClientGameTestContext context, TestServerContext server) {
		Bot anna = on(server, p -> {
			p.setGameMode(GameType.CREATIVE);
			Bot bot = Bot.join(p.level().getServer(), "Anna");
			ServerPlayer a = bot.player();
			a.teleportTo(8.5, Y, 8.5);
			ItemStack pack = pack(PackTier.ROYAL);
			Backpacks.insert(pack, new ItemStack(Items.DIAMOND, 11));
			Backpacks.wear(a, pack);
			return bot;
		});
		context.waitTicks(10);
		check(context.computeOnClient(mc -> mc.level.players().stream().anyMatch(o -> o != mc.player && Backpacks.look(o) != null && Backpacks.look(o).tier() == PackTier.ROYAL)), "others see it");
		on(server, p -> {
			anna.leave();
			return 0;
		});
		context.waitTicks(5);
		on(server, p -> {
			anna.join(p.level().getServer());
			return 0;
		});
		context.waitTicks(5);
		on(server, p -> {
			ServerPlayer a = anna.player();
			check(inside(Backpacks.worn(a), Items.DIAMOND) == 11 && Backpacks.look(a) != null, "it is there again after leaving the game");
			a.hurtServer(a.level(), a.damageSources().fellOutOfWorld(), 10000);
			return 0;
		});
		context.waitTicks(3);
		on(server, p -> {
			List<ItemEntity> lying = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(30), i -> Backpacks.tier(i.getItem()) != null);
			check(lying.size() == 1 && inside(lying.getFirst().getItem(), Items.DIAMOND) == 11, "whoever dies loses it there, with all that is in it: " + lying);
			lying.forEach(ItemEntity::discard);
			anna.respawn();
			check(Backpacks.worn(anna.player()).isEmpty(), "and has it no more");
			ItemStack pack = pack(PackTier.DRAGONSCALE);
			pack.set(Backpacks.SCALES, PackScales.NONE.with(DragonKind.SOUL));
			Backpacks.insert(pack, new ItemStack(Items.DIAMOND, 12));
			Backpacks.wear(anna.player(), pack);
			anna.player().hurtServer(anna.player().level(), anna.player().damageSources().fellOutOfWorld(), 10000);
			return 0;
		});
		context.waitTicks(3);
		on(server, p -> {
			anna.respawn();
			return 0;
		});
		context.waitTicks(5);
		on(server, p -> {
			check(inside(Backpacks.worn(anna.player()), Items.DIAMOND) == 12 && Backpacks.look(anna.player()) != null
				&& p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(60), i -> Backpacks.tier(i.getItem()) != null).isEmpty(), "with scales of a soul dragon it stays, and only once");
			anna.leave();
			return 0;
		});
	}

	// --- Pictures ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(5);
			mc.options.fov().set(30);
		});
		List<Bot> bots = new ArrayList<>();
		if (SCENES.contains("row") || SCENES.contains("armor") || SCENES.contains("wings")) {
			on(server, p -> {
				p.setGameMode(GameType.SPECTATOR);
				for (PackTier tier : PackTier.values()) {
					Bot bot = Bot.join(p.level().getServer(), List.of("Anna", "Bert", "Cleo", "Dora", "Emil", "Finn").get(tier.ordinal()));
					ServerPlayer a = bot.player();
					a.getInventory().clearContent();
					a.teleportTo(a.level(), 3.75 - tier.ordinal() * 1.5, Y, 0.5, Set.of(), 0, 0, true);
					ItemStack pack = pack(tier);
					if (tier.scaled()) {
						pack.set(Backpacks.SCALES, new PackScales(127, 0));
					}
					Backpacks.wear(a, pack);
					bots.add(bot);
				}
				return 0;
			});
		}
		for (String scene : new String[]{"row", "armor", "wings"}) {
			if (!SCENES.contains(scene)) {
				continue;
			}
			on(server, p -> {
				for (Bot bot : bots) {
					dress(bot.player(), scene);
				}
				return 0;
			});
			shot(context, server, scene + "_behind", 0.0, 1.6, -9, 0, 5);
			shot(context, server, scene + "_side", -7.6, 2.2, -4.2, -62, 7);
			shot(context, server, scene + "_front", 0.0, 1.6, 10, 180, 5);
			for (int i = 0; i < 6; i++) {
				shot(context, server, scene + "_close_" + PackTier.of(i).id, 3.75 - i * 1.5 + 1.7, 1.75, -2.6, 30, 11);
			}
		}
		on(server, p -> {
			bots.forEach(Bot::leave);
			return 0;
		});
		if (SCENES.contains("pages")) {
			pages(context, server);
		}
	}

	private static void dress(ServerPlayer a, String scene) {
		// Gifts of advancements end up in their hands.
		a.getInventory().clearContent();
		Item[] gear = {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4 && !scene.equals("row"); i++) {
			ItemStack stack = new ItemStack(gear[i]);
			if (scene.equals("wings")) {
				for (int n = 0; n < 3; n++) {
					DragonArmor.apply(stack, Work.SCALES, null);
				}
				if (i == 1) {
					DragonArmor.apply(stack, Work.WINGS, null);
				}
			}
			a.setItemSlot(slots[i], stack);
		}
	}

	private static void shot(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, float yaw, float pitch) {
		on(server, p -> {
			p.teleportTo(p.level(), x, Y + y - 1.62, z, Set.of(), yaw, pitch, true);
			return 0;
		});
		context.waitTicks(12);
		context.runOnClient(mc -> mc.level.players().stream().filter(a -> a != mc.player).forEach(a -> {
			a.setYRot(0);
			a.setYHeadRot(0);
			a.setYBodyRot(0);
		}));
		DragonTest.clear(context, "backpack_" + name);
	}

	private static void pages(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> mc.options.fov().set(70));
		on(server, p -> {
			p.setGameMode(GameType.SURVIVAL);
			p.teleportTo(p.level(), 0.5, Y, 0.5, Set.of(), 0, 0, true);
			p.setExperienceLevels(60);
			Skills.set(p, Dragoncraft.learned(Skills.data(p)).withPassed(Skill.DRAGONCRAFT, 5).withXp(Skill.DRAGONCRAFT, Leveling.totalXpFor(95)));
			p.level().setBlock(new BlockPos(2, Y, 2), DragonArmor.FORGE.defaultBlockState(), 3);
			return 0;
		});
		for (PackTier tier : PackTier.values()) {
			for (int kinds : tier == PackTier.DRAGONSCALE ? new int[]{0b10110, 127} : new int[]{tier.scaled() ? 127 : 0}) {
				on(server, p -> {
					ItemStack pack = pack(tier);
					pack.set(Backpacks.SCALES, new PackScales(kinds, 0));
					Backpacks.insert(pack, new ItemStack(Items.BREAD, 12));
					Backpacks.insert(pack, new ItemStack(Items.TORCH, 48));
					Backpacks.insert(pack, new ItemStack(Items.DIAMOND_PICKAXE));
					fill(p, new ItemStack(Items.IRON_BLOCK, 4), new ItemStack(Items.LEATHER, 24), new ItemStack(Items.GOLD_BLOCK, 2), new ItemStack(DragonArmor.SCALES.get(DragonKind.TIDE), 6), new ItemStack(DragonArmor.glue(), 6));
					Backpacks.wear(p, pack);
					return 0;
				});
				ask(context, PackPayloads.Do.of(Ask.OPEN));
				context.waitForScreen(PackScreen.class);
				context.runOnClient(mc -> mc.gui.toastManager().clear());
				context.waitTicks(3);
				String name = "backpack_page_" + tier.id + (kinds == 127 && tier == PackTier.DRAGONSCALE ? "_whole" : "");
				context.takeScreenshot(name + "_load");
				int[] at = context.computeOnClient(mc -> new int[]{Math.max(24, (mc.getWindow().getGuiScaledWidth() - (tier.slots > PackMenu.PAGE ? PackMenu.SECOND + 196 : 196)) / 2), (mc.getWindow().getGuiScaledHeight() - 232) / 2, (int) mc.getWindow().getGuiScale()});
				click(context, (at[0] - 10) * at[2], (at[1] + 50) * at[2]);
				context.getInput().setCursorPos((at[0] + 98) * at[2], (at[1] + 191) * at[2]);
				context.waitTicks(4);
				context.runOnClient(mc -> mc.gui.toastManager().clear());
				context.waitTicks(1);
				context.takeScreenshot(name + "_workshop");
				context.setScreen(() -> null);
				context.waitTicks(35);
			}
		}
	}

	private static void click(ClientGameTestContext context, double x, double y) {
		context.getInput().setCursorPos(x, y);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void check(boolean ok, String what) {
		System.out.println("[BackpackTest] " + (ok ? "ok: " : "FAILED: ") + what);
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
