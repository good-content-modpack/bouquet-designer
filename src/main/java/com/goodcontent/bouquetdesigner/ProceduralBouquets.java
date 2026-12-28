package com.goodcontent.bouquetdesigner;

import com.goodcontent.bouquetdesigner.config.BouquetRulesSync;
import com.goodcontent.bouquetdesigner.config.ModClientConfig;
import com.goodcontent.bouquetdesigner.config.ModCommonConfig;
import com.goodcontent.bouquetdesigner.registry.ModBlockEntities;
import com.goodcontent.bouquetdesigner.registry.ModBlocks;
import com.goodcontent.bouquetdesigner.registry.ModCreativeTabs;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import com.goodcontent.bouquetdesigner.registry.ModMenus;
import com.goodcontent.bouquetdesigner.registry.ModRecipeSerializers;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ProceduralBouquets.MOD_ID)
public final class ProceduralBouquets {
    public static final String MOD_ID = "bouquet_designer";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ProceduralBouquets() {
        com.goodcontent.bouquetdesigner.diagnostics.RuntimeDiagnostics.initialize();
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modBus);
        ModMenus.register(modBus);
        ModRecipeSerializers.register(modBus);
        modBus.addListener(ModCreativeTabs::onBuildCreativeTabContents);

        ModCommonConfig.register();
        BouquetRulesSync.register();
        ModClientConfig.register();
    }
}
