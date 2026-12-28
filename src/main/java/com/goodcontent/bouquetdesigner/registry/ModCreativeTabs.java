package com.goodcontent.bouquetdesigner.registry;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;

public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModItems.BOUQUET_GRID_ITEM.get());
            event.accept(ModItems.POTTED_BOUQUET_ITEM.get());
        }
        // A loose bouquet is meaningful only after exporting a flower arrangement.
    }
}
