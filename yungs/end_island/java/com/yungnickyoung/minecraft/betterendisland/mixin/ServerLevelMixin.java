package com.yungnickyoung.minecraft.betterendisland.mixin;

import com.yungnickyoung.minecraft.betterendisland.BetterEndIslandCommon;
import com.yungnickyoung.minecraft.betterendisland.world.ExtraFightData;
import com.yungnickyoung.minecraft.betterendisland.world.IBetterDragonFight;
import com.yungnickyoung.minecraft.betterendisland.world.IPrimaryLevelData;
import com.yungnickyoung.minecraft.betterendisland.world.util.WorldgenUtils;
import net.livingseasons.yungs.Yungs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    /** How close to the middle of the island a player has to come for the first dragon to be called. */
    @Unique
    private static final double SUMMON_DISTANCE = 25.0D;

    @Shadow
    @Nullable
    private EnderDragonFight dragonFight;

    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void betterendisland_attachExtraData1(CallbackInfo ci) {
        if (this.dragonFight == null || !Yungs.has(BetterEndIslandCommon.MOD_ID)) return;
        if (!(this.server.getWorldData() instanceof IPrimaryLevelData levelData)) return;

        ExtraFightData extraFightData = levelData.getExtraEnderDragonFightData();
        IBetterDragonFight betterDragonFight = (IBetterDragonFight) this.dragonFight;
        betterDragonFight.setIsFirstExitPortalSpawn(extraFightData.firstExitPortalSpawn());
        betterDragonFight.setHasDragonEverSpawned(extraFightData.hasDragonEverSpawned());
        betterDragonFight.setNumTimesDragonKilled(extraFightData.numTimesDragonKilled());
    }

    @Inject(method = "saveLevelData", at = @At("HEAD"))
    private void betterendisland_attachExtraData2(CallbackInfo ci) {
        if (this.dragonFight == null || !Yungs.has(BetterEndIslandCommon.MOD_ID)) return;
        if (!(this.server.getWorldData() instanceof IPrimaryLevelData levelData)) return;

        IBetterDragonFight betterDragonFight = (IBetterDragonFight) this.dragonFight;
        levelData.setExtraEnderDragonFightData(new ExtraFightData(
                betterDragonFight.isFirstExitPortalSpawn(),
                betterDragonFight.hasDragonEverSpawned(),
                betterDragonFight.getNumTimesDragonKilled()));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void betterendisland_tickInitialDragonSummonTrigger(BooleanSupplier haveTime, CallbackInfo ci) {
        if (this.dragonFight == null || !Yungs.has(BetterEndIslandCommon.MOD_ID)) return;

        ServerLevel level = (ServerLevel) (Object) this;
        IBetterDragonFight betterDragonFight = (IBetterDragonFight) this.dragonFight;

        // Call the first dragon once a player comes close to the middle of the island
        if (!betterDragonFight.hasDragonEverSpawned()
                && betterDragonFight.getDragonRespawnStage() == null
                && level.getGameTime() % 5 == 0) {
            for (ServerPlayer player : level.players()) {
                if (EntitySelector.NO_SPECTATORS.test(player)
                        && WorldgenUtils.distSqr(0, 0, player.getX(), player.getZ()) < SUMMON_DISTANCE * SUMMON_DISTANCE) {
                    betterDragonFight.doInitialDragonSpawn();
                    break;
                }
            }
        }

        betterDragonFight.tickBellSound();
    }
}
