package com.goodcontent.bouquetdesigner.block;

import com.goodcontent.bouquetdesigner.blockentity.PottedBouquetBlockEntity;
import com.goodcontent.bouquetdesigner.data.BouquetData;
import com.goodcontent.bouquetdesigner.config.ModCommonConfig;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class PottedBouquetBlock extends BaseEntityBlock {
    public PottedBouquetBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Blocks.FLOWER_POT.defaultBlockState().getShape(level, pos, context);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Blocks.FLOWER_POT.defaultBlockState().getCollisionShape(level, pos, context);
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PottedBouquetBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PottedBouquetBlockEntity be)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);

        if (player.isShiftKeyDown() && held.isEmpty() && !be.isEmpty()) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            ItemStack bouquet = be.createBouquetStack();
            be.setEntries(List.of());
            be.markUpdated();
            if (!player.addItem(bouquet)) {
                popResource(level, pos, bouquet);
            }
            level.playSound(null, pos, SoundEvents.GRASS_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!held.is(ModItems.BOUQUET.get()) || !be.isEmpty()) {
            return InteractionResult.PASS;
        }

        List<com.goodcontent.bouquetdesigner.data.BouquetEntry> entries = BouquetData.readForTransfer(held);
        if (entries.isEmpty()) {
            return InteractionResult.CONSUME;
        }

        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        be.setEntries(entries);
        be.markUpdated();

        if (!player.isCreative() || ModCommonConfig.CONSUME_FLOWERS_IN_CREATIVE.get()) {
            held.shrink(1);
        }

        level.playSound(null, pos, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        drops.add(new ItemStack(net.minecraft.world.item.Items.FLOWER_POT));

        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PottedBouquetBlockEntity be && !be.isEmpty()) {
            drops.add(be.createBouquetStack());
        }

        return drops;
    }
}
