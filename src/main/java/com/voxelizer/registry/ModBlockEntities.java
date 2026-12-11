package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.block.VoxelSpaceBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, VoxelizerMod.MODID);

    @SuppressWarnings("DataFlowIssue") // build(null) is the standard 1.21.1 idiom: no datafixer type
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VoxelSpaceBlockEntity>> VOXEL_SPACE =
            BLOCK_ENTITIES.register("voxel_space", () -> BlockEntityType.Builder
                    .of(VoxelSpaceBlockEntity::new, ModBlocks.VOXEL_SPACE.get())
                    .build(null));

    private ModBlockEntities() {}
}
