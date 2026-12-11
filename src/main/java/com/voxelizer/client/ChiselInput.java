package com.voxelizer.client;

import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.item.ChiselItem;
import com.voxelizer.network.CarvePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Left-click with the chisel carves instead of mining: the click is cancelled before vanilla
 * starts breaking the block, and the exact hit goes to the server.
 */
public final class ChiselInput {
    /** Holding the button repeats, but no faster than this many ticks per cut. */
    private static final int REPEAT_TICKS = 4;
    private static long lastCarveTick = Long.MIN_VALUE;

    private ChiselInput() {}

    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!(mc.player.getMainHandItem().getItem() instanceof ChiselItem)) return;
        HitResult target = mc.hitResult;
        if (!(target instanceof BlockHitResult hit) || target.getType() != HitResult.Type.BLOCK) return;
        if (!(mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof VoxelSpaceBlock)) return;

        event.setCanceled(true); // never start mining the space
        long now = mc.level.getGameTime();
        if (now - lastCarveTick < REPEAT_TICKS) {
            event.setSwingHand(false);
            return;
        }
        lastCarveTick = now;
        event.setSwingHand(true);
        PacketDistributor.sendToServer(new CarvePayload(hit));
    }
}
