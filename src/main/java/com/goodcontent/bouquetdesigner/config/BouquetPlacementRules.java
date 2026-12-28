package com.goodcontent.bouquetdesigner.config;

import com.goodcontent.bouquetdesigner.data.BouquetData;
import net.minecraft.network.FriendlyByteBuf;

/** Authoritative placement options; server file format remains unchanged. */
public record BouquetPlacementRules(int capacity, boolean allowReplacement) {
    public BouquetPlacementRules {
        if (capacity < 1 || capacity > BouquetData.MAX_ENTRIES) throw new IllegalArgumentException("Invalid bouquet capacity");
    }

    static BouquetPlacementRules configured() {
        return new BouquetPlacementRules(ModCommonConfig.MAX_FLOWERS_PER_BOUQUET.get(),
                ModCommonConfig.ALLOW_REPLACEMENT_WHEN_SNEAKING.get());
    }

    void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(capacity).writeBoolean(allowReplacement);
    }

    static BouquetPlacementRules decode(FriendlyByteBuf buffer) {
        return new BouquetPlacementRules(buffer.readUnsignedByte(), buffer.readBoolean());
    }

    public boolean full(int entries) {
        return entries >= capacity;
    }
}
