package com.goodcontent.bouquetdesigner.data;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public record BouquetEntry(
    ResourceLocation itemId,
    int x,
    int z,
    int rotation,
    float scale,
    int yOffset
) {
    // Each step is 0.006 model blocks. Keep imported offsets within about a tenth of a block.
    static final int MAX_ABS_Y_OFFSET = 16;

    public BouquetEntry {
        if (itemId == null) {
            throw new IllegalArgumentException("itemId cannot be null");
        }
        x = Mth.clamp(x, 0, 15);
        z = Mth.clamp(z, 0, 15);
        rotation = rotation & 3;
        scale = Float.isFinite(scale) ? Mth.clamp(scale, 0.65F, 1.15F) : 1.0F;
        yOffset = Mth.clamp(yOffset, -MAX_ABS_Y_OFFSET, MAX_ABS_Y_OFFSET);
    }

    public float rotationDegrees() {
        return rotation * 90.0F;
    }

    public BouquetEntry rotatedByQuarterTurns(int quarterTurns) {
        return new BouquetEntry(itemId, x, z, rotation + quarterTurns, scale, yOffset);
    }
}
