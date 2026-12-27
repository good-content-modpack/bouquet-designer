package com.goodcontent.bouquetdesigner.menu;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class BouquetGridPacketTest {
    @Test void preservesExactPositionAndRefusesMissingOrTruncatedPacket() {
        assertThrows(IllegalArgumentException.class, () -> BouquetGridMenu.decodeGridPos(null));
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            bytes.writeZero(Long.BYTES - 1);
            assertThrows(IllegalArgumentException.class, () -> BouquetGridMenu.decodeGridPos(bytes));
            assertEquals(0, bytes.readerIndex());
            var expected = new BlockPos(-127, -41, 1024);
            bytes.clear(); bytes.writeBlockPos(expected);
            assertEquals(expected, BouquetGridMenu.decodeGridPos(bytes));
            assertEquals(0, bytes.readableBytes());
        } finally { bytes.release(); }
    }
}
