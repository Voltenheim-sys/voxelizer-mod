package com.voxelizer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Tints voxel faces with their material's own colour handler (grass, leaves, modded blocks).
 * The quad's tint index carries the material state id; see {@link QuadMaker#encodeTint}.
 */
public final class VoxelBlockColor implements BlockColor, ItemColor {
    @Override
    public int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        return colorFor(level, pos, tintIndex);
    }

    @Override
    public int getColor(ItemStack stack, int tintIndex) {
        return colorFor(null, null, tintIndex);
    }

    private static int colorFor(@Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (tintIndex < 0) return -1;
        BlockState material = Block.stateById(tintIndex >>> 4);
        return Minecraft.getInstance().getBlockColors().getColor(material, level, pos, tintIndex & 15);
    }
}
