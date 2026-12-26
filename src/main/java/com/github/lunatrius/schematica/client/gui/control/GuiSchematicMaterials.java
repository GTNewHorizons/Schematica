package com.github.lunatrius.schematica.client.gui.control;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Formatter;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

import org.apache.commons.io.IOUtils;

import com.github.lunatrius.core.client.gui.GuiScreenBase;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.util.BlockList;
import com.github.lunatrius.schematica.client.world.SchematicWorld;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.handler.MaterialSource;
import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.MessageMaterialRequest;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import com.github.lunatrius.schematica.reference.Names;
import com.github.lunatrius.schematica.reference.Reference;
import com.github.lunatrius.schematica.util.ItemStackSortType;

import cpw.mods.fml.client.config.GuiUnicodeGlyphButton;

public class GuiSchematicMaterials extends GuiScreenBase {

    private GuiSchematicMaterialsSlot guiSchematicMaterialsSlot;
    private static int nextToken;
    private int pendingToken;
    private int refreshTicks;
    private int pendingSince;
    private final List<BlockList.WrappedItemStack> pending = new ArrayList<>();
    final boolean showWireless;

    private ItemStackSortType sortType = ItemStackSortType.fromString(ConfigurationHandler.sortType);

    private GuiUnicodeGlyphButton btnSort = null;
    private GuiButton btnDump = null;
    private GuiButton btnDone = null;

    private final String strMaterialName = I18n.format(Names.Gui.Control.MATERIAL_NAME);
    private final String strMaterialAmount = I18n.format(Names.Gui.Control.MATERIAL_AMOUNT);

    protected final List<BlockList.WrappedItemStack> blockList;
    private int playerHeadStockRevision = BlockList.getPlayerHeadStockRevision();

    public GuiSchematicMaterials(GuiScreen guiScreen) {
        super(guiScreen);
        final Minecraft minecraft = Minecraft.getMinecraft();
        showWireless = ConfigurationHandler.useAE2 && !minecraft.thePlayer.capabilities.isCreativeMode;
        final SchematicWorld schematic = ClientProxy.schematic;
        this.blockList = new BlockList().getList(minecraft.thePlayer, schematic, minecraft.theWorld);
        this.sortType.sort(this.blockList);
    }

    @Override
    public void initGui() {
        int id = 0;

        this.btnSort = new GuiUnicodeGlyphButton(
            ++id,
            this.width / 2 - 154,
            this.height - 30,
            100,
            20,
            " " + I18n.format(Names.Gui.Control.SORT_PREFIX + this.sortType.label),
            this.sortType.glyph,
            2.0f);
        this.buttonList.add(this.btnSort);

        this.btnDump = new GuiButton(
            ++id,
            this.width / 2 - 50,
            this.height - 30,
            100,
            20,
            I18n.format(Names.Gui.Control.DUMP));
        this.buttonList.add(this.btnDump);

        this.btnDone = new GuiButton(++id, this.width / 2 + 54, this.height - 30, 100, 20, I18n.format(Names.Gui.DONE));
        this.buttonList.add(this.btnDone);

        this.guiSchematicMaterialsSlot = new GuiSchematicMaterialsSlot(this);
    }

    @Override
    protected void actionPerformed(GuiButton guiButton) {
        if (guiButton.enabled) {
            if (guiButton.id == this.btnSort.id) {
                this.sortType = this.sortType.next();
                this.sortType.sort(this.blockList);
                this.btnSort.displayString = " " + I18n.format(Names.Gui.Control.SORT_PREFIX + this.sortType.label);
                this.btnSort.glyph = this.sortType.glyph;

                ConfigurationHandler.propSortType.set(String.valueOf(this.sortType));
                ConfigurationHandler.loadConfiguration();
            } else if (guiButton.id == this.btnDump.id) {
                dumpMaterialList(this.blockList);
            } else if (guiButton.id == this.btnDone.id) {
                this.mc.displayGuiScreen(this.parentScreen);
            } else {
                this.guiSchematicMaterialsSlot.actionPerformed(guiButton);
            }
        }
    }

    @Override
    public void renderToolTip(ItemStack stack, int x, int y) {
        super.renderToolTip(stack, x, y);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return !(showWireless && ClientProxy.serverAllowsAE2) && super.doesGuiPauseGame();
    }

