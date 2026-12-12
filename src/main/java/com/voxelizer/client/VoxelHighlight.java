package com.voxelizer.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.item.ChiselItem;
import com.voxelizer.item.ToolMode;
import com.voxelizer.item.VoxelBagItem;
import com.voxelizer.item.VoxelItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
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

        Vec3 cam = event.getCamera().getPosition();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        boolean drew = false;
        if (stack.getItem() instanceof ChiselItem) {
            // Dark: what left-click carves. Light: what right-click adds from the bag.
            if (player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof VoxelSpaceBlock) {
                draw(event, lines, cam, ToolMode.region(player, stack, hit, false), 0.0F, 0.45F);
                drew = true;
            }
            var bag = VoxelBagItem.findBag(player);
            if (bag != null && VoxelBagItem.contents(bag).selectedEntry() != null) {
                draw(event, lines, cam, ToolMode.region(player, stack, hit, true), 1.0F, 0.6F);
                drew = true;
            }
        } else if (stack.getItem() instanceof VoxelItem && VoxelItem.materialOf(stack) != null
                || stack.getItem() instanceof VoxelBagItem && VoxelBagItem.contents(stack).selectedEntry() != null) {
            draw(event, lines, cam, ToolMode.region(player, stack, hit, true), 0.0F, 0.45F);
            drew = true;
        }
        if (drew) event.setCanceled(true);
    }

    private static void draw(RenderHighlightEvent.Block event, VertexConsumer lines, Vec3 cam, VoxelRegion region,
                             float grey, float alpha) {
        var pose = event.getPoseStack().last();
        double ox = region.pos().getX() - cam.x, oy = region.pos().getY() - cam.y, oz = region.pos().getZ() - cam.z;
        region.localShape().forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            float dx = (float) (x1 - x0), dy = (float) (y1 - y0), dz = (float) (z1 - z0);
            float len = net.minecraft.util.Mth.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= len; dy /= len; dz /= len;
            lines.addVertex(pose, (float) (x0 + ox), (float) (y0 + oy), (float) (z0 + oz)).setColor(grey, grey, grey, alpha).setNormal(pose, dx, dy, dz);
            lines.addVertex(pose, (float) (x1 + ox), (float) (y1 + oy), (float) (z1 + oz)).setColor(grey, grey, grey, alpha).setNormal(pose, dx, dy, dz);
        });
    }
}
