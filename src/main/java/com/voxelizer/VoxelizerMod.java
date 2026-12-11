package com.voxelizer;

import com.mojang.logging.LogUtils;
import com.voxelizer.registry.ModAttachments;
import com.voxelizer.registry.ModBlockEntities;
import com.voxelizer.registry.ModBlocks;
import com.voxelizer.registry.ModDataComponents;
import com.voxelizer.registry.ModItems;
import com.voxelizer.registry.ModMenus;
import com.voxelizer.network.CarvePayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.slf4j.Logger;

@Mod(VoxelizerMod.MODID)
public final class VoxelizerMod {
    public static final String MODID = "voxelizer";
    public static final Logger LOGGER = LogUtils.getLogger();

    public VoxelizerMod(IEventBus modBus, ModContainer container) {
        ModDataComponents.COMPONENTS.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModMenus.MENUS.register(modBus);
        modBus.addListener(VoxelizerMod::registerCapabilities);
        modBus.addListener(VoxelizerMod::registerPayloads);
        modBus.addListener(VoxelizerMod::addCreative);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        // Voxels are deliberately not in the creative menu: they only come from carving.
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.VOXELIZER.get());
            event.accept(ModItems.CHISEL.get());
            event.accept(ModItems.VOXEL_BAG.get());
        }
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // Hoppers, pipes and Create funnels see a storage-function space as a 27-slot inventory.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.VOXEL_SPACE.get(),
                (space, side) -> space.itemHandler(side));
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(CarvePayload.TYPE, CarvePayload.STREAM_CODEC, CarvePayload::handle);
        registrar.playToServer(com.voxelizer.network.BagActionPayload.TYPE, com.voxelizer.network.BagActionPayload.STREAM_CODEC,
                com.voxelizer.network.BagActionPayload::handle);
        registrar.playToServer(com.voxelizer.network.ToolModePayload.TYPE, com.voxelizer.network.ToolModePayload.STREAM_CODEC,
                com.voxelizer.network.ToolModePayload::handle);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
