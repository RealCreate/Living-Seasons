package com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier;

import com.yungnickyoung.minecraft.yungsapi.mixin.BeardifierMixin;
import com.yungnickyoung.minecraft.yungsapi.world.structure.YungJigsawStructure;
import com.yungnickyoung.minecraft.yungsapi.world.structure.jigsaw.element.YungJigsawPoolElement;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.adaptations.EnhancedTerrainAdaptation;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.adaptations.NoneAdaptation;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.aquiferoverride.AquiferOverride;
import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.aquiferoverride.NoneAquiferOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What {@link EnhancedTerrainAdaptation}s do to the terrain of one chunk: they add to its density, and can replace the
 * water and lava of aquifers.
 *
 * <p>Changed for Living Seasons: 26.4 samples density for a whole volume at once, so this is no longer a set of helpers
 * that are called for each block. It only looks at blocks inside the box that can be affected.</p>
 */
public final class EnhancedBeardifier {
    private final List<EnhancedBeardifierRigid> pieces;
    private final List<EnhancedJigsawJunction> junctions;
    private final BoundingBox affectedBox;
    private final boolean overridesAquifers;

    private EnhancedBeardifier(List<EnhancedBeardifierRigid> pieces, List<EnhancedJigsawJunction> junctions, BoundingBox affectedBox) {
        this.pieces = pieces;
        this.junctions = junctions;
        this.affectedBox = affectedBox;
        this.overridesAquifers = pieces.stream().anyMatch(p -> p.pieceTerrainAdaptation().getAquiferOverride() != NoneAquiferOverride.INSTANCE)
                || junctions.stream().anyMatch(j -> j.pieceTerrainAdaptation().getAquiferOverride() != NoneAquiferOverride.INSTANCE);
    }

    /**
     * Collects the enhanced adaptations that reach into a chunk.
     * @return null if there are none
     */
    public static @Nullable EnhancedBeardifier forStructuresInChunk(StructureManager structureManager, ChunkPos chunkPos) {
        List<EnhancedBeardifierRigid> enhancedBeardifierRigidList = new ArrayList<>();
        List<EnhancedJigsawJunction> enhancedJunctionList = new ArrayList<>();
        int chunkMinBlockX = chunkPos.getMinBlockX();
        int chunkMinBlockZ = chunkPos.getMinBlockZ();
        List<StructureStart> structureStarts = structureManager.startsForStructure(chunkPos.x(), chunkPos.z(), structure -> structure instanceof YungJigsawStructure);
        for (StructureStart structureStart : structureStarts) {
            EnhancedTerrainAdaptation structureTerrainAdaptation = ((YungJigsawStructure) structureStart.getStructure()).enhancedTerrainAdaptation;

            // Determine max kernel radius in the structure.
            // Both the structure itself and any pieces may specify an enhanced terrain adaptation, so we must
            // check everything.
            int kernelRadius = structureTerrainAdaptation.getKernelRadius();
            for (StructurePiece structurePiece : structureStart.getPieces()) {
                if (structurePiece instanceof PoolElementStructurePiece poolPiece
                        && poolPiece.getElement() instanceof YungJigsawPoolElement yungElement
                        && yungElement.getEnhancedTerrainAdaptation().isPresent()) {
                    kernelRadius = Math.max(kernelRadius, yungElement.getEnhancedTerrainAdaptation().get().getKernelRadius());
                }
            }

            int maxKernelRadius = kernelRadius;
            if (maxKernelRadius <= 0) {
                continue;
            }

            // Use max kernel radius to get list of nearby pieces for this chunk.
            // A piece is considered nearby if its bounding box, when padded by maxKernelRadius, intersects this chunk.
            List<StructurePiece> nearbyPieces = structureStart.getPieces().stream()
                    .filter(structurePiece -> structurePiece.isCloseToChunk(chunkPos, maxKernelRadius))
                    .toList();

            for (StructurePiece nearbyPiece : nearbyPieces) {
                if (nearbyPiece instanceof PoolElementStructurePiece poolElementPiece) {
                    StructureTemplatePool.Projection projection = poolElementPiece.getElement().getProjection();

                    // Check if piece overrides terrain adaptation
                    EnhancedTerrainAdaptation pieceTerrainAdaptation = structureTerrainAdaptation;
                    if (poolElementPiece.getElement() instanceof YungJigsawPoolElement yungElement && yungElement.getEnhancedTerrainAdaptation().isPresent()) {
                        pieceTerrainAdaptation = yungElement.getEnhancedTerrainAdaptation().get();
                    }

                    // If no terrain adaptation for this piece, we can ignore it
                    if (pieceTerrainAdaptation == NoneAdaptation.INSTANCE) continue;

                    int pieceKernelRadius = pieceTerrainAdaptation.getKernelRadius();

                    // Add rigid for piece
                    if (projection == StructureTemplatePool.Projection.RIGID) {
                        enhancedBeardifierRigidList.add(
                                EnhancedBeardifierRigid.of(
                                        poolElementPiece.getBoundingBox(),
                                        pieceTerrainAdaptation,
                                        poolElementPiece.getRotation()
                                )
                        );
                    }

                    // Add rigid for jigsaw junctions within the intersecting piece
                    for (JigsawJunction jigsawJunction : poolElementPiece.getJunctions()) {
                        int sourceX = jigsawJunction.getSourceX();
                        int sourceZ = jigsawJunction.getSourceZ();
                        // Only consider junctions which are intersecting with this chunk (padded by kernel radius)
                        if (sourceX > chunkMinBlockX - pieceKernelRadius
                                && sourceZ > chunkMinBlockZ - pieceKernelRadius
                                && sourceX < chunkMinBlockX + 15 + pieceKernelRadius
                                && sourceZ < chunkMinBlockZ + 15 + pieceKernelRadius) {
                            enhancedJunctionList.add(new EnhancedJigsawJunction(jigsawJunction, pieceTerrainAdaptation));
                        }
                    }
                } else if (structureTerrainAdaptation != NoneAdaptation.INSTANCE) {
                    enhancedBeardifierRigidList.add(EnhancedBeardifierRigid.of(
                            nearbyPiece.getBoundingBox(),
                            structureTerrainAdaptation,
                            Rotation.NONE));
                }
            }
        }

        BoundingBox affectedBox = null;
        for (EnhancedBeardifierRigid rigid : enhancedBeardifierRigidList) {
            affectedBox = include(affectedBox, rigid.paddedBox().inflatedBy(rigid.pieceTerrainAdaptation().getKernelRadius()));
        }
        for (EnhancedJigsawJunction junction : enhancedJunctionList) {
            JigsawJunction source = junction.jigsawJunction();
            BlockPos center = new BlockPos(source.getSourceX(), source.getSourceGroundY() + (int) junction.pieceTerrainAdaptation().getBottomOffset(), source.getSourceZ());
            affectedBox = include(affectedBox, new BoundingBox(center).inflatedBy(junction.pieceTerrainAdaptation().getKernelRadius()));
        }
        return affectedBox == null ? null
                : new EnhancedBeardifier(List.copyOf(enhancedBeardifierRigidList), List.copyOf(enhancedJunctionList), affectedBox);
    }

