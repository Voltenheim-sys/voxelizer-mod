package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.item.ChiselItem;
import com.voxelizer.item.VoxelBagItem;
import com.voxelizer.item.VoxelItem;
import com.voxelizer.item.VoxelizerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(VoxelizerMod.MODID);

    public static final DeferredItem<VoxelizerItem> VOXELIZER = ITEMS.registerItem("voxelizer",
            VoxelizerItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    /** Decided 2026-12-11: stacks of 64; a voxel pouch for bulk storage comes later. */
    public static final DeferredItem<VoxelItem> VOXEL = ITEMS.registerItem("voxel",
            VoxelItem::new, new Item.Properties().stacksTo(64));

    public static final DeferredItem<ChiselItem> CHISEL = ITEMS.registerItem("chisel",
            ChiselItem::new, new Item.Properties().durability(512));

    public static final DeferredItem<VoxelBagItem> VOXEL_BAG = ITEMS.registerItem("voxel_bag",
            VoxelBagItem::new, new Item.Properties().stacksTo(1));

    private ModItems() {}
}
