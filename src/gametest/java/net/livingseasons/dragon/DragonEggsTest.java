package net.livingseasons.dragon;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.LivingSeasons;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;

import static net.livingseasons.test.DragonTest.on;

/** The spawn eggs of our dragons, used with real clicks: LS_SMOKE=1 LS_ONLY=DragonEggsTest, about a minute. */
public class DragonEggsTest implements FabricClientGameTest {
	private static final int Y = 191;

	/** How far away a grown one appears. */
	private static void look(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			clear(p);
			return 0;
		});
		click(context, server, "tide", false);
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 5");
		context.waitTicks(10);
		context.takeScreenshot("dragon_eggs_one");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 4000", "weather clear", "forceload add -48 -48 48 48", "gamemode creative @p"}) {
				server.runCommand(c);
			}
			on(server, p -> {
				for (BlockPos b : BlockPos.betweenClosed(-40, Y - 1, -40, 40, Y + 20, 40)) {
					p.level().setBlock(b, (b.getY() < Y ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
				}
				return 0;
			});
			Object story = on(server, p -> ElderStory.state(p.level().getServer()));
			for (DragonKind kind : DragonKind.values()) {
				Dragon d = one(context, server, kind.getSerializedName(), false);
				on(server, p -> {
					check(d.kind() == kind && d.isGrown() && d.isOwnedBy(p) && d.isSaddled() && !d.isWild(), kind + ": grown, saddled and yours");
					check(d.getHealth() == d.getMaxHealth() && d.getMaxHealth() == 120, kind + ": full health");
					check(DragonSpawnEggItem.of(d).is(p.getMainHandItem().getItem()), kind + ": the pick key gives its egg");
					check(d.interact(p, InteractionHand.MAIN_HAND, d.position()).consumesAction(), kind + ": the egg works on a dragon");
					List<Dragon> small = p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(40), o -> o != d);
					check(small.size() == 1 && small.getFirst().growth() < 0.01f && small.getFirst().kind() == kind && small.getFirst().isOwnedBy(p), kind + ": a hatchling beside it");
					p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
					check(d.interact(p, InteractionHand.MAIN_HAND, d.position()).consumesAction() && p.getVehicle() == d, kind + ": carries you");
					p.stopRiding();
					return 0;
				});
				Dragon wild = one(context, server, kind.getSerializedName(), true);
				on(server, p -> {
					check(wild.kind() == kind && wild.isGrown() && wild.isFierce() && !wild.isTame(), kind + ": sneaking gives a wild one");
					return 0;
				});
			}
			look(context, server);
			Dragon elder = one(context, server, "elder", false);
			server.runCommand("tp @p 0.5 " + Y + " 0.5 0 -5");
			context.waitTicks(10);
			context.takeScreenshot("dragon_eggs_elder");
			on(server, p -> {
				check(elder instanceof ElderDragon && elder.isOwnedBy(p) && elder.isSaddled() && !elder.getBoundingBox().intersects(p.getBoundingBox()), "elder: tame, yours, and not around you");
				check(DragonSpawnEggItem.of(elder).is(p.getMainHandItem().getItem()), "elder: the pick key gives its egg");
				check(elder.interact(p, InteractionHand.MAIN_HAND, elder.position()) == net.minecraft.world.InteractionResult.PASS, "elder: its egg does nothing on a dragon");
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				elder.interact(p, InteractionHand.MAIN_HAND, elder.position());
				check(p.getVehicle() == elder, "elder: carries you");
				p.stopRiding();
				return 0;
			});
			context.waitTicks(40);
			on(server, p -> {
				check(elder.isAlive() && story.equals(ElderStory.state(p.level().getServer())), "elder: it stays, and the one of the world is untouched");
				clear(p);
				for (BlockPos b : BlockPos.betweenClosed(-30, Y, 4, 30, Y + 20, 5)) {
					p.level().setBlock(b, Blocks.STONE.defaultBlockState(), 2);
				}
				return 0;
			});
			Dragon beside = one(context, server, "elder", false);
			on(server, p -> {
				check(p.level().noCollision(beside), "elder: finds room beside a wall");
				clear(p);
				// In a tiny room there is no place for it.
				for (BlockPos b : BlockPos.betweenClosed(-30, Y, -30, 30, Y + 20, 30)) {
					p.level().setBlock(b, (Math.abs(b.getX()) < 2 && b.getZ() >= -1 && b.getZ() < 4 && b.getY() < Y + 3 ? Blocks.AIR : Blocks.STONE).defaultBlockState(), 2);
				}
				return 0;
			});
			click(context, server, "elder", false);
			check(on(server, DragonEggsTest::all).isEmpty(), "elder: not inside of walls");
			on(server, p -> {
				p.level().setBlock(new BlockPos(0, Y - 1, 2), Blocks.SPAWNER.defaultBlockState(), 3);
				return 0;
			});
			click(context, server, "frost", false);
			check(on(server, p -> all(p).isEmpty() && p.level().getBlockEntity(new BlockPos(0, Y - 1, 2)).saveWithoutMetadata(p.registryAccess()).toString().indexOf("livingseasons") < 0), "a spawner takes no dragon");
			tab(context);
		}
	}

	/** How the eggs look among those of the game. */
	private static void tab(ClientGameTestContext context) {
		context.setScreen(() -> null);
		context.runOnClient(mc -> mc.player.setXRot(0));
		context.getInput().resizeWindow(1200, 800);
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitForScreen(CreativeModeInventoryScreen.class);
		context.getInput().pressKey(o -> o.keyChat);
		context.waitTicks(5);
		context.getInput().typeChars("dragon spawn");
		context.waitTicks(10);
		context.takeScreenshot("dragon_eggs_tab");
	}

	private static Dragon one(ClientGameTestContext context, TestServerContext server, String name, boolean sneak) {
		on(server, p -> {
			clear(p);
			return 0;
		});
		click(context, server, name, sneak);
		List<Dragon> found = on(server, DragonEggsTest::all);
		check(found.size() == 1, name + (sneak ? ", sneaking" : "") + ": one click, one dragon, found " + found.size());
		return found.getFirst();
	}

	private static void click(ClientGameTestContext context, TestServerContext server, String name, boolean sneak) {
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 45");
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id(name + "_dragon_spawn_egg"))));
			return 0;
		});
		context.waitTicks(8);
		if (sneak) {
			context.getInput().holdKey(o -> o.keyShift);
			context.waitTicks(3);
		}
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(6);
		if (sneak) {
			context.getInput().releaseKey(o -> o.keyShift);
		}
	}

	private static List<Dragon> all(net.minecraft.server.level.ServerPlayer p) {
		return p.level().getEntitiesOfClass(Dragon.class, new AABB(p.blockPosition()).inflate(60, 90, 60));
	}

	private static void clear(net.minecraft.server.level.ServerPlayer p) {
		all(p).forEach(Dragon::discard);
	}

	private static void check(boolean ok, String what) {
		System.out.println("[DragonEggsTest] " + (ok ? "ok: " : "FAILED: ") + what);
		if (!ok) {
			throw new AssertionError(what);
		}
	}
}
