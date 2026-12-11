package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.block.VoxelSpaceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(VoxelizerMod.MODID);

    public static final DeferredBlock<VoxelSpaceBlock> VOXEL_SPACE = BLOCKS.registerBlock("voxel_space",
            VoxelSpaceBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .lightLevel(state -> state.getValue(VoxelSpaceBlock.LIGHT))
                    // Spec: removal only with the chisel tool, so normal mining can't break it.
                    // Creative players can still break it. Revisit when the chisel exists (step 3).
                    .strength(-1.0F, 3_600_000.0F)
                    .noLootTable()
                    .noOcclusion()
                    .dynamicShape()
                    // Pistons would drop the contents; Create contraptions move block entity data instead.
                    .pushReaction(PushReaction.BLOCK));

    private ModBlocks() {}
}
