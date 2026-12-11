package com.voxelizer.client;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.registry.ModBlocks;
import com.voxelizer.registry.ModItems;
import com.voxelizer.registry.ModMenus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only entry point: never loaded on a dedicated server. */
@Mod(value = VoxelizerMod.MODID, dist = Dist.CLIENT)
public final class VoxelizerClient {
    public VoxelizerClient(IEventBus modBus) {
        modBus.addListener(VoxelizerClient::onModifyBakingResult);
        modBus.addListener(VoxelizerClient::onBakingCompleted);
        modBus.addListener(VoxelizerClient::onBlockColors);
        modBus.addListener(VoxelizerClient::onItemColors);
        modBus.addListener(VoxelizerClient::onMenuScreens);
        modBus.addListener(ToolMenuKey::register);
        NeoForge.EVENT_BUS.addListener(ToolMenuKey::onTick);
        NeoForge.EVENT_BUS.addListener(VoxelHighlight::onHighlight);
        NeoForge.EVENT_BUS.addListener(ChiselInput::onInteraction);
    }

    private static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        // Every voxel_space state (all light / opacity combinations) gets the voxel model.
        // All states share one placeholder model, so they can share one wrapper too.
        Map<BakedModel, VoxelSpaceModel> wrappers = new java.util.IdentityHashMap<>();
        for (BlockState state : ModBlocks.VOXEL_SPACE.get().getStateDefinition().getPossibleStates()) {
            ModelResourceLocation key = BlockModelShaper.stateToModelLocation(state);
            BakedModel placeholder = models.get(key);
            if (placeholder != null && !(placeholder instanceof VoxelSpaceModel)) {
                models.put(key, wrappers.computeIfAbsent(placeholder, VoxelSpaceModel::new));
            }
        }
        ModelResourceLocation voxelItem = ModelResourceLocation.inventory(ModItems.VOXEL.getId());
        BakedModel generic = models.get(voxelItem);
        if (generic != null) {
            models.put(voxelItem, VoxelItemModel.wrap(generic));
        } else {
            VoxelizerMod.LOGGER.warn("Voxel item model {} missing; voxels will use the default icon", voxelItem);
        }
    }

    private static void onBakingCompleted(ModelEvent.BakingCompleted event) {
        // Models (ours and every material's) were rebaked: drop meshes built from the old ones.
        MaterialFaces.invalidateAll();
    }

    private static void onMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.FUNCTION_CORE.get(), FunctionCoreScreen::new);
    }

    private static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register(new VoxelBlockColor(), ModBlocks.VOXEL_SPACE.get());
    }

    private static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(new VoxelBlockColor(), ModItems.VOXEL.get());
    }
}
