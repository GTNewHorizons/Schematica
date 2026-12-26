package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.lunatrius.schematica.reference.Reference;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.ILocatable;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.implementations.tiles.IWirelessAccessPoint;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.ISecurityProvider;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageHelper;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.DimensionalCoord;
import appeng.tile.misc.TileSecurity;
import appeng.tile.networking.TileWireless;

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
        for (ItemStack terminal : player.inventory.mainInventory) {
            if (terminal == null || terminal.stackSize <= 0) continue;
            IWirelessTermHandler handler = registries.wireless()
                .getWirelessTerminalHandler(terminal);
            if (handler == null) continue;
            ILocatable link;
            try {
                link = registries.locatable()
                    .getLocatableBy(Long.parseLong(handler.getEncryptionKey(terminal)));
            } catch (NumberFormatException unlinked) {
                continue;
            }
            if (!(link instanceof TileSecurity || link instanceof TileWireless) || !(link instanceof IActionHost host))
                continue;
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

    static MaterialSource connect(EntityPlayer player, IWirelessTermHandler handler, ItemStack terminal,
        IActionHost host, IStorageHelper stacks) {
        IGridNode node = host.getGridNode(ForgeDirection.UNKNOWN);
        // The linked radio resolves the grid; the in-range active radio can be a different one.
        if (node == null || (!(host instanceof IWirelessAccessPoint) && !node.isActive())) return null;
        IGrid grid = node.getGrid();
        if (grid == null || !canAccess(player, grid)) return null;
        if (!handler.hasInfinityPower(terminal) && !handler.hasPower(player, 1, terminal)) return null;
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        if (storage == null || storage.getItemInventory() == null) return null;
        return new WirelessStock(stacks, new PlayerSource(player, host), handler, terminal, storage.getItemInventory());
    }

    // As in Matter Manipulator, require a live access point on this grid, in this dimension, within its actual range.
    private static boolean canAccess(EntityPlayer player, IGrid grid) {
        IEnergyGrid power = grid.getCache(IEnergyGrid.class);
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (power == null || !power.isNetworkPowered() || security == null) return false;
        // SecurityCache.hasPermission returns true while its provider is starting up or unavailable.
        // An ordinary unsecured network linked through a wireless access point is still valid.
        if (!security.isAvailable()) {
            for (Class<? extends IGridHost> type : grid.getMachinesClasses()) {
                if (ISecurityProvider.class.isAssignableFrom(type) && !grid.getMachines(type)
                    .isEmpty()) return false;
            }
        }
        if (!security.hasPermission(player, SecurityPermissions.EXTRACT)
            || !security.hasPermission(player, SecurityPermissions.INJECT)) return false;
        for (IGridNode node : grid.getMachines(TileWireless.class)) {
            if (!(node.getMachine() instanceof IWirelessAccessPoint wap) || wap.getGrid() != grid || !wap.isActive())
                continue;
            DimensionalCoord location = wap.getLocation();
            double range = wap.getRange();
            if (location.getWorld() == player.worldObj && range > 0
                && player.getDistanceSq(location.x, location.y, location.z) < range * range) return true;
        }
        return false;
    }

    @Override
    protected boolean charge() {
        // Storage listeners can replace the terminal during extraction. Don't debit a discarded copy.
        for (ItemStack carried : source.player.inventory.mainInventory) {
            if (carried != terminal || carried.stackSize <= 0) continue;
            try {
                return handler.hasInfinityPower(terminal) || handler.usePower(source.player, 1, terminal);
            } catch (RuntimeException e) {
                Reference.logger.error("Wireless terminal debit failed; keeping the extracted item pending", e);
                return false;
            }
        }
        return false;
    }

    @Override
    protected ItemStack extract(ItemStack wanted, boolean simulate) {
        IAEItemStack request = stacks.createItemStack(wanted);
        IAEItemStack result = items.extractItems(request, simulate ? Actionable.SIMULATE : Actionable.MODULATE, source);
        if (result == null || result.getStackSize() <= 0) return null;
        ItemStack stock = result.getItemStack();
        if (simulate && stock.stackSize > 1) {
            // Simulation can visit a subnet through multiple buses. Its deduplicated listing is a cap,
            // never proof that the player can extract anything.
            IAEItemStack listed = items.getStorageList()
                .findPrecise(request);
            if (listed == null) return null;
            stock.stackSize = (int) Math.min(stock.stackSize, listed.getStackSize());
        }
        if (simulate && !handler.hasInfinityPower(terminal)) {
            // One AE per item. Simulating must not drain the terminal or count more items than it can power.
            int low = 0, high = stock.stackSize;
            while (low < high) {
                int mid = low + ((high - low) >>> 1) + 1;
                if (handler.hasPower(source.player, mid, terminal)) low = mid;
                else high = mid - 1;
            }
            stock.stackSize = low;
        }
        return stock;
    }
}
