package com.github.lunatrius.schematica.client.printer;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBucket;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C03PacketPlayer.C05PacketPlayerLook;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.Action;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.IFluidBlock;

import com.github.lunatrius.schematica.client.compat.ArchitectureCraftSupport;
import com.github.lunatrius.schematica.client.compat.CarpentersBlocksSupport;
import com.github.lunatrius.schematica.client.util.BlockToItemStack;
import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.network.PacketHandler;
import com.github.lunatrius.schematica.network.message.MessagePlaceBlock;
import com.github.lunatrius.schematica.proxy.ClientProxy;
import com.github.lunatrius.schematica.reference.Constants;
import com.github.lunatrius.schematica.reference.Mods;
import com.github.lunatrius.schematica.util.PlacementCube;

import cpw.mods.fml.common.eventhandler.Event.Result;

final class PrinterInteraction {

    final World world;
    final EntityClientPlayerMP player;
    private final PlayerControllerMP controller;
    private final InventoryPlayer inventory;

    private final PlacementScan scan;
    private final int radius;

    PrinterInteraction(World world, EntityClientPlayerMP player, PlayerControllerMP controller, PlacementScan scan,
        int radius) {
        this.world = world;
        this.player = player;
        this.controller = controller;
        this.inventory = player.inventory;
        this.scan = scan;
        this.radius = radius;
    }

    /** Whether a click has to go through Schematica. Always false when the server doesn't offer a larger radius. */
    boolean isBeyondReach(int x, int y, int z) {
        return PlacementCube.enabled(this.radius) && PlacementCube.beyondNormalReach(this.player, x, y, z);
    }

    private boolean canClick(int x, int y, int z) {
        return !isBeyondReach(x, y, z) || PlacementCube.contains(this.player, this.radius, x, y, z);
    }

    double blockReach() {
        return this.controller.getBlockReachDistance();
    }

    boolean canSelectItem(ItemStack item) {
        final int slot = findItemSlot(item, false);
        return (slot >= 0 && slot < Constants.Inventory.Size.HOTBAR)
            || (!ConfigurationHandler.swapSlotsQueue.isEmpty() && (this.controller.isInCreativeMode()
                || (slot >= 0 && this.player.openContainer == this.player.inventoryContainer)));
    }

    boolean selectItem(ItemStack item) {
        return selectItem(item, false);
    }

    boolean selectBlockItem(ItemStack item) {
        return selectItem(item, true);
    }

    private boolean selectItem(ItemStack item, boolean blockStock) {
        if (!selectItem(item, blockStock, true)) {
            return false;
        }
        final ItemStack selected = this.inventory.getCurrentItem();
        return selected != null && matchesSelection(selected, item, blockStock);
    }

    private boolean selectItem(ItemStack item, boolean blockStock, boolean allowInventorySwap) {
        final int slot = findItemSlot(item, blockStock);
        final boolean inHotbar = slot >= Constants.Inventory.InventoryOffset.HOTBAR
            && slot < Constants.Inventory.InventoryOffset.HOTBAR + Constants.Inventory.Size.HOTBAR;

        if (this.controller.isInCreativeMode() && !inHotbar && !ConfigurationHandler.swapSlotsQueue.isEmpty()) {
            this.inventory.currentItem = nextSwapSlot();
            this.inventory.setInventorySlotContents(this.inventory.currentItem, item.copy());
            this.controller.sendSlotPacket(
                this.inventory.getStackInSlot(this.inventory.currentItem),
                Constants.Inventory.SlotOffset.HOTBAR + this.inventory.currentItem);
            return true;
        }

        if (inHotbar) {
            this.inventory.currentItem = slot;
            return true;
        }
        return allowInventorySwap && slot >= Constants.Inventory.InventoryOffset.INVENTORY
            && slot < Constants.Inventory.InventoryOffset.INVENTORY + Constants.Inventory.Size.INVENTORY
            && swapIntoHotbar(slot)
            && selectItem(item, blockStock, false);
    }

