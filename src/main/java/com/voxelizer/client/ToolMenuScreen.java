package com.voxelizer.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.voxelizer.block.ToolShape;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.item.ToolMode;
import com.voxelizer.network.ToolModePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Radial tool menu, opened by holding the tool-menu key with a chisel, voxel or bag in the main
 * hand. Outer ring: shape. Inner ring: size. Point at an option and release the key (or click) to
 * pick it.
 */
public class ToolMenuScreen extends Screen {
    private static final ToolShape[] SHAPES = ToolShape.values();
    private static final int INNER_R0 = 22, INNER_R1 = 52, OUTER_R0 = 56, OUTER_R1 = 100;

    private final KeyMapping key;
    private ToolShape shape;
    private int size;

    public static void open(KeyMapping key) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ToolMode.applies(mc.player.getMainHandItem())) return;
        mc.setScreen(new ToolMenuScreen(key));
    }

    private ToolMenuScreen(KeyMapping key) {
        super(Component.translatable("gui.voxelizer.tool_menu"));
        this.key = key;
        var player = Minecraft.getInstance().player;
        ItemStack stack = player.getMainHandItem();
        this.shape = ToolMode.shape(player, stack);
        this.size = ToolMode.size(player, stack);
    }

    /** Which option the mouse points at: 0..3 shapes, 4..7 sizes, -1 none. */
    private int hovered(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < INNER_R0) return -1;
        // Angle from straight up, clockwise, 0..1; each ring has 4 quarter segments.
        double turn = (Math.atan2(dx, -dy) / (2 * Math.PI) + 1.0 + 1.0 / 8) % 1.0;
        int seg = (int) (turn * 4) & 3;
        return dist < (INNER_R1 + OUTER_R0) / 2.0 ? 4 + seg : seg;
    }

    private void apply(int option) {
        if (option < 0) return;
        if (option < 4) shape = SHAPES[option];
        else size = VoxelRegion.SIZES[option - 4];
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        // Set it here too so the outline changes at once; the server confirms.
        ToolMode.set(player, player.getMainHandItem(), shape, size);
        PacketDistributor.sendToServer(new ToolModePayload(shape.ordinal(), size));
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        int cx = width / 2, cy = height / 2;
        int hover = hovered(mx, my);
        VertexConsumer buf = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < 4; i++) {
            boolean chosen = SHAPES[i] == shape;
            ring(buf, m, cx, cy, OUTER_R0, OUTER_R1, i, color(chosen, hover == i));
            boolean sizeChosen = VoxelRegion.SIZES[i] == size;
            ring(buf, m, cx, cy, INNER_R0, INNER_R1, i, color(sizeChosen, hover == 4 + i));
        }
        g.flush();
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            int ro = (OUTER_R0 + OUTER_R1) / 2, ri = (INNER_R0 + INNER_R1) / 2;
            Component name = Component.translatable(SHAPES[i].key());
            g.drawCenteredString(font, name, cx + (int) (Math.sin(a) * ro), cy - (int) (Math.cos(a) * ro) - 4, 0xFFFFFFFF);
            g.drawCenteredString(font, Integer.toString(VoxelRegion.SIZES[i]), cx + (int) (Math.sin(a) * ri), cy - (int) (Math.cos(a) * ri) - 4, 0xFFFFFFFF);
        }
        Component help = Component.translatable("gui.voxelizer.tool_menu.size_means." + shape.name().toLowerCase(java.util.Locale.ROOT), size);
        g.drawCenteredString(font, help, cx, cy + OUTER_R1 + 10, 0xFFE0E0E0);
    }

    private static int color(boolean chosen, boolean hover) {
        if (chosen) return hover ? 0xD05FA05F : 0xC03F7F3F;
        return hover ? 0xC0707070 : 0x90202020;
    }

    /** One quarter of a ring (centred on up / right / down / left), drawn as thin quads. */
    private static void ring(VertexConsumer buf, Matrix4f m, int cx, int cy, int r0, int r1, int quarter, int argb) {
        double gap = 0.04;
        double start = quarter * Math.PI / 2 - Math.PI / 4 + gap, end = start + Math.PI / 2 - 2 * gap;
        int steps = 16;
        for (int k = 0; k < steps; k++) {
            double a0 = start + (end - start) * k / steps, a1 = start + (end - start) * (k + 1) / steps;
            float s0 = (float) Math.sin(a0), c0 = (float) -Math.cos(a0), s1 = (float) Math.sin(a1), c1 = (float) -Math.cos(a1);
            // Both windings, so face culling can't hide it.
            buf.addVertex(m, cx + s0 * r0, cy + c0 * r0, 0).setColor(argb);
            buf.addVertex(m, cx + s0 * r1, cy + c0 * r1, 0).setColor(argb);
            buf.addVertex(m, cx + s1 * r1, cy + c1 * r1, 0).setColor(argb);
            buf.addVertex(m, cx + s1 * r0, cy + c1 * r0, 0).setColor(argb);
            buf.addVertex(m, cx + s1 * r0, cy + c1 * r0, 0).setColor(argb);
            buf.addVertex(m, cx + s1 * r1, cy + c1 * r1, 0).setColor(argb);
            buf.addVertex(m, cx + s0 * r1, cy + c0 * r1, 0).setColor(argb);
            buf.addVertex(m, cx + s0 * r0, cy + c0 * r0, 0).setColor(argb);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            apply(hovered(mx, my));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        // The menu key may be bound to a mouse button.
        if (key.matchesMouse(button)) {
            apply(hovered(mx, my));
            onClose();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (key.matches(keyCode, scanCode)) {
            var mc = Minecraft.getInstance();
            double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
            double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
            apply(hovered(mx, my));
            onClose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
        // No blur or dimming: you keep seeing the outline you're shaping.
    }

}
