package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/** A trader's trip to another village and back. It goes on by itself; what can be seen of it on the road is a {@link net.livingseasons.caravans.TradeCart}. */
final class Errand {
	static final Codec<Errand> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.CODEC.fieldOf("trader").forGetter(e -> e.trader),
		Codec.STRING.fieldOf("name").forGetter(e -> e.name),
		Codec.STRING.fieldOf("to").forGetter(e -> e.to),
		Codec.INT.fieldOf("chunk_x").forGetter(e -> e.chunkX),
		Codec.INT.fieldOf("chunk_z").forGetter(e -> e.chunkZ),
		Codec.INT.fieldOf("length").forGetter(e -> e.length),
		ItemStack.CODEC.listOf().fieldOf("goods").forGetter(e -> e.goods),
		ItemStack.CODEC.listOf().fieldOf("bought").forGetter(e -> e.bought),
		Codec.INT.fieldOf("emeralds").forGetter(e -> e.emeralds),
		Codec.DOUBLE.fieldOf("walked").forGetter(e -> e.walked),
		Codec.BOOL.fieldOf("met").forGetter(e -> e.met),
		Codec.BOOL.fieldOf("robbed").forGetter(e -> e.robbed)
	).apply(i, Errand::new));

	/** How long they stay at the market, in blocks of the way. */
	static final int STAY = 200;

	final UUID trader;
	/** Of the trader, and of the village they go to, which may not be known. */
	final String name, to;
	final int chunkX, chunkZ, length;
	final List<ItemStack> goods;
	/** What they bring home. */
	List<ItemStack> bought;
	int emeralds;
	/** How far they have come on the way there, at the market, and back. Below 0 they have not left yet. */
	double walked;
	/** Whether robbers have come already, and whether they got something. */
	boolean met, robbed;

	Errand(UUID trader, String name, String to, int chunkX, int chunkZ, int length, List<ItemStack> goods, List<ItemStack> bought, int emeralds, double walked, boolean met, boolean robbed) {
		this.trader = trader;
		this.name = name;
		this.to = to;
		this.chunkX = chunkX;
		this.chunkZ = chunkZ;
		this.length = length;
		this.goods = List.copyOf(goods);
		this.bought = List.copyOf(bought);
		this.emeralds = emeralds;
		this.walked = walked;
		this.met = met;
		this.robbed = robbed;
	}

	boolean isBack() {
		return walked >= length + STAY;
	}

	boolean isThere() {
		return walked >= length && !isBack();
	}

	boolean isDone() {
		return walked >= 2.0 * length + STAY;
	}

	/** Robbers take four parts in ten. */
	void rob() {
		robbed = true;
		emeralds -= Math.round(emeralds * 0.4f);
		bought = bought.stream().map(s -> s.copyWithCount(s.getCount() - Math.round(s.getCount() * 0.4f))).filter(s -> !s.isEmpty()).toList();
	}
}