    private int findItemSlot(ItemStack item, boolean blockStock) {
        final boolean shape = Mods.ARCHITECTURE_CRAFT && ArchitectureCraftSupport.isShapeItem(item);
        final int connections = shape ? ArchitectureCraftSupport.getDisabledConnections(item) : 0;
        final boolean canSwap = !ConfigurationHandler.swapSlotsQueue.isEmpty()
            && this.player.openContainer == this.player.inventoryContainer;
        int fallback = -1;
        for (int i = 0; i < this.inventory.mainInventory.length; i++) {
            final ItemStack stack = this.inventory.mainInventory[i];
            if (stack != null && stack.stackSize > 0 && matchesSelection(stack, item, blockStock)) {
                if (!shape || (ArchitectureCraftSupport.getDisabledConnections(stack) == connections
                    && (i < Constants.Inventory.Size.HOTBAR || canSwap))) {
                    return i;
                }
                if (fallback < 0) {
                    fallback = i;
                }
            }
        }
        // Creative can make an exact stack. Survival can use the sawbench shape and adjust its connections by hand.
        return shape && this.controller.isInCreativeMode() && !ConfigurationHandler.swapSlotsQueue.isEmpty() ? -1
            : fallback;
    }

    private static boolean matchesSelection(ItemStack stack, ItemStack target, boolean blockStock) {
        return blockStock ? BlockToItemStack.matchesBlockStock(stack, target) : BlockToItemStack.matches(stack, target);
    }

    private boolean swapIntoHotbar(int sourceSlot) {
        // A late slot update for a distant click would overwrite a stack swapped in after it.
        if (this.scan.waiting() || this.player.openContainer != this.player.inventoryContainer
            || ConfigurationHandler.swapSlotsQueue.isEmpty()) {
            return false;
        }
        this.controller
            .windowClick(this.player.inventoryContainer.windowId, sourceSlot, nextSwapSlot(), 2, this.player);
        return true;
    }

    private static int nextSwapSlot() {
        final int slot = ConfigurationHandler.swapSlotsQueue.poll() % Constants.Inventory.Size.HOTBAR;
        ConfigurationHandler.swapSlotsQueue.offer(slot);
        return slot;
    }

    static boolean isBlacklisted(Block block, ItemStack item) {
        return block instanceof IFluidBlock || block instanceof BlockLiquid
            || item.getItem() instanceof ItemBucket
            || item.getItem() == Items.sign
            || ClientProxy.lotrProxy.isBlackListed(block, item);
    }

