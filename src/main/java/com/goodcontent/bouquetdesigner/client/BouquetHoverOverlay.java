package com.goodcontent.bouquetdesigner.client;

import com.goodcontent.bouquetdesigner.ProceduralBouquets;
import com.goodcontent.bouquetdesigner.block.BouquetGridBlock;
import com.goodcontent.bouquetdesigner.block.BouquetPlacement;
import com.goodcontent.bouquetdesigner.blockentity.BouquetGridBlockEntity;
import com.goodcontent.bouquetdesigner.config.BouquetRulesSync;
import com.goodcontent.bouquetdesigner.config.ModClientConfig;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.registry.ModBlocks;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ProceduralBouquets.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BouquetHoverOverlay {
    private BouquetHoverOverlay() {
    }

    @SubscribeEvent
    public static void onRenderBlockHighlight(RenderHighlightEvent.Block event) {
        if (!ModClientConfig.RENDER_HOVER_INDICATOR.get()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }

        BlockHitResult hit = event.getTarget();
        if (hit == null || hit.getDirection() != net.minecraft.core.Direction.UP) {
            return;
        }

        BlockPos pos = hit.getBlockPos();
        if (mc.level == null
            || !mc.level.getBlockState(pos).is(ModBlocks.BOUQUET_GRID.get())
            || !(mc.level.getBlockEntity(pos) instanceof BouquetGridBlockEntity bouquetGrid)) {
            return;
        }

        ItemStack heldFlower = heldFlower(player);
        if (heldFlower.isEmpty()) {
            return;
        }

        Vec3 local = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        int x = BouquetPlacement.gridCoordinate(local.x);
        int z = BouquetPlacement.gridCoordinate(local.z);
        var rules = BouquetRulesSync.forLevel(mc.level);
        if (rules == null) return;
        boolean occupied = bouquetGrid.getAt(x, z).isPresent();
        boolean usableOccupied = occupied && bouquetGrid.hasUsableFlowerAt(x, z);
        // Secondary use normally skips block dispatch. Only the exact replacement gesture opts back in.
        if (player.isSecondaryUseActive() && !BouquetPlacement.secondaryReplacement(usableOccupied, rules.allowReplacement())) return;
        BouquetPlacement.State placementState = occupied && !usableOccupied
            ? BouquetPlacement.State.BLOCKED_OCCUPIED
            : BouquetPlacement.state(occupied, bouquetGrid.isFull(rules), player.isShiftKeyDown(), rules.allowReplacement());
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(heldFlower.getItem());
        BouquetEntry ghost = BouquetPlacement.entry(pos, player.getUUID(), itemId, x, z);

        Vec3 cam = event.getCamera().getPosition();
        event.getPoseStack().pushPose();
        event.getPoseStack().translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
        BouquetPlacementGhostRenderer.render(
            ghost,
            placementState,
            event.getPoseStack(),
            event.getMultiBufferSource(),
            LevelRenderer.getLightColor(mc.level, pos.above()),
            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
            mc.level,
            (int) pos.asLong(),
            cam.x - pos.getX() - (x + 0.5D) / 16.0D,
            cam.z - pos.getZ() - (z + 0.5D) / 16.0D
        );
        event.getPoseStack().popPose();

        double minX = pos.getX() + (x / 16.0D);
        double minZ = pos.getZ() + (z / 16.0D);
        double maxX = minX + (1.0D / 16.0D);
        double maxZ = minZ + (1.0D / 16.0D);
        double y = pos.getY() + BouquetGridBlock.TRAY_HEIGHT + 0.001D;

        VertexConsumer consumer = event.getMultiBufferSource().getBuffer(RenderType.lines());
        float r = BouquetPlacementGhostRenderer.red(placementState);
        float g = BouquetPlacementGhostRenderer.green(placementState);
        float b = BouquetPlacementGhostRenderer.blue(placementState);

        LevelRenderer.renderLineBox(
            event.getPoseStack(),
            consumer,
            minX - cam.x,
            y - cam.y,
            minZ - cam.z,
            maxX - cam.x,
            y + 0.002D - cam.y,
            maxZ - cam.z,
            r,
            g,
            b,
            1.0F
        );
    }

    private static ItemStack heldFlower(Player player) {
        if (BouquetGridBlock.isValidFlower(player.getMainHandItem())) {
            return player.getMainHandItem();
        }
        if (player.getMainHandItem().isEmpty() && BouquetGridBlock.isValidFlower(player.getOffhandItem())) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }
}
