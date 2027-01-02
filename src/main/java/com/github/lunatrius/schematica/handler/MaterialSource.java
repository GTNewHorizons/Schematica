package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Only plain block stock crosses this boundary. Neither NBT nor a network key comes from the client. */
public abstract class MaterialSource {

    public static final int MAX_BATCH = 64;

    public static int key(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ItemBlock) || stack.hasTagCompound()) return -1;
        int id = Item.getIdFromItem(stack.getItem());
        int meta = stack.getItemDamage();
        return id > 0 && id <= 32767 && meta >= 0 && meta < 32767 ? (id << 16) | meta : -1;
    }

    private static ItemStack decode(int key) {
        Item item = Item.getItemById(key >>> 16);
        if (!(item instanceof ItemBlock)) return null;
        ItemStack stack = new ItemStack(item, 1, key & 0xffff);
        return key(stack) == key ? stack : null;
    }

    /** Stock this player could extract, without extracting it. */
    protected abstract int count(ItemStack wanted);

    /** Extracts and pays for up to the wanted amount. Null when nothing came out. */
    protected abstract ItemStack withdraw(ItemStack wanted);

    public int available(int key) {
        ItemStack wanted = decode(key);
        return wanted == null ? 0 : count(wanted);
    }

    public void supply(EntityPlayer player, int key, int slot, int amount) {
        ItemStack wanted = decode(key);
        ItemStack[] inventory = player.inventory.mainInventory;
        if (wanted == null || amount < 1 || slot < 0 || slot >= inventory.length || inventory[slot] != null) return;
        for (ItemStack stack : inventory) {
            if (stack != null && stack.stackSize > 0 && stack.isItemEqual(wanted)) return;
        }
        wanted.stackSize = Math.min(amount, wanted.getMaxStackSize());
        ItemStack received = withdraw(wanted);
        if (received == null) return;
        player.inventory.setInventorySlotContents(slot, received);
        player.inventoryContainer.detectAndSendChanges();
    }
}
