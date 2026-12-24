package net.livingseasons.client.book;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.band.Band;
import net.livingseasons.band.BandPayloads.Tell;
import net.livingseasons.band.BandPayloads.Tell.Command;
import net.livingseasons.band.Bands;
import net.livingseasons.band.Member;
import net.livingseasons.band.Role;
import net.livingseasons.client.band.FighterRenderer;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.story.StoryBook;
import net.livingseasons.story.StoryBook.Chapter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everyone who goes with you: the companions on the left, the soldiers and the orders on the right. */
final class BandPages {
	private static final int ROW = 6;
	private static final int MOST_SHOWN = 18;

	private final OpenBook book;
	/** The member that orders go to, or 0 for everyone. */
	private int chosen;
	/** The soldier to send away at a second click. */
	private int leaving;

	private BandPages(OpenBook book) {
		this.book = book;
	}

	static void add(OpenBook book, List<Page> pages) {
		BandPages both = new BandPages(book);
		pages.add(both.new Companions());
		pages.add(both.new Soldiers());
	}

	private Band band() {
		return Bands.of(book.player());
	}

	private long now() {
		return book.player().level().getGameTime();
	}

	private long minutes(Member m) {
		return Math.max(1, (m.back() - now() + 1199) / 1200);
	}

	private abstract class BandPage extends Page {
		BandPage() {
			super(BandPages.this.book);
		}

		@Override
		int state() {
			return band().hashCode();
		}

		/** Someone whom orders can go to. */
		abstract class MemberSpot extends Spot {
			final @Nullable Member member;

			MemberSpot(@Nullable Member member, int x, int y, int w, int h, Component name) {
				super(x, y, w, h, name);
				this.member = member;
			}

			boolean isChosen() {
				return member != null && member.id() == chosen;
			}

			int frame() {
				return isChosen() ? Art.BLUE : lit() && member != null ? Art.GOLD_LIGHT : member != null && member.isOut(now()) ? Art.GOLD : Art.TROUGH;
			}

			@Override
			public void onPress(InputWithModifiers input) {
				if (member != null) {
					chosen = isChosen() ? 0 : member.id();
					leaving = 0;
					book.rebuild();
				}
			}

			List<Component> about(Member m) {
				List<Component> lines = new ArrayList<>();
				lines.add(Art.gold(m.title()));
				lines.add(Art.plain(m.role().about()));
				lines.add(Component.translatable("livingseasons.band.at_level", m.level(), Member.MAX_LEVEL).withStyle(net.minecraft.ChatFormatting.WHITE));
				lines.add(m.isHurt(now()) ? Art.red(Component.translatable("livingseasons.band.hurt", minutes(m)))
					: Art.plain(Component.translatable("livingseasons.band.order." + m.order().getSerializedName())));
				return lines;
			}
		}
	}

	private final class Companions extends BandPage {
		@Override
		void build() {
			int n = 0;
			for (Role role : Role.values()) {
				if (role.companion) {
					add(new CompanionSpot(role, band().companion(role), X + 2 + n % 2 * 81, 36 + n / 2 * 54));
					n++;
				}
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.band"));
		}

		private final class CompanionSpot extends MemberSpot {
			private final Role role;

			CompanionSpot(Role role, @Nullable Member member, int x, int y) {
				super(member, x, y, 77, 50, member == null ? Component.translatable("livingseasons.band.unknown") : role.title());
				this.role = role;
			}

			@Override
			List<Component> lines() {
				if (member != null) {
					return about(member);
				}
				List<Component> lines = new ArrayList<>();
				lines.add(Art.gold(getMessage()));
				for (Chapter chapter : StoryBook.CHAPTERS) {
					if (chapter.who() == role) {
						lines.add(Art.plain(Component.translatable("livingseasons.band.unknown.about", Component.translatable("livingseasons.story." + chapter.id()))));
					}
				}
				return lines;
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				g.fill(x, y, x + 36, y + 36, Seals.INK);
				g.fill(x + 1, y + 1, x + 35, y + 35, frame());
				g.fill(x + 2, y + 2, x + 34, y + 34, member == null ? 0xFFBFA57A : 0xFF5E4A34);
				if (member == null) {
					Seals.centered(g, font, Seals.heading(font, Component.literal("?"), 30), x + 18, y + 14, Seals.FADED);
					Seals.centered(g, font, Component.literal("..."), x + 18, y + 38, Seals.FADED);
					return;
				}
				FighterRenderer.face(g, role, 0, x + 2, y + 2, 4);
				boolean hurt = member.isHurt(now());
				if (hurt) {
					g.fill(x + 2, y + 2, x + 34, y + 34, 0x90681814);
					Seals.centered(g, font, Component.literal(minutes(member) + "m"), x + 18, y + 14, 0xFFFFF4D2);
				} else if (member.order() == Member.Order.REST) {
					g.fill(x + 2, y + 2, x + 34, y + 34, Art.VEIL);
				}
				g.text(font, cut(role.title().copy(), w), x + 1, y + 39, isChosen() ? Art.BLUE : hurt ? Seals.RED : Seals.INK, false);
				// How far they have come, and how well they are.
				Seals.centered(g, font, Component.literal(String.valueOf(member.level())), x + 56, y + 5, Seals.GOLD_INK);
				Art.bar(g, x + 39, y + 17, 34, 6, member.level() >= Member.MAX_LEVEL ? 1 : member.xp() / (float) member.need(), Seals.GREEN);
				Art.bar(g, x + 39, y + 26, 34, 6, hurt ? 0 : member.health(), Seals.RED);
			}
		}
	}

