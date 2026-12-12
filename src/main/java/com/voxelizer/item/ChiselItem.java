package com.voxelizer.item;

import com.voxelizer.block.VoxelOps;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.registry.ModDataComponents;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The sculpting tool. Left-click a voxel space to carve (voxels go to your bag, or your inventory
 * without one); right-click to add voxels of the material picked in your bag. Both use the shape
 * and size from the tool menu. Sneak + right-click the air to change the size.
 */
public class ChiselItem extends Item {
    public ChiselItem(Properties properties) {
        super(properties);
    }

    public static int size(ItemStack stack) {
        return VoxelRegion.sanitize(stack.getOrDefault(ModDataComponents.TOOL_SIZE.get(), 1));
    }

    /**
     * Right-click places voxels of the bag's selected material, in the chisel's shape and size.
     * Works on any block face, like a voxel item: an empty spot in front becomes a new space.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        ItemStack bag = VoxelBagItem.findBag(player);
        BagContents.Entry entry = bag == null ? null : VoxelBagItem.contents(bag).selectedEntry();
        if (entry == null) {
            if (context.getLevel().isClientSide) {
                player.displayClientMessage(Component.translatable(bag == null ? "message.voxelizer.no_bag" : "message.voxelizer.bag_empty"), true);
            }
            return InteractionResult.FAIL;
        }
        Level level = context.getLevel();
        ItemStack chisel = context.getItemInHand();
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
                context.getClickedPos(), context.isInside());
        VoxelRegion region = ToolMode.region(player, chisel, hit, true);
        if (!player.mayUseItemAt(region.pos(), context.getClickedFace(), chisel)) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        boolean creative = player.getAbilities().instabuild;
        int placed = VoxelOps.place(level, region, entry.material(), creative ? Integer.MAX_VALUE : entry.count(),
                player, context.getClickedFace());
        if (placed <= 0) return InteractionResult.FAIL;
        if (!creative) {
            bag.set(ModDataComponents.BAG_CONTENTS.get(), VoxelBagItem.contents(bag).remove(entry.material(), placed));
        }
        return InteractionResult.CONSUME;
    }

    /**
     * Server side: cuts the voxel cube at the hit, gives the voxels to the player and wears the
     * chisel. Used by right-click and by the left-click packet.
     */
    public static boolean carve(Level level, @Nullable Player player, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return false;
        BlockPos pos = hit.getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof VoxelSpaceBlock)) return false;
        VoxelRegion region = ToolMode.region(player, stack, hit, false);
        if (!region.pos().equals(pos)) return false;
        if (player != null && !player.mayUseItemAt(pos, hit.getDirection(), stack)) return false;
        if (!VoxelOps.mayCarve(level, pos, player)) return false;

        Object2IntMap<BlockState> removed = VoxelOps.carve(level, region);
        if (removed.isEmpty()) return false;
        // A bag collects even in creative (so you can build with what you carve); loose items don't.
        if (player == null || !player.getAbilities().instabuild || VoxelBagItem.findBag(player) != null) {
            VoxelOps.giveVoxels(level, pos, player, removed);
        }
        if (player != null) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        int next = VoxelRegion.next(size(stack));
        stack.set(ModDataComponents.TOOL_SIZE.get(), next);
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.voxelizer.chisel_size", next), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        // Left-click does nothing with the chisel; it never breaks whole blocks, even in creative.
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.voxelizer.shape",
                Component.translatable(ToolMode.shape(null, stack).key()), size(stack)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.voxelizer.chisel.help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
