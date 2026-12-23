package com.yungnickyoung.minecraft.travelerstitles.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

import java.util.LinkedList;
import java.util.function.Predicate;

/**
 * One line of text that fades in and out, in the letters of the Living Seasons books, with a golden rule below it.
 */
public class TitleRenderer<T> {
    /** The font belongs to Living Seasons. The game uses its own letters if it is missing. */
    private static final Style LETTERS = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("livingseasons", "heading")));
    private static final int TEXT = 0xFFF4D2;
    private static final int OUTLINE = 0x24140C;
    private static final int GOLD = 0xD9A441;
    private static final int GOLD_SHADE = 0x7A4E1C;

    public final LinkedList<T> recentEntries = new LinkedList<>();
    public @Nullable Component displayedTitle = null;
    public int titleTimer = 0;
    public int cooldownTimer = 0;

    private final int maxRecentListSize;
    private final int titleFadeInTicks;
    private final int titleDisplayTime;
    private final int titleFadeOutTicks;
    private final float titleTextSize;
    private int titleTextcolor = TEXT;

    public TitleRenderer(int maxRecentListSize, int fadeInTicks, int displayTicks, int fadeOutTicks, float textSize) {
        this.maxRecentListSize = maxRecentListSize;
        this.titleFadeInTicks = fadeInTicks;
        this.titleDisplayTime = displayTicks;
        this.titleFadeOutTicks = fadeOutTicks;
        this.titleTextSize = textSize;
    }

    /**
     * @param top where the letters begin, from the top of the screen
     */
    public void renderText(GuiGraphicsExtractor guiGraphics, Font font, float partialTicks, int top) {
        if (displayedTitle == null || titleTimer <= 0) return;

        float age = (float) titleTimer - partialTicks;
        int opacity = 255;
        if (titleTimer > titleFadeOutTicks + titleDisplayTime) {
            float r = (float) (titleFadeInTicks + titleDisplayTime + titleFadeOutTicks) - age;
            opacity = (int) (r * 255.0F / (float) titleFadeInTicks);
        }
        if (titleTimer <= titleFadeOutTicks) {
            opacity = (int) (age * 255.0F / (float) titleFadeOutTicks);
        }
        opacity = Math.clamp(opacity, 0, 255);
        if (opacity <= 8) return;

        int width = font.width(displayedTitle);
        // A long name in a small window is drawn smaller
        float size = Math.min(titleTextSize, (guiGraphics.guiWidth() - 24f) / Math.max(1, width));

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().translate(guiGraphics.guiWidth() / 2f, top);
        guiGraphics.pose().scale(size, size);
        int x = -width / 2;
        int outline = ARGB.color(opacity, OUTLINE);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) guiGraphics.text(font, displayedTitle, x + dx, 2 + dy, outline, false);
            }
        }
        guiGraphics.text(font, displayedTitle, x, 2, ARGB.color(opacity, titleTextcolor), false);
        guiGraphics.pose().popMatrix();

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().translate(guiGraphics.guiWidth() / 2f, top + 15 * size);
        rule(guiGraphics, Math.max(40, (int) (width * size / 2) + 10), opacity);
        guiGraphics.pose().popMatrix();
    }

    /** A line that gets thinner to both ends, with a lozenge in the middle. */
    private static void rule(GuiGraphicsExtractor guiGraphics, int half, int opacity) {
        int gold = ARGB.color(opacity, GOLD), shade = ARGB.color(opacity, GOLD_SHADE), outline = ARGB.color(opacity, OUTLINE);
        guiGraphics.fill(-half * 2 / 3 - 1, -1, half * 2 / 3 + 1, 3, outline);
        guiGraphics.fill(-half - 1, 0, half + 1, 2, outline);
        for (int i = 1; i <= 4; i++) guiGraphics.fill(-i, i - 4, i, 6 - i, outline);
        guiGraphics.fill(-half, 0, half, 1, gold);
        guiGraphics.fill(-half * 2 / 3, 1, half * 2 / 3, 2, shade);
        for (int i = 1; i <= 3; i++) guiGraphics.fill(-i, i - 3, i, 5 - i, gold);
        guiGraphics.fill(-1, 0, 1, 2, ARGB.color(opacity, 0x9E2A1E));
    }

    public void tick() {
        if (titleTimer > 0) --titleTimer;
        if (cooldownTimer > 0) --cooldownTimer;
    }

    public void displayTitle(Component titleText, @Nullable String color) {
        displayedTitle = titleText.copy().withStyle(LETTERS);
        titleTimer = titleFadeInTicks + titleDisplayTime + titleFadeOutTicks;
        titleTextcolor = TEXT;
        if (color != null) {
            try {
                titleTextcolor = Integer.parseInt(color, 16);
            } catch (NumberFormatException ignored) {
                // A translation with a broken colour gets the usual one
            }
        }
    }

    public void clearTimer() {
        titleTimer = 0;
    }

    public void reset() {
        titleTimer = 0;
        cooldownTimer = 0;
        displayedTitle = null;
        recentEntries.clear();
    }

    public void addRecentEntry(T entry) {
        if (this.recentEntries.size() >= this.maxRecentListSize) {
            this.recentEntries.removeFirst();
        }
        recentEntries.addLast(entry);
    }

    public boolean matchesAnyRecentEntry(Predicate<T> entryMatchPredicate) {
        return this.recentEntries.stream().anyMatch(entryMatchPredicate);
    }
}
