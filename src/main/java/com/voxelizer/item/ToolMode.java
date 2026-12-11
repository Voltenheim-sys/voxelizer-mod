package com.voxelizer.item;

import com.voxelizer.block.ToolShape;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.registry.ModAttachments;
import com.voxelizer.registry.ModDataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Shape and size of what a held item cuts or places. The chisel keeps its own on the item;
 * voxels and the bag share the player's placement setting, so voxel stacks keep stacking.
 */
public final class ToolMode {
    private ToolMode() {}

    /** True for items the tool menu applies to. */
    public static boolean applies(ItemStack stack) {
        return stack.getItem() instanceof ChiselItem || stack.getItem() instanceof VoxelItem
                || stack.getItem() instanceof VoxelBagItem;
    }

    public static ToolShape shape(Player player, ItemStack stack) {
        if (stack.getItem() instanceof ChiselItem) {
            return ToolShape.byId(stack.getOrDefault(ModDataComponents.TOOL_SHAPE.get(), 0));
        }
        return player == null ? ToolShape.CUBE : ToolShape.byId(player.getData(ModAttachments.PLACE_SHAPE));
    }

    public static int size(Player player, ItemStack stack) {
        if (stack.getItem() instanceof ChiselItem) return ChiselItem.size(stack);
        return player == null ? 1 : VoxelItem.placeSize(player);
    }

    /** Sets shape and size for the held item (both sides call this so outlines stay in step). */
    public static void set(Player player, ItemStack stack, ToolShape shape, int size) {
        int s = VoxelRegion.sanitize(size);
        if (stack.getItem() instanceof ChiselItem) {
            stack.set(ModDataComponents.TOOL_SHAPE.get(), shape.ordinal());
            stack.set(ModDataComponents.TOOL_SIZE.get(), s);
        } else {
            player.setData(ModAttachments.PLACE_SHAPE, shape.ordinal());
            player.setData(ModAttachments.PLACE_SIZE, s);
        }
    }

    /** The region the held item would cut ({@code place == false}) or fill at a hit. */
    public static VoxelRegion region(Player player, ItemStack stack, BlockHitResult hit, boolean place) {
        return VoxelRegion.target(hit, shape(player, stack), size(player, stack), place,
                player == null ? net.minecraft.core.Direction.NORTH : player.getDirection());
    }
}
