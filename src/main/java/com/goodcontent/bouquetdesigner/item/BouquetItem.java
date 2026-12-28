package com.goodcontent.bouquetdesigner.item;

import com.goodcontent.bouquetdesigner.blockentity.PottedBouquetBlockEntity;
import com.goodcontent.bouquetdesigner.client.BouquetItemRenderer;
import com.goodcontent.bouquetdesigner.config.ModCommonConfig;
import com.goodcontent.bouquetdesigner.data.BouquetData;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.registry.ModBlocks;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public class BouquetItem extends Item {
    public BouquetItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!context.getLevel().getBlockState(context.getClickedPos()).is(Blocks.FLOWER_POT)) return InteractionResult.PASS;
        // Forge has already checked RightClickBlock. Let ItemStack perform normal item-use
        // placement checks and capture snapshots; only the outer late-use creative restore is bypassed.
        return stack.useOn(context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!level.getBlockState(context.getClickedPos()).is(Blocks.FLOWER_POT)) return InteractionResult.PASS;

        ItemStack stack = context.getItemInHand();
        List<BouquetEntry> entries = BouquetData.readForTransfer(stack);
        if (entries.isEmpty()) return InteractionResult.PASS;

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (!level.setBlock(context.getClickedPos(), ModBlocks.POTTED_BOUQUET.get().defaultBlockState(), 3)) {
            return InteractionResult.FAIL;
        }

        if (level.getBlockEntity(context.getClickedPos()) instanceof PottedBouquetBlockEntity be) {
            be.setEntries(entries);
            be.markUpdated();
        } else {
            level.setBlock(context.getClickedPos(), Blocks.FLOWER_POT.defaultBlockState(), 3);
            return InteractionResult.FAIL;
        }

        if (context.getPlayer() == null || !context.getPlayer().isCreative() || ModCommonConfig.CONSUME_FLOWERS_IN_CREATIVE.get()) {
            stack.shrink(1);
        }

        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        List<BouquetEntry> entries = BouquetData.read(stack);
        tooltip.add(Component.translatable("tooltip.bouquet_designer.flower_count", entries.size()).withStyle(ChatFormatting.GRAY));

        int shown = Math.min(5, entries.size());
        for (int i = 0; i < shown; i++) {
            BouquetEntry entry = entries.get(i);
            BouquetData.resolve(entry).ifPresent(item ->
                tooltip.add(Component.literal("- ").append(item.getDescription()).withStyle(ChatFormatting.DARK_GRAY))
            );
        }

        if (entries.size() > shown) {
            tooltip.add(Component.translatable("tooltip.bouquet_designer.more", entries.size() - shown).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return BouquetItemRenderer.get();
            }
        });
    }
}
