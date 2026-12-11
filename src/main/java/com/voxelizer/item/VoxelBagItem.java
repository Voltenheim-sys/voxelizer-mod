package com.voxelizer.item;

import com.voxelizer.block.VoxelOps;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.registry.ModDataComponents;
import com.voxelizer.registry.ModItems;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Holds any number of voxels of any materials. Carved voxels go into the first bag in your
 * inventory. Right-click a block to place the selected material, sneak + right-click the air to
 * select the next material, right-click the air to take out a stack. Click voxel items onto the
 * bag in your inventory to put them in.
 */
public class VoxelBagItem extends Item {
    public VoxelBagItem(Properties properties) {
        super(properties);
    }

    public static BagContents contents(ItemStack bag) {
        return bag.getOrDefault(ModDataComponents.BAG_CONTENTS.get(), BagContents.EMPTY);
    }

    /** The first bag in the player's inventory (offhand included), or null. */
    @Nullable
    public static ItemStack findBag(Player player) {
        if (player.getOffhandItem().getItem() instanceof VoxelBagItem) return player.getOffhandItem();
        for (ItemStack s : player.getInventory().items) {
            if (s.getItem() instanceof VoxelBagItem) return s;
        }
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack bag = context.getItemInHand();
        BagContents contents = contents(bag);
        BagContents.Entry entry = contents.selectedEntry();
        Player player = context.getPlayer();
        if (entry == null) return InteractionResult.FAIL;
        Level level = context.getLevel();
        int size = player == null ? 1 : VoxelItem.placeSize(player);
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
                context.getClickedPos(), context.isInside());
        VoxelRegion region = VoxelRegion.target(hit, size, true);
        if (player != null && !player.mayUseItemAt(region.pos(), context.getClickedFace(), bag)) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        boolean creative = player != null && player.getAbilities().instabuild;
        int placed = VoxelOps.place(level, region, entry.material(), creative ? Integer.MAX_VALUE : entry.count(),
                player, context.getClickedFace());
        if (placed <= 0) return InteractionResult.FAIL;
        if (!creative) bag.set(ModDataComponents.BAG_CONTENTS.get(), contents.remove(entry.material(), placed));
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack bag = player.getItemInHand(hand);
        BagContents contents = contents(bag);
        if (contents.entries().isEmpty()) return InteractionResultHolder.pass(bag);
        if (player.isShiftKeyDown()) {
            BagContents next = contents.cycle(1);
            bag.set(ModDataComponents.BAG_CONTENTS.get(), next);
            if (!level.isClientSide && next.selectedEntry() != null) {
                player.displayClientMessage(Component.translatable("message.voxelizer.bag_selected",
                        next.selectedEntry().material().getBlock().getName(), next.selectedEntry().count()), true);
            }
            return InteractionResultHolder.sidedSuccess(bag, level.isClientSide);
        }
        if (!level.isClientSide) {
            BagContents.Entry e = contents.selectedEntry();
            int n = Math.min(64, e.count());
            bag.set(ModDataComponents.BAG_CONTENTS.get(), contents.remove(e.material(), n));
            player.getInventory().placeItemBackInInventory(VoxelItem.of(e.material(), n));
        }
        return InteractionResultHolder.sidedSuccess(bag, level.isClientSide);
    }

    /** Click a voxel stack onto the bag in an inventory screen to put it in. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack bag, ItemStack other, Slot slot, ClickAction action,
                                            Player player, SlotAccess carried) {
        if (action != ClickAction.PRIMARY || !(other.getItem() instanceof VoxelItem)) return false;
        var material = VoxelItem.materialOf(other);
        if (material == null) return false;
        bag.set(ModDataComponents.BAG_CONTENTS.get(), contents(bag).add(material, other.getCount()));
        other.setCount(0);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BagContents contents = contents(stack);
        if (contents.entries().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.voxelizer.bag.empty").withStyle(ChatFormatting.GRAY));
        } else {
            int shown = 0;
            for (int i = 0; i < contents.entries().size() && shown < 8; i++, shown++) {
                BagContents.Entry e = contents.entries().get(i);
                Component line = Component.literal((i == contents.selected() ? "> " : "  ") + e.count() + " ")
                        .append(e.material().getBlock().getName());
                tooltip.add(line.copy().withStyle(i == contents.selected() ? ChatFormatting.WHITE : ChatFormatting.GRAY));
            }
            if (contents.entries().size() > 8) {
                tooltip.add(Component.translatable("tooltip.voxelizer.bag.more", contents.entries().size() - 8).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        tooltip.add(Component.translatable("tooltip.voxelizer.bag.help").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static ItemStack create() {
        return new ItemStack(ModItems.VOXEL_BAG.get());
    }
}
