package com.voxelizer.menu;

import com.voxelizer.function.FunctionAccess;
import com.voxelizer.function.VoxelFunction;
import com.voxelizer.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The function core screen: one slot for the block that gives the voxel space its function,
 * plus the player's inventory. Layout matches the vanilla hopper screen (176 x 133).
 */
public class FunctionCoreMenu extends AbstractContainerMenu {
    public static final int CORE_X = 80, CORE_Y = 20;
    private final Container core;
    private final ContainerLevelAccess access;

    /** Client side: built from the open-screen packet. */
    public FunctionCoreMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, new SimpleContainer(1), ContainerLevelAccess.NULL);
        buf.readBlockPos(); // position isn't needed on the client
    }

    /** Server side. */
    public FunctionCoreMenu(int id, Inventory inventory, Container core, BlockPos pos, Player player) {
        this(id, inventory, core, ContainerLevelAccess.create(player.level(), pos));
    }

    private FunctionCoreMenu(int id, Inventory inventory, Container core, ContainerLevelAccess access) {
        super(ModMenus.FUNCTION_CORE.get(), id);
        this.core = core;
        this.access = access;
        checkContainerSize(core, 1);
        core.startOpen(inventory.player);

        addSlot(new Slot(core, 0, CORE_X, CORE_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return VoxelFunction.of(stack) != VoxelFunction.NONE;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 51 + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, col, 8 + col * 18, 109));
    }

    @Override
    public boolean stillValid(Player player) {
        return FunctionAccess.stillValid(access, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            Slot coreSlot = slots.get(0);
            if (coreSlot.hasItem() || !coreSlot.mayPlace(stack)) return ItemStack.EMPTY;
            coreSlot.setByPlayer(stack.split(1));
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        core.stopOpen(player);
    }
}
