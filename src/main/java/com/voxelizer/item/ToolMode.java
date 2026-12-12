package com.voxelizer.item;

import com.voxelizer.block.ToolShape;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.registry.ModDataComponents;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Shape and size of what a held item cuts or places. Only the chisel has a shape (set in the
 * tool menu, used for both carving and placing); voxel items and the bag place cubes of the
 * player's placement size.
 */
public final class ToolMode {
    private ToolMode() {}

    /** The tool menu only works with the chisel. */
    public static boolean applies(ItemStack stack) {
        return stack.getItem() instanceof ChiselItem;
    }

    public static ToolShape shape(Player player, ItemStack stack) {
        if (stack.getItem() instanceof ChiselItem) {
            return ToolShape.byId(stack.getOrDefault(ModDataComponents.TOOL_SHAPE.get(), 0));
        }
        return ToolShape.CUBE;
    }

    public static int size(Player player, ItemStack stack) {
        if (stack.getItem() instanceof ChiselItem) return ChiselItem.size(stack);
        return player == null ? 1 : VoxelItem.placeSize(player);
    }

    /** Sets the chisel's shape and size (both sides call this so outlines stay in step). */
    public static void set(ItemStack stack, ToolShape shape, int size) {
        if (!(stack.getItem() instanceof ChiselItem)) return;
        stack.set(ModDataComponents.TOOL_SHAPE.get(), shape.ordinal());
        stack.set(ModDataComponents.TOOL_SIZE.get(), VoxelRegion.sanitize(size));
    }

    /** The region the held item would cut ({@code place == false}) or fill at a hit. */
    public static VoxelRegion region(Player player, ItemStack stack, BlockHitResult hit, boolean place) {
        return VoxelRegion.target(hit, shape(player, stack), size(player, stack), place,
                player == null ? Direction.NORTH : player.getDirection());
    }
}
