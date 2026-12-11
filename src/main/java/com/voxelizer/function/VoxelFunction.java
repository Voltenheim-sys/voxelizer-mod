package com.voxelizer.function;

import com.voxelizer.VoxelizerMod;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import com.voxelizer.block.VoxelSpaceBlockEntity;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.BlastFurnaceMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FletchingTableBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.SmithingTableBlock;
import net.minecraft.world.level.block.SmokerBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

/**
 * What a voxel space does when its function core holds a block. Each function reuses the
 * vanilla menu, with its "is the right block still there" check swapped for "is this voxel
 * space still there", so vanilla screens open unchanged on the client.
 */
public enum VoxelFunction {
    NONE,
    /** 27 slots of its own, like a chest or barrel. Hoppers and Create funnels can use it. */
    STORAGE,
    /** The player's ender chest inventory. */
    ENDER_STORAGE,
    CRAFTING,
    STONECUTTER,
    SMITHING,
    LOOM,
    GRINDSTONE,
    CARTOGRAPHY,
    ANVIL,
    /** Cooks like the block it came from, and keeps cooking while nobody is looking. */
    FURNACE,
    SMOKER,
    BLAST_FURNACE;

    /** Modded blocks can join with these block tags. */
    public static final TagKey<Block> STORAGE_TAG = TagKey.create(Registries.BLOCK, VoxelizerMod.id("functions/storage"));
    public static final TagKey<Block> CRAFTING_TAG = TagKey.create(Registries.BLOCK, VoxelizerMod.id("functions/crafting"));

    private static final Map<Block, VoxelFunction> VANILLA = Map.ofEntries(
            Map.entry(Blocks.CHEST, STORAGE),
            Map.entry(Blocks.TRAPPED_CHEST, STORAGE),
            Map.entry(Blocks.BARREL, STORAGE),
            Map.entry(Blocks.ENDER_CHEST, ENDER_STORAGE),
            Map.entry(Blocks.CRAFTING_TABLE, CRAFTING),
            Map.entry(Blocks.STONECUTTER, STONECUTTER),
            Map.entry(Blocks.SMITHING_TABLE, SMITHING),
            Map.entry(Blocks.LOOM, LOOM),
            Map.entry(Blocks.GRINDSTONE, GRINDSTONE),
            Map.entry(Blocks.CARTOGRAPHY_TABLE, CARTOGRAPHY),
            Map.entry(Blocks.ANVIL, ANVIL),
            Map.entry(Blocks.CHIPPED_ANVIL, ANVIL),
            Map.entry(Blocks.DAMAGED_ANVIL, ANVIL),
            Map.entry(Blocks.FURNACE, FURNACE),
            Map.entry(Blocks.SMOKER, SMOKER),
            Map.entry(Blocks.BLAST_FURNACE, BLAST_FURNACE));

