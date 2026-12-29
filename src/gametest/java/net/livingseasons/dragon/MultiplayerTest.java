package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.impl.attachment.AttachmentRegistryImpl;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.carving.Carving;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.story.Stories;
import net.livingseasons.story.Story;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.together.ServerRules;
import net.livingseasons.warband.Marauder;
import net.livingseasons.warband.Warbands;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Several players at once. LS_PART picks a part: rules, ride, cart, elder, end or army. */
public class MultiplayerTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	/** The end on YUNG's island. */
	private static final boolean YUNGS = System.getenv("LS_YUNGS") != null;
	private static final int Y = 150;
	private static Bot anna, ben, cara;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		ServerTickEvents.END_SERVER_TICK.register(server -> Bot.tickAll());
		if ("rules".matches(PART)) {
			context.runOnClient(mc -> rules());
		}
		if (!PART.equals("end")) {
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				TestServerContext server = sp.getServer();
				begin(context, server);
				if ("ride".matches(PART)) {
					ride(context, server);
				}
				if ("cart".matches(PART)) {
					cart(context, server);
				}
				if ("army".matches(PART)) {
					army(context, server);
				}
				if ("elder".matches(PART)) {
					elder(context, server);
				}
				goodbye(server);
			}
		}
		if ("end".matches(PART)) {
			// The flat world of the other parts has no fight.
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(8);
				WorldSettings settings = new WorldSettings();
				settings.setYungsStructures(YUNGS);
				WorldSettings.pick(settings);
			});
			try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
				begin(context, sp.getServer());
				end(context, sp.getServer());
				goodbye(sp.getServer());
			}
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(5);
				WorldSettings.pick(null);
			});
		}
		log("all passed");
	}

	private static void begin(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "difficulty normal", "gamemode survival @a", "time set noon",
			"gamerule keep_inventory true", "tp @p 0.5 " + Y + " 0.5", "fill -40 " + (Y - 1) + " -40 40 " + (Y - 1) + " 40 stone"}) {
			server.runCommand(c);
		}
		run(server, s -> {
			anna = Bot.join(s, "Anna");
			ben = Bot.join(s, "Ben");
			cara = Bot.join(s, "Cara");
			for (Bot bot : List.of(anna, ben, cara)) {
				bot.player().teleportTo(s.overworld(), 2.5, Y, 2.5, Set.of(), 0, 0, true);
			}
			check(s.getPlayerCount() == 4, "Four players, not " + s.getPlayerCount());
		});
		context.waitTicks(60);
	}

	private static void goodbye(TestServerContext server) {
		run(server, s -> List.of(anna, ben, cara).forEach(Bot::leave));
	}

	// --- Settings ---

	private static void rules() {
		SkillsConfig own = SkillsConfig.INSTANCE;
		float cost = SeasonsConfig.INSTANCE.runestoneCost;
		var gson = new com.google.gson.Gson();
		var seasons = new SeasonsConfig.Rules(cost + 2, 77, 88, false, true, true);
		ServerRules.follow("{\"seasons\":" + gson.toJson(seasons) + ",\"skills\":{\"maxPrestige\":2},\"runes\":" + gson.toJson(net.livingseasons.carving.RuneConfig.INSTANCE)
			+ ",\"dragons\":" + gson.toJson(net.livingseasons.dragonarmor.DragonConfig.INSTANCE) + ",\"bands\":" + gson.toJson(BandConfig.INSTANCE) + "}");
		check(SkillsConfig.INSTANCE.maxPrestige == 2 && SeasonsConfig.INSTANCE.bookTravelLevel == 77, "The rules of the server must count");
		SeasonsConfig.INSTANCE.save();
		check(SeasonsConfig.INSTANCE.bookTravelLevel == 77, "Saving must not end them");
		try {
			String file = java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("livingseasons.json"));
			check(!file.contains("77"), "They must not get into the player's own file");
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		ServerRules.follow("not json");
		ServerRules.leave();
		check(SkillsConfig.INSTANCE == own && SeasonsConfig.INSTANCE.runestoneCost == cost && SeasonsConfig.INSTANCE.bookTravelLevel != 77, "One's own rules must be back");
		log("rules: passed");
	}

	// --- Two on one dragon ---

	private static void ride(ClientGameTestContext context, TestServerContext server) {
		run(server, s -> {
			skilled(anna.player());
			Dragon d = Dragons.DRAGON.create(s.overworld(), EntitySpawnReason.COMMAND);
			d.snapTo(6, Y, 6, 0, 0);
			d.setGrowth(1);
			d.tame(anna.player());
			d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			s.overworld().addFreshEntity(d);
			d.mobInteract(ben.player(), InteractionHand.MAIN_HAND);
			check(!ben.player().isPassenger(), "Nobody may take the dragon of someone else");
			d.mobInteract(anna.player(), InteractionHand.MAIN_HAND);
			check(anna.player().getVehicle() == d, "Its owner must get on");
			d.mobInteract(ben.player(), InteractionHand.MAIN_HAND);
			check(ben.player().getVehicle() == d, "A friend must get on behind the owner");
			d.mobInteract(cara.player(), InteractionHand.MAIN_HAND);
			check(!cara.player().isPassenger(), "There are only two seats");
			check(d.getControllingPassenger() == anna.player(), "The owner steers");
			check(d.getPassengerRidingPosition(anna.player()).distanceTo(d.getPassengerRidingPosition(ben.player())) > 0.5, "They must not sit in each other");
			anna.player().stopRiding();
			check(ben.player().getVehicle() == d && d.getControllingPassenger() == null, "Whoever stays on alone must not steer it");
			d.mobInteract(cara.player(), InteractionHand.MAIN_HAND);
			check(!cara.player().isPassenger(), "Nobody gets on while the owner is off");
			Vec3 front = d.getPassengerRidingPosition(ben.player());
			d.mobInteract(anna.player(), InteractionHand.MAIN_HAND);
			check(d.getControllingPassenger() == anna.player() && d.getPassengerRidingPosition(anna.player()).distanceTo(front) < 0.01, "The owner takes the front seat again");
		});
		context.waitTicks(5);
		// Up, and then three moves of a fast flight in one tick.
		run(server, s -> anna.steer(anna.player().getVehicle().position().add(0, 9, 0)));
		context.waitTicks(25);
		run(server, s -> {
			check(Deeds.count(anna.player(), "together/pilot") > 0 && Deeds.count(ben.player(), "together/guest") > 0, "Flying together must count for both");
			Entity d = anna.player().getVehicle();
			Vec3 from = d.position();
			for (int i = 1; i <= 3; i++) {
				anna.steer(from.add(0, 0, 4.6 * i));
			}
			check(d.position().distanceTo(from) > 13, "The server must not hold back a fast dragon, it came only " + d.position().distanceTo(from));
			check(ben.player().getVehicle() == d, "The friend must still be on it");
		});
		context.waitTicks(3);
		run(server, s -> {
			Dragon d = (Dragon) anna.player().getVehicle();
			check(d.isFlying(), "It must fly");
			anna.leave();
			check(!d.isRemoved() && ben.player().getVehicle() == d, "The dragon must stay under the friend");
			anna.join(s);
			check(!anna.player().isPassenger() && anna.player().hasEffect(MobEffects.SLOW_FALLING), "Its owner must come back gliding, not falling");
			check(dragons(s).size() == 1, "One dragon, not " + dragons(s).size());
			check(d.getControllingPassenger() == null, "The friend alone must not steer it");
		});
		double high = compute(server, s -> dragons(s).getFirst().getY());
		context.waitTicks(40);
		run(server, s -> {
			Dragon d = dragons(s).getFirst();
			check(d.getY() < high - 2, "Without its owner it must come down");
			ben.leave();
			check(!d.isRemoved(), "A friend who leaves must not take the dragon along");
			ben.join(s);
			check(!ben.player().isPassenger() && dragons(s).size() == 1, "One dragon and nobody on it");
			d.mobInteract(anna.player(), InteractionHand.MAIN_HAND);
			check(anna.player().getVehicle() == d, "The owner gets on again");
			anna.leave();
			check(dragons(s).isEmpty(), "Its owner takes it along when nobody else sits on it");
			anna.join(s);
			check(anna.player().getVehicle() instanceof Dragon && dragons(s).size() == 1, "And comes back on it");
			anna.player().stopRiding();
			dragons(s).forEach(Entity::discard);
		});
		log("ride: passed");
	}

	private static List<Dragon> dragons(MinecraftServer s) {
		List<Dragon> out = new ArrayList<>();
		for (ServerLevel level : s.getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				if (e instanceof Dragon d && !d.isRemoved()) {
					out.add(d);
				}
			}
		}
		return out;
	}

	// --- A cart that many use ---

	private static void cart(ClientGameTestContext context, TestServerContext server) {
		run(server, s -> {
			Cart cart = Carts.spawn(s.overworld(), new Vec3(-10, Y, -10), 0, CartLook.DEFAULT.withTier(CartTier.GRAND_WAGON));
			check(anna.player().startRiding(cart) && ben.player().startRiding(cart) && cara.player().startRiding(cart), "Three must fit on a grand wagon");
			check(cart.getControllingPassenger() == anna.player(), "The first one drives");
		});
		context.waitTicks(5);
		for (int i = 0; i < 25; i++) {
			run(server, s -> anna.steer(anna.player().getVehicle().position().add(0, 0, 0.2)));
			context.waitTicks(2);
		}
		run(server, s -> {
			Cart cart = (Cart) anna.player().getVehicle();
			check(Deeds.count(cara.player(), "max/cart_crew") == 3, "Three on a rolling cart must count, not " + Deeds.count(cara.player(), "max/cart_crew"));
			anna.leave();
			check(cart.getControllingPassenger() == ben.player(), "The next one drives on");
			ben.leave();
			cara.leave();
			check(!cart.isRemoved(), "The cart must stay for the others when the last one leaves the game");
			for (Bot bot : List.of(anna, ben, cara)) {
				bot.join(s);
				check(!bot.player().isPassenger(), "They come back beside it");
			}
			long carts = s.overworld().getEntitiesOfClass(Cart.class, cart.getBoundingBox().inflate(60)).size();
			check(carts == 1, "One cart, not " + carts);
			cart.discard();
		});
		log("cart: passed");
	}

	// --- Armies ---

	private static void army(ClientGameTestContext context, TestServerContext server) {
		int warning = BandConfig.INSTANCE.armyWarning;
		BandConfig.INSTANCE.armyWarning = 2;
		var next = AttachmentRegistryImpl.get(LivingSeasons.id("next_army"));
		run(server, s -> {
			for (Bot bot : List.of(anna, ben, cara)) {
				strong(bot.player());
				bot.player().teleportTo(3.5, Y, 3.5);
				bot.player().setAttached(Stories.STORY, new Story(4, 1, 0, "", Optional.empty()));
				bot.player().setAttached((net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long>) next, 1L); // due at once
			}
			cara.player().teleportTo(3.5, Y, 1000); // too far to be a part of it
			cara.player().setAttached((net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long>) next, 123456789L);
			strong(host(s));
			host(s).teleportTo(5.5, Y, 5.5);
		});
		server.runCommand("execute as Anna at Anna run army call");
		run(server, s -> {
			check(Warbands.of(anna.player()) != null && Warbands.of(anna.player()) == Warbands.of(ben.player()), "Both must be in the same army's way");
			check((Long) ben.player().getAttached(next) > 20000, "The friend's own army must wait");
			check((Long) cara.player().getAttached(next) == 123456789L, "Someone far away has nothing to do with it");
		});
		context.waitTicks(700); // long enough to have earned it
		run(server, s -> {
			check(!marauders(s).isEmpty(), "The army must be there");
			anna.leave();
		});
		int rounds = 0;
		while (compute(server, s -> Warbands.of(ben.player()) != null)) {
			check(++rounds < 60, "The army must end");
			run(server, s -> marauders(s).forEach(m -> m.hurtServer(s.overworld(), ben.player().damageSources().playerAttack(ben.player()), 10000)));
			context.waitTicks(20);
		}
		run(server, s -> {
			check(Stories.chaptersDone(ben.player()) == 5, "A friend's army must count for the story of everyone at this step");
			check(Deeds.count(ben.player(), "together/army") == 1, "They beat it together");
			check(ben.player().getInventory().countItem(Items.EMERALD) >= 10, "A helper gets a reward");
			anna.join(s);
		});
		context.waitTicks(80);
		run(server, s -> {
			check(Stories.chaptersDone(anna.player()) == 5, "Whoever lost the connection must get it too");
			check(anna.player().getInventory().countItem(Items.EMERALD) >= 10, "And the reward");
			check(Stories.chaptersDone(cara.player()) == 4, "But nobody who was not there");
		});
		BandConfig.INSTANCE.armyWarning = warning;
		log("army: passed");
	}

	private static List<Marauder> marauders(MinecraftServer s) {
		List<Marauder> out = new ArrayList<>();
		for (Entity e : s.overworld().getAllEntities()) {
			if (e instanceof Marauder m && m.isAlive()) {
				out.add(m);
			}
		}
		return out;
	}

	// --- The elder dragon ---

	private static void elder(ClientGameTestContext context, TestServerContext server) {
		run(server, s -> {
			ServerLevel end = s.getLevel(Level.END);
			BlockPos c = ElderLair.center(end);
			ServerPlayer p = host(s);
			strong(p);
			p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			p.teleportTo(end, c.getX() + 10, c.getY() - 60, c.getZ() + 10, Set.of(), 180, 0, true);
		});
		waitFor(context, server, s -> ElderStory.state(s).lair() && ElderStory.dragon(s) != null, "the lair");
		run(server, s -> {
			ServerLevel end = s.getLevel(Level.END);
			Vec3 to = ElderLair.arrival(end);
			for (Bot bot : List.of(anna, ben, cara)) {
				strong(bot.player());
				skilled(bot.player());
				bot.player().getInventory().clearContent();
				bot.player().teleportTo(end, to.x, to.y, to.z, Set.of(), 0, 0, true);
				bot.player().addEffect(new MobEffectInstance(Elder.SIGHT, 9600));
			}
		});
		context.waitTicks(20);
		run(server, s -> {
			String no = ElderLair.wake(anna.player().level(), anna.player(), new ItemStack(ElderItems.CHART));
			check(no == null, "It must wake: " + no);
			check(ElderLair.wake(ben.player().level(), ben.player(), new ItemStack(ElderItems.CHART)) != null, "It can't be woken twice");
		});
		context.waitTicks(130);
		run(server, s -> {
			ElderDragon elder = ElderStory.dragon(s);
			for (Bot bot : List.of(anna, ben, cara)) {
				float before = elder.getHealth();
				elder.hurtServer(anna.player().level(), bot.player().damageSources().playerAttack(bot.player()), 60);
				check(elder.getHealth() < before, "The blow of " + bot.name + " must count");
			}
			// One loses the connection, one dies and comes back into the fight.
			cara.leave();
			ben.player().hurtServer(anna.player().level(), ben.player().damageSources().genericKill(), Float.MAX_VALUE);
			check(!ben.player().isAlive(), "Ben must be dead");
		});
		context.waitTicks(5);
		run(server, s -> {
			ben.respawn();
			strong(ben.player());
			Vec3 to = ElderLair.arrival(s.getLevel(Level.END));
			ben.player().teleportTo(s.getLevel(Level.END), to.x, to.y, to.z, Set.of(), 0, 0, true);
		});
		context.waitTicks(30);
		run(server, s -> {
			check(ben.player().hasEffect(Elder.SIGHT), "Whoever comes back must see it again");
			ElderDragon elder = ElderStory.dragon(s);
			List.of(anna, ben).forEach(b -> b.player().getInventory().clearContent()); // full of gifts, and the horn would lie on the ground
			beat(elder, anna.player());
			check(ElderStory.dragon(s) == null, "No wild one is left for now");
			check(ElderStory.own(anna.player()) == elder && elder.isOwnedBy(anna.player()), "The one that was woken must follow whoever woke it");
			ElderDragon second = ElderStory.own(ben.player());
			check(second != null && second != elder && second.isOwnedBy(ben.player()), "Ben must get one of his own");
			check(ElderStory.state(s).friends().size() == 3, "Three have beaten it, also the one who is offline");
			for (Bot bot : List.of(anna, ben)) {
				check(bot.player().getInventory().countItem(ElderItems.HORN) == 1, bot.name + " must get a horn");
			}
		});
		context.takeScreenshot("multiplayer_elders");
		context.waitTicks(45);
		run(server, s -> {
			check(elders(s) == 2, "Two dragons after two seconds, not " + elders(s));
			ElderDragon annas = ElderStory.own(anna.player());
			ben.player().setShiftKeyDown(false);
			annas.mobInteract(ben.player(), InteractionHand.MAIN_HAND);
			check(!ben.player().isPassenger() && annas.isOwnedBy(anna.player()), "Ben must not get on Anna's alone");
			annas.mobInteract(anna.player(), InteractionHand.MAIN_HAND);
			annas.mobInteract(ben.player(), InteractionHand.MAIN_HAND);
			check(annas.getPassengers().size() == 2 && annas.getControllingPassenger() == anna.player(), "Both ride it, Anna steers");
			ben.player().stopRiding();
			anna.player().stopRiding();
			// Ben's falls: only Ben has to wait.
			ElderDragon bens = ElderStory.own(ben.player());
			bens.hurtServer((ServerLevel) bens.level(), bens.damageSources().genericKill(), Float.MAX_VALUE);
			check(!ElderStory.call(ben.player()) && ElderStory.own(anna.player()) == annas, "Only the one that fell needs time");
			check(ElderStory.call(anna.player()) || ElderStory.own(anna.player()) != null, "Anna's still comes");
			cara.join(s);
			cara.player().getInventory().clearContent(); // it is full of gifts for all the levels, and the horn would lie on the ground
		});
		context.waitTicks(80);
		run(server, s -> {
			check(cara.player().getInventory().countItem(ElderItems.HORN) == 1, "Who lost the connection must get the horn later: " + cara.told);
			check(Deeds.count(cara.player(), "together/elder_dragon") == 1 && Deeds.count(anna.player(), "together/elder_dragon") == 1, "They beat it together");
			check(ElderStory.call(cara.player()) && ElderStory.own(cara.player()) != null, "And a dragon of their own");
			check(ElderStory.own(cara.player()) != ElderStory.own(anna.player()), "Not the same one");
			// Time goes by, and there is a wild one for the last player.
			ElderStory.remember(s, ElderStory.state(s).beaten(0));
			host(s).teleportTo(s.getLevel(Level.END), ElderLair.center(s.getLevel(Level.END)).getX() + 10, ElderLair.center(s.getLevel(Level.END)).getY() - 60, ElderLair.center(s.getLevel(Level.END)).getZ() + 10, Set.of(), 180, 0, true);
		});
		waitFor(context, server, s -> ElderStory.dragon(s) != null, "the next wild one");
		run(server, s -> {
			ElderDragon wild = ElderStory.dragon(s);
			check(wild.isAsleep() && !wild.isTame(), "A wild one must sleep in the lair again");
			check(ElderLair.wake((ServerLevel) wild.level(), anna.player(), new ItemStack(ElderItems.CHART)) == null && wild.fight == null, "Anna has to wait a week");
			ServerPlayer p = host(s);
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			strong(p);
			skilled(p);
			Vec3 to = ElderLair.arrival(p.level());
			p.teleportTo(to.x, to.y, to.z);
			p.addEffect(new MobEffectInstance(Elder.SIGHT, 9600));
			String no = ElderLair.wake(p.level(), p, new ItemStack(ElderItems.CHART));
			check(no == null, "The next player must be able to wake it: " + no);
		});
		context.waitTicks(130);
		run(server, s -> {
			beat(ElderStory.dragon(s), host(s));
			check(ElderStory.own(host(s)) != null, "And to win it");
		});
		context.waitTicks(45);
		run(server, s -> {
			check(Deeds.count(host(s), "together/elder_dragon") == 0, "The host was alone");
			check(elders(s) == 1, "Those of Anna and Cara were sent away for the fight, so only the host's, not " + elders(s));
			check(ElderStory.call(anna.player()) && ElderStory.own(anna.player()) != null && ElderStory.call(cara.player()), "And they come again");
			check(elders(s) == 3, "Anna's, Cara's and the host's, not " + elders(s));
			dragons(s).forEach(Entity::discard);
		});
		log("elder: passed");
	}

	private static void beat(ElderDragon elder, ServerPlayer player) {
		for (int i = 0; i < 400 && elder.fight != null; i++) {
			elder.damageCooldownTime = 0;
			elder.hurtServer(player.level(), player.damageSources().playerAttack(player), 1000);
		}
		check(elder.fight == null, "It must be beaten");
	}

	private static long elders(MinecraftServer s) {
		return dragons(s).stream().filter(d -> d instanceof ElderDragon).count();
	}

	// --- The Ender Dragon ---

	private static void end(ClientGameTestContext context, TestServerContext server) {
		run(server, s -> {
			ServerLevel end = s.getLevel(Level.END);
			for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) {
				strong(p);
				skilled(p);
				p.getInventory().clearContent();
				p.setAttached(Stories.STORY, Story.BEGIN);
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				// On YUNG's island the pillars are only built once someone is near the middle.
				int x = YUNGS ? 0 : 30, z = YUNGS ? 12 : 0;
				end.getChunk(x >> 4, z >> 4);
				p.teleportTo(end, x + 0.5, end.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, Set.of(), 90, 0, true);
				p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 2000));
			}
		});
		waitFor(context, server, s -> ender(s) != null, "the Ender Dragon");
		context.waitTicks(100);
		run(server, s -> {
			EnderDragon d = ender(s);
			d.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
			for (Bot bot : List.of(anna, ben, cara)) {
				d.damageCooldownTime = 0;
				float before = d.getHealth();
				d.hurt(s.getLevel(Level.END), d.head, bot.player().damageSources().playerAttack(bot.player()), 30);
				check(d.getHealth() < before, "The blow of " + bot.name + " must count");
			}
			ben.leave();
			cara.player().hurtServer(cara.player().level(), cara.player().damageSources().genericKill(), Float.MAX_VALUE);
			check(!cara.player().isAlive(), "Cara must be dead");
			// The host strikes last.
			ServerPlayer p = host(s);
			for (int i = 0; i < 400 && d.getPhaseManager().getCurrentPhase().getPhase() != EnderDragonPhase.DYING; i++) {
				d.damageCooldownTime = 0;
				d.setHealth(1);
				d.hurt(s.getLevel(Level.END), d.head, p.damageSources().playerAttack(p), 1000);
			}
			check(d.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING, "It must die");
			d.setHealth(0);
			// They are full of gifts for all the levels, and what does not fit lies on the ground.
			s.getPlayerList().getPlayers().forEach(q -> q.getInventory().clearContent());
		});
		// It counts as gone at once, but falls apart for ten seconds first.
		waitFor(context, server, s -> s.getLevel(Level.END).getEntitiesOfClass(EnderDragon.class, new net.minecraft.world.phys.AABB(-150, 0, -150, 150, 250, 150)).isEmpty(), "its end");
		context.waitTicks(10);
		run(server, s -> {
			won(host(s), "The last one to strike");
			won(anna.player(), "Another fighter");
			check(cara.player().getInventory().countItem(Carving.GREATER) == 0, "The dead wait for theirs");
			cara.respawn();
			ben.join(s);
			cara.player().getInventory().clearContent();
			ben.player().getInventory().clearContent();
		});
		context.waitTicks(80);
		run(server, s -> {
			won(cara.player(), "Whoever died");
			won(ben.player(), "Whoever lost the connection");
		});
		context.waitTicks(60);
		run(server, s -> check(cara.player().getInventory().countItem(Carving.GREATER) < 5, "And only once"));
		log("end: passed");
	}

	private static void won(ServerPlayer p, String who) {
		int runes = p.getInventory().countItem(Carving.GREATER);
		check(runes >= 2, who + " must get runes, not " + runes);
		int kills = p.getStats().getValue(Stats.ENTITY_KILLED.get(EntityTypes.ENDER_DRAGON));
		check(kills == 1, who + " must have beaten one dragon, not " + kills);
		var free = p.level().getServer().getAdvancements().get(Identifier.withDefaultNamespace("end/kill_dragon"));
		check(free != null && p.getAdvancements().getOrStartProgress(free).isDone(), who + " must get the advancement");
	}

	private static EnderDragon ender(MinecraftServer s) {
		List<? extends EnderDragon> all = s.getLevel(Level.END).getDragons();
		return all.isEmpty() || all.getFirst().isRemoved() ? null : all.getFirst();
	}

	// --- Helpers ---

	private static ServerPlayer host(MinecraftServer s) {
		return s.getPlayerList().getPlayers().stream().filter(p -> s.isSingleplayerOwner(p.nameAndId())).findFirst().orElseThrow();
	}

	private static void strong(ServerPlayer p) {
		p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		p.setHealth(1000);
	}

	private static void skilled(ServerPlayer p) {
		SkillData data = SkillData.EMPTY;
		for (Skill skill : Skill.values()) {
			data = data.withPassed(skill, 4).withXp(skill, Leveling.totalXpFor(80));
		}
		Skills.set(p, data);
	}

	private static void waitFor(ClientGameTestContext context, TestServerContext server, Predicate<MinecraftServer> done, String what) {
		for (int i = 0; i < 120; i++) {
			if (compute(server, done::test)) {
				return;
			}
			context.waitTicks(20);
		}
		run(server, s -> s.getPlayerList().getPlayers().forEach(p -> log(p.getPlainTextName() + " is at " + p.position() + " in " + p.level().dimension().identifier() + ", alive " + p.isAlive())));
		throw new AssertionError("Waited in vain for " + what);
	}

	private static void run(TestServerContext server, Consumer<MinecraftServer> what) {
		server.runOnServer(what::accept);
	}

	private static <T> T compute(TestServerContext server, Function<MinecraftServer, T> what) {
		return server.computeOnServer(what::apply);
	}

	private static void log(String s) {
		System.out.println("[Multiplayer] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