	private final class Soldiers extends BandPage {
		@Override
		void build() {
			Band band = band();
			if (chosen != 0 && band.get(chosen) == null) {
				chosen = 0;
			}
			int n = 0;
			for (Member m : band.members()) {
				if (!m.role().companion && n < MOST_SHOWN) {
					add(new SoldierSpot(m, X + 3 + n % ROW * 27, 52 + n / ROW * 27));
					n++;
				}
			}
			if (band.members().isEmpty()) {
				return;
			}
			Member one = band.get(chosen);
			List<Command> commands = one == null ? List.of(Command.FOLLOW, Command.HOLD, Command.CHARGE)
				: one.role().companion ? List.of(Command.FOLLOW, Command.HOLD, Command.REST) : List.of(Command.FOLLOW, Command.HOLD, Command.REST, Command.DISMISS);
			int w = (W - 4 - 4 * (commands.size() - 1)) / commands.size();
			for (int i = 0; i < commands.size(); i++) {
				add(new OrderSpot(commands.get(i), X + 2 + i * (w + 4), 168, w));
			}
		}

		@Override
		void draw(GuiGraphicsExtractor g) {
			title(g, Component.translatable("livingseasons.band.soldiers"));
			long have = band().soldiers();
			int most = Bands.mostSoldiers(player());
			String of = have + "/" + most;
			int right = X + W - 4 - font.width(of);
			Art.bar(g, X + 4, 38, right - X - 10, 7, have / (float) Math.max(1, most), Art.GOLD);
			g.text(font, of, right, 38, Seals.INK, false);
			if (have == 0) {
				writeCentered(g, Component.translatable("livingseasons.band.no_soldiers"), 74, W - 16, Seals.FADED);
			}
			if (!band().members().isEmpty()) {
				Art.divider(g, X + 1, 140);
				Member one = band().get(chosen);
				Seals.centered(g, font, cut(one == null ? Component.translatable("livingseasons.band.everyone") : one.title().copy(), W), MIDDLE, 153, one == null ? Seals.INK : Art.BLUE);
			}
		}

		private final class SoldierSpot extends MemberSpot {
			SoldierSpot(Member member, int x, int y) {
				super(member, x, y, 22, 22, member.title());
			}

			@Override
			List<Component> lines() {
				return about(member);
			}

			@Override
			void drawOnPage(GuiGraphicsExtractor g) {
				g.fill(x, y, x + 22, y + 22, Seals.INK);
				g.fill(x + 1, y + 1, x + 21, y + 21, frame());
				FighterRenderer.face(g, member.role(), member.look(), x + 3, y + 3, 2);
				if (!member.isOut(now())) {
					g.fill(x + 3, y + 3, x + 19, y + 19, Art.VEIL);
				} else if (member.health() < 0.99f) {
					g.fill(x + 3, y + 17, x + 19, y + 19, 0xFF681814);
					g.fill(x + 3, y + 17, x + 3 + Math.round(16 * member.health()), y + 19, 0xFFCC523A);
				}
			}
		}

		private final class OrderSpot extends WordSpot {
			private final Command command;

			OrderSpot(Command command, int x, int y, int w) {
				super(x, y, w, 18, Component.translatable("livingseasons.band.command." + command.name().toLowerCase(Locale.ROOT)),
					command == Command.DISMISS || command == Command.CHARGE ? Seals.RED : Art.BLUE);
				this.command = command;
			}

			@Override
			boolean isOn() {
				Member one = band().get(chosen);
				return one != null && one.order().name().equals(command.name());
			}

			@Override
			public void onPress(InputWithModifiers input) {
				if (command == Command.DISMISS && leaving != chosen) {
					leaving = chosen;
					return;
				}
				leaving = 0;
				if (ClientPlayNetworking.canSend(Tell.TYPE)) {
					ClientPlayNetworking.send(new Tell(chosen, command));
				}
			}

			@Override
			List<Component> lines() {
				Member one = band().get(chosen);
				return command == Command.DISMISS && leaving == chosen ? List.of(Art.red(Component.translatable("livingseasons.band.sure")))
					: List.of(Art.gold(one == null ? Component.translatable("livingseasons.band.everyone") : one.title()),
					Art.plain(Component.translatable("livingseasons.band.command." + command.name().toLowerCase(Locale.ROOT) + ".about")));
			}
		}
	}
}
