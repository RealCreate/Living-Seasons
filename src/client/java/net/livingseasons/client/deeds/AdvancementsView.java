package net.livingseasons.client.deeds;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementTree;

import java.util.Map;

/** What the client knows about advancements. The game's own class implements it through a mixin. */
public interface AdvancementsView {
	Map<AdvancementHolder, AdvancementProgress> livingseasons$progress();

	AdvancementTree livingseasons$tree();
}
