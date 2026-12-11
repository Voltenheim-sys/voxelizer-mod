package com.voxelizer.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The tool-menu key (R by default, rebindable under Controls > Voxelizer). */
public final class ToolMenuKey {
    public static final KeyMapping KEY = new KeyMapping("key.voxelizer.tool_menu", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.voxelizer");

    private ToolMenuKey() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.screen == null) ToolMenuScreen.open(KEY);
        }
    }
}
