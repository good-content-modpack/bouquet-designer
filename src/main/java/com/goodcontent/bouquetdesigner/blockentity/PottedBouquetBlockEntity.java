package com.goodcontent.bouquetdesigner.blockentity;

import com.goodcontent.bouquetdesigner.data.BouquetData;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.registry.ModBlockEntities;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class PottedBouquetBlockEntity extends BlockEntity {
    private final List<BouquetEntry> entries = new ArrayList<>();
    private Tag opaque;

    public PottedBouquetBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POTTED_BOUQUET.get(), pos, state);
    }

    public boolean isEmpty() {
        return opaque == null && entries.isEmpty();
    }

    public void setEntries(List<BouquetEntry> newEntries) {
        if (newEntries.size() > BouquetData.MAX_ENTRIES) throw new IllegalArgumentException("Over-format bouquet");
        var owned = List.copyOf(newEntries);
        entries.clear(); opaque = null;
        entries.addAll(owned);
    }

    public List<BouquetEntry> getEntriesView() {
        return Collections.unmodifiableList(entries);
    }

    public ItemStack createBouquetStack() {
        ItemStack stack = new ItemStack(ModItems.BOUQUET.get());
        if (opaque != null) stack.getOrCreateTag().put(BouquetData.TAG_ROOT, opaque.copy());
        else BouquetData.write(stack, entries);
        return stack;
    }

    public void markUpdated() {
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(BouquetData.TAG_ROOT, opaque == null ? BouquetData.toTag(entries) : opaque.copy());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        entries.clear(); opaque = null;
        Tag raw = tag.get(BouquetData.TAG_ROOT);
        if (raw != null) {
            var decoded = raw instanceof CompoundTag compound ? BouquetData.fromTag(compound) : List.<BouquetEntry>of();
            if (BouquetData.isComplete(raw, decoded)) entries.addAll(decoded); else opaque = raw.copy();
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
