package com.voxelizer.function;

import com.voxelizer.block.VoxelSpaceBlock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;

/** The "screen may stay open" rule for every function: the voxel space is still there and in reach. */
public final class FunctionAccess {
    private FunctionAccess() {}

    public static boolean stillValid(ContainerLevelAccess access, Player player) {
        return access.evaluate((level, pos) ->
                level.getBlockState(pos).getBlock() instanceof VoxelSpaceBlock
                        && player.canInteractWithBlock(pos, 4.0), true);
    }
}