    ForgeDirection[] findSupports(int x, int y, int z) {
        final List<ForgeDirection> supports = new ArrayList<>();
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            final int sx = x + side.offsetX;
            final int sy = y + side.offsetY;
            final int sz = z + side.offsetZ;
            final Block block = this.world.getBlock(sx, sy, sz);
            if (block != null && !block.isAir(this.world, sx, sy, sz)
                && !(block instanceof BlockFluidBase)
                && !block.isReplaceable(this.world, sx, sy, sz)
                && canClick(sx, sy, sz)) {
                supports.add(side);
            }
        }
        return supports.toArray(new ForgeDirection[supports.size()]);
    }

    static boolean canClickForPlacement(Block clicked, ItemStack item, boolean sneaking) {
        return !Mods.CARPENTERS_BLOCKS || CarpentersBlocksSupport.allowsPlacementClick(clicked, item, sneaking);
    }

    boolean place(ItemStack held, int x, int y, int z, int side, Vec3 hit) {
        return held != null && canClickForPlacement(this.world.getBlock(x, y, z), held, this.player.isSneaking())
            && useBlock(held, x, y, z, side, hit);
    }

    boolean useBlock(ItemStack held, int x, int y, int z, int side, Vec3 hit) {
        if (isBeyondReach(x, y, z)) {
            return useDistantBlock(held, x, y, z, side, hit);
        }
        if (prepareBlockUse(held, x, y, z, side) == null) {
            return false;
        }
        final boolean success = this.controller.onPlayerRightClick(this.player, this.world, held, x, y, z, side, hit);
        if (success) {
            this.player.swingItem();
        }
        return success;
    }

    /** PlayerControllerMP.onPlayerRightClick without activation, sending the click through Schematica. */
    private boolean useDistantBlock(ItemStack held, int x, int y, int z, int side, Vec3 hit) {
        this.scan.attempt();
        if (!canUseDistantBlock(held, x, y, z) || prepareBlockUse(held, x, y, z, side) == null) {
            return false;
        }
        final float hitX = (float) (hit.xCoord - x), hitY = (float) (hit.yCoord - y), hitZ = (float) (hit.zCoord - z);
        if (held.getItem()
            .onItemUseFirst(held, this.player, this.world, x, y, z, side, hitX, hitY, hitZ)) {
            return true;
        }
        if (held.getItem() instanceof ItemBlock item
            && !item.func_150936_a(this.world, x, y, z, side, this.player, held)) {
            return false;
        }
        sendDistantClick(new C08PacketPlayerBlockPlacement(x, y, z, side, held, hitX, hitY, hitZ));
        final int damage = held.getItemDamage(), size = held.stackSize;
        final boolean placed = held.tryPlaceItemIntoWorld(this.player, this.world, x, y, z, side, hitX, hitY, hitZ);
        if (this.controller.isInCreativeMode()) {
            held.setItemDamage(damage);
            held.stackSize = size;
        } else if (placed && held.stackSize <= 0) {
            MinecraftForge.EVENT_BUS.post(new PlayerDestroyItemEvent(this.player, held));
        }
        if (placed) {
            this.player.swingItem();
        }
        return placed;
    }

    /** Matches the server's rules: no tools, and nothing that would activate the clicked block. */
    private boolean canUseDistantBlock(ItemStack held, int x, int y, int z) {
        return held != null && !held.isItemStackDamageable()
            && (this.world.getBlock(x, y, z)
                .isReplaceable(this.world, x, y, z)
                || (this.player.isSneaking() && !held.getItem()
                    .doesSneakBypassUse(this.world, x, y, z, this.player)));
    }

    private void sendDistantClick(C08PacketPlayerBlockPlacement click) {
        PacketHandler.INSTANCE.sendToServer(new MessagePlaceBlock(this.player.dimension, click));
        this.scan.sent();
    }

    boolean useBlockOnServer(ItemStack held, int x, int y, int z, int side, Vec3 hit) {
        final boolean distant = isBeyondReach(x, y, z);
        if (distant) {
            this.scan.attempt();
            if (!canUseDistantBlock(held, x, y, z)) {
                return false;
            }
        }
        final PlayerInteractEvent event = prepareBlockUse(held, x, y, z, side);
        if (event == null || event.useItem == Result.DENY) {
            return false;
        }
        final C08PacketPlayerBlockPlacement click = new C08PacketPlayerBlockPlacement(
            x,
            y,
            z,
            side,
            held,
            (float) (hit.xCoord - x),
            (float) (hit.yCoord - y),
            (float) (hit.zCoord - z));
        if (distant) {
            sendDistantClick(click);
        } else {
            this.player.sendQueue.addToSendQueue(click);
        }
        this.player.swingItem();
        return true;
    }

    boolean breakBlock(int x, int y, int z) {
        if (!this.controller.isInCreativeMode()) {
            return false;
        }
        final int originalSlot = this.inventory.currentItem;
        int breakSlot = originalSlot;
        if (!canBreakWith(this.inventory.getCurrentItem())) {
            for (breakSlot = 0; breakSlot < Constants.Inventory.Size.HOTBAR; breakSlot++) {
                if (canBreakWith(this.inventory.getStackInSlot(breakSlot))) {
                    break;
                }
            }
            if (breakSlot == Constants.Inventory.Size.HOTBAR) {
                return false;
            }
        }
        this.inventory.currentItem = breakSlot;
        try {
            return withSneaking(false, () -> {
                this.controller.syncCurrentPlayItem();
                this.controller.clickBlock(x, y, z, ForgeDirection.DOWN.ordinal());
                return true;
            });
        } finally {
            this.inventory.currentItem = originalSlot;
        }
    }

    private static boolean canBreakWith(ItemStack held) {
        return held == null || (!(held.getItem() instanceof ItemSword)
            && (!Mods.CARPENTERS_BLOCKS || !CarpentersBlocksSupport.isCarpenterTool(held)));
    }

    boolean activateCarpenterBlock(ItemStack held, int x, int y, int z, int side) {
        if (!isStillHolding(held) || !CarpentersBlocksSupport.isCoverable(this.world.getBlock(x, y, z))
            || !CarpentersBlocksSupport.canConfigure(this.world.getTileEntity(x, y, z), this.player)) {
            return false;
        }
        this.controller.syncCurrentPlayItem();
        // Carpenter's activation packet runs a Forge interaction check on the server before changing the tile.
        CarpentersBlocksSupport.sendActivation(x, y, z, side);
        this.player.swingItem();
        return true;
    }

    boolean tapBlock(ItemStack held, int x, int y, int z, int side) {
        if (!isStillHolding(held) || (!this.controller.isInCreativeMode() && this.world.getBlock(x, y, z)
            .getPlayerRelativeBlockHardness(this.player, this.world, x, y, z) >= 1)) {
            return false;
        }
        this.controller.syncCurrentPlayItem();
        final PlayerInteractEvent event = ForgeEventFactory
            .onPlayerInteract(this.player, Action.LEFT_CLICK_BLOCK, x, y, z, side, this.world);
        if (event.isCanceled() || event.useBlock == Result.DENY || !isStillHolding(held)) {
            return false;
        }
        // Carpenter's handles the hammer on the first click. Abort before mining can progress.
        this.player.sendQueue.addToSendQueue(new C07PacketPlayerDigging(0, x, y, z, side));
        this.player.sendQueue.addToSendQueue(new C07PacketPlayerDigging(1, x, y, z, side));
        this.player.swingItem();
        return true;
    }

    private PlayerInteractEvent prepareBlockUse(ItemStack held, int x, int y, int z, int side) {
        if (!isStillHolding(held)) {
            return null;
        }
        // Interaction listeners can send packets before PlayerControllerMP handles the vanilla click.
        this.controller.syncCurrentPlayItem();
        final PlayerInteractEvent event = ForgeEventFactory
            .onPlayerInteract(this.player, Action.RIGHT_CLICK_BLOCK, x, y, z, side, this.world);
        return event.isCanceled() || !isStillHolding(held) ? null : event;
    }

    private boolean isStillHolding(ItemStack item) {
        return item != null && item.stackSize > 0 && item == this.player.getHeldItem();
    }

    private void syncSneaking(boolean sneaking) {
        this.player.setSneaking(sneaking);
        this.player.sendQueue.addToSendQueue(new C0BPacketEntityAction(this.player, sneaking ? 1 : 2));
    }

    boolean withSneaking(boolean sneaking, BooleanSupplier action) {
        final boolean previousInput = this.player.movementInput.sneak;
        final boolean wasSneaking = this.player.isSneaking();
        this.player.movementInput.sneak = sneaking;
        if (sneaking != wasSneaking) {
            syncSneaking(sneaking);
        }
        try {
            return action.getAsBoolean();
        } finally {
            this.player.movementInput.sneak = previousInput;
            if (sneaking != wasSneaking) {
                syncSneaking(wasSneaking);
            }
        }
    }

    boolean withLook(float yaw, float pitch, BooleanSupplier action) {
        final float previousYaw = this.player.rotationYaw;
        final float previousPitch = this.player.rotationPitch;
        syncLook(yaw, pitch);
        try {
            return action.getAsBoolean();
        } finally {
            syncLook(previousYaw, previousPitch);
        }
    }

    private void syncLook(float yaw, float pitch) {
        this.player.rotationYaw = yaw;
        this.player.rotationPitch = pitch;
        this.player.sendQueue.addToSendQueue(new C05PacketPlayerLook(yaw, pitch, this.player.onGround));
    }
}