    private static BoundingBox include(@Nullable BoundingBox all, BoundingBox box) {
        return all == null ? box : BoundingBox.encapsulating(all, box);
    }

    /** Adds the contribution of every block in the volume to what the buffer already holds. */
    public void addTo(DensityBuffer buffer, DensityVolume volume) {
        if (!volume.intersects(this.affectedBox)) {
            return;
        }
        for (int x = 0; x < volume.sizeX(); x++) {
            int blockX = volume.blockX(x);
            if (blockX < this.affectedBox.minX() || blockX > this.affectedBox.maxX()) continue;
            for (int z = 0; z < volume.sizeZ(); z++) {
                int blockZ = volume.blockZ(z);
                if (blockZ < this.affectedBox.minZ() || blockZ > this.affectedBox.maxZ()) continue;
                for (int y = 0; y < volume.sizeY(); y++) {
                    int blockY = volume.blockY(y);
                    if (blockY < this.affectedBox.minY() || blockY > this.affectedBox.maxY()) continue;
                    float density = this.density(blockX, blockY, blockZ);
                    if (density != 0) {
                        buffer.addTo(volume.indexUnchecked(x, y, z), density);
                    }
                }
            }
        }
    }

    /** What the adaptations add to the density of one block. */
    public float density(int x, int y, int z) {
        if (!this.affectedBox.isInside(x, y, z)) {
            return 0;
        }
        double density = 0;
        for (EnhancedBeardifierRigid rigid : this.pieces) {
            density += densityFactor(rigid, x, y, z) * 0.8D;
        }
        for (EnhancedJigsawJunction junction : this.junctions) {
            density += densityFactor(junction, x, y, z) * 0.4D;
        }
        return (float) density;
    }

    public boolean overridesAquifers() {
        return this.overridesAquifers;
    }

    /** What should take the place of an aquifer's fluid here. As in the original, the last adaptation that reaches the block wins. */
    public AquiferOverride aquiferOverride(int x, int y, int z) {
        AquiferOverride aquiferOverride = NoneAquiferOverride.INSTANCE;
        if (!this.overridesAquifers || !this.affectedBox.isInside(x, y, z)) {
            return aquiferOverride;
        }
        for (EnhancedBeardifierRigid rigid : this.pieces) {
            AquiferOverride own = rigid.pieceTerrainAdaptation().getAquiferOverride();
            if (own != NoneAquiferOverride.INSTANCE && densityFactor(rigid, x, y, z) != 0) {
                aquiferOverride = own;
            }
        }
        for (EnhancedJigsawJunction junction : this.junctions) {
            AquiferOverride own = junction.pieceTerrainAdaptation().getAquiferOverride();
            if (own != NoneAquiferOverride.INSTANCE && densityFactor(junction, x, y, z) != 0) {
                aquiferOverride = own;
            }
        }
        return aquiferOverride;
    }

    private static double densityFactor(EnhancedBeardifierRigid rigid, int x, int y, int z) {
        // Distance to the box along each axis, 0 inside it.
        BoundingBox box = rigid.paddedBox();
        int xDistance = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
        int yDistance = Math.max(0, Math.max(box.minY() - y, y - box.maxY()));
        int zDistance = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
        return rigid.pieceTerrainAdaptation().computeDensityFactor(xDistance, yDistance, zDistance, y - box.minY());
    }

    private static double densityFactor(EnhancedJigsawJunction enhancedJunction, int x, int y, int z) {
        JigsawJunction junction = enhancedJunction.jigsawJunction();
        EnhancedTerrainAdaptation adaptation = enhancedJunction.pieceTerrainAdaptation();
        int yDistance = y - junction.getSourceGroundY() - (int) adaptation.getBottomOffset();
        return adaptation.computeDensityFactor(x - junction.getSourceX(), yDistance, z - junction.getSourceZ(), yDistance);
    }
}
