package com.github.lunatrius.schematica.client.gui.control;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.github.lunatrius.schematica.client.gui.GuiHelper;
import com.github.lunatrius.schematica.client.util.BlockList;
import com.github.lunatrius.schematica.reference.Names;

class GuiSchematicMaterialsSlot extends GuiSlot {

    private final Minecraft minecraft = Minecraft.getMinecraft();

    private final GuiSchematicMaterials guiSchematicMaterials;

    private final String strMaterialRequired = I18n.format(Names.Gui.Control.MATERIAL_REQUIRED);
    private final String strMaterialAvailable = I18n.format(Names.Gui.Control.MATERIAL_AVAILABLE);

    protected int selectedIndex = -1;

    public GuiSchematicMaterialsSlot(GuiSchematicMaterials par1) {
        super(Minecraft.getMinecraft(), par1.width, par1.height, 16, par1.height - 34, par1.showWireless ? 36 : 24);
        this.guiSchematicMaterials = par1;
        this.selectedIndex = -1;
    }

    @Override
    protected int getSize() {
        return this.guiSchematicMaterials.blockList.size();
    }

    @Override
    protected void elementClicked(int index, boolean par2, int par3, int par4) {
        this.selectedIndex = index;
    }

    @Override
    protected boolean isSelected(int index) {
        return index == this.selectedIndex;
    }

    @Override
    protected void drawBackground() {}

    @Override
    protected void drawContainerBackground(Tessellator tessellator) {}

    @Override
    protected void drawSlot(int index, int x, int y, int par4, Tessellator tessellator, int mouseX, int mouseY) {
        final BlockList.WrappedItemStack wrappedItemStack = this.guiSchematicMaterials.blockList.get(index);
        final ItemStack itemStack = wrappedItemStack.itemStack;

        final String itemName = wrappedItemStack.getItemStackDisplayName();
        final String amount = wrappedItemStack.getFormattedAmount();
        final String requirement = wrappedItemStack
            .getFormattedAmountRequired(strMaterialRequired, strMaterialAvailable);
        final int statusX = x + 215 - this.minecraft.fontRenderer.getStringWidth(requirement);

        GuiHelper.drawItemStack(this.minecraft.renderEngine, this.minecraft.fontRenderer, x, y, itemStack);

        this.guiSchematicMaterials.drawString(this.minecraft.fontRenderer, itemName, x + 24, y + 6, 0xFFFFFF);
        this.guiSchematicMaterials.drawString(
            this.minecraft.fontRenderer,
            amount,
            x + 215 - this.minecraft.fontRenderer.getStringWidth(amount),
            y + 6,
            0xFFFFFF);
        this.guiSchematicMaterials.drawString(this.minecraft.fontRenderer, requirement, statusX, y + 16, 0xFFFFFF);

        if (this.guiSchematicMaterials.showWireless) {
            String stock = wrappedItemStack.wireless < 0 ? I18n.format("schematica.gui.ae2unavailable")
                : Integer.toString(wrappedItemStack.wireless);
            String label = I18n.format("schematica.gui.materialstock", wrappedItemStack.inventory, stock);
            this.guiSchematicMaterials.drawString(this.minecraft.fontRenderer, label, x + 24, y + 26, 0xAAAAAA);
        }

        final int manualSubstitutes = wrappedItemStack.getManualSubstitutes();
        if (manualSubstitutes > 0) {
            final int labelX = x + 24;
            final String label = I18n.format(Names.Gui.Control.MATERIAL_MANUAL_OPTION, manualSubstitutes);
            final String fittedLabel = this.minecraft.fontRenderer.trimStringToWidth(label, statusX - labelX - 4);
            this.guiSchematicMaterials.drawString(this.minecraft.fontRenderer, fittedLabel, labelX, y + 16, 0xFFFF55);
        }

        if (mouseX > x && mouseY > y && mouseX <= x + 18 && mouseY <= y + 18) {
            this.guiSchematicMaterials.renderToolTip(itemStack, mouseX, mouseY);
            GL11.glDisable(GL11.GL_LIGHTING);
        }
    }
}
