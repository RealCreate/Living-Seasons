package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.alchemy.Alchemy;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.SkillsScreen;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Upgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.function.Function;

/** Alchemy: brewing by hand trains it and uses its perks, a brewing machine works as it always did, and potions last longer. */
public class AlchemyTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos STAND = new BlockPos(0, Y, 2);
	private static final BlockPos MACHINE = new BlockPos(6, Y + 2, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule natural_health_regeneration false",
				"time set noon", "weather clear", "season set summer", "difficulty normal", "fill -12 " + (Y - 1) + " -12 12 " + (Y - 1) + " 12 stone_bricks",
				"setblock 0 " + Y + " 2 brewing_stand", "tp @p 0.5 " + Y + " 0.0 0 35", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(60);
			byHand(server);
			perks(server);
			machine(context, server);
			drinking(server);
			levels(server);
			photos(context, server);
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	// --- Brewing ---

	private static void byHand(TestServerContext server) {
		on(server, p -> {
			fresh(p, SkillData.EMPTY);
			fill(p, Potions.WATER);
			hand(p, new ItemStack(Items.NETHER_WART));
			check(Alchemy.brewer(stand(p)) == p, "The stand must know who filled it");

			// Leaving the chunk or the world must not lose it.
			var saved = stand(p).saveWithFullMetadata(p.registryAccess());
			BlockEntity loaded = BlockEntity.loadStatic(STAND, stand(p).getBlockState(), saved, p.registryAccess());
			loaded.setLevel(p.level());
			check(Alchemy.brewer((BrewingStandBlockEntity) loaded) == p, "A reloaded stand must still know its brewer");

			int ticks = brew(p);
			check(ticks == 400, "A normal brew takes 400 ticks, not " + ticks);
			check(xp(p) == 12, "Three awkward potions are worth 12 XP, not " + xp(p));
			check(Alchemy.brewer(stand(p)) == null, "Nothing of the player's is left in the stand");
			hand(p, new ItemStack(Items.SUGAR));
			brew(p);
			check(xp(p) == 48 && trial(p, 0) == 1, "Swiftness: 36 more XP and one kind of potion, not " + xp(p) + ", " + trial(p, 0));
			hand(p, new ItemStack(Items.REDSTONE));
			brew(p);
			check(xp(p) == 78 && trial(p, 0) == 1, "Long swiftness: 30 more XP and no new kind, not " + xp(p) + ", " + trial(p, 0));
			hand(p, new ItemStack(Items.GUNPOWDER));
			brew(p);
			check(xp(p) == 96 && stand(p).getItem(0).is(Items.SPLASH_POTION), "Splash: 18 more XP, not " + xp(p));

			// The second and fourth trials.
			fresh(p, SkillData.EMPTY.withPassed(Skill.ALCHEMY, 1));
			fill(p, Potions.HEALING);
			hand(p, new ItemStack(Items.GLOWSTONE_DUST));
			brew(p);
			check(trial(p, 1) == 3, "Three stronger potions must count, not " + trial(p, 1));
			fresh(p, SkillData.EMPTY.withPassed(Skill.ALCHEMY, 3));
			fill(p, Potions.HEALING);
			hand(p, new ItemStack(Items.GUNPOWDER));
			brew(p);
			check(trial(p, 3) == 0, "Splash is not lingering");
			hand(p, new ItemStack(Items.DRAGON_BREATH));
			brew(p);
			check(trial(p, 3) == 3, "Three lingering potions must count, not " + trial(p, 3));

			// Two by hand, then a hopper adds one, then the player takes one away.
			fresh(p, SkillData.EMPTY);
			fill(p, Potions.WATER);
			hand(p, new ItemStack(Items.NETHER_WART, 2));
			stand(p).getItem(3).grow(1);
			brew(p);
			fill(p, Potions.WATER);
			brew(p);
			check(xp(p) == 24, "Two brews were the player's: 24 XP, not " + xp(p));
			fill(p, Potions.WATER);
			brew(p);
			check(xp(p) == 24 && stand(p).getItem(3).isEmpty(), "The hopper's brew must give nothing, not " + xp(p));

			// Taking everything out and letting a hopper put it back.
			hand(p, new ItemStack(Items.NETHER_WART, 4));
			click(p, 3);
			check(stand(p).getItem(3).isEmpty() && Alchemy.brewer(stand(p)) == null, "Taking the ingredient out must clear the brewer");
			stand(p).setItem(3, new ItemStack(Items.NETHER_WART, 4));
			check(Alchemy.brewer(stand(p)) == null, "What a hopper brings belongs to nobody");
			return null;
		});
	}

	private static void perks(TestServerContext server) {
		on(server, p -> {
			fresh(p, SkillData.EMPTY.withPerk(Skill.ALCHEMY, 0, Perk.QUICK_BOIL));
			fill(p, Potions.WATER);
			hand(p, new ItemStack(Items.NETHER_WART));
			int ticks = brew(p);
			check(ticks == 200, "Quick Boil must take 200 ticks, not " + ticks);
			fill(p, Potions.WATER);
			stand(p).setItem(3, new ItemStack(Items.NETHER_WART));
			ticks = brew(p);
			check(ticks == 400, "Quick Boil is only for what you put in yourself, not " + ticks);

			fresh(p, SkillData.EMPTY.withPerk(Skill.ALCHEMY, 1, Perk.FRUGAL_BREWER));
			int brews = 0;
			hand(p, new ItemStack(Items.SUGAR, 64));
			while (!stand(p).getItem(3).isEmpty()) {
				fill(p, Potions.AWKWARD);
				check(Alchemy.brewer(stand(p)) == p, "All of the sugar is the player's");
				brew(p);
				brews++;
			}
			check(brews > 72 && brews < 125, "64 sugar must last for about 91 brews with Frugal Brewer, not " + brews);

			fresh(p, SkillData.EMPTY.withPrestige(Skill.ALCHEMY, 5).withRank(Upgrade.SPARE_BOTTLE, 3));
			p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(STAND).inflate(6)).forEach(net.minecraft.world.entity.Entity::discard);
			hand(p, new ItemStack(Items.SUGAR, 64));
			for (int i = 0; i < 64; i++) {
				fill(p, Potions.AWKWARD);
				brew(p);
			}
			int spare = p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(STAND).inflate(6)).stream()
				.filter(e -> e.getItem().is(Items.POTION)).mapToInt(e -> e.getItem().getCount()).sum();
			check(spare > 6 && spare < 36, "Spare Bottle III must give about 19 of 64, not " + spare);
			p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(STAND).inflate(6)).forEach(net.minecraft.world.entity.Entity::discard);
			return null;
		});
	}

	/** Hoppers bring bottles, wart and powder and take the potions away, next to a player with every perk. */
	private static void machine(ClientGameTestContext context, TestServerContext server) {
		int x = MACHINE.getX();
		int y = MACHINE.getY();
		int z = MACHINE.getZ();
		on(server, p -> {
			fresh(p, SkillData.EMPTY.withPrestige(Skill.ALCHEMY, 5).withRank(Upgrade.SPARE_BOTTLE, 3).withPerk(Skill.ALCHEMY, 0, Perk.QUICK_BOIL).withPerk(Skill.ALCHEMY, 1, Perk.FRUGAL_BREWER));
			return null;
		});
		for (String c : new String[]{
			"setblock " + x + " " + (y - 2) + " " + z + " chest", "setblock " + x + " " + (y - 1) + " " + z + " hopper[facing=down,enabled=true]",
			"setblock " + x + " " + y + " " + z + " brewing_stand",
			"setblock " + (x + 1) + " " + y + " " + z + " hopper[facing=west]{Items:[{Slot:0b,id:\"minecraft:blaze_powder\",count:1}]}",
			"setblock " + x + " " + (y + 1) + " " + z + " hopper[facing=down]{Items:[{Slot:0b,id:\"minecraft:nether_wart\",count:3}]}",
			"setblock " + (x - 1) + " " + y + " " + z + " hopper[facing=east]{Items:[{Slot:0b,id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":\"minecraft:water\"}},"
				+ "{Slot:1b,id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":\"minecraft:water\"}},{Slot:2b,id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":\"minecraft:water\"}}]}"}) {
			server.runCommand(c);
		}
		// The hopper below takes bottles out at once, so real machines lock it until the brew is done.
		server.runCommand("setblock " + x + " " + (y - 1) + " " + (z + 1) + " redstone_block");
		context.waitTicks(350);
		check(on(server, p -> awkward(p, MACHINE)) == 0, "The machine must not be faster than in Minecraft");
		context.waitTicks(110);
		check(on(server, p -> awkward(p, MACHINE)) == 3, "The machine must have brewed three potions");
		server.runCommand("setblock " + x + " " + (y - 1) + " " + (z + 1) + " air");
		context.waitTicks(60);
		String end = on(server, p -> {
			int out = awkward(p, MACHINE.below(2)) + awkward(p, MACHINE.below());
			int wart = ((BaseContainerBlockEntity) p.level().getBlockEntity(MACHINE)).getItem(3).getCount() + ((BaseContainerBlockEntity) p.level().getBlockEntity(MACHINE.above())).getItem(0).getCount();
			return out + " potions, " + wart + " wart, " + xp(p) + " XP";
		});
		check(end.equals("3 potions, 2 wart, 0 XP"), "The machine must work as in Minecraft: " + end);
	}

	// --- Drinking ---

	private static void drinking(TestServerContext server) {
		on(server, p -> {
			fresh(p, SkillData.EMPTY);
			check(drink(p, Potions.SWIFTNESS, MobEffects.SPEED) == 3600, "At level 1 a potion is as in Minecraft");
			fresh(p, max());
			int time = drink(p, Potions.SWIFTNESS, MobEffects.SPEED);
			check(time == 5400, "At level 100 swiftness lasts 5400 ticks, not " + time);
			fresh(p, max().withPrestige(Skill.ALCHEMY, 5).withRank(Upgrade.mastery(Skill.ALCHEMY), 3));
			time = drink(p, Potions.SWIFTNESS, MobEffects.SPEED);
			check(Math.abs(time - 5940) <= 1, "Mastery III: 5940 ticks, not " + time);
			fresh(p, max());
			int slow = drink(p, Potions.TURTLE_MASTER, MobEffects.SLOWNESS);
			int tough = p.getEffect(MobEffects.RESISTANCE).getDuration();
			check(slow == 400 && tough == 600, "Only the good half of the turtle master lasts longer: " + slow + ", " + tough);

			fresh(p, SkillData.EMPTY.withPerk(Skill.ALCHEMY, 1, Perk.IRON_STOMACH));
			check(drink(p, Potions.POISON, MobEffects.POISON) == 450, "Iron Stomach must halve poison");
			check(drink(p, Potions.SWIFTNESS, MobEffects.SPEED) == 3600, "Iron Stomach leaves good effects alone");
			p.removeAllEffects();
			p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, -1));
			check(p.getEffect(MobEffects.WEAKNESS).isInfiniteDuration(), "An endless effect stays endless");

			fresh(p, SkillData.EMPTY.withPrestige(Skill.ALCHEMY, 1).withRank(Upgrade.VIGOR, 2));
			p.setHealth(6);
			drink(p, Potions.SWIFTNESS, MobEffects.SPEED);
			check(p.getHealth() == 10, "Vigor II heals 2 hearts: " + p.getHealth());

			fresh(p, SkillData.EMPTY.withPerk(Skill.ALCHEMY, 0, Perk.BOTTOMLESS_FLASK));
			int full = 0;
			for (int i = 0; i < 400; i++) {
				drink(p, Potions.SWIFTNESS, MobEffects.SPEED);
				full += p.getMainHandItem().is(Items.POTION) ? 1 : 0;
				check(p.getMainHandItem().is(Items.POTION) || p.getMainHandItem().is(Items.GLASS_BOTTLE), "Either the potion or the bottle must be left");
			}
			check(full > 65 && full < 140, "Bottomless Flask must fill about 100 of 400, not " + full);
			return null;
		});
	}

	private static void levels(TestServerContext server) {
		on(server, p -> {
			fresh(p, SkillData.EMPTY);
			check(Alchemy.level(p) == 1, "Everyone starts at level 1");
			fresh(p, SkillData.EMPTY.withPassed(Skill.ALCHEMY, 3).withXp(Skill.ALCHEMY, Leveling.totalXpFor(75)));
			check(Alchemy.level(p) == 75, "Level 75, not " + Alchemy.level(p));
			fresh(p, SkillData.EMPTY.withPassed(Skill.ALCHEMY, 4).withPrestige(Skill.ALCHEMY, 1));
			check(Alchemy.level(p) == 100, "A prestige must not lock anything");
			return null;
		});
	}

	// --- Pictures ---

	private static void photos(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.removeAllEffects();
			SkillData data = SkillData.EMPTY.withPassed(Skill.ALCHEMY, 2).withXp(Skill.ALCHEMY, 12000).withPerk(Skill.ALCHEMY, 0, Perk.QUICK_BOIL)
				.withPassed(Skill.ENCHANTING, 1).withXp(Skill.ENCHANTING, 2600).withPassed(Skill.EXPLORATION, 2).withXp(Skill.EXPLORATION, 9000).withXp(Skill.LUCK, 700);
			for (String kind : new String[]{"swiftness", "healing", "leaping", "night_vision", "strength"}) {
				data = data.withTrial("al3#" + kind, 1);
			}
			Skills.set(p, data);
			return null;
		});
		context.getInput().resizeWindow(1708, 960);
		context.waitTicks(10);
		book(context, "alchemy_page");
		on(server, p -> {
			Skills.set(p, Skills.data(p).withPassed(Skill.ALCHEMY, 4).withPrestige(Skill.ALCHEMY, 2).withPerk(Skill.ALCHEMY, 1, Perk.IRON_STOMACH)
				.withRank(Upgrade.VIGOR, 2).withRank(Upgrade.SPARE_BOTTLE, 1));
			return null;
		});
		context.waitTicks(5);
		book(context, "alchemy_prestige");
		context.getInput().resizeWindow(854, 480);
	}

	private static void book(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> {
			SkillsScreen screen = new SkillsScreen(null);
			ClientCompat.setScreen(mc, screen);
		});
		context.waitTicks(3);
		open(context);
		TestCompat.clearToasts(context);
		context.takeScreenshot(name);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** Turns to the Lore chapter and clicks the Alchemy row. */
	private static void open(ClientGameTestContext context) {
		click(context, context.computeOnClient(mc -> SkillsScreen.tabX(mc.font, Skill.Chapter.LORE)) + 10, 48);
		click(context, 100, 70 + Skill.Chapter.LORE.skills().indexOf(Skill.ALCHEMY) * 24);
		hover(context, 5, 5);
	}

	private static void hover(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth();
			int h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0));
			double gui = mc.getWindow().getScreenWidth() / (double) w;
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	// --- Helpers ---

	private static SkillData max() {
		return SkillData.EMPTY.withPassed(Skill.ALCHEMY, 4).withXp(Skill.ALCHEMY, Leveling.totalXpFor(100));
	}

	private static void fresh(ServerPlayer p, SkillData data) {
		Skills.set(p, data);
		p.removeAllEffects();
		p.setHealth(p.getMaxHealth());
		p.getInventory().clearContent();
		for (int i = 0; i < 4; i++) {
			stand(p).setItem(i, ItemStack.EMPTY);
		}
		stand(p).setItem(4, new ItemStack(Items.BLAZE_POWDER, 64));
		p.openMenu(stand(p));
	}

	private static BrewingStandBlockEntity stand(ServerPlayer p) {
		return (BrewingStandBlockEntity) p.level().getBlockEntity(STAND);
	}

	private static void fill(ServerPlayer p, Holder<Potion> potion) {
		for (int i = 0; i < 3; i++) {
			stand(p).setItem(i, PotionContents.createItemStack(Items.POTION, potion));
		}
	}

	/** Shift-clicks a stack from the hotbar into the open stand, as a player would. */
	private static void hand(ServerPlayer p, ItemStack stack) {
		p.getInventory().setItem(0, stack);
		click(p, 32);
		p.getInventory().setItem(0, ItemStack.EMPTY);
	}

	private static void click(ServerPlayer p, int slot) {
		p.containerMenu.clicked(slot, 0, ContainerInput.QUICK_MOVE, p);
	}

	/** Runs the stand until a brew is done and returns how long it took. */
	private static int brew(ServerPlayer p) {
		int ticks = 0;
		BrewingStandBlockEntity stand = stand(p);
		ItemStack before = stand.getItem(0).copy();
		while (ItemStack.matches(before, stand.getItem(0))) {
			BrewingStandBlockEntity.serverTick(p.level(), STAND, p.level().getBlockState(STAND), stand);
			check(++ticks < 1000, "The stand does not brew " + before + " with " + stand.getItem(3));
		}
		return ticks - 1;
	}

	/** Drinks a potion from the hand and returns how long the effect lasts. */
	private static int drink(ServerPlayer p, Holder<Potion> potion, Holder<MobEffect> effect) {
		p.removeAllEffects();
		p.getInventory().setSelectedSlot(0);
		p.getInventory().setItem(0, PotionContents.createItemStack(Items.POTION, potion));
		p.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		try {
			// The same call the game makes once the bottle is empty.
			var finish = net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("completeUsingItem");
			finish.setAccessible(true);
			finish.invoke(p);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		return p.getEffect(effect).getDuration();
	}

	private static int awkward(ServerPlayer p, BlockPos pos) {
		BaseContainerBlockEntity box = (BaseContainerBlockEntity) p.level().getBlockEntity(pos);
		int n = 0;
		for (int i = 0; i < box.getContainerSize(); i++) {
			PotionContents contents = box.getItem(i).get(DataComponents.POTION_CONTENTS);
			n += contents != null && contents.is(Potions.AWKWARD) ? 1 : 0;
		}
		return n;
	}

	private static int xp(ServerPlayer p) {
		return Skills.data(p).xp(Skill.ALCHEMY);
	}

	private static int trial(ServerPlayer p, int i) {
		return Skills.data(p).trialCount(Skill.ALCHEMY.trials.get(i));
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
