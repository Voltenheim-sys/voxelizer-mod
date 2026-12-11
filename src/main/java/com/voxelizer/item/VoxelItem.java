package com.voxelizer.item;

import com.voxelizer.block.VoxelOps;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.registry.ModAttachments;
import com.voxelizer.registry.ModDataComponents;
import com.voxelizer.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * One 1/16-scale voxel. A single registered item; the material is the block state in the
 * {@code voxelizer:material} data component. Right-click to place voxels (a cube of the
 * player's placement size); sneak + right-click the air to change that size.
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

    /** The player's placement size (1, 2, 4 or 8), shared by all their voxel stacks. */
    public static int placeSize(Player player) {
        return VoxelRegion.sanitize(player.getData(ModAttachments.PLACE_SIZE));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        BlockState material = materialOf(stack);
        Player player = context.getPlayer();
        if (material == null || material.isAir()) return InteractionResult.FAIL;
        Level level = context.getLevel();
        int size = player == null ? 1 : placeSize(player);
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
                context.getClickedPos(), context.isInside());
        VoxelRegion region = VoxelRegion.target(hit, size, true);
        if (player != null && !player.mayUseItemAt(region.pos(), context.getClickedFace(), stack)) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        boolean creative = player != null && player.getAbilities().instabuild;
        int budget = creative ? Integer.MAX_VALUE : stack.getCount();
        int placed = VoxelOps.place(level, region, material, budget, player, context.getClickedFace());
        if (placed <= 0) return InteractionResult.FAIL;
        if (!creative) stack.shrink(placed);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        // Runs on both sides, so client (for the outline) and server stay in step.
        int next = VoxelRegion.next(placeSize(player));
        player.setData(ModAttachments.PLACE_SIZE, next);
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.voxelizer.place_size", next), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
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
        } else {
            tooltip.add(Component.translatable("tooltip.voxelizer.voxel.help").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (material != null && flag.isAdvanced() && material != material.getBlock().defaultBlockState()) {
            // Show non-default states (log axis, etc.) in advanced tooltips (F3+H).
            tooltip.add(Component.literal(material.toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
