package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Only plain block stock crosses this boundary. Neither NBT nor a network key comes from the client. */
public abstract class MaterialSource {

    private static final String PENDING = "SchematicaWirelessRemainder";

    public static int key(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ItemBlock) || stack.hasTagCompound()) return -1;
        int id = Item.getIdFromItem(stack.getItem());
        int meta = stack.getItemDamage();
        return id > 0 && id <= 32767 && meta >= 0 && meta < 32767 ? (id << 16) | meta : -1;
    }

    private static ItemStack decode(int key) {
        if (key < 0 || (key & 0xffff) >= 32767) return null;
        Item item = Item.getItemById(key >>> 16);
        if (!(item instanceof ItemBlock)) return null;
        ItemStack stack = new ItemStack(item, 1, key & 0xffff);
        return key(stack) == key ? stack : null;
    }

    protected abstract ItemStack extract(ItemStack wanted, boolean simulate);

    protected abstract boolean charge();

    // Both Materials and the printer use exact, simulated extraction, not the grid's advertised contents.
    public int available(int key) {
        ItemStack wanted = decode(key);
        if (wanted == null) return 0;
        wanted.stackSize = Integer.MAX_VALUE;
        ItemStack result = extract(wanted, true);
        return key(result) == key ? Math.max(0, result.stackSize) : 0;
    }

    public void supply(EntityPlayer player, int key, int slot) {
        ItemStack wanted = decode(key);
        ItemStack[] inventory = player.inventory.mainInventory;
        if (wanted == null || slot < 0 || slot >= inventory.length || inventory[slot] != null) return;
        NBTTagCompound data = persisted(player);
        if (data.hasKey(PENDING)) {
            // Settle a previous debit on the next authorized request, never withdraw a second copy.
            NBTTagCompound pending = data.getCompoundTag(PENDING);
            if (!pending.getBoolean("Paid") && charge()) pending.setBoolean("Paid", true);
            deliverPending(player, slot);
            return;
        }
        for (ItemStack stack : inventory) {
            if (stack != null && stack.stackSize > 0 && stack.isItemEqual(wanted)) return;
        }
        if (!ItemStack.areItemStacksEqual(wanted, extract(wanted, true)) || inventory[slot] != null) return;
        ItemStack received = extract(wanted, false);
        if (received == null || received.stackSize <= 0) return;

        // Extraction commits ownership. Reinserting into arbitrary ME storage can void the item, and a
        // toss can be cancelled. Keep one real result across logout/death if a callback took the slot.
        boolean paid = charge();
        if (paid && inventory[slot] == null) {
            player.inventory.setInventorySlotContents(slot, received);
        } else {
            NBTTagCompound pending = received.writeToNBT(new NBTTagCompound());
            pending.setBoolean("Paid", paid);
            data.setTag(PENDING, pending);
            player.getEntityData()
                .setTag(EntityPlayer.PERSISTED_NBT_TAG, data);
        }
        sync(player);
    }

    private static NBTTagCompound persisted(EntityPlayer player) {
        return player.getEntityData()
            .getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
    }

    static void deliverPending(EntityPlayer player) {
        if (persisted(player).hasKey(PENDING)) deliverPending(player, -1);
    }

    private static void deliverPending(EntityPlayer player, int preferred) {
        NBTTagCompound data = persisted(player);
        if (player.openContainer != player.inventoryContainer || !player.isEntityAlive()) return;
        NBTTagCompound pending = data.getCompoundTag(PENDING);
        int slot = preferred >= 0 && player.inventory.mainInventory[preferred] == null ? preferred
            : player.inventory.getFirstEmptyStack();
        if (slot < 0 || !pending.getBoolean("Paid")) return;
        ItemStack stack = ItemStack.loadItemStackFromNBT(pending);
        if (stack == null) data.setTag(PENDING + "Unresolved", pending);
        else player.inventory.setInventorySlotContents(slot, stack);
        data.removeTag(PENDING);
        sync(player);
    }

    private static void sync(EntityPlayer player) {
        player.inventory.markDirty();
        player.inventoryContainer.detectAndSendChanges();
    }
}
