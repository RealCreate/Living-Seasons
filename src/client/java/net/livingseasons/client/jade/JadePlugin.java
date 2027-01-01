package net.livingseasons.client.jade;

import com.mojang.blaze3d.platform.Window;
import net.livingseasons.client.bars.BossBars;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.dragon.ElderRenderer;
import net.livingseasons.client.hud.SeasonDial;
import net.livingseasons.client.people.PeopleClient;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.dragon.WakingEggBlock;
import net.livingseasons.life.SeasonalLife;
import net.livingseasons.people.Mayors;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.work.Work;
import net.livingseasons.work.Worker;
import net.livingseasons.world.Climate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.Rect2f;

import java.util.Set;

/**
 * Our lines in Jade. Only Jade itself loads this class, through the entrypoint in fabric.mod.json. Everything here is known to
 * the player's own game, so it works on servers without Jade. Each part has a switch in Jade's settings, named config.jade.plugin_livingseasons.*.
 */
public final class JadePlugin implements IWailaPlugin {
	/** Half the width of the season dial at its largest. */
	private static final int DIAL = 108;

	@Override
	public void registerClient(IWailaClientRegistration jade) {
		jade.registerEntityComponent(new Dragons(), Dragon.class);
		jade.registerEntityComponent(new Villagers(), Villager.class);
		jade.registerBlockComponent(new Crops(), Block.class);
		jade.registerBlockComponent(new Eggs(), WakingEggBlock.class);
		// Whoever can't see the elder dragon must not read its name in thin air.
		jade.addRayTraceCallback((hit, accessor, original) -> hidden(accessor) ? null : accessor);
		// Jade hangs at the top of the screen like the season dial, so it goes below it, as the boss bars do.
		jade.addBeforeRenderCallback((box, at, g, accessor) -> {
			moved = belowDial(at.rect);
			at.rect.setY(at.rect.getY() + moved);
			return false;
		});
		jade.addAfterRenderCallback((box, at, g, accessor) -> at.rect.setY(at.rect.getY() - moved));
	}

	private static float moved;

	private static int belowDial(Rect2f box) {
		Window window = Minecraft.getInstance().getWindow();
		float middle = window.getGuiScaledWidth() / 2f;
		boolean under = box.getY() < window.getGuiScaledHeight() / 3f && box.getX() < middle + DIAL && box.getRight() > middle - DIAL;
		// Jade makes room for Minecraft's boss bars by itself, but does not see ours.
		return under ? SeasonDial.height() + (int) Math.max(0, BossBars.height() - box.getY()) : 0;
	}

	private static boolean hidden(Accessor<?> accessor) {
		return accessor instanceof EntityAccessor at && at.getEntity() instanceof ElderDragon elder && !ElderRenderer.seen(elder);
	}

	private static MutableComponent text(String key, Object... with) {
		return Component.translatable("livingseasons.jade." + key, with);
	}

	private static final class Dragons implements IEntityComponentProvider {
		@Override
		public void appendTooltip(ITooltip tip, EntityAccessor at, IPluginConfig config) {
			if (!(at.getEntity() instanceof Dragon dragon) || dragon instanceof ElderDragon) {
				return;
			}
			if (dragon instanceof net.livingseasons.dragon.Drake drake) {
				tip.add(Component.translatable("livingseasons.dragon.coat." + drake.coat()).withStyle(drake.isRare() ? ChatFormatting.GOLD : ChatFormatting.GRAY));
			} else {
				tip.add(Component.translatable("livingseasons.dragon.kind." + dragon.kind().getSerializedName()).withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			float growth = dragon.growth();
			// It learns to fly long before it is grown, and grows on for long after.
			tip.add(growth >= 1 ? text(growth >= Dragon.ANCIENT ? "ancient" : "grown") : text("growth", (int) (growth * 100)));
		}

		@Override
		public Identifier getUid() {
			return LivingSeasons.id("dragon");
		}
	}

	private static final class Villagers implements IEntityComponentProvider {
		@Override
		public void appendTooltip(ITooltip tip, EntityAccessor at, IPluginConfig config) {
			Person person = at.getEntity() instanceof Villager villager ? People.of(villager) : null;
			if (person == null) {
				return;
			}
			Villager villager = (Villager) at.getEntity();
			if (!villager.hasCustomName()) {
				tip.replace(JadeIds.CORE_OBJECT_NAME, Component.literal(person.fullName()));
			}
			tip.remove(JadeIds.MC_VILLAGER_PROFESSION);
			int office = villager.getAttachedOrElse(Mayors.OFFICE, 0);
			if (office != 0) {
				tip.add(Component.translatable("livingseasons.mayor." + (office == Mayors.MAYOR ? "mayor" : person.woman() ? "is_wife" : "is_husband")).withStyle(ChatFormatting.GOLD));
			}
			Worker worker = villager.getAttached(Work.WORKER);
			if (worker != null) {
				tip.add(text("job", Component.translatable(worker.job().key()), Component.translatable(worker.rank(worker.job()).key())));
			} else if (office == 0) {
				tip.add(PeopleClient.job(villager));
			}
			tip.add(Component.translatable(person.feelingKey()).withStyle(ChatFormatting.GRAY));
		}

		@Override
		public Identifier getUid() {
			return LivingSeasons.id("villager");
		}

		/** After Jade's own lines, one of which it replaces. */
		@Override
		public int getDefaultPriority() {
			return 1000;
		}
	}

	private static final class Crops implements IBlockComponentProvider {
		@Override
		public void appendTooltip(ITooltip tip, BlockAccessor at, IPluginConfig config) {
			Level level = at.getLevel();
			BlockPos pos = at.getPosition();
			BlockState state = at.getBlockState();
			if (!SeasonalLife.isPlant(state) || SeasonalLife.isRipe(state)) {
				return;
			}
			if (!Climate.canGrow(level, pos)) {
				tip.add(text("cold").withStyle(ChatFormatting.AQUA));
				return;
			}
			Set<Season> best = SeasonalLife.seasons(level, pos, state);
			if (best.isEmpty()) {
				return;
			}
			if (best.contains(SeasonClock.season())) {
				tip.add(text("in_season").withStyle(ChatFormatting.GREEN));
			} else {
				tip.add(text("slow").withStyle(ChatFormatting.YELLOW));
				MutableComponent names = Component.empty();
				for (Season season : best) {
					names.append(names.getSiblings().isEmpty() ? "" : ", ").append(text(season.id()));
				}
				tip.add(text("likes", names).withStyle(ChatFormatting.GRAY));
			}
		}

		@Override
		public Identifier getUid() {
			return LivingSeasons.id("crops");
		}
	}

	private static final class Eggs implements IBlockComponentProvider {
		@Override
		public void appendTooltip(ITooltip tip, BlockAccessor at, IPluginConfig config) {
			boolean ready = at.getBlockState().getValue(WakingEggBlock.CRACKS) == WakingEggBlock.READY;
			boolean warm = WakingEggBlock.isWarm(at.getLevel(), at.getPosition());
			tip.add(text(ready ? "egg_ready" : warm ? "egg_warm" : "egg_cold").withStyle(ready ? ChatFormatting.GREEN : warm ? ChatFormatting.GOLD : ChatFormatting.AQUA));
		}

		@Override
		public Identifier getUid() {
			return LivingSeasons.id("dragon_egg");
		}
	}
}
