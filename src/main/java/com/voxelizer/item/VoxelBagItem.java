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
 * select the next material, right-click the air to open the bag and pick a material or take a stack out. Click voxel items onto the
 * bag in your inventory to put them in.
 */
public class VoxelBagItem extends Item {
    public VoxelBagItem(Properties properties) {
        super(properties);
    }

    public static BagContents contents(ItemStack bag) {
        return bag.getOrDefault(ModDataComponents.BAG_CONTENTS.get(), BagContents.EMPTY);
    }

    /** Inventory slot index of the offhand, as {@link net.minecraft.world.entity.player.Inventory#getItem} counts. */
    public static final int OFFHAND_SLOT = 40;

    /** The first bag in the player's inventory (offhand first), or null. */
    @Nullable
    public static ItemStack findBag(Player player) {
        int slot = findBagSlot(player);
        return slot < 0 ? null : player.getInventory().getItem(slot);
    }

    /** Slot of the first bag (offhand first, then hotbar and main inventory), or -1. */
    public static int findBagSlot(Player player) {
        if (player.getOffhandItem().getItem() instanceof VoxelBagItem) return OFFHAND_SLOT;
        var items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getItem() instanceof VoxelBagItem) return i;
        }
        return -1;
    }

    /** The bag in a slot, or null if that slot no longer holds one. */
    @Nullable
    public static ItemStack bagAt(Player player, int slot) {
        if (slot != OFFHAND_SLOT && (slot < 0 || slot >= player.getInventory().items.size())) return null;
        ItemStack s = player.getInventory().getItem(slot);
        return s.getItem() instanceof VoxelBagItem ? s : null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack bag = context.getItemInHand();
        BagContents contents = contents(bag);
        BagContents.Entry entry = contents.selectedEntry();
        Player player = context.getPlayer();
        if (entry == null) return InteractionResult.FAIL;
        Level level = context.getLevel();
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(),
                context.getClickedPos(), context.isInside());
        VoxelRegion region = ToolMode.region(player, context.getItemInHand(), hit, true);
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
        if (player.isShiftKeyDown()) {
            if (contents.entries().isEmpty()) return InteractionResultHolder.pass(bag);
            BagContents next = contents.cycle(1);
            bag.set(ModDataComponents.BAG_CONTENTS.get(), next);
            if (!level.isClientSide && next.selectedEntry() != null) {
                player.displayClientMessage(Component.translatable("message.voxelizer.bag_selected",
                        VoxelItem.of(next.selectedEntry().material(), 1).getHoverName(), next.selectedEntry().count()), true);
            }
            return InteractionResultHolder.sidedSuccess(bag, level.isClientSide);
        }
        // Plain right-click in the air opens the bag screen (client only; the server does nothing).
        if (level.isClientSide) {
            com.voxelizer.client.BagScreen.open(hand == InteractionHand.OFF_HAND ? OFFHAND_SLOT : player.getInventory().selected);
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
                        .append(VoxelItem.of(e.material(), 1).getHoverName());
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
