package com.github.lunatrius.schematica.handler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.lunatrius.schematica.reference.Mods;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.ILocatable;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageHelper;
import appeng.api.storage.data.IAEItemStack;
import baubles.api.BaublesApi;

/** Loaded only on AE2 servers. Resolve a fresh connection for each request, never cache permissions or range. */
public final class WirelessStock extends MaterialSource {

    private final IStorageHelper stacks;
    private final PlayerSource source;
    private final IWirelessTermHandler handler;
    private final ItemStack terminal;
    private final IMEMonitor<IAEItemStack> items;

    private WirelessStock(IStorageHelper stacks, PlayerSource source, IWirelessTermHandler handler, ItemStack terminal,
        IMEMonitor<IAEItemStack> items) {
        this.stacks = stacks;
        this.source = source;
        this.handler = handler;
        this.terminal = terminal;
        this.items = items;
    }

    public static MaterialSource open(EntityPlayer player) {
        final var registries = AEApi.instance()
            .registries();
        for (ItemStack terminal : carried(player)) {
            // AE2's own test: linked, with an active access point in range (or infinite range).
            if (terminal == null || !registries.wireless()
                .checkRange(terminal, player)) continue;
            IWirelessTermHandler handler = registries.wireless()
                .getWirelessTerminalHandler(terminal);
            ILocatable link = registries.locatable()
                .getLocatableBy(Long.parseLong(handler.getEncryptionKey(terminal)));
            if (!(link instanceof IActionHost host)) continue;
            MaterialSource source = connect(
                player,
                handler,
                terminal,
                host,
                AEApi.instance()
                    .storage());
            if (source != null) return source;
        }
        return null;
    }

    // Bauble slots first, like AE2's own terminal hotkey.
    private static List<ItemStack> carried(EntityPlayer player) {
        final List<ItemStack> stacks = new ArrayList<>();
        final IInventory baubles = Mods.BAUBLES ? BaublesApi.getBaubles(player) : null;
        if (baubles != null) {
            for (int i = 0; i < baubles.getSizeInventory(); i++) stacks.add(baubles.getStackInSlot(i));
        }
        Collections.addAll(stacks, player.inventory.mainInventory);
        return stacks;
    }

    static MaterialSource connect(EntityPlayer player, IWirelessTermHandler handler, ItemStack terminal,
        IActionHost host, IStorageHelper stacks) {
        IGrid grid = host.getGridNode(ForgeDirection.UNKNOWN)
            .getGrid();
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (!security.hasPermission(player, SecurityPermissions.EXTRACT)) return null;
        if (!handler.hasInfinityPower(terminal) && !handler.hasPower(player, 1, terminal)) return null;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        return new WirelessStock(stacks, new PlayerSource(player, host), handler, terminal, storage.getItemInventory());
    }

    @Override
    protected int count(ItemStack wanted) {
        wanted.stackSize = Integer.MAX_VALUE;
        IAEItemStack request = stacks.createItemStack(wanted);
        IAEItemStack result = items.extractItems(request, Actionable.SIMULATE, source);
        // Simulation can visit a subnet through multiple buses. The listing doesn't count it twice.
        IAEItemStack listed = result == null ? null
            : items.getStorageList()
                .findPrecise(request);
        return listed == null ? 0 : (int) Math.min(result.getStackSize(), listed.getStackSize());
    }

    @Override
    protected ItemStack withdraw(ItemStack wanted) {
        final boolean free = handler.hasInfinityPower(terminal);
        // One AE per item.
        while (!free && !handler.hasPower(source.player, wanted.stackSize, terminal)) {
            if (--wanted.stackSize == 0) return null;
        }
        IAEItemStack result = items.extractItems(stacks.createItemStack(wanted), Actionable.MODULATE, source);
        if (result == null) return null;
        ItemStack received = result.getItemStack();
        // Ignore the result. The Wireless Crafting Terminal can't pay until it has ticked in the main inventory,
        // so one worn as a bauble would otherwise never supply anything.
        if (!free) handler.usePower(source.player, received.stackSize, terminal);
        return received;
    }
}
