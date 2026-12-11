package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, VoxelizerMod.MODID);

    /**
     * The material of a voxel item. Same block state = same component value, so voxels
     * of one material stack and different materials don't.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockState>> MATERIAL =
            COMPONENTS.registerComponentType("material", builder -> builder
                    .persistent(BlockState.CODEC)
                    .networkSynchronized(ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY)));

    /** Chisel cut size in voxels: 1, 2, 4 or 8. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TOOL_SIZE =
            COMPONENTS.registerComponentType("tool_size", builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Chisel cut shape, a {@link com.voxelizer.block.ToolShape} ordinal. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TOOL_SHAPE =
            COMPONENTS.registerComponentType("tool_shape", builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Voxel bag contents. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.voxelizer.item.BagContents>> BAG_CONTENTS =
            COMPONENTS.registerComponentType("bag_contents", builder -> builder
                    .persistent(com.voxelizer.item.BagContents.CODEC)
                    .networkSynchronized(com.voxelizer.item.BagContents.STREAM_CODEC)
                    .cacheEncoding());

    private ModDataComponents() {}
}
