package net.livingseasons.bosses;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneItem;
import net.livingseasons.carving.Runes;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.regex.Pattern;

/** The season bosses in a real circle. LS_PART: fights, or photos (LS_SCENES picks bosses by a pattern), which only run when asked for. */
public class BossTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", ".*");
	private static final Pattern BIOME = Pattern.compile("^(?!.*(snow|frost|froz|cold|larch|taiga)).*(plains|meadow|flower|birch|maple|valley|steppe)");
	/** When each act shows best. The seventh is the second blow of the first act. */
	private static final int[][] MOMENTS = {{27, 38, 40, 24}, {26, 40, 70, 20}, {18, 78, 34, 45, 28, 28, 41}, {24, 24, 50, 90}};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.runOnClient(client -> client.options.renderDistance().set(8));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			if ("table".matches(PART)) {
				table(context, server);
			}
			if (!"fights".matches(PART) && !"photos".matches(PART) && !PART.equals("bars")) {
				return;
			}
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamemode spectator @a", "difficulty normal", "time set 4000", "weather clear", "season set summer 3"}) {
				server.runCommand(c);
			}
			BlockPos altar = circle(context, server);
			if ("fights".matches(PART)) {
				fights(context, server, altar);
				things(server);
			}
			if (PART.equals("bars")) {
				bars(context, server, altar);
			}
			if ("photos".matches(PART) && !PART.equals(".*")) {
				photos(context, server, altar);
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[Boss] all passed");
	}

	/** What the player sees in the fight: the boss, its bar and the marks of its helpers. */
	private static void bars(ClientGameTestContext context, TestServerContext server, BlockPos altar) {
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance infinite 4 true");
		for (BossKind kind : BossKind.values()) {
			if (!kind.id.matches(SCENES)) {
				continue;
			}
			server.runCommand("season set " + kind.season.id() + " 3");
			context.waitTicks(45);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.getInventory().clearContent();
				p.teleportTo(altar.getX() + 0.5, altar.getY(), altar.getZ() + 14.5);
				offer(p, altar, kind);
				p.getInventory().clearContent();
			});
			context.waitTicks(SeasonBoss.RISING + 90);
			server.runOnServer(s -> {
				SeasonBoss b = boss(s, altar);
				b.setHealth(b.getMaxHealth() * 0.72f);
				if (kind == BossKind.THORN_STAG) {
					BossCalls.flowers(b, 3);
				} else if (kind == BossKind.HOLLOW_REAPER) {
					BossCalls.turkeys(b, 7);
				}
			});
			context.waitTicks(16);
			server.runOnServer(s -> {
				SeasonBoss b = boss(s, altar);
				if (kind == BossKind.THORN_STAG) {
					BossCalls.cut(s.overworld(), b);
				}
				b.setHealth(b.getHealth() - b.getMaxHealth() * 0.05f);
				s.getPlayerList().getPlayers().getFirst().lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, b.position().add(0, 4.5, 0));
			});
			context.waitTicks(11);
			TestCompat.clearToasts(context);
			context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
			context.takeScreenshot(TestScreenshotOptions.of("bars_" + kind.id).withSize(1920, 1080));
			server.runOnServer(s -> boss(s, altar).discard());
			context.waitTicks(20);
		}
	}

	/** Goes to the closest circle and gives where its altar is. */
	private static BlockPos circle(ClientGameTestContext context, TestServerContext server) {
		long start = System.nanoTime();
		BlockPos at = server.computeOnServer(s -> {
			// The seasons show best where it is neither hot nor cold.
			BlockPos any = null;
			for (int i = 0; i < 40; i++) {
				BlockPos from = i == 0 ? BlockPos.ZERO : new BlockPos((int) ((2500 + 150 * i) * Math.cos(i)), 0, (int) ((2500 + 150 * i) * Math.sin(i)));
				BlockPos found = s.overworld().findNearestMapStructure(TagKey.create(Registries.STRUCTURE, LivingSeasons.id("season_circles")), from, 12, false);
				if (found != null) {
					String name = s.overworld().getUncachedBiome(found.getX() >> 2, 70, found.getZ() >> 2).getRegisteredName();
					System.out.println("[Boss] " + found.toShortString() + " " + name);
					any = any == null || BIOME.matcher(name).find() ? found : any;
					if (BIOME.matcher(name).find()) {
						break;
					}
				}
			}
			return any;
		});
		check(at != null, "no season circle anywhere");
		System.out.println("[Boss] circle at " + at.toShortString() + ", " + Math.round(Math.hypot(at.getX(), at.getZ())) + " from the start, found in " + (System.nanoTime() - start) / 1000000 + " ms");
		server.runCommand("tp @a " + at.getX() + " 200 " + at.getZ());
		server.runCommand("forceload add " + (at.getX() - 48) + " " + (at.getZ() - 48) + " " + (at.getX() + 48) + " " + (at.getZ() + 48));
		TestCompat.waitFor(context, server, s -> s.overworld().getChunkSource().hasChunk(at.getX() + 48 >> 4, at.getZ() + 48 >> 4) && altar(s, at) != null, 20 * 120);
		BlockPos altar = server.computeOnServer(s -> altar(s, at));
		System.out.println("[Boss] altar at " + altar.toShortString());
		return altar;
	}

	private static BlockPos altar(MinecraftServer s, BlockPos at) {
		ServerLevel level = s.overworld();
		for (BlockPos p : BlockPos.betweenClosed(at.getX() - 16, 40, at.getZ() - 16, at.getX() + 16, 280, at.getZ() + 16)) {
			if (level.hasChunkAt(p) && level.getBlockState(p).getBlock() instanceof SeasonAltarBlock) {
				return p.immutable();
			}
		}
		return null;
	}

	/** Two players win against all four, are paid, and can't do it again until the next year. The ground stays as it was. */
	private static void fights(ClientGameTestContext context, TestServerContext server, BlockPos altar) {
		Vec3 m = Vec3.atBottomCenterOf(altar);
		Bot[] bots = new Bot[2];
		server.runOnServer(s -> {
			for (int i = 0; i < 2; i++) {
				bots[i] = Bot.join(s, "Fighter" + i);
			}
		});
		server.runCommand("gamemode survival @a[gamemode=!spectator]");
		server.runCommand("effect give @a resistance infinite 4 true");
		long before = server.computeOnServer(s -> ground(s, altar));
		for (int year = 0; year < 2; year++) {
			for (BossKind kind : BossKind.values()) {
				int rank = year;
				server.runCommand("season set " + kind.season.id() + " 3");
				context.waitTicks(45);
				server.runOnServer(s -> {
					for (Bot bot : bots) {
						bot.player().getInventory().clearContent();
						stand(bot, m);
					}
					ServerPlayer p = bots[0].player();
					use(p, altar, new ItemStack(BossItems.offering(BossKind.values()[(kind.ordinal() + 1) % 4])));
					check(s.overworld().getEntitiesOfClass(SeasonBoss.class, new AABB(altar).inflate(60)).isEmpty(), "an offering of another season wakes a boss");
					p.getInventory().clearContent();
					offer(p, altar, kind);
					use(bots[1].player(), altar, new ItemStack(BossItems.offering(kind)));
					if (kind == BossKind.HOLLOW_REAPER) {
						boss(s, altar).setNoGravity(true); // as an older version of the mod saved it
					}
					check(boss(s, altar).rank() == rank, "rank " + boss(s, altar).rank() + " instead of " + rank);
					bots[1].player().getInventory().clearContent();
				});
				context.waitTicks(SeasonBoss.RISING + 10);
				server.runOnServer(s -> check(kind != BossKind.HOLLOW_REAPER || boss(s, altar).act() == Harvestwing.LEAP || !boss(s, altar).isNoGravity(), "it still floats"));
				// Both strike once every 12 ticks from close by, with what a strong sword does.
				int ticks = 0;
				float[] lost = new float[2];
				while (ticks < 20 * 240) {
					boolean over = server.computeOnServer(s -> {
						var all = s.overworld().getEntitiesOfClass(SeasonBoss.class, new AABB(altar).inflate(60), b -> b.isAlive() && !(b instanceof Harvestwing w && w.isShade()));
						if (all.isEmpty()) {
							return true;
						}
						SeasonBoss b = all.getFirst();
						for (int i = 0; i < 2; i++) {
							ServerPlayer p = bots[i].player();
							lost[i] += p.getMaxHealth() - p.getHealth();
							p.setHealth(p.getMaxHealth());
							p.teleportTo(b.getX() + (i == 0 ? 4 : -4), m.y, b.getZ() + 1);
							b.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 40);
						}
						return false;
					});
					if (over) {
						break;
					}
					context.waitTicks(12);
					ticks += 12;
				}
				System.out.println("[Boss] " + kind.id + " " + (year + 1) + " fell after " + ticks / 20 + " seconds");
				check(ticks < 20 * 240, kind.id + " does not fall");
				context.waitTicks(SeasonBoss.DYING + 20);
				server.runOnServer(s -> {
					for (Bot bot : bots) {
						ServerPlayer p = bot.player();
						check(p.getInventory().countItem(BossItems.material(kind)) == BossRewards.materials(rank), "materials of " + kind.id + ": " + p.getInventory().countItem(BossItems.material(kind)));
						check(p.getInventory().countItem(BossItems.heart(kind)) == BossRewards.hearts(rank), "hearts of " + kind.id);
						check(p.getInventory().countItem(Carving.GREATER) == 1, "a legendary rune from " + kind.id);
						if (kind == BossKind.HOLLOW_REAPER) {
							Feast.loot(rank).forEach(dish -> check(p.getInventory().countItem(dish.getItem()) == dish.getCount(), "feast: " + dish));
						}
						for (ItemStack stack : p.getInventory()) {
							check(RuneItem.rune(stack) == null || RuneItem.rune(stack).is(BossPowers.runes(kind).get(rank)), "the wrong rune from " + kind.id + ": " + stack);
						}
						check(BossRewards.wins(p, kind) == rank + 1 && BossRewards.done(p, kind), "the win against " + kind.id + " does not count");
						use(p, altar, new ItemStack(BossItems.offering(kind)));
						check(p.getInventory().contains(new ItemStack(BossItems.offering(kind))), "a second win in one season");
						check(Deeds.count(p, "boss/" + kind.id) == rank + 1 && Deeds.count(p, "together/season_boss") > 0, "deeds");
					}
				});
			}
		}
		check(before == server.computeOnServer(s -> ground(s, altar)), "the bosses have changed the ground");
		server.runOnServer(s -> feast(bots[0].player(), bots[1].player()));
		// Nobody left: it goes back to sleep.
		server.runCommand("season set spring 3");
		context.waitTicks(45);
		server.runOnServer(s -> {
			stand(bots[0], m);
			offer(bots[0].player(), altar, BossKind.THORN_STAG);
			bots[1].leave();
			bots[0].leave();
		});
		context.waitTicks(560);
		server.runOnServer(s -> check(s.overworld().getEntitiesOfClass(SeasonBoss.class, new AABB(altar).inflate(60)).isEmpty(), "a boss that nobody fights stays"));
	}

	/** One eats, both at the table get the good of it, and nobody further away. */
	private static void feast(ServerPlayer eater, ServerPlayer guest) {
		for (boolean close : new boolean[]{false, true}) {
			for (var dish : java.util.Map.of(Feast.TURKEY, MobEffects.ABSORPTION, Feast.PIE, MobEffects.HASTE, Feast.CORN, MobEffects.SPEED).entrySet()) {
				eater.removeAllEffects();
				guest.removeAllEffects();
				guest.teleportTo(eater.getX() + (close ? 3 : 12), eater.getY(), eater.getZ());
				ItemStack left = new ItemStack(dish.getKey(), 2).finishUsingItem(eater.level(), eater);
				check(left.getCount() == 1 && eater.hasEffect(dish.getValue()) && guest.hasEffect(dish.getValue()) == close, "feast " + dish.getKey() + ", close: " + close);
			}
			check(Deeds.count(eater, "kinds/feast") == 3 && Deeds.count(eater, "feast_shared") == (close ? 3 : 0), "the feast does not count");
		}
	}

	/** Every block of the arena, as one number. Snow and leaves come and go with the seasons. */
	private static long ground(MinecraftServer s, BlockPos altar) {
		long sum = 1;
		for (BlockPos p : BlockPos.betweenClosed(altar.offset(-24, -3, -24), altar.offset(24, 9, 24))) {
			var state = s.overworld().getBlockState(p);
			if (state.isCollisionShapeFullBlock(s.overworld(), p) && !state.is(net.minecraft.tags.BlockTags.LEAVES) && !state.is(net.minecraft.tags.BlockTags.SNOW) && !state.is(net.minecraft.world.level.block.Blocks.ICE)) {
				sum = sum * 31 + p.hashCode();
			}
		}
		return sum;
	}

	/** Weapons, their levels, the map, and the legendary runes at the table. */
	private static void things(TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			for (BossKind kind : BossKind.values()) {
				ItemStack base = new ItemStack(switch (kind) {
					case THORN_STAG -> Items.NETHERITE_SPEAR;
					case CINDER_GIANT -> Items.NETHERITE_AXE;
					case HOLLOW_REAPER -> Items.NETHERITE_SWORD;
					case FROST_MATRIARCH -> Items.MACE;
				});
				Holder<Enchantment> unbreaking = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING);
				base.enchant(unbreaking, 3);
				ItemStack weapon = smith(s, new ItemStack(BossItems.material(kind)), base, new ItemStack(BossItems.heart(kind)));
				check(BossItems.weaponOf(weapon) == kind && EnchantmentHelper.getItemEnchantmentLevel(unbreaking, weapon) == 3, "no weapon of " + kind.id + ": " + weapon);
				double first = damage(weapon);
				for (int i = 0; i < 45; i++) {
					weapon = smith(s, ItemStack.EMPTY, weapon, new ItemStack(BossItems.heart(kind)));
				}
				check(BossItems.level(weapon) == 10 && Math.abs(damage(weapon) - first - 13.5) < 0.01, "level " + BossItems.level(weapon) + ", damage " + first + " to " + damage(weapon));
				check(smith(s, ItemStack.EMPTY, weapon, new ItemStack(BossItems.heart(kind))).isEmpty(), "more than level X");
				for (var key : BossPowers.runes(kind)) {
					Holder<Enchantment> rune = s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
					ItemStack gear = new ItemStack(key == BossPowers.runes(kind).get(0) ? BossItems.weapon(kind) : Items.NETHERITE_BOOTS);
					SkillData data = Skills.data(p);
					check(Runes.top(rune) == 3 && Runes.fits(rune, gear) && Runes.hasRoom(rune, gear, data), key + " does not fit " + gear);
					int used = Runes.used(gear);
					EnchantmentHelper.updateEnchantments(gear, e -> e.set(rune, 1));
					check(Runes.used(gear) == used, "a legendary rune takes up a slot");
					for (BossKind other : BossKind.values()) {
						for (var o : BossPowers.runes(other)) {
							check(o == key || !Runes.hasRoom(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(o), gear, data), "two legendary runes on one piece");
						}
					}
				}
			}
			ItemStack map = CircleMap.loot(p, false);
			check(map.is(Items.FILLED_MAP) && CircleMap.loot(p, false).isEmpty() && !CircleMap.loot(p, true).isEmpty(), "the map to a circle: " + map);
		});
	}

	/** Carves a legendary rune at a real table, step by step, and takes a picture of the book. */
	private static void table(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"gamemode survival @a", "skills set @p enchanting 100", "gamerule advance_time false", "difficulty peaceful", "execute as @p at @s run fill ~-4 ~-1 ~-4 ~4 ~-1 ~4 stone", "execute as @p at @s run fill ~-4 ~ ~-4 ~4 ~4 ~4 air", "execute as @p at @s run setblock ~ ~ ~2 enchanting_table", "execute as @p at @s run tp @s ~ ~ ~ 0 40"}) {
			server.runCommand(c);
		}
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			p.getInventory().clearContent();
			p.getInventory().setItem(0, new ItemStack(BossItems.weapon(BossKind.FROST_MATRIARCH)));
			p.getInventory().setItem(1, new ItemStack(Items.NETHERITE_CHESTPLATE));
			int i = 9;
			for (BossKind kind : BossKind.values()) {
				for (var key : BossPowers.runes(kind)) {
					p.getInventory().setItem(i++, Carving.stack(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), true, 4));
				}
				p.getInventory().setItem(i++, new ItemStack(BossItems.material(kind), 12));
				p.getInventory().setItem(i++, new ItemStack(BossItems.heart(kind), 8));
			}
			p.setExperienceLevels(200);
			p.getInventory().setSelectedSlot(0);
			p.inventoryMenu.broadcastChanges();
		});
		context.waitTicks(10);
		BlockPos at = server.computeOnServer(s -> {
			BlockPos feet = s.getPlayerList().getPlayers().getFirst().blockPosition();
			for (BlockPos p : BlockPos.betweenClosed(feet.offset(-3, -2, -3), feet.offset(3, 2, 3))) {
				if (s.overworld().getBlockState(p).is(net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE)) {
					return p.immutable();
				}
			}
			return feet;
		});
		for (int step = 0; step < 4; step++) {
			int level = step;
			for (int slot = 0; slot < 2; slot++) {
				int which = slot;
				// The fourth goes too far, and must do nothing.
				context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new net.livingseasons.carving.CarvingPayloads.Carve(at, which,
					mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(BossPowers.runes(BossKind.CINDER_GIANT).get(which)), level, level + 1)));
			}
			context.waitTicks(6);
			if (step == 0) {
				context.getInput().pressKey(o -> o.keyUse);
				context.waitTicks(12);
				shot(context, "boss_rune_table");
				context.runOnClient(mc -> mc.gui.setScreen(null));
			}
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int slot = 0; slot < 2; slot++) {
					int has = EnchantmentHelper.getEnchantmentsForCrafting(p.getInventory().getItem(slot)).getLevel(s.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(BossPowers.runes(BossKind.CINDER_GIANT).get(slot)));
					check(has == Math.min(3, level + 1), "carved to " + has + " instead of " + (level + 1));
				}
			});
		}
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			check(p.getInventory().countItem(BossItems.heart(BossKind.CINDER_GIANT)) == 0, "hearts left: " + p.getInventory().countItem(BossItems.heart(BossKind.CINDER_GIANT)));
			check(p.getInventory().countItem(BossItems.material(BossKind.CINDER_GIANT)) == 0, "slag left: " + p.getInventory().countItem(BossItems.material(BossKind.CINDER_GIANT)));
			check(Deeds.count(p, "rune/eruption") == 3, "the runes do not count");
		});
	}

	private static double damage(ItemStack weapon) {
		return weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
	}

	private static ItemStack smith(MinecraftServer s, ItemStack template, ItemStack base, ItemStack addition) {
		SmithingRecipeInput in = new SmithingRecipeInput(template, base, addition);
		return s.getRecipeManager().getRecipeFor(RecipeType.SMITHING, in, s.overworld()).map(r -> r.value().assemble(in)).orElse(ItemStack.EMPTY);
	}

	private static void use(ServerPlayer p, BlockPos altar, ItemStack stack) {
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(altar), Direction.UP, altar, false));
	}

	private static void photos(ClientGameTestContext context, TestServerContext server, BlockPos altar) {
		Vec3 m = Vec3.atBottomCenterOf(altar);
		context.runOnClient(client -> client.gui.hud.toggle());
		context.waitTicks(100);
		Bot[] bot = new Bot[1];
		server.runOnServer(s -> {
			bot[0] = Bot.join(s, "Fighter");
			bot[0].player().snapTo(m.x + 9, m.y, m.z + 2, 90, 0);
		});
		server.runCommand("gamemode survival Fighter");
		server.runCommand("effect give Fighter resistance infinite 4 true");
		for (BossKind kind : BossKind.values()) {
			if (!kind.id.matches(SCENES)) {
				continue;
			}
			server.runCommand("time set " + new int[]{1500, 12300, 11900, 23300}[kind.ordinal()]);
			server.runCommand("season set " + kind.season.id() + " 5");
			server.runOnServer(s -> stand(bot[0], m));
			look(server, m.add(24, 17, 24), m.add(0, 1, 0));
			context.waitTicks(120);
			shot(context, "boss_circle_" + kind.season.id());
			server.runOnServer(s -> offer(bot[0].player(), altar, kind));
			look(server, m.add(14, 3, 10), m.add(0, 4, 0));
			context.waitTicks(72);
			shot(context, "boss_" + kind.id + "_rise");
			context.waitTicks(28);
			for (int i = 0; i < MOMENTS[kind.ordinal()].length; i++) {
				int act = SeasonBoss.OWN + i % 6;
				server.runOnServer(s -> {
					stand(bot[0], m);
					SeasonBoss b = boss(s, altar);
					b.snapTo(m.x, m.y + 0.5, m.z, -80, 0);
					b.begin(act);
				});
				context.waitTicks(MOMENTS[kind.ordinal()][i] - 4);
				Vec3 at = server.computeOnServer(s -> boss(s, altar).position());
				look(server, kind == BossKind.HOLLOW_REAPER ? at.add(9.5, 2.4, 5.5) : at.add(12, 2.6, 7.5), at.add(1, kind == BossKind.HOLLOW_REAPER ? 3.4 : 3.8, 0));
				context.waitTicks(4);
				shot(context, "boss_" + kind.id + "_" + (i + 1));
			}
			server.runCommand("kill @e[type=livingseasons:" + kind.id + "]");
			context.waitTicks(40);
			shot(context, "boss_" + kind.id + "_dies");
			context.waitTicks(80);
			server.runCommand("kill @e[type=item]");
			server.runCommand("kill @e[type=experience_orb]");
		}
		server.runOnServer(s -> bot[0].leave());
	}

	private static void stand(Bot bot, Vec3 m) {
		ServerPlayer p = bot.player();
		p.setHealth(p.getMaxHealth());
		p.teleportTo(m.x + 11, m.y, m.z + 2);
	}

	static void offer(ServerPlayer p, BlockPos altar, BossKind kind) {
		use(p, altar, new ItemStack(BossItems.offering(kind)));
		check(!p.getInventory().contains(new ItemStack(BossItems.offering(kind))), "the altar does not take the offering of " + kind.id);
		boss(p.level().getServer(), altar);
	}

	static SeasonBoss boss(MinecraftServer s, BlockPos altar) {
		var all = s.overworld().getEntitiesOfClass(SeasonBoss.class, new AABB(altar).inflate(60), b -> !(b instanceof Harvestwing w && w.isShade()));
		check(all.size() == 1, all.size() + " bosses instead of one");
		return all.getFirst();
	}

	private static void look(TestServerContext server, Vec3 from, Vec3 at) {
		Vec3 d = at.subtract(from);
		server.runCommand(String.format(Locale.ROOT, "execute as @a[gamemode=spectator] run tp @s %.2f %.2f %.2f %.2f %.2f", from.x, from.y - 1.62, from.z, Math.toDegrees(Math.atan2(-d.x, d.z)), Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)))));
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1600, 900));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