    private void refreshWireless() {
        // Without server support keep the original snapshot of both placed and carried counts.
        if (!ClientProxy.serverAllowsAE2) {
            pending.clear();
            for (BlockList.WrappedItemStack row : blockList) row.wireless = -1;
            return;
        }
        BlockList.refreshInventory(blockList, mc.thePlayer);
        // A slow reply should outlive one refresh interval. Keep row references across sorts.
        if (!pending.isEmpty()) {
            if (++pendingSince < 5) return;
            pending.clear();
            for (BlockList.WrappedItemStack row : blockList) row.wireless = -1;
        }
        int first = Math.max(0, guiSchematicMaterialsSlot.getAmountScrolled() / guiSchematicMaterialsSlot.slotHeight);
        int end = Math.min(
            blockList.size(),
            first + Math.min(MessageMaterialRequest.MAX_ROWS, height / guiSchematicMaterialsSlot.slotHeight + 2));
        for (int i = first; i < end; i++) {
            BlockList.WrappedItemStack row = blockList.get(i);
            if (MaterialSource.key(row.itemStack) >= 0) pending.add(row);
        }
        if (pending.isEmpty()) {
            for (BlockList.WrappedItemStack row : blockList) row.wireless = -1;
            return;
        }
        pendingSince = 0;
        pendingToken = ++nextToken & Integer.MAX_VALUE;
        int[] keys = pending.stream()
            .mapToInt(row -> MaterialSource.key(row.itemStack))
            .toArray();
        PacketHandler.INSTANCE
            .sendToServer(new MessageMaterialRequest(pendingToken, MessageMaterialRequest.QUERY, keys));
    }

    public void acceptStock(int token, int[] counts) {
        if (token != pendingToken || pending.isEmpty() || mc.thePlayer == null) return;
        for (BlockList.WrappedItemStack row : blockList) row.wireless = -1;
        if (ClientProxy.serverAllowsAE2 && counts.length == pending.size()) {
            for (int i = 0; i < counts.length; i++) pending.get(i).wireless = counts[i];
        }
        pending.clear();
        BlockList.refreshInventory(blockList, mc.thePlayer);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (showWireless && this.mc.thePlayer != null && refreshTicks-- <= 0) {
            refreshTicks = 19;
            refreshWireless();
        }
        final int revision = BlockList.getPlayerHeadStockRevision();
        if (this.playerHeadStockRevision != revision && this.mc.thePlayer != null) {
            this.playerHeadStockRevision = revision;
            BlockList.refreshPlayerHeadStock(this.blockList, this.mc.thePlayer);
        }
    }

    @Override
    public void drawScreen(int x, int y, float partialTicks) {
        this.guiSchematicMaterialsSlot.drawScreen(x, y, partialTicks);

        drawString(this.fontRendererObj, this.strMaterialName, this.width / 2 - 108, 4, 0x00FFFFFF);
        drawString(
            this.fontRendererObj,
            this.strMaterialAmount,
            this.width / 2 + 108 - this.fontRendererObj.getStringWidth(this.strMaterialAmount),
            4,
            0x00FFFFFF);
        super.drawScreen(x, y, partialTicks);
    }

    private void dumpMaterialList(final List<BlockList.WrappedItemStack> blockList) {
        if (blockList.isEmpty()) {
            return;
        }

        int maxLengthName = 0;
        int maxSize = 0;
        for (final BlockList.WrappedItemStack wrappedItemStack : blockList) {
            maxLengthName = Math.max(
                maxLengthName,
                wrappedItemStack.getExportDisplayName()
                    .length());
            maxSize = Math.max(maxSize, wrappedItemStack.total);
        }

        final int maxLengthSize = String.valueOf(maxSize)
            .length();
        final String formatName = "%-" + maxLengthName + "s";
        final String formatSize = "%" + maxLengthSize + "d";

        final StringBuilder stringBuilder = new StringBuilder((maxLengthName + 1 + maxLengthSize) * blockList.size());
        final Formatter formatter = new Formatter(stringBuilder);
        for (final BlockList.WrappedItemStack wrappedItemStack : blockList) {
            formatter.format(formatName, wrappedItemStack.getExportDisplayName());
            stringBuilder.append(" ");
            formatter.format(formatSize, wrappedItemStack.total);
            stringBuilder.append(System.lineSeparator());
        }

        final File dumps = Schematica.proxy.getDirectory("dumps");
        try (
            FileOutputStream outputStream = new FileOutputStream(new File(dumps, Reference.MODID + "-materials.txt"))) {
            IOUtils.write(stringBuilder.toString(), outputStream);
        } catch (final Exception e) {
            Reference.logger.error("Could not dump the material list!", e);
        }
    }
}
