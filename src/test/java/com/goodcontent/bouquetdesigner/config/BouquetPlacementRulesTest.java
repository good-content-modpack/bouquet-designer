package com.goodcontent.bouquetdesigner.config;

import com.goodcontent.bouquetdesigner.block.BouquetPlacement;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BouquetPlacementRulesTest {
    @Test void packetCarriesServerCapacityAndReplacementInsteadOfClientDefaults() {
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var server = new BouquetPlacementRules(8, false);
            var clientDefaults = new BouquetPlacementRules(64, true);
            server.encode(bytes);
            var synced = BouquetPlacementRules.decode(bytes);
            assertEquals(server, synced);
            assertFalse(clientDefaults.full(8));
            assertTrue(synced.full(8));
            assertFalse(synced.full(7));
            assertFalse(BouquetPlacement.state(false,synced.full(8),false,synced.allowReplacement()).placeable());
            assertFalse(BouquetPlacement.state(true,synced.full(7),true,synced.allowReplacement()).placeable());
            assertTrue(BouquetPlacement.state(true,clientDefaults.full(8),true,clientDefaults.allowReplacement()).placeable());
        } finally {
            bytes.release();
        }
    }

    @Test void invalidServerCapacityDoesNotBecomeUnbounded() {
        var bytes = new FriendlyByteBuf(Unpooled.buffer().writeByte(65).writeBoolean(true));
        try {
            assertThrows(IllegalArgumentException.class, () -> BouquetPlacementRules.decode(bytes));
        } finally {
            bytes.release();
        }
    }
}
