package com.goodcontent.bouquetdesigner.block;

import com.goodcontent.bouquetdesigner.blockentity.BouquetGridBlockEntity;
import com.goodcontent.bouquetdesigner.config.BouquetRulesSync;
import com.goodcontent.bouquetdesigner.config.ModCommonConfig;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import com.goodcontent.bouquetdesigner.registry.ModTags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;

@Mod.EventBusSubscriber(modid = com.goodcontent.bouquetdesigner.ProceduralBouquets.MOD_ID)
public class BouquetGridBlock extends BaseEntityBlock {
    public static final double TRAY_HEIGHT = 2.0D / 16.0D;
    private static final VoxelShape SHAPE = box(0.0D, 0.0D, 0.0D, 16.0D, 2.0D, 16.0D);

    public BouquetGridBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return false;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BouquetGridBlockEntity(pos, state);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void allowSecondaryReplacement(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (!player.isSecondaryUseActive() || !player.isShiftKeyDown() || player.isSpectator()
                || event.getUseBlock() != Event.Result.DEFAULT || event.getUseItem() == Event.Result.DENY
                || event.getFace() != Direction.UP || !isValidFlower(event.getItemStack())) return;
        var level = event.getLevel();
        var pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof BouquetGridBlockEntity be)) return;
        var hit = event.getHitVec().getLocation();
        var rules = BouquetRulesSync.forLevel(level);
        if (BouquetPlacement.secondaryReplacement(be.hasUsableFlowerAt(gridCoord(hit.x - pos.getX()), gridCoord(hit.z - pos.getZ())),
                rules != null && rules.allowReplacement())) event.setUseBlock(Event.Result.ALLOW);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BouquetGridBlockEntity be)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        boolean emptyHand = held.isEmpty();

        if (player.isShiftKeyDown() && emptyHand) {
            if (player instanceof ServerPlayer serverPlayer) {
                NetworkHooks.openScreen(serverPlayer, be, pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (hit.getDirection() != Direction.UP) {
            return InteractionResult.PASS;
        }

        if (!isValidFlower(held)) {
            return InteractionResult.PASS;
        }

        int x = gridCoord(hit.getLocation().x - pos.getX());
        int z = gridCoord(hit.getLocation().z - pos.getZ());

        boolean occupied = be.getAt(x, z).isPresent();
        var rules = BouquetRulesSync.forLevel(level);
        if (rules == null) return InteractionResult.CONSUME;
        BouquetPlacement.State placementState = BouquetPlacement.state(
            occupied, be.isFull(rules), player.isShiftKeyDown(), rules.allowReplacement()
        );
        if (!placementState.placeable()) {
            return InteractionResult.CONSUME;
        }

        if (occupied && !be.hasUsableFlowerAt(x, z)) {
            return InteractionResult.CONSUME; // Recovery-only cells cannot be replaced by extracting their previous contents.
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem());
        BouquetEntry entry = BouquetPlacement.entry(pos, player.getUUID(), id, x, z);
        ItemStack refund = ItemStack.EMPTY;
        if (placementState == BouquetPlacement.State.REPLACEMENT) {
            refund = be.replace(entry);
            if (refund.isEmpty()) return InteractionResult.CONSUME;
        } else {
            if (!be.addEntry(entry)) return InteractionResult.CONSUME;
            be.markUpdated();
        }

        boolean consume = !player.isCreative() || ModCommonConfig.CONSUME_FLOWERS_IN_CREATIVE.get();
        if (consume) {
            held.shrink(1);
        }

        if (!player.isCreative() && !refund.isEmpty()) popResource(level, pos, refund);
        level.playSound(null, pos, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.7F, 0.9F + level.random.nextFloat() * 0.2F);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static int gridCoord(double local) {
        return BouquetPlacement.gridCoordinate(local);
    }

    public static boolean isValidFlower(ItemStack stack) {
        // Entries only preserve the item ID and transform, never stack metadata.
        return !stack.isEmpty() && !stack.hasTag() && (stack.is(ModTags.Items.BOUQUET_FLOWERS) || stack.is(ItemTags.FLOWERS))
            && !stack.serializeNBT().contains("ForgeCaps");
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof BouquetGridBlockEntity be) {
            if (be.hasArrangement()) {
                drops.add(be.createBouquetStack());
            } else {
                drops.add(new ItemStack(ModItems.BOUQUET_GRID_ITEM.get()));
            }
            return drops;
        }
        return super.getDrops(state, params);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(ModItems.BOUQUET_GRID_ITEM.get());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }
}
