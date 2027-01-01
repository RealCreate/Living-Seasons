package net.livingseasons.dragonfight;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.carving.Carving;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndSpikeFeature;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The End portal that asks for skills, and the whole dragon fight up to the second dragon, on Minecraft's island and on
 * YUNG's. LS_PART picks gate, plain or yungs, and LS_STEP=attacks or win only that step of the fight.
 */
public class DragonFightTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private static final String STEP = System.getenv("LS_STEP");
	private static final AABB ISLAND = new AABB(-120, 0, -120, 120, 200, 120);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.runOnClient(client -> {
			client.options.renderDistance().set(8);
			client.options.gamma().set(1.0);
		});
		context.getInput().resizeWindow(1280, 720);
		if ("gate".matches(PART)) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				gate(context, sp.getServer());
			}
		}
		for (String part : new String[]{"plain", "yungs"}) {
			if (!part.matches(PART)) {
				continue;
			}
			try (TestSingleplayerContext sp = world(context, part.equals("yungs"))) {
				fight(context, sp.getServer(), part);
			} finally {
				context.runOnClient(client -> WorldSettings.pick(null));
			}
		}
		log("all passed");
	}

	private static TestSingleplayerContext world(ClientGameTestContext context, boolean island) {
		context.runOnClient(client -> {
			WorldSettings settings = new WorldSettings();
			settings.setYungsStructures(island);
			WorldSettings.pick(settings);
		});
		return context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create();
	}

	// --- The portal ---

	private static void gate(ClientGameTestContext context, TestServerContext server) {
		int y = 150;
		for (String c : new String[]{"gamerule advance_time false", "gamerule spawn_mobs false", "time set noon", "weather clear", "difficulty peaceful",
			"fill -8 " + (y - 1) + " -8 8 " + (y - 1) + " 8 stone_bricks", "gamemode survival @p", "tp @p 0.5 " + y + " -4.5 0 35"}) {
			server.runCommand(c);
		}
		List<BlockPos> frames = frames(y);
		on(server, p -> {
			for (BlockPos f : frames) {
				Direction in = f.getX() == -2 ? Direction.EAST : f.getX() == 2 ? Direction.WEST : f.getZ() == -2 ? Direction.SOUTH : Direction.NORTH;
				p.level().setBlockAndUpdate(f, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(EndPortalFrameBlock.FACING, in));
			}
			Skills.set(p, levels(23, 12, 25, 8));
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ENDER_EYE, 16));
			return 0;
		});
		context.waitTicks(200); // until the name of the biome is gone
		on(server, p -> {
			frames.forEach(f -> place(p, f));
			return 0;
		});
		context.waitTicks(15);
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		picture(context, "portal_refused", 0);
		check(on(server, p -> p.getMainHandItem().getCount()) == 5, "The refused eye must stay in the hand, and only that one");
		check(server.computeOnServer(s -> count(s.overworld(), frames.getFirst(), Blocks.END_PORTAL)) == 0, "The portal must stay dark");
		on(server, p -> {
			Skills.set(p, levels(30, 30, 25, 19));
			place(p, frames.getLast());
			check(p.getMainHandItem().getCount() == 5, "One missing level must be enough to refuse");
			Skills.set(p, levels(30, 30, 25, 20));
			place(p, frames.getLast());
			return 0;
		});
		check(server.computeOnServer(s -> count(s.overworld(), frames.getFirst(), Blocks.END_PORTAL)) == 9, "Whoever has the levels must light the portal");
		log("gate: passed");
	}

	private static List<BlockPos> frames(int y) {
		List<BlockPos> out = new java.util.ArrayList<>();
		for (int i = -1; i <= 1; i++) {
			out.add(new BlockPos(i, y, -2));
			out.add(new BlockPos(-2, y, i));
			out.add(new BlockPos(2, y, i));
			out.add(new BlockPos(i, y, 2));
		}
		return out;
	}

	private static void place(ServerPlayer p, BlockPos frame) {
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(frame), Direction.UP, frame, false));
	}

	// --- The fight ---

	private static void fight(ClientGameTestContext context, TestServerContext server, String part) {
		for (String c : new String[]{"gamerule spawn_mobs false", "difficulty normal", "gamemode survival @a", "gamerule keep_inventory true",
			"attribute @p max_health base set 1000", "effect give @a instant_health 1 20 true"}) {
			server.runCommand(c);
		}
		on(server, p -> {
			Skills.set(p, levels(45, 40, 25, 20));
			return 0;
		});
		if (part.equals("yungs")) {
			tp(server, 0, 12, 180);
			wait(context, server, s -> s.getLevel(Level.END).getEntitiesOfClass(EndCrystal.class, ISLAND).size() >= 4, 120);
		} else {
			tp(server, 30, 0, 90);
		}
		wait(context, server, s -> dragon(s) != null, 150);
		tp(server, 25, 0, 90);
		context.waitTicks(110);
		int crystals = server.computeOnServer(s -> dragon(s).getDragonFight().aliveCrystals());
		check(crystals == 10, crystals + " crystals at the start");
		marks(context, 10, 10);
		server.runOnServer(s -> check(DragonFights.state(dragon(s)).rank == 0, "The first dragon must have no rank"));
		if (STEP != null) { // only this step of the fight
			server.runOnServer(s -> blow(s, 20, player(s).damageSources().playerAttack(player(s))));
			if (STEP.equals("attacks")) {
				attacks(context, server, part);
			} else {
				show(context, server, part);
				win(context, server, part, 0);
				again(context, server, part);
			}
			log(part + ": " + STEP + " passed");
			return;
		}

		// A blow on a warded dragon, then what a crystal takes.
		float warded = server.computeOnServer(s -> blow(s, 20, player(s).damageSources().playerAttack(player(s))));
		server.runOnServer(s -> {
			EndCrystal c = pillarCrystals(s).getFirst();
			ServerPlayer p = player(s);
			check(!c.hasAttached(DragonFights.BLOWS), "Something else hit the crystal: " + c.getAttached(DragonFights.BLOWS));
			for (int i = 1; i < DragonFights.crystalBlows(1); i++) {
				c.hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
				check(!c.isRemoved(), "A crystal must hold blow " + i);
				c.hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
				check(!c.isRemoved(), "A second arrow in the same moment must not count");
				c.setAttached(lastBlow(), 0L);
			}
			c.hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
			check(c.isRemoved(), "The crystal must break at last");
		});
		context.waitTicks(20);
		marks(context, 9, 10);
		look(context, server);
		picture(context, server, part + "_warded", 20, false);
		// The others at once, as if creative.
		server.runOnServer(s -> {
			DragonState state = DragonFights.state(dragon(s));
			for (EndCrystal c : pillarCrystals(s)) {
				state.broken.add(c.blockPosition());
				c.discard();
			}
		});
		context.waitTicks(105);
		check(server.computeOnServer(s -> dragon(s).getDragonFight().aliveCrystals()) == 0, "Crystals are left");
		float open = server.computeOnServer(s -> blow(s, 20, player(s).damageSources().playerAttack(player(s))));
		float unskilled = server.computeOnServer(s -> {
			Skills.set(player(s), SkillData.EMPTY);
			float f = blow(s, 20, player(s).damageSources().playerAttack(player(s)));
			Skills.set(player(s), levels(45, 40, 25, 20));
			return f;
		});
		float mace = server.computeOnServer(s -> blow(s, 5000, player(s).damageSources().playerAttack(player(s))));
		float group = server.computeOnServer(s -> {
			DragonFights.state(dragon(s)).group = 4;
			return blow(s, 20, player(s).damageSources().playerAttack(player(s)));
		});
		log(part + ": a blow of 20 at the head takes " + open + ", warded " + warded + ", without skill " + unskilled + ", in a group of 4 " + group + "; one of 5000 takes " + mace);
		check(Math.abs(warded * 4 - open) < 0.05 && Math.abs(unskilled * 45 / (0.2 * 45 + 0.8) - open) < 0.1 && mace == DragonFights.MOST_PER_BLOW, "Wrong damage");
		check(Math.abs(open / group - 13 / 4f) < 0.05, "A group of four must meet a dragon more than three times as tough");
		double hit = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			DragonState state = DragonFights.state(dragon(s));
			state.group = 1;
			float one = DragonFights.modifyDamage(p, p.damageSources().mobAttack(dragon(s)), 10);
			state.group = 4;
			float four = DragonFights.modifyDamage(p, p.damageSources().mobAttack(dragon(s)), 10);
			log("a hit of 10 is " + one + " alone and " + four + " in a group of four");
			return (double) four / one;
		});
		// What is left of its hits for someone in full netherite with Protection IV.
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var protection = s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION);
			net.minecraft.world.item.Item[] suit = {Items.NETHERITE_BOOTS, Items.NETHERITE_LEGGINGS, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_HELMET};
			net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS,
				net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD};
			for (int i = 0; i < 4; i++) {
				ItemStack piece = new ItemStack(suit[i]);
				piece.enchant(protection, 4);
				p.setItemSlot(slots[i], piece);
			}
			DragonFights.state(dragon(s)).group = 1;
		});
		context.waitTicks(25);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			var end = s.getLevel(Level.END);
			var strike = p.damageSources().source(DragonAttacks.VOID_STRIKE, dragon(s));
			for (var harm : List.of(p.damageSources().mobAttack(dragon(s)), strike)) {
				p.damageCooldownTime = 0;
				p.setHealth(1000);
				p.hurtServer(end, harm, harm == strike ? 9 : 10);
				log((harm == strike ? "a void strike" : "a bite") + " takes " + (1000 - p.getHealth()) + " in netherite with Protection IV");
			}
			p.damageCooldownTime = 0;
			for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
				p.setItemSlot(slot, ItemStack.EMPTY);
			}
		});
		check(hit > 1.2, "The dragon must hit a group harder");

		attacks(context, server, part);

		// Stages: crystals and phantoms come, and it heals only to where the stage began.
		for (int stage = 1; stage <= 2; stage++) {
			int now = stage;
			server.runOnServer(s -> dragon(s).setHealth(DragonFights.stageTop(dragon(s), now) - 1));
			context.waitTicks(3);
			server.runOnServer(s -> {
				DragonState state = DragonFights.state(dragon(s));
				check(state.stage == now, "Stage " + state.stage + " instead of " + now);
				int back = dragon(s).getDragonFight().aliveCrystals();
				check(back == (now == 1 ? 3 : 7), back + " crystals in stage " + now + ": 3 come back first, then 4 more");
				int phantoms = s.getLevel(Level.END).getEntitiesOfClass(Phantom.class, ISLAND).size();
				check(phantoms >= 2, phantoms + " phantoms in stage " + now);
				dragon(s).setHealth(200);
			});
			look(context, server);
			picture(context, server, part + "_stage_" + stage, 25, false);
			check(server.computeOnServer(s -> dragon(s).getHealth()) <= 200f * (3 - stage) / 3 + 0.01, "It healed past its stage");
		}
		// Let it do what it wants for a while, to see that nothing breaks.
		server.runCommand("effect give @a instant_health 1 20 true");
		float least = 1000;
		for (int i = 0; i < 6; i++) {
			context.waitTicks(100);
			least = Math.min(least, server.computeOnServer(s -> player(s).getHealth()));
			look(context, server);
			if (i % 2 == 1) {
				picture(context, server, part + "_free_" + i, 0, false);
			}
		}
		log(part + ": left with " + least + " of 1000 health, no armor, standing still for 30 seconds in the last stage");
		check(least < 990, "The dragon did nothing for 30 seconds");

		win(context, server, part, 0);
		again(context, server, part);
		log(part + ": passed");
	}

	private static void attacks(ClientGameTestContext context, TestServerContext server, String part) {
		tp(server, 22, 0, 90);
		context.waitTicks(20);
		server.runCommand("item replace entity @p weapon.mainhand with netherite_sword");
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 90 35");
		picture(context, server, part + "_strike", 14, true, s -> {
			quiet(s);
			aside(s);
			DragonAttacks.strike(dragon(s), player(s), 30, 0);
		});
		context.waitTicks(50);
		tp(server, 22, 0, 90);
		context.waitTicks(20);
		// Standing still in a void strike hurts, stepping out does not.
		for (boolean step : new boolean[]{false, true}) {
			server.runOnServer(s -> {
				quiet(s);
				aside(s);
				player(s).setHealth(1000);
				DragonAttacks.strike(dragon(s), player(s), 30, 0);
			});
			if (step) {
				tp(server, 28, 0, 90);
			}
			context.waitTicks(40);
			float lost = server.computeOnServer(s -> 1000 - player(s).getHealth());
			log("void strike " + (step ? "avoided: " : "taken: ") + lost);
			check(step ? lost < 1 : lost > 5, "Wrong damage by a void strike: " + lost);
			tp(server, 22, 0, 90);
			context.waitTicks(20);
		}
		// Perched, with a gust on its way.
		server.runOnServer(s -> {
			EnderDragon d = dragon(s);
			int top = s.getLevel(Level.END).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
			d.snapTo(0.5, top, 0.5, 90, 0);
			d.setDeltaMovement(Vec3.ZERO);
			d.getPhaseManager().setPhase(EnderDragonPhase.SITTING_SCANNING);
			quiet(s);
		});
		tp(server, 15, 0, 90);
		context.waitTicks(10);
		server.runOnServer(s -> {
			quiet(s);
			player(s).setHealth(1000);
			DragonAttacks.gust(dragon(s));
		});
		context.waitTicks(35);
		float lost = server.computeOnServer(s -> 1000 - player(s).getHealth());
		log("gust taken: " + lost);
		check(lost > 3, "The gust did not reach the player");
		tp(server, 19, 0, 90);
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 90 15");
		picture(context, server, part + "_gust", 13, true, s -> {
			quiet(s);
			dragon(s).getPhaseManager().setPhase(EnderDragonPhase.SITTING_SCANNING);
			DragonAttacks.gust(dragon(s));
		});
		server.runOnServer(s -> {
			dragon(s).getPhaseManager().setPhase(EnderDragonPhase.TAKEOFF);
			DragonAttacks.volley(dragon(s), player(s), 5);
		});
		context.waitTicks(40);
	}

	/** The dragon calls its crystals back, over the middle of the island. */
	private static void show(ClientGameTestContext context, TestServerContext server, String part) {
		server.runCommand("item replace entity @p weapon.mainhand with netherite_sword");
		tp(server, 25, 0, 90);
		server.runOnServer(s -> {
			DragonState state = DragonFights.state(dragon(s));
			for (EndCrystal c : pillarCrystals(s)) {
				state.broken.add(c.blockPosition());
				c.discard();
			}
			dragon(s).setHealth(DragonFights.stageTop(dragon(s), 1) - 1);
		});
		context.waitTicks(3);
		picture(context, server, part + "_called", 6, false, s -> {
			quiet(s);
			EnderDragon d = dragon(s);
			d.setHealth(DragonFights.stageTop(d, 2) - 1);
			before(s);
		});
		// The same with night vision, for a look at the whole place.
		server.runCommand("effect give @a night_vision 60 0 true");
		picture(context, server, part + "_called_bright", 6, false);
		server.runCommand("effect clear @a night_vision");
	}

	/** Kills it as a player would in the end, and looks at what is left. */
	private static void win(ClientGameTestContext context, TestServerContext server, String part, int before) {
		server.runCommand("clear @a");
		server.runOnServer(s -> dragon(s).setHealth(0));
		context.waitTicks(60);
		picture(context, server, part + "_dying_" + before, 0, false);
		// It counts as gone at once, but falls apart for ten seconds first.
		wait(context, server, s -> s.getLevel(Level.END).getEntitiesOfClass(EnderDragon.class, ISLAND).isEmpty(), 30);
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel end = s.getLevel(Level.END);
			check(DragonFights.wins(end) == before + 1, DragonFights.wins(end) + " wins counted");
			int runes = player(s).getInventory().countItem(Carving.GREATER);
			check(runes >= 2, runes + " greater runes for the winner");
			int scales = player(s).getInventory().countItem(net.livingseasons.dragonarmor.DragonArmor.SCALE);
			check(scales >= 6 && scales <= 10, scales + " dragon scales for the winner, who must be paid once");
			int wings = player(s).getInventory().countItem(net.livingseasons.dragonarmor.DragonArmor.WINGS);
			check(before > 0 || wings == 1, wings + " wings for the first win");
			log("win " + (before + 1) + ": " + scales + " scales, " + wings + " wings");
			check(middle(end, Blocks.DRAGON_EGG) == 1, middle(end, Blocks.DRAGON_EGG) + " eggs for win " + (before + 1));
			end.getServer().getCommands().performPrefixedCommand(s.createCommandSourceStack(), "execute in the_end run fill -1 40 -1 1 130 1 air replace dragon_egg");
			check(end.getEntitiesOfClass(Phantom.class, ISLAND).isEmpty(), "Its phantoms are left");
			check(middle(end, Blocks.END_PORTAL) > 0, "The way home is closed");
		});
	}

	/** Four crystals call the next dragon, which is stronger. */
	private static void again(ClientGameTestContext context, TestServerContext server, String part) {
		tp(server, 25, 0, 90);
		context.waitTicks(40);
		BlockPos portal = server.computeOnServer(s -> {
			ServerLevel end = s.getLevel(Level.END);
			for (BlockPos p : BlockPos.betweenClosed(-3, 40, -3, 3, 110, 3)) {
				if (end.getBlockState(p).is(Blocks.END_PORTAL)) {
					return new BlockPos(0, p.getY(), 0);
				}
			}
			throw new AssertionError("no portal");
		});
		for (int[] side : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
			server.runCommand("execute in the_end run summon end_crystal " + (side[0] + 0.5) + " " + (portal.getY() + 1) + " " + (side[1] + 0.5));
		}
		server.runOnServer(s -> s.getLevel(Level.END).getDragonFight().tryRespawn());
		wait(context, server, s -> dragon(s) != null, 90);
		context.waitTicks(30);
		server.runOnServer(s -> {
			DragonState state = DragonFights.state(dragon(s));
			check(state.rank == 1 && state.stage == 0 && dragon(s).getHealth() > 190, "The second dragon has rank " + state.rank + ", stage " + state.stage);
		});
		picture(context, server, part + "_second", 6, false, s -> {
			quiet(s);
			before(s);
		});
		server.runOnServer(s -> blow(s, 20, player(s).damageSources().playerAttack(player(s))));
		win(context, server, part, 1);
	}

	// --- Helpers ---

	/** The bar has a mark for each crystal, dark when it is broken. */
	private static void marks(ClientGameTestContext context, int alive, int total) {
		context.runOnClient(mc -> {
			var bars = ((net.livingseasons.client.mixin.BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().values();
			check(bars.size() == 1, bars.size() + " bars");
			var bar = bars.iterator().next();
			check("ender_dragon".equals(net.livingseasons.client.bars.BossBars.look(bar.getName())), "the bar of the dragon is not ours");
			var told = net.livingseasons.client.bars.BossBars.helpers(bar.getId());
			check(told != null && told.groups().contains(new net.livingseasons.bars.BarPayload.Group(net.livingseasons.bars.Helper.CRYSTAL.ordinal(), alive, total)), "marks of the crystals: " + told);
		});
	}

	private static net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> lastBlow() {
		return DragonFights.LAST_BLOW;
	}

	/** Its own attacks wait, so that only the one under test happens. */
	private static void quiet(MinecraftServer s) {
		DragonState state = DragonFights.state(dragon(s));
		state.nextStrike = state.nextGust = state.nextVolley = state.nextCharge = 400;
	}

	/** The dragon hovers right before the player, who looks up at it. */
	private static void before(MinecraftServer s) {
		EnderDragon d = dragon(s);
		ServerPlayer p = player(s);
		d.snapTo(p.getX() - 17, p.getY() + 7, p.getZ() + 2, 90, 0);
		d.setDeltaMovement(Vec3.ZERO);
		d.getPhaseManager().setPhase(EnderDragonPhase.HOVERING);
		p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 90, -14, true);
	}

	/** The dragon hovers far from the player, and no old breath lies around. */
	private static void aside(MinecraftServer s) {
		EnderDragon d = dragon(s);
		d.snapTo(-50, 100, 20, 90, 0);
		d.setDeltaMovement(Vec3.ZERO);
		d.getPhaseManager().setPhase(EnderDragonPhase.HOVERING);
		s.getLevel(Level.END).getEntitiesOfClass(net.minecraft.world.entity.AreaEffectCloud.class, ISLAND).forEach(net.minecraft.world.entity.Entity::discard);
	}

	/** The health that a blow at the head takes. */
	private static float blow(MinecraftServer s, float damage, net.minecraft.world.damagesource.DamageSource source) {
		EnderDragon d = dragon(s);
		d.setHealth(200);
		d.damageCooldownTime = 0;
		d.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
		// Without the bonus of a weapon: the hand is empty.
		d.hurt((ServerLevel) d.level(), d.head, source, damage);
		float lost = 200 - d.getHealth();
		d.setHealth(200);
		return lost;
	}

	private static List<EndCrystal> pillarCrystals(MinecraftServer s) {
		ServerLevel end = s.getLevel(Level.END);
		return EndSpikeFeature.getSpikesForLevel(end).stream().flatMap(p -> end.getEntitiesOfClass(EndCrystal.class,
			new AABB(p.getCenterX() - 2, 0, p.getCenterZ() - 2, p.getCenterX() + 3, 200, p.getCenterZ() + 3)).stream()).toList();
	}

	private static EnderDragon dragon(MinecraftServer s) {
		List<? extends EnderDragon> all = s.getLevel(Level.END).getDragons();
		return all.isEmpty() || all.getFirst().isRemoved() ? null : all.getFirst();
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	/** On the ground of the island. */
	private static void tp(TestServerContext server, int x, int z, int yaw) {
		int y = server.computeOnServer(s -> {
			ServerLevel end = s.getLevel(Level.END);
			end.getChunk(x >> 4, z >> 4);
			return end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		});
		server.runCommand("execute in the_end run tp @a " + x + ".5 " + y + " " + z + ".5 " + yaw + " 0");
	}

	/** Turns the player to the dragon. */
	private static void look(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ facing entity @e[type=ender_dragon,limit=1]");
		context.waitTicks(2);
	}

	private static int count(ServerLevel level, BlockPos at, Block block) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-6, -12, -6), at.offset(6, 6, 6))) {
			n += level.getBlockState(p).is(block) ? 1 : 0;
		}
		return n;
	}

	/** How many of these stand in the middle of the island, at any height. */
	private static int middle(ServerLevel level, Block block) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(-6, 40, -6, 6, 130, 6)) {
			n += level.getBlockState(p).is(block) ? 1 : 0;
		}
		return n;
	}

	private static SkillData levels(int strength, int toughness, int exploration, int enchanting) {
		SkillData data = SkillData.EMPTY;
		Skill[] skills = {Skill.SWORDS, Skill.TOUGHNESS, Skill.EXPLORATION, Skill.ENCHANTING};
		int[] levels = {strength, toughness, exploration, enchanting};
		for (int i = 0; i < 4; i++) {
			data = data.withPassed(skills[i], 4).withXp(skills[i], Leveling.totalXpFor(levels[i]));
		}
		return data;
	}

	/** With the ten hearts of a normal player, seen from behind if asked. */
	private static void picture(ClientGameTestContext context, TestServerContext server, String name, int after, boolean behind) {
		picture(context, server, name, after, behind, s -> {
		});
	}

	private static void picture(ClientGameTestContext context, TestServerContext server, String name, int after, boolean behind, java.util.function.Consumer<MinecraftServer> scene) {
		server.runCommand("effect give @a resistance 6 5 true");
		server.runCommand("attribute @p max_health base set 20");
		context.waitTicks(35); // until the hearts have settled
		server.runOnServer(scene::accept);
		context.runOnClient(mc -> mc.options.setCameraType(behind ? net.minecraft.client.CameraType.THIRD_PERSON_BACK : net.minecraft.client.CameraType.FIRST_PERSON));
		picture(context, name, after);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		server.runCommand("effect clear @a resistance");
		server.runCommand("attribute @p max_health base set 1000");
		server.runOnServer(s -> player(s).setHealth(1000));
	}

	private static void picture(ClientGameTestContext context, String name, int after) {
		context.waitTicks(after);
		context.runOnClient(mc -> {
			mc.gui.toastManager().clear();
			mc.gui.hud.getChat().clearMessages(true);
		});
		context.takeScreenshot(TestScreenshotOptions.of("dragon_" + name).withSize(1280, 720));
	}

	private static void wait(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> until, int seconds) {
		TestCompat.waitFor(context, server, until::test, 20 * seconds);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(player(s)));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[DragonFight] " + message);
		}
	}

	private static void log(String s) {
		System.out.println("[DragonFight] " + s);
	}
}
