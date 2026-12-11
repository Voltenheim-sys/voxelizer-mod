package com.voxelizer.client;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.menu.FunctionCoreMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class FunctionCoreScreen extends AbstractContainerScreen<FunctionCoreMenu> {
    private static final ResourceLocation TEXTURE = VoxelizerMod.id("textures/gui/function_core.png");

    public FunctionCoreScreen(FunctionCoreMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 133;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (!menu.getSlot(0).hasItem()) {
            graphics.drawString(font, Component.translatable("gui.voxelizer.function_core.hint"), 100, 24, 0x606060, false);
        }
    }
}
