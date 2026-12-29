package net.livingseasons.client.people;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.robbers.RobberPayloads.Answer;
import net.livingseasons.robbers.RobberPayloads.Page;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.npc.villager.Villager;
import org.jspecify.annotations.Nullable;

/** Someone who was just let out of a cage: who they are on the left page, and where they can go on the right. */
public final class RescueScreen extends BookScreen {
	private static final int FACE = 5;
	private final Page page;

	private RescueScreen(Page page) {
		super(Component.translatable("livingseasons.robbers.where"));
		this.page = page;
	}

	static void listen() {
		ClientPlayNetworking.registerGlobalReceiver(Page.TYPE, (payload, context) -> ClientCompat.setScreen(context.client(), new RescueScreen(payload)));
	}

	private @Nullable Villager villager() {
		return minecraft != null && minecraft.level != null && minecraft.level.getEntity(page.villager()) instanceof Villager v && People.of(v) != null ? v : null;
	}

	private void answer(boolean withUs) {
		if (ClientPlayNetworking.canSend(Answer.TYPE)) {
			ClientPlayNetworking.send(new Answer(page.villager(), withUs));
		}
		onClose();
	}

	@Override
	void build() {
		WordButton home = addRenderableWidget(new WordButton(RIGHT + 2, 50, PAGE_W - 4, Component.translatable("livingseasons.robbers.go_home"), BLUE, () -> answer(false)));
		WordButton us = addRenderableWidget(new WordButton(RIGHT + 2, 124, PAGE_W - 4, Component.translatable("livingseasons.robbers.go_us"), Seals.GREEN, () -> answer(true)));
		us.active = !page.home().isEmpty();
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		Villager villager = villager();
		if (villager == null) {
			return;
		}
		Person person = People.of(villager);
		title(g, Component.literal(person.fullName()), LEFT);
		int x = LEFT + (PAGE_W - 8 * FACE) / 2, y = 46;
		g.fill(x - 10, y - 6, x + 8 * FACE + 10, y + 9 * FACE + 8, TROUGH_EDGE);
		g.fillGradient(x - 9, y - 5, x + 8 * FACE + 9, y + 9 * FACE + 7, 0xFFC8D8D4, 0xFFA8B488);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(FACE, FACE);
		PeopleClient.face(g, person.woman(), false, person.look(), 0, 0);
		g.pose().popMatrix();
		part(g, LEFT + 1, 108, 0, 160, 160, 7);
		text(g, Component.literal("\u201c").append(Component.translatable("livingseasons.robbers.thanks." + (1 + Math.floorMod(person.look() >> 9, 4)), minecraft.player.getName())).append("\u201d"), LEFT + 4, 122, PAGE_W - 8, Seals.INK, 6);
		title(g, getTitle(), RIGHT);
		text(g, page.town().isEmpty() ? Component.translatable("livingseasons.robbers.go_home.unknown") : Component.translatable("livingseasons.robbers.go_home.about", page.town()), RIGHT + 6, 72, PAGE_W - 12, Seals.FADED, 4);
		part(g, RIGHT + 1, 112, 0, 160, 160, 7);
		text(g, page.home().isEmpty() ? Component.translatable("livingseasons.robbers.go_us.none") : Component.translatable("livingseasons.robbers.go_us.about", person.name(), page.home()), RIGHT + 6, 146, PAGE_W - 12, Seals.FADED, 4);
	}

	@Override
	public void tick() {
		super.tick();
		Villager villager = villager();
		if (villager == null || !villager.isAlive() || villager.distanceTo(minecraft.player) > 8) {
			onClose();
		}
	}
}
