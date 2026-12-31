package net.livingseasons.halls;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Holds a share of its own for every player who opens it. When the hall is full again, so is this. */
public class CofferEntity extends BlockEntity {
	private record Share(UUID who, int filling, List<ItemStack> items) {
		static final Codec<Share> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("who").forGetter(Share::who),
			Codec.INT.fieldOf("filling").forGetter(Share::filling),
			ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(Share::items)
		).apply(i, Share::new));
	}

	private final Map<UUID, Share> shares = new HashMap<>();

	public CofferEntity(BlockPos pos, BlockState state) {
		super(HallBlocks.COFFER_ENTITY, pos, state);
	}

	void open(ServerPlayer player) {
		ServerLevel level = player.level();
		Halls.Found hall = Halls.at(level, worldPosition);
		if (hall == null || player.isSpectator()) {
			return; // one that someone placed has nothing in it
		}
		int filling = hall.state().filling();
		Share share = shares.get(player.getUUID());
		SimpleContainer box = new SimpleContainer(27) {
			@Override
			public void setChanged() {
				super.setChanged();
				keep(player, filling, this);
			}

			@Override
			public boolean stillValid(Player who) {
				return !isRemoved() && who.position().closerThan(Vec3.atCenterOf(worldPosition), 8);
			}
		};
		if (share != null && share.filling == filling) {
			for (int i = 0; i < share.items.size(); i++) {
				box.setItem(i, share.items.get(i).copy());
			}
		} else {
			fill(level, player, hall, box);
			keep(player, filling, box);
			Deeds.event(player, "hall_coffer", hall.plan().house.id, 1);
		}
		level.playSound(null, worldPosition, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.6f, 0.6f);
		player.openMenu(new SimpleMenuProvider((id, inventory, who) -> ChestMenu.threeRows(id, inventory, box), Component.translatable("livingseasons.hall_coffer." + hall.plan().house.id)));
	}

	private void fill(ServerLevel level, ServerPlayer player, Halls.Found hall, SimpleContainer box) {
		boolean rich = hall.plan().rich.contains(hall.local(worldPosition));
		LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/hall_" + hall.plan().house.id + (rich ? "_rich" : ""))));
		LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(worldPosition)).withOptionalParameter(LootContextParams.THIS_ENTITY, player).withLuck(player.getLuck()).create(LootContextParamSets.CHEST);
		table.fill(box, params, level.getRandom().nextLong());
		int more = HallRewards.more(level, player, hall, rich);
		for (int i = 0; i < more; i++) {
			// In its own season, and for a riddle solved, there is more of the house's own.
			box.addItem(HallRewards.material(level, hall.plan().house));
		}
	}

	private void keep(ServerPlayer player, int filling, SimpleContainer box) {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < box.getContainerSize(); i++) {
			items.add(box.getItem(i).copy());
		}
		shares.put(player.getUUID(), new Share(player.getUUID(), filling, items));
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		shares.clear();
		input.read("shares", Share.CODEC.listOf()).orElse(List.of()).forEach(s -> shares.put(s.who, s));
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("shares", Share.CODEC.listOf(), List.copyOf(shares.values()));
	}
}
