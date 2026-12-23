package com.yungnickyoung.minecraft.travelerstitles.module;

import java.util.List;

/** What the original lets players set. Here Living Seasons only turns the titles on or off, see TitleRenderManager. */
public class ConfigModule {
    public final Biomes biomes = new Biomes();
    public final Dimensions dimensions = new Dimensions();

    public static class Biomes {
        public int textFadeInTime = 10;
        public int textDisplayTime = 50;
        public int textFadeOutTime = 10;
        public int textCooldownTime = 80;
        public float textSize = 1.5f;
        public List<String> biomeBlacklist = List.of("minecraft:the_end", "minecraft:river", "minecraft:frozen_river");
        public int recentBiomeCacheSize = 5;
        public boolean onlyUpdateAtSurface = true;
    }

    public static class Dimensions {
        public int textFadeInTime = 10;
        public int textDisplayTime = 70;
        public int textFadeOutTime = 20;
        public float textSize = 2.0f;
    }
}
