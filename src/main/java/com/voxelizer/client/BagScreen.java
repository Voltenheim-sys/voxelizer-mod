package com.voxelizer.client;

import com.voxelizer.item.BagContents;
import com.voxelizer.item.VoxelBagItem;
import com.voxelizer.item.VoxelItem;
import com.voxelizer.network.BagActionPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The voxel bag's screen: every material in the bag, sorted by colour. Left-click picks the
 * voxel you build with, right-click takes a stack out. Reads the held bag every frame, so it
 * stays current as the server updates it.
 */
public class BagScreen extends Screen {
    private static final int COLS = 9, ROWS = 6, CELL = 18, PAD = 8, TITLE_H = 14, FOOT_H = 14;
    private final int slot;
    private int scrollRow;
    private int left, top, panelW, panelH;

    /** Opens the bag in an inventory slot (see {@link VoxelBagItem#OFFHAND_SLOT}). */
    public static void open(int slot) {
        Minecraft.getInstance().setScreen(new BagScreen(slot));
    }

    /** Opens the first bag the player carries, if any. Returns false when there is none. */
    public static boolean openFirst() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        int slot = VoxelBagItem.findBagSlot(player);
        if (slot < 0) {
            player.displayClientMessage(Component.translatable("message.voxelizer.no_bag"), true);
            return false;
        }
        open(slot);
        return true;
    }

    private BagScreen(int slot) {
        super(Component.translatable("gui.voxelizer.voxel_bag"));
        this.slot = slot;
    }

    private BagContents contents() {
        var player = Minecraft.getInstance().player;
        if (player == null) return BagContents.EMPTY;
        ItemStack bag = VoxelBagItem.bagAt(player, slot);
        return bag == null ? null : VoxelBagItem.contents(bag);
    }

    @Override
    protected void init() {
        panelW = PAD * 2 + COLS * CELL;
        panelH = PAD * 2 + TITLE_H + ROWS * CELL + FOOT_H;
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
    }

    @Override
    public void tick() {
        // The bag left the hand (dropped, swapped): nothing to show.
        if (contents() == null) onClose();
    }

    private int maxScroll(BagContents c) {
        int rows = (c.entries().size() + COLS - 1) / COLS;
        return Math.max(0, rows - ROWS);
    }

    /** Index into the bag of the cell under the mouse, or -1. */
    private int indexAt(double mx, double my, BagContents c) {
        int gx = left + PAD, gy = top + PAD + TITLE_H;
        if (mx < gx || my < gy) return -1;
        int col = (int) ((mx - gx) / CELL), row = (int) ((my - gy) / CELL);
        if (col >= COLS || row >= ROWS) return -1;
        int i = (row + scrollRow) * COLS + col;
        return i < c.entries().size() ? i : -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        BagContents c = contents();
        if (c == null) return;
        scrollRow = Mth.clamp(scrollRow, 0, maxScroll(c));

        // Panel in the vanilla inventory style.
        g.fill(left, top, left + panelW, top + panelH, 0xFFC6C6C6);
        g.fill(left, top, left + panelW - 1, top + 1, 0xFFFFFFFF);
        g.fill(left, top, left + 1, top + panelH - 1, 0xFFFFFFFF);
        g.fill(left + 1, top + panelH - 1, left + panelW, top + panelH, 0xFF555555);
        g.fill(left + panelW - 1, top + 1, left + panelW, top + panelH, 0xFF555555);
        g.drawString(font, title, left + PAD, top + PAD, 0xFF404040, false);

        int gx = left + PAD, gy = top + PAD + TITLE_H;
        int hovered = indexAt(mx, my, c);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int x = gx + col * CELL, y = gy + row * CELL;
                g.fill(x, y, x + CELL, y + CELL, 0xFF8B8B8B);
                g.fill(x + 1, y + 1, x + CELL, y + CELL, 0xFFFFFFFF);
                g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF8B8B8B);
                int i = (row + scrollRow) * COLS + col;
                if (i >= c.entries().size()) continue;
                BagContents.Entry e = c.entries().get(i);
                if (i == c.selected()) {
                    g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF3F7F3F);
                }
                ItemStack icon = VoxelItem.of(e.material(), 1);
                g.renderItem(icon, x + 1, y + 1);
                g.renderItemDecorations(font, icon, x + 1, y + 1, shortCount(e.count()));
                if (i == hovered) {
                    g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0x80FFFFFF);
                }
            }
        }
        int max = maxScroll(c);
        if (max > 0) {
            int trackX = left + panelW - PAD + 2, trackH = ROWS * CELL;
            int thumbH = Math.max(8, trackH * ROWS / (ROWS + max));
            int thumbY = gy + (trackH - thumbH) * scrollRow / max;
            g.fill(trackX, gy, trackX + 3, gy + trackH, 0xFF8B8B8B);
            g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFFFFFFF);
        }
        Component foot = c.entries().isEmpty()
                ? Component.translatable("tooltip.voxelizer.bag.empty")
                : Component.translatable("gui.voxelizer.voxel_bag.hint", c.total());
        g.drawString(font, foot, left + PAD, gy + ROWS * CELL + 4, 0xFF404040, false);

        if (hovered >= 0) {
            BagContents.Entry e = c.entries().get(hovered);
            List<Component> lines = new ArrayList<>();
            lines.add(VoxelItem.of(e.material(), 1).getHoverName());
            lines.add(Component.translatable("gui.voxelizer.voxel_bag.count", e.count()));
            lines.add(Component.translatable("gui.voxelizer.voxel_bag.controls").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mx, my);
        }
    }

    private static String shortCount(int n) {
        if (n < 1000) return Integer.toString(n);
        if (n < 10000) return String.format(java.util.Locale.ROOT, "%.1fk", n / 1000.0);
        if (n < 1_000_000) return (n / 1000) + "k";
        return (n / 1_000_000) + "M";
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        BagContents c = contents();
        if (c != null && (button == 0 || button == 1)) {
            int i = indexAt(mx, my, c);
            if (i >= 0) {
                PacketDistributor.sendToServer(new BagActionPayload(slot,
                        c.entries().get(i).material(), button == 1));
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        BagContents c = contents();
        if (c != null) scrollRow = Mth.clamp(scrollRow - (int) Math.signum(scrollY), 0, maxScroll(c));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // The inventory key closes it too, like a container screen.
        if (minecraft != null && (minecraft.options.keyInventory.matches(key, scan) || ToolMenuKey.BAG_KEY.matches(key, scan))) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
