package com.voxelizer.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The chisel's keys, rebindable under Controls > Voxelizer: shape menu (R) and bag picker (G). */
public final class ToolMenuKey {
    public static final KeyMapping KEY = new KeyMapping("key.voxelizer.tool_menu", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.voxelizer");

    public static final KeyMapping BAG_KEY = new KeyMapping("key.voxelizer.bag_picker", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.voxelizer");

    private ToolMenuKey() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(KEY);
        event.register(BAG_KEY);
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.screen == null) ToolMenuScreen.open(KEY);
        }
        while (BAG_KEY.consumeClick()) {
            // Only with the chisel in hand: pick which voxel its right-click places.
            if (mc.screen == null && mc.player != null
                    && mc.player.getMainHandItem().getItem() instanceof com.voxelizer.item.ChiselItem) {
                BagScreen.openFirst();
            }
        }
    }
}
