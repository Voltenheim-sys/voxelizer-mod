package com.voxelizer.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.item.ChiselItem;
import com.voxelizer.item.VoxelItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

/**
 * Replaces the block outline with the voxel cube that the chisel would cut or the voxel item
 * would fill, so you can see exactly what a click will do.
 */
public final class VoxelHighlight {
    private VoxelHighlight() {}

    public static void onHighlight(RenderHighlightEvent.Block event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.level() == null) return;
        BlockHitResult hit = event.getTarget();
        ItemStack stack = player.getMainHandItem();

        VoxelRegion region;
        if (stack.getItem() instanceof ChiselItem) {
            if (!(player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof VoxelSpaceBlock)) return;
            region = VoxelRegion.target(hit, ChiselItem.size(stack), false);
        } else if (stack.getItem() instanceof VoxelItem && VoxelItem.materialOf(stack) != null
                || stack.getItem() instanceof com.voxelizer.item.VoxelBagItem
                && com.voxelizer.item.VoxelBagItem.contents(stack).selectedEntry() != null) {
            region = VoxelRegion.target(hit, VoxelItem.placeSize(player), true);
        } else {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        AABB box = region.worldBox().move(-cam.x, -cam.y, -cam.z).inflate(0.002);
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(event.getPoseStack(), lines, box, 0.0F, 0.0F, 0.0F, 0.45F);
        event.setCanceled(true);
    }
}
