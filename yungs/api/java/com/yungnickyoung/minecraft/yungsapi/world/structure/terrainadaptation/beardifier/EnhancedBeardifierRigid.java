package com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier;

import com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.adaptations.EnhancedTerrainAdaptation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;

/**
 * Equivalent to vanilla's {@link Beardifier.Rigid}, but with an {@link EnhancedTerrainAdaptation} instead of
 * vanilla's {@link TerrainAdjustment}. The box already includes the adaptation's offset and padding.
 */
public record EnhancedBeardifierRigid(BoundingBox paddedBox, EnhancedTerrainAdaptation pieceTerrainAdaptation) {
    static EnhancedBeardifierRigid of(BoundingBox pieceBoundingBox, EnhancedTerrainAdaptation pieceTerrainAdaptation, Rotation pieceRotation) {
        // Apply properties from the piece's terrain adaptation to the bounding box:
        // - bottom offset
        pieceBoundingBox = pieceBoundingBox.moved(0, (int) pieceTerrainAdaptation.getBottomOffset(), 0);

        // - x/z padding
        Direction.Axis xPaddingDirection = pieceRotation.rotate(Direction.EAST).getAxis();
        int xPadding = xPaddingDirection == Direction.Axis.X ? pieceTerrainAdaptation.getPadding().x() : pieceTerrainAdaptation.getPadding().z();
        int zPadding = xPaddingDirection == Direction.Axis.X ? pieceTerrainAdaptation.getPadding().z() : pieceTerrainAdaptation.getPadding().x();
        pieceBoundingBox = pieceBoundingBox.inflatedBy(xPadding, 0, zPadding);

        // - top/bottom padding
        if (pieceTerrainAdaptation.getPadding().top() != 0) {
            pieceBoundingBox = new BoundingBox(
                    pieceBoundingBox.minX(), pieceBoundingBox.minY(), pieceBoundingBox.minZ(),
                    pieceBoundingBox.maxX(), pieceBoundingBox.maxY() + pieceTerrainAdaptation.getPadding().top(), pieceBoundingBox.maxZ());
        }
        if (pieceTerrainAdaptation.getPadding().bottom() != 0) {
            pieceBoundingBox = new BoundingBox(
                    pieceBoundingBox.minX(), pieceBoundingBox.minY() - pieceTerrainAdaptation.getPadding().bottom(), pieceBoundingBox.minZ(),
                    pieceBoundingBox.maxX(), pieceBoundingBox.maxY(), pieceBoundingBox.maxZ());
        }

        return new EnhancedBeardifierRigid(pieceBoundingBox, pieceTerrainAdaptation);
    }
}
