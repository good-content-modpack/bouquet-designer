package com.goodcontent.bouquetdesigner.config;

import com.goodcontent.bouquetdesigner.ProceduralBouquets;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.Nullable;

@Mod.EventBusSubscriber(modid = ProceduralBouquets.MOD_ID)
public final class BouquetRulesSync {
    private record Received(Connection connection, BouquetPlacementRules rules) {}

    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ProceduralBouquets.MOD_ID,"placement_rules"), () -> VERSION,
            VERSION::equals, VERSION::equals);
    private static @Nullable Received received;
    private static @Nullable BouquetPlacementRules lastBroadcast;

    private BouquetRulesSync() {}

    public static void register() {
        CHANNEL.messageBuilder(BouquetPlacementRules.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BouquetPlacementRules::encode).decoder(BouquetPlacementRules::decode)
                .consumerMainThread((rules, context) -> {
                    Connection connection = context.get().getNetworkManager();
                    if (connection.isConnected()) received = new Received(connection, rules);
                }).add();
    }

    public static @Nullable BouquetPlacementRules forLevel(@Nullable Level level) {
        if (level == null || !level.isClientSide) return BouquetPlacementRules.configured();
        // No local COMMON fallback on a multiplayer client, including during reconnect.
        return received != null && received.connection().isConnected() ? received.rules() : null;
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player,BouquetPlacementRules.configured());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var current = BouquetPlacementRules.configured();
        if (!current.equals(lastBroadcast)) {
            event.getServer().getPlayerList().getPlayers().forEach(player -> send(player,current));
            lastBroadcast = current;
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        lastBroadcast = null;
    }

    private static void send(ServerPlayer player, BouquetPlacementRules rules) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), rules);
    }
}
