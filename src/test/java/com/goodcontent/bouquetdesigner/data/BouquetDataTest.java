package com.goodcontent.bouquetdesigner.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class BouquetDataTest {

    @Test
    void bouquetEntryClampsValues() {
        BouquetEntry entry = new BouquetEntry(id("minecraft:poppy"), -3, 99, 21, 5.0F, 0);

        assertEquals(0, entry.x());
        assertEquals(15, entry.z());
        assertEquals(1, entry.rotation());
        assertEquals(1.15F, entry.scale());
    }

    @Test
    void bouquetEntryMapsStoredRotationToQuarterTurns() {
        for (int rotation = 0; rotation < 4; rotation++) {
            BouquetEntry entry = new BouquetEntry(id("minecraft:poppy"), 0, 0, rotation, 1.0F, 0);
            assertEquals(rotation * 90.0F, entry.rotationDegrees());
        }
    }

    @Test
    void bouquetEntryRotationPreservesEveryOtherPropertyAndWraps() {
        BouquetEntry entry = new BouquetEntry(id("minecraft:cornflower"), 4, 11, 0, 0.9F, -2);

        assertEquals(new BouquetEntry(entry.itemId(), 4, 11, 1, 0.9F, -2), entry.rotatedByQuarterTurns(1));
        assertEquals(new BouquetEntry(entry.itemId(), 4, 11, 3, 0.9F, -2), entry.rotatedByQuarterTurns(-1));
        assertEquals(entry, entry.rotatedByQuarterTurns(4));
    }

    @Test
    void toTagAppliesClampRules() {
        List<BouquetEntry> entries = List.of(
            new BouquetEntry(id("minecraft:poppy"), -2, 40, 19, 5.0F, 0)
        );

        CompoundTag tag = BouquetData.toTag(entries);
        ListTag out = tag.getList(BouquetData.TAG_ENTRIES, Tag.TAG_COMPOUND);
        CompoundTag first = out.getCompound(0);

        assertEquals(0, first.getInt("x"));
        assertEquals(15, first.getInt("z"));
        assertEquals(3, first.getInt("rot"));
        assertEquals(1.15F, first.getFloat("scale"));
    }

    @Test
    void toTagClampsToMaxEntries() {
        List<BouquetEntry> entries = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            entries.add(new BouquetEntry(id("minecraft:poppy"), i % 16, (i / 16) % 16, i, 1.0F, 0));
        }

        CompoundTag tag = BouquetData.toTag(entries);
        ListTag out = tag.getList(BouquetData.TAG_ENTRIES, Tag.TAG_COMPOUND);

        assertEquals(BouquetData.MAX_ENTRIES, out.size());
    }

    @Test
    void stableHashIsDeterministicForSameEntries() {
        List<BouquetEntry> entries = List.of(
            new BouquetEntry(id("minecraft:poppy"), 2, 2, 1, 0.95F, 0),
            new BouquetEntry(id("minecraft:cornflower"), 3, 3, 2, 1.0F, 0)
        );

        long a = BouquetData.stableHash(entries);
        long b = BouquetData.stableHash(List.copyOf(entries));
        assertEquals(a, b);
    }

    @Test
    void bouquetEntryRejectsNullId() {
        assertThrows(IllegalArgumentException.class, () -> new BouquetEntry(null, 0, 0, 0, 1.0F, 0));
    }

    @Test
    void fromTagHandlesMissingAndInvalidListPayload() {
        assertTrue(BouquetData.fromTag(null).isEmpty());
        assertTrue(BouquetData.fromTag(new CompoundTag()).isEmpty());

        CompoundTag root = new CompoundTag();
        ListTag entries = new ListTag();
        entries.add(StringTag.valueOf("wrong-type"));
        root.put(BouquetData.TAG_ENTRIES, entries);

        assertTrue(BouquetData.fromTag(root).isEmpty());
    }

    @Test
    void fromTagSkipsMalformedResourceIdsBeforeRegistryLookup() {
        CompoundTag root = new CompoundTag();
        ListTag entries = new ListTag();
        entries.add(entryTag("not a valid id", 4, 5, 0.9F));
        root.put(BouquetData.TAG_ENTRIES, entries);

        assertTrue(BouquetData.fromTag(root).isEmpty());
    }

    @Test
    void unavailableFlowerCoordinatesAndTransformsRoundTrip() {
        var entries = List.of(new BouquetEntry(id("minecraft:poppy"), 0, 0, 2, 1.0F, 3),
            new BouquetEntry(id("missing_provider:unavailable_flower"), 15, 3, 1, 0.8F, -2));
        var tag = BouquetData.toTag(entries);
        assertEquals(entries, BouquetData.fromTag(tag));
        assertTrue(BouquetData.isComplete(tag, entries));
        var rows = tag.getList(BouquetData.TAG_ENTRIES, Tag.TAG_COMPOUND);
        rows.add(rows.get(0).copy());
        assertFalse(BouquetData.isComplete(tag, BouquetData.fromTag(tag)));
    }

    @Test
    void toTagPreservesYOffsetForRendererVariation() {
        CompoundTag tag = BouquetData.toTag(List.of(
            new BouquetEntry(id("minecraft:poppy"), 2, 3, 0, 1.0F, -2)
        ));

        assertEquals(-2, tag.getList(BouquetData.TAG_ENTRIES, Tag.TAG_COMPOUND).getCompound(0).getInt("y"));
    }

    @Test
    void nonFiniteScaleAndExtremeHeightNormalizeWithoutMakingCorruptNbtTransferable() {
        for (float scale : new float[] {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            for (int y : new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE}) {
                int clampedHeight = y < 0 ? -16 : 16;
                var expected = new BouquetEntry(id("minecraft:poppy"), 4, 5, 1, 1.0F, clampedHeight);
                assertEquals(expected, new BouquetEntry(expected.itemId(), 4, 5, 1, scale, y));

                var row = entryTag("minecraft:poppy", 4, 5, scale);
                row.putInt("y", y);
                var rows = new ListTag();
                rows.add(row);
                var root = new CompoundTag();
                root.put(BouquetData.TAG_ENTRIES, rows);
                var decoded = BouquetData.fromTag(root);
                assertEquals(List.of(expected), decoded);
                assertFalse(BouquetData.isComplete(root, decoded));
                assertEquals(decoded, BouquetData.fromTag(BouquetData.toTag(decoded)));
                assertEquals(y, row.getInt("y"));
            }
        }
    }

    @Test
    void stableHashChangesWhenEntriesChange() {
        List<BouquetEntry> first = List.of(
            new BouquetEntry(id("minecraft:poppy"), 2, 2, 1, 0.95F, 0)
        );
        List<BouquetEntry> second = List.of(
            new BouquetEntry(id("minecraft:poppy"), 2, 2, 1, 1.0F, 0)
        );

        assertFalse(BouquetData.stableHash(first) == BouquetData.stableHash(second));
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    private static CompoundTag entryTag(String itemId, int x, int z, float scale) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", itemId);
        tag.putInt("x", x);
        tag.putInt("z", z);
        tag.putInt("rot", 1);
        tag.putFloat("scale", scale);
        tag.putInt("y", 0);
        return tag;
    }
}
