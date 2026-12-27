package com.goodcontent.bouquetdesigner.gametest;

import com.goodcontent.bouquetdesigner.ProceduralBouquets;
import com.goodcontent.bouquetdesigner.blockentity.BouquetGridBlockEntity;
import com.goodcontent.bouquetdesigner.blockentity.PottedBouquetBlockEntity;
import com.goodcontent.bouquetdesigner.config.ModCommonConfig;
import com.goodcontent.bouquetdesigner.data.BouquetData;
import com.goodcontent.bouquetdesigner.data.BouquetEntry;
import com.goodcontent.bouquetdesigner.item.PottedBouquetItem;
import com.goodcontent.bouquetdesigner.menu.BouquetGridMenu;
import com.goodcontent.bouquetdesigner.registry.ModBlocks;
import com.goodcontent.bouquetdesigner.registry.ModItems;
import com.goodcontent.bouquetdesigner.recipe.PottedBouquetRecipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ProceduralBouquets.MOD_ID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = ProceduralBouquets.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ProceduralBouquetsGameTests {
    public ProceduralBouquetsGameTests() {
    }

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        event.register(ProceduralBouquetsGameTests.class);
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_blocks", timeoutTicks = 40)
    public static void bouquetGridRejectsDuplicateCellsAndExportsBouquetStack(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.BOUQUET_GRID.get());
        BouquetGridBlockEntity grid = gridAt(helper, pos);

        BouquetEntry poppy = entry("minecraft:poppy", 2, 3);
        BouquetEntry dandelion = entry("minecraft:dandelion", 2, 3);

        helper.assertTrue(grid.addEntry(poppy), "first flower should be accepted");
        helper.assertTrue(!grid.addEntry(dandelion), "duplicate grid cell should be rejected");
        helper.assertTrue(grid.getEntriesView().size() == 1, "grid should keep only one entry for the occupied cell");

        ItemStack bouquet = grid.createBouquetStack();
        List<BouquetEntry> exported = BouquetData.read(bouquet);
        helper.assertTrue(exported.equals(List.of(poppy)), "exported bouquet stack should preserve grid entries");

        BouquetGridBlockEntity reloaded = new BouquetGridBlockEntity(pos, grid.getBlockState());
        reloaded.load(grid.saveWithoutMetadata());
        helper.assertTrue(reloaded.getEntriesView().equals(List.of(poppy)),
            "saved grid block entity should restore the same arrangement after a reload");
        helper.assertTrue(BouquetData.read(reloaded.createBouquetStack()).equals(exported),
            "reloaded grid should export the same bouquet as before the save");
        var unavailable = entry("missing_provider:flower", 5, 6);
        var mixed = List.of(poppy, unavailable);
        var original = new CompoundTag(); original.put(BouquetData.TAG_ROOT, BouquetData.toTag(mixed));
        reloaded.load(original);
        int hidden = BouquetGridMenu.slotIndex(5, 6);
        reloaded.setItem(hidden, ItemStack.EMPTY); reloaded.setItem(hidden, new ItemStack(Items.POPPY));
        helper.assertTrue(reloaded.removeItemNoUpdate(hidden).isEmpty() && BouquetData.read(reloaded.createBouquetStack()).equals(mixed),
            "Unavailable cell cannot be overwritten or silently extracted as empty");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_blocks", timeoutTicks = 40)
    public static void pottedBouquetPersistsEntriesThroughBlockEntityTag(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.POTTED_BOUQUET.get());
        PottedBouquetBlockEntity original = pottedAt(helper, pos);
        List<BouquetEntry> entries = List.of(
            entry("minecraft:poppy", 1, 1),
            entry("missing_provider:flower", 4, 7)
        );

        original.setEntries(entries);
        PottedBouquetBlockEntity loaded = new PottedBouquetBlockEntity(pos, original.getBlockState());
        loaded.load(original.saveWithoutMetadata());

        helper.assertTrue(loaded.getEntriesView().equals(entries) && BouquetData.read(loaded.createBouquetStack()).equals(entries),
            "potted bouquet must preserve both known and unavailable saved entries and transforms");
        var malformed = original.saveWithoutMetadata();
        var root = malformed.getCompound(BouquetData.TAG_ROOT);
        var rows = root.getList(BouquetData.TAG_ENTRIES, Tag.TAG_COMPOUND);
        rows.add(rows.get(0).copy());
        loaded.load(malformed);
        helper.assertTrue(!loaded.isEmpty() && loaded.saveWithoutMetadata().get(BouquetData.TAG_ROOT).equals(root)
            && loaded.createBouquetStack().getTagElement(BouquetData.TAG_ROOT).equals(root),
            "unrepresentable saved arrangement stays opaque through save and export");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_lifecycle", timeoutTicks = 40)
    public static void bouquetOnlyPotsAnExistingFlowerPot(GameTestHelper helper) {
        BlockPos potPos = new BlockPos(1, 1, 1);
        BlockPos stonePos = new BlockPos(2, 1, 1);
        helper.setBlock(potPos, Blocks.FLOWER_POT);
        helper.setBlock(stonePos, Blocks.STONE);

        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        List<BouquetEntry> entries = sampleEntries();
        ItemStack bouquet = bouquet(entries);
        player.setItemInHand(InteractionHand.MAIN_HAND, bouquet);

        InteractionResult potted = ModItems.BOUQUET.get().useOn(context(helper, player, potPos, bouquet));
        helper.assertTrue(potted.consumesAction(), "using a bouquet on an empty flower pot should succeed");
        helper.assertBlockPresent(ModBlocks.POTTED_BOUQUET.get(), potPos);
        helper.assertTrue(pottedAt(helper, potPos).getEntriesView().equals(entries), "direct potting should preserve bouquet entries");
        helper.assertTrue(bouquet.isEmpty(), "direct potting should consume the survival bouquet");

        ItemStack rejected = bouquet(entries);
        player.setItemInHand(InteractionHand.MAIN_HAND, rejected);
        InteractionResult unrelated = ModItems.BOUQUET.get().useOn(context(helper, player, stonePos, rejected));
        helper.assertTrue(unrelated == InteractionResult.PASS, "using a bouquet on an unrelated block should pass through");
        helper.assertBlockPresent(Blocks.STONE, stonePos);
        helper.assertTrue(rejected.getCount() == 1, "rejected placement must not consume the bouquet");

        var mixed = bouquet(List.of(entries.get(0), entry("missing_provider:flower", 15, 15)));
        helper.setBlock(potPos, Blocks.FLOWER_POT);
        player.setItemInHand(InteractionHand.MAIN_HAND, mixed);
        var before = mixed.copy();
        ModItems.BOUQUET.get().useOn(context(helper, player, potPos, mixed));
        helper.assertBlockPresent(Blocks.FLOWER_POT, potPos);
        helper.assertTrue(ItemStack.matches(mixed, before), "unavailable flowers must not be consumed by direct potting");
        helper.setBlock(potPos, ModBlocks.POTTED_BOUQUET.get());
        helper.useBlock(potPos, player);
        helper.assertTrue(pottedAt(helper, potPos).isEmpty() && ItemStack.matches(mixed, before),
            "refilling an empty pot also rejects a bouquet containing unavailable flowers without mutation");
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_lifecycle", timeoutTicks = 40)
    public static void pottedRecipePreservesBouquetDataOnItemAndPlacement(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        List<BouquetEntry> entries = sampleEntries();
        TransientCraftingContainer crafting = new TransientCraftingContainer(player.inventoryMenu, 2, 1);
        crafting.setItem(0, bouquet(entries));
        crafting.setItem(1, new ItemStack(Items.FLOWER_POT));

        Recipe<?> loaded = helper.getLevel().getRecipeManager()
            .byKey(ResourceLocation.fromNamespaceAndPath(ProceduralBouquets.MOD_ID, "potted_bouquet"))
            .orElseThrow(() -> new IllegalStateException("Potted bouquet recipe did not load"));
        helper.assertTrue(loaded instanceof PottedBouquetRecipe, "recipe JSON should resolve to the custom NBT-preserving serializer");
        PottedBouquetRecipe recipe = (PottedBouquetRecipe) loaded;
        helper.assertTrue(recipe.matches(crafting, helper.getLevel()), "one populated bouquet plus one flower pot should match");

        ItemStack result = recipe.assemble(crafting, helper.getLevel().registryAccess());
        helper.assertTrue(result.is(ModItems.POTTED_BOUQUET_ITEM.get()), "recipe should output the placeable potted bouquet item");
        helper.assertTrue(PottedBouquetItem.readEntries(result).equals(entries), "recipe output should preserve every bouquet entry");

        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.POTTED_BOUQUET.get());
        boolean applied = BlockItem.updateCustomBlockEntityTag(helper.getLevel(), player, helper.absolutePos(pos), result);
        helper.assertTrue(applied, "potted item should apply its block entity data when placed");
        helper.assertTrue(pottedAt(helper, pos).getEntriesView().equals(entries), "placed potted item should retain the crafted arrangement");
        var unavailable = bouquet(List.of(entries.get(0), entry("missing_provider:flower", 15, 15)));
        var duplicate = bouquet(entries);
        var encoded = (ListTag) duplicate.getTagElement(BouquetData.TAG_ROOT).get(BouquetData.TAG_ENTRIES);
        encoded.add(encoded.get(0).copy());
        for (var invalid : List.of(unavailable, duplicate)) {
            crafting.setItem(0, invalid);
            var before = invalid.copy();
            helper.assertTrue(!recipe.matches(crafting, helper.getLevel())
                && recipe.assemble(crafting, helper.getLevel().registryAccess()).isEmpty()
                && ItemStack.matches(invalid, before), "crafting rejects unavailable or incompletely decoded flowers without changing the inputs");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_lifecycle", timeoutTicks = 40)
    public static void filledPotDropsExactlyItsPotAndBouquet(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.POTTED_BOUQUET.get());
        PottedBouquetBlockEntity potted = pottedAt(helper, pos);
        List<BouquetEntry> entries = sampleEntries();
        potted.setEntries(entries);

        var restore = lowerCapacityInMemory();
        try {
            potted.load(potted.saveWithoutMetadata());
            LootParams.Builder loot = new LootParams.Builder(helper.getLevel())
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, potted);
            List<ItemStack> drops = ModBlocks.POTTED_BOUQUET.get().getDrops(potted.getBlockState(), loot);

            helper.assertTrue(drops.size() == 2, "filled pot should have exactly two drops");
            helper.assertTrue(drops.stream().filter(stack -> stack.is(Items.FLOWER_POT)).mapToInt(ItemStack::getCount).sum() == 1,
                "filled pot should return exactly one flower pot");
            ItemStack bouquetDrop = drops.stream().filter(stack -> stack.is(ModItems.BOUQUET.get())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Filled pot did not return its bouquet"));
            helper.assertTrue(BouquetData.read(bouquetDrop).equals(entries), "broken pot retains every saved flower above the current cap");

            var level = helper.getLevel();
            var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "bouquet-extract"));
            player.setShiftKeyDown(true);
            var target = helper.absolutePos(pos);
            var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
            helper.assertTrue(potted.getBlockState().use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction() && potted.isEmpty()
                && player.getInventory().items.stream().anyMatch(item -> item.is(ModItems.BOUQUET.get()) && BouquetData.read(item).equals(entries)),
                "empty-hand extraction after reload returns the full arrangement above the current cap");
        } finally { restore.run(); }
        helper.succeed();
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_editor", timeoutTicks = 40)
    public static void gridInventoryMapsEveryCellAndEnforcesFlowerCapacity(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.BOUQUET_GRID.get());
        BouquetGridBlockEntity grid = gridAt(helper, pos);

        int southeast = BouquetGridMenu.slotIndex(15, 15);
        grid.setItem(southeast, new ItemStack(Items.POPPY));
        helper.assertTrue(grid.getAt(15, 15).isPresent(), "slot 255 should map to the southeast grid cell");
        helper.assertTrue(grid.getItem(southeast).is(Items.POPPY), "mapped inventory slot should expose its flower");

        grid.setItem(BouquetGridMenu.slotIndex(0, 0), new ItemStack(Items.STONE));
        helper.assertTrue(grid.getAt(0, 0).isEmpty(), "non-flower items must be rejected");

        for (int slot = 0; slot < 63; slot++) {
            grid.setItem(slot, new ItemStack(Items.DANDELION));
        }
        helper.assertTrue(grid.getEntriesView().size() == BouquetData.MAX_ENTRIES, "editor should accept exactly 64 flowers");
        grid.setItem(63, new ItemStack(Items.CORNFLOWER));
        helper.assertTrue(grid.getAt(15, 3).isEmpty(), "the 65th occupied cell must be rejected");

        grid.setItem(southeast, new ItemStack(Items.CORNFLOWER));
        helper.assertTrue(grid.getItem(southeast).is(Items.CORNFLOWER), "a full grid should still allow replacing an occupied cell");
        ItemStack removed = grid.removeItem(southeast, 1);
        helper.assertTrue(removed.is(Items.CORNFLOWER) && grid.getAt(15, 15).isEmpty(), "inventory removal should return exactly its flower");
        checkLoweredCapacityAndDirectReplacement(helper, pos, grid);
        checkHopperAndSavedFlowerPolicy(helper, pos, grid);
        helper.succeed();
    }

    private static void checkHopperAndSavedFlowerPolicy(GameTestHelper helper, BlockPos local, BouquetGridBlockEntity grid) {
        var level = helper.getLevel();
        var hopperPos = helper.absolutePos(local).below();
        level.setBlock(hopperPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(hopperPos, Blocks.HOPPER.defaultBlockState(), 3);
        var hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) level.getBlockEntity(hopperPos);
        for (int i = 0; i < hopper.getContainerSize(); i++) hopper.setItem(i, new ItemStack(Items.COBBLESTONE, 63));
        grid.rotateAt(0, 0, 1);
        var before = grid.createBouquetStack();
        net.minecraft.world.level.block.entity.HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
        helper.assertTrue(ItemStack.matches(before, grid.createBouquetStack()), "Rejected hopper insertion cannot erase a stored transform");
        hopper.setItem(0, ItemStack.EMPTY); hopper.setCooldown(0);
        net.minecraft.world.level.block.entity.HopperBlockEntity.pushItemsTick(level, hopperPos, level.getBlockState(hopperPos), hopper);
        helper.assertTrue(hopper.getItem(0).isEmpty() && ItemStack.matches(before, grid.createBouquetStack()), "Hopper cannot extract even into an empty slot");

        var suspect = new BouquetEntry(ResourceLocation.parse("minecraft:stone"), 5, 13, 2, .92F, 3);
        var tag = new net.minecraft.nbt.CompoundTag();
        var original = BouquetData.toTag(List.of(suspect));
        tag.put(BouquetData.TAG_ROOT, original);
        int slot = BouquetGridMenu.slotIndex(5, 13);
        grid.load(tag);
        helper.assertTrue(grid.getItem(slot).isEmpty() && grid.removeItem(slot, 1).isEmpty()
                && !grid.canPlaceItem(slot, new ItemStack(Items.POPPY)), "Saved non-flower must be recovery-only, not extractable or replaceable");
        grid.setItem(slot, ItemStack.EMPTY); grid.clearContent();
        helper.assertTrue(grid.saveWithoutMetadata().getCompound(BouquetData.TAG_ROOT).equals(original),
                "Rejected inventory access must preserve the exact saved recovery payload");

        // Registry-authoritative tag binding; restore the affected holder before leaving this synchronous check.
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, suspect.itemId());
        var holder = net.minecraft.core.registries.BuiltInRegistries.ITEM.getHolder(key).orElseThrow();
        var tags = holder.tags().toList();
        var withCustomFlower = new java.util.ArrayList<>(tags);
        withCustomFlower.add(com.goodcontent.bouquetdesigner.registry.ModTags.Items.BOUQUET_FLOWERS);
        try {
            holder.bindTags(withCustomFlower);
            grid.load(tag);
            helper.assertTrue(grid.getItem(slot).is(Items.STONE) && grid.removeItem(slot, 1).is(Items.STONE)
                    && grid.removeItem(slot, 1).isEmpty(), "An item in the current custom flower tag loads and extracts exactly once");
        } finally { holder.bindTags(tags); }
    }

    // Both checks are synchronous. Never write the file-backed config: its watcher can
    // reload a partial TOML between placement and the saved-grid assertions.
    private static Runnable lowerCapacityInMemory() {
        var loaded = java.util.Objects.requireNonNull(net.minecraftforge.fml.config.ConfigTracker.INSTANCE
            .fileMap().get(ProceduralBouquets.MOD_ID + "-common.toml"), "Missing loaded common config");
        var original = loaded.getConfigData();
        var fixture = com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        fixture.putAll(original);
        fixture.set("maxFlowersPerBouquet", 1);
        try {
            ModCommonConfig.SPEC.setConfig(fixture);
            if (ModCommonConfig.MAX_FLOWERS_PER_BOUQUET.get() != 1) throw new IllegalStateException("Fixture capacity not applied");
            return () -> ModCommonConfig.SPEC.setConfig(original);
        } catch (RuntimeException | Error failure) {
            ModCommonConfig.SPEC.setConfig(original);
            throw failure;
        }
    }

    private static void checkLoweredCapacityAndDirectReplacement(GameTestHelper helper, BlockPos local, BouquetGridBlockEntity grid) {
        var player = FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos pos = helper.absolutePos(local);
        var level = helper.getLevel();
        var state = level.getBlockState(pos);
        boolean sneaking = player.isShiftKeyDown();
        var previousHand = player.getMainHandItem();
        var restore = lowerCapacityInMemory();
        try {
            var before = grid.createBouquetStack();
            grid.load(grid.saveWithoutMetadata());
            helper.assertTrue(grid.isFull() && grid.getEntriesView().size() == 63 && ItemStack.matches(grid.createBouquetStack(), before),
                "capacity reduction preserves saved grid and previously exported item");
            var newCell = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(.95, .05, .95), Direction.UP, pos, false);
            var oldCell = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(.02, .05, .02), Direction.UP, pos, false);
            var named = new ItemStack(Items.CORNFLOWER).setHoverName(Component.literal("Named"));
            player.setItemInHand(InteractionHand.MAIN_HAND, named);
            player.setShiftKeyDown(true);
            state.use(level, player, InteractionHand.MAIN_HAND, newCell);
            state.use(level, player, InteractionHand.MAIN_HAND, oldCell);
            helper.assertTrue(named.getCount() == 1 && ItemStack.matches(grid.createBouquetStack(), before),
                "named flower cannot enter direct slots or cause removal during replacement");
            var plain = new ItemStack(Items.CORNFLOWER);
            player.setItemInHand(InteractionHand.MAIN_HAND, plain);
            state.use(level, player, InteractionHand.MAIN_HAND, oldCell);
            helper.assertTrue(plain.isEmpty() && grid.getEntriesView().size() == 63 && grid.getItem(0).is(Items.CORNFLOWER)
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).stream()
                    .filter(e -> e.getItem().is(Items.DANDELION)).mapToInt(e -> e.getItem().getCount()).sum() == 1,
                "over-capacity direct replacement returns exactly one original flower and keeps every other cell");
            var drops = state.getBlock().getDrops(state, new LootParams.Builder(level).withOptionalParameter(LootContextParams.BLOCK_ENTITY, grid));
            helper.assertTrue(drops.size() == 1 && BouquetData.read(drops.get(0)).size() == 63,
                "breaking/export still represents every existing entry after capacity is lowered");
        } finally {
            restore.run(); player.setShiftKeyDown(sneaking); player.setItemInHand(InteractionHand.MAIN_HAND, previousHand);
        }
    }

    @GameTest(templateNamespace = "minecraft", template = "empty", batch = "bouquet_designer_editor", timeoutTicks = 40)
    public static void gridMenuSupportsStandardShiftClickAndCursorMovement(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModBlocks.BOUQUET_GRID.get());
        BouquetGridBlockEntity grid = gridAt(helper, pos);
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        BlockPos absolute = helper.absolutePos(pos);
        player.setPos(absolute.getX() + 0.5D, absolute.getY() + 0.5D, absolute.getZ() + 0.5D);
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.POPPY, 3));

        BouquetGridMenu menu = new BouquetGridMenu(1, player.getInventory(), grid);
        int playerHotbarSlot = menu.findSlot(player.getInventory(), 0)
            .orElseThrow(() -> new IllegalStateException("Player hotbar slot was not added to bouquet menu"));
        ItemStack moved = menu.quickMoveStack(player, playerHotbarSlot);
        helper.assertTrue(moved.getCount() == 3, "shift-click should report the original moved stack");
        helper.assertTrue(grid.getEntriesView().size() == 3, "shift-click should distribute a flower stack into one-item cells");
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "shift-click should consume only the inserted player stack");

        var named = new ItemStack(Items.POPPY).setHoverName(Component.literal("Keepsake"));
        player.getInventory().setItem(0, named.copy());
        helper.assertTrue(menu.quickMoveStack(player, playerHotbarSlot).isEmpty()
            && ItemStack.matches(player.getInventory().getItem(0), named), "shift-click cannot strip a flower's name");
        menu.setCarried(named.copy());
        menu.clicked(BouquetGridMenu.slotIndex(8, 8), 0, ClickType.PICKUP, player);
        menu.clicked(BouquetGridMenu.slotIndex(0, 0), 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), named) && grid.getAt(8, 8).isEmpty() && grid.getEntriesView().size()==3,
            "normal menu insertion or occupied-cell swap cannot strip metadata");
        menu.setCarried(ItemStack.EMPTY);
        player.getInventory().setItem(0, ItemStack.EMPTY);

        int source = BouquetGridMenu.slotIndex(0, 0);
        int destination = BouquetGridMenu.slotIndex(5, 7);
        menu.clicked(source, 0, ClickType.PICKUP, player);
        menu.clicked(destination, 0, ClickType.PICKUP, player);
        helper.assertTrue(grid.getAt(0, 0).isEmpty(), "cursor pickup should clear the source cell");
        helper.assertTrue(grid.getAt(5, 7).isPresent(), "cursor placement should populate the exact destination cell");
        helper.assertTrue(menu.getCarried().isEmpty(), "completed cursor movement should leave no carried flower");

        BouquetEntry arranged = grid.getAt(5, 7).orElseThrow();
        helper.assertTrue(
            menu.rotationForSlot(destination) == arranged.rotation(),
            "menu should expose the selected flower's stored rotation to its slot renderer"
        );
        menu.clicked(destination, BouquetGridMenu.ROTATE_CLOCKWISE_BUTTON, ClickType.CLONE, player);
        helper.assertTrue(
            grid.getAt(5, 7).orElseThrow().equals(arranged.rotatedByQuarterTurns(1)),
            "clockwise rotation should change only the selected flower's quarter-turn"
        );
        helper.assertTrue(
            menu.rotationForSlot(destination) == arranged.rotatedByQuarterTurns(1).rotation(),
            "slot renderer rotation should update with the server-authoritative flower rotation"
        );
        menu.clicked(destination, BouquetGridMenu.ROTATE_COUNTERCLOCKWISE_BUTTON, ClickType.CLONE, player);
        helper.assertTrue(
            grid.getAt(5, 7).orElseThrow().equals(arranged),
            "counterclockwise rotation should restore the selected flower without changing its arrangement data"
        );

        checkDelayedGridPosition(helper, pos, player);
        helper.assertTrue(menu.stillValid(player), "menu should remain valid beside its grid");
        helper.setBlock(pos, Blocks.AIR);
        helper.assertTrue(!menu.stillValid(player), "menu should become invalid when its grid is removed");
        menu.removed(player);
        helper.succeed();
    }

    private static void checkDelayedGridPosition(GameTestHelper helper, BlockPos original, FakePlayer player) {
        BlockPos delayed = original.east();
        helper.setBlock(delayed, Blocks.AIR);
        var wire = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            wire.writeBlockPos(helper.absolutePos(delayed));
            var preview = new BouquetGridMenu(2, player.getInventory(), wire);
            int cell = BouquetGridMenu.slotIndex(6, 8);
            preview.getSlot(cell).set(new ItemStack(Items.POPPY));
            helper.assertTrue(preview.rotationForSlot(cell) == 0, "Open packet need not have a grid entity yet");
            helper.setBlock(delayed, ModBlocks.BOUQUET_GRID.get());
            var entity = gridAt(helper, delayed);
            helper.assertTrue(entity.addEntry(new BouquetEntry(ResourceLocation.parse("minecraft:poppy"), 6, 8, 3, 1F, 0))
                    && preview.rotationForSlot(cell) == 3 && preview.getSlot(cell).getItem().is(Items.POPPY),
                    "Late exact-position data restores rotation without replacing synchronized menu slots");
        } finally { wire.release(); }
    }

    private static BouquetGridBlockEntity gridAt(GameTestHelper helper, BlockPos pos) {
        BlockEntity blockEntity = helper.getBlockEntity(pos);
        if (blockEntity instanceof BouquetGridBlockEntity grid) {
            return grid;
        }
        throw new IllegalStateException("Expected bouquet grid block entity at " + pos);
    }

    private static PottedBouquetBlockEntity pottedAt(GameTestHelper helper, BlockPos pos) {
        BlockEntity blockEntity = helper.getBlockEntity(pos);
        if (blockEntity instanceof PottedBouquetBlockEntity potted) {
            return potted;
        }
        throw new IllegalStateException("Expected potted bouquet block entity at " + pos);
    }

    private static BouquetEntry entry(String itemId, int x, int z) {
        return new BouquetEntry(ResourceLocation.parse(itemId), x, z, 0, 1.0F, 0);
    }

    private static List<BouquetEntry> sampleEntries() {
        return List.of(
            entry("minecraft:poppy", 3, 4),
            entry("minecraft:cornflower", 10, 11)
        );
    }

    private static ItemStack bouquet(List<BouquetEntry> entries) {
        ItemStack stack = new ItemStack(ModItems.BOUQUET.get());
        BouquetData.write(stack, entries);
        return stack;
    }

    private static UseOnContext context(GameTestHelper helper, FakePlayer player, BlockPos relativePos, ItemStack stack) {
        BlockPos absolutePos = helper.absolutePos(relativePos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolutePos), Direction.UP, absolutePos, false);
        return new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit);
    }
}
