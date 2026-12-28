package com.goodcontent.bouquetdesigner.blockentity;

import com.goodcontent.bouquetdesigner.block.BouquetGridBlock;
import com.goodcontent.bouquetdesigner.config.BouquetPlacementRules;
import com.goodcontent.bouquetdesigner.config.BouquetRulesSync;
import com.goodcontent.bouquetdesigner.data.BouquetData;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.registry.ModBlockEntities;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import com.goodcontent.bouquetdesigner.menu.BouquetGridMenu;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

public class BouquetGridBlockEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    private static final int[] NO_AUTOMATION_SLOTS = new int[0];
    private final List<BouquetEntry> entries = new ArrayList<>();
    private Tag opaque;

    public BouquetGridBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BOUQUET_GRID.get(), pos, state);
    }

    public List<BouquetEntry> getEntriesView() {
        return Collections.unmodifiableList(entries);
    }

    public boolean addEntry(BouquetEntry entry) {
        if (isFull() || usableStack(entry).isEmpty() || getAt(entry.x(), entry.z()).isPresent()) {
            return false;
        }
        entries.add(entry);
        return true;
    }

    /** At an occupied cell, a one-for-one exchange does not need an admission slot. */
    public ItemStack replace(BouquetEntry entry) {
        if (opaque != null || usableStack(entry).isEmpty()) return ItemStack.EMPTY;
        for (int i = 0; i < entries.size(); i++) {
            var old = entries.get(i);
            if (old.x() != entry.x() || old.z() != entry.z()) continue;
            var refund = usableStack(old).orElse(ItemStack.EMPTY);
            if (refund.isEmpty()) return ItemStack.EMPTY;
            entries.set(i, entry);
            markUpdated();
            return refund;
        }
        return ItemStack.EMPTY;
    }

    private void removeAt(int x, int z) {
        for (int i = 0; i < entries.size(); i++) {
            BouquetEntry entry = entries.get(i);
            if (entry.x() == x && entry.z() == z) {
                entries.remove(i);
                return;
            }
        }
    }

    public Optional<BouquetEntry> getAt(int x, int z) {
        return entries.stream().filter(entry -> entry.x() == x && entry.z() == z).findFirst();
    }

    public boolean hasUsableFlowerAt(int x, int z) {
        return getAt(x, z).flatMap(BouquetGridBlockEntity::usableStack).isPresent();
    }

    public boolean rotateAt(int x, int z, int quarterTurns) {
        for (int i = 0; i < entries.size(); i++) {
            BouquetEntry entry = entries.get(i);
            if (entry.x() == x && entry.z() == z) {
                if (usableStack(entry).isEmpty()) return false;
                entries.set(i, entry.rotatedByQuarterTurns(quarterTurns));
                markUpdated();
                return true;
            }
        }
        return false;
    }

    public boolean isFull() {
        return isFull(BouquetRulesSync.forLevel(level));
    }

    public boolean isFull(@Nullable BouquetPlacementRules rules) {
        return opaque != null || rules == null || rules.full(entries.size());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("screen.bouquet_designer.bouquet_grid");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new BouquetGridMenu(id, inventory, this);
    }

    @Override
    public int getContainerSize() {
        return BouquetGridMenu.GRID_SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return entries.stream().noneMatch(entry -> usableStack(entry).isPresent());
    }

    public boolean hasArrangement() { return opaque != null || !entries.isEmpty(); }

    @Override
    public ItemStack getItem(int slot) {
        int x = BouquetGridMenu.xForSlot(slot);
        int z = BouquetGridMenu.zForSlot(slot);
        return getAt(x, z).flatMap(BouquetGridBlockEntity::usableStack).orElse(ItemStack.EMPTY);
    }

    private static Optional<ItemStack> usableStack(BouquetEntry entry) {
        // A missing provider or a tag reload can make a saved cell recovery-only. Keep
        // its coordinates and transform, but never expose it as mutable free inventory.
        return BouquetData.resolve(entry).map(ItemStack::new).filter(BouquetGridBlock::isValidFlower);
    }

    // The vanilla hopper transaction carries only a flat item stack on rollback,
    // not rotation/scale. The editor is deliberately not an automation port.
    @Override public int[] getSlotsForFace(Direction side) { return NO_AUTOMATION_SLOTS; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = removeItemNoUpdate(slot);
        if (!removed.isEmpty()) {
            markUpdated();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        int x = BouquetGridMenu.xForSlot(slot);
        int z = BouquetGridMenu.zForSlot(slot);
        ItemStack stack = getItem(slot);
        if (!stack.isEmpty()) removeAt(x, z);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        int x = BouquetGridMenu.xForSlot(slot);
        int z = BouquetGridMenu.zForSlot(slot);
        Optional<BouquetEntry> current = getAt(x, z);

        if (stack.isEmpty()) {
            if (current.flatMap(BouquetGridBlockEntity::usableStack).isPresent()) {
                removeAt(x, z);
                markUpdated();
            }
            return;
        }
        if (!canPlaceItem(slot, stack)) {
            return;
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (current.filter(entry -> entry.itemId().equals(id)).isPresent()) {
            return;
        }

        long seed = worldPosition.asLong() ^ ((long) id.hashCode() << 32) ^ slot;
        int rotation = (int) Math.floorMod(seed, 4L);
        float scale = 0.85F + (Math.floorMod(seed >>> 2, 21L) / 100.0F);
        var entry = new BouquetEntry(id, x, z, rotation, scale, 0);
        if (current.isPresent()) replace(entry);
        else if (addEntry(entry)) markUpdated();
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (!BouquetGridBlock.isValidFlower(stack)) {
            return false;
        }
        int x = BouquetGridMenu.xForSlot(slot);
        int z = BouquetGridMenu.zForSlot(slot);
        var current = getAt(x, z);
        return current.isPresent() ? current.flatMap(BouquetGridBlockEntity::usableStack).isPresent() : !isFull();
    }

    @Override
    public void clearContent() {
        if (entries.removeIf(entry -> usableStack(entry).isPresent())) markUpdated();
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
