package com.voxelizer.item;

import com.voxelizer.registry.ModDataComponents;
import com.voxelizer.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * One 1/16-scale voxel. A single registered item; the material is the block state in the
 * {@code voxelizer:material} data component. Placing voxels arrives in step 3.
 */
public class VoxelItem extends Item {
    public VoxelItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(BlockState material, int count) {
        ItemStack stack = new ItemStack(ModItems.VOXEL.get(), count);
        stack.set(ModDataComponents.MATERIAL.get(), material);
        return stack;
    }

    @Nullable
    public static BlockState materialOf(ItemStack stack) {
        return stack.get(ModDataComponents.MATERIAL.get());
    }

    @Override
    public Component getName(ItemStack stack) {
        BlockState material = materialOf(stack);
        if (material == null) return super.getName(stack);
        return Component.translatable(getDescriptionId() + ".material", material.getBlock().getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BlockState material = materialOf(stack);
        if (material == null) {
            tooltip.add(Component.translatable("tooltip.voxelizer.voxel.no_material").withStyle(ChatFormatting.RED));
        } else if (flag.isAdvanced() && material != material.getBlock().defaultBlockState()) {
            // Show non-default states (log axis, etc.) in advanced tooltips (F3+H).
            tooltip.add(Component.literal(material.toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