    public static VoxelFunction of(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return NONE;
        Block block = blockItem.getBlock();
        VoxelFunction f = VANILLA.get(block);
        if (f != null) return f;
        // Many packs swap vanilla blocks for their own (Quark's chests, Visual Workbench's
        // crafting table), so match by block family, common tags and item id as well.
        BlockState state = block.defaultBlockState();
        if (block instanceof EnderChestBlock || state.is(Tags.Blocks.CHESTS_ENDER)) return ENDER_STORAGE;
        if (block instanceof ChestBlock || block instanceof BarrelBlock
                || state.is(Tags.Blocks.CHESTS) || state.is(Tags.Blocks.BARRELS) || state.is(STORAGE_TAG)) return STORAGE;
        if (block instanceof CraftingTableBlock && !(block instanceof SmithingTableBlock) && !(block instanceof CartographyTableBlock)
                && !(block instanceof FletchingTableBlock)
                || state.is(Tags.Blocks.PLAYER_WORKSTATIONS_CRAFTING_TABLES) || state.is(CRAFTING_TAG)) return CRAFTING;
        if (block instanceof SmokerBlock) return SMOKER;
        if (block instanceof BlastFurnaceBlock) return BLAST_FURNACE;
        if (block instanceof FurnaceBlock || state.is(Tags.Blocks.PLAYER_WORKSTATIONS_FURNACES)) return FURNACE;
        if (block instanceof StonecutterBlock) return STONECUTTER;
        if (block instanceof SmithingTableBlock) return SMITHING;
        if (block instanceof LoomBlock) return LOOM;
        if (block instanceof GrindstoneBlock) return GRINDSTONE;
        if (block instanceof CartographyTableBlock) return CARTOGRAPHY;
        if (block instanceof AnvilBlock) return ANVIL;
        // Last resort: the item id itself.
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Block vanillaBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(id.getPath()));
        if ("minecraft".equals(id.getNamespace()) && VANILLA.containsKey(vanillaBlock)) return VANILLA.get(vanillaBlock);
        return NONE;
    }

    /**
     * Opens this function's screen for the player.
     *
     * @param space the voxel space whose function is used
     */
    public boolean open(Player player, Level level, BlockPos pos, VoxelSpaceBlockEntity space) {
        Container storage = space.storageContainer();
        Component title = space.functionTitle();
        ContainerLevelAccess access = ContainerLevelAccess.create(level, pos);
        SimpleMenuProvider provider = switch (this) {
            case NONE -> null;
            case STORAGE -> new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, storage), title);
            case ENDER_STORAGE -> {
                var ender = player.getEnderChestInventory();
                ender.setActiveChest(null);
                yield new SimpleMenuProvider((id, inv, p) -> ChestMenu.threeRows(id, inv, ender), title);
            }
            case CRAFTING -> new SimpleMenuProvider((id, inv, p) -> new CraftingMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case STONECUTTER -> new SimpleMenuProvider((id, inv, p) -> new StonecutterMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case SMITHING -> new SimpleMenuProvider((id, inv, p) -> new SmithingMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case LOOM -> new SimpleMenuProvider((id, inv, p) -> new LoomMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case GRINDSTONE -> new SimpleMenuProvider((id, inv, p) -> new GrindstoneMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case CARTOGRAPHY -> new SimpleMenuProvider((id, inv, p) -> new CartographyTableMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case ANVIL -> new SimpleMenuProvider((id, inv, p) -> new AnvilMenu(id, inv, access) {
                @Override public boolean stillValid(Player pl) { return FunctionAccess.stillValid(access, pl); }
            }, title);
            case FURNACE -> new SimpleMenuProvider((id, inv, p) ->
                    new FurnaceMenu(id, inv, space.furnace().container(), space.furnace().data), title);
            case SMOKER -> new SimpleMenuProvider((id, inv, p) ->
                    new SmokerMenu(id, inv, space.furnace().container(), space.furnace().data), title);
            case BLAST_FURNACE -> new SimpleMenuProvider((id, inv, p) ->
                    new BlastFurnaceMenu(id, inv, space.furnace().container(), space.furnace().data), title);
        };
        if (provider == null) return false;
        player.openMenu(provider);
        return true;
    }

    /**
     * Which of the space's inventories this function uses: functions in the same group share it
     * (chest to barrel, furnace to smoker keep their contents); switching group drops it.
     */
    public InventoryGroup inventoryGroup() {
        return switch (this) {
            case STORAGE -> InventoryGroup.STORAGE;
            case FURNACE, SMOKER, BLAST_FURNACE -> InventoryGroup.FURNACE;
            default -> InventoryGroup.NONE;
        };
    }

    public enum InventoryGroup { NONE, STORAGE, FURNACE }

    @Nullable
    public RecipeType<? extends AbstractCookingRecipe> cookingType() {
        return switch (this) {
            case FURNACE -> RecipeType.SMELTING;
            case SMOKER -> RecipeType.SMOKING;
            case BLAST_FURNACE -> RecipeType.BLASTING;
            default -> null;
        };
    }

    @Nullable
    public static VoxelFunction byName(String name) {
        for (VoxelFunction f : values()) if (f.name().equalsIgnoreCase(name)) return f;
        return null;
    }
}
