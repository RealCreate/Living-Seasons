package com.yungnickyoung.minecraft.yungsapi.world.structure.terrainadaptation.beardifier;

import com.yungnickyoung.minecraft.yungsapi.mixin.BeardifierMixin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Utility interface for use with {@link BeardifierMixin}.
 */
@NullMarked
public interface EnhancedBeardifierData {
    /** The enhanced adaptations that reach into this chunk, or null if there are none. */
    @Nullable EnhancedBeardifier yungsapi_getEnhanced();

    void yungsapi_setEnhanced(EnhancedBeardifier enhanced);
}
