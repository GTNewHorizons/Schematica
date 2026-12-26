package com.github.lunatrius.schematica.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Only plain block stock crosses this boundary. Neither NBT nor a network key comes from the client. */
public abstract class MaterialSource {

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

    protected abstract ItemStack returnRemainder(ItemStack received);

    // Both Materials and the printer use the same exact, simulated extraction, not the grid's advertised contents.
    public int available(int key) {
        ItemStack wanted = decode(key);
        if (wanted == null) return 0;
        wanted.stackSize = Integer.MAX_VALUE;
        return simulate(key, wanted);
    }

    private int simulate(int key, ItemStack wanted) {
        ItemStack result = extract(wanted, true);
        return key(result) == key ? Math.max(0, result.stackSize) : 0;
    }

    public void supply(EntityPlayer player, int key, int slot) {
        ItemStack wanted = decode(key);
        ItemStack[] inventory = player.inventory.mainInventory;
        if (wanted == null || slot < 0 || slot >= inventory.length || inventory[slot] != null) return;
        // A delayed or repeated request must not refill stock already received or picked up in the meantime.
        for (ItemStack stack : inventory) {
            if (stack != null && stack.stackSize > 0 && stack.isItemEqual(wanted)) return;
        }
        if (simulate(key, wanted) != 1 || inventory[slot] != null) return;
        ItemStack received = extract(wanted, false);
        if (received == null || received.stackSize <= 0) return;
        // Transfer the actual result exactly once. Placement (including cancellation) happens later, normally.
        if (inventory[slot] == null) {
            player.inventory.setInventorySlotContents(slot, received);
        } else {
            // A synchronous storage callback occupied our destination. Only return the unaccepted remainder.
            player.inventory.addItemStackToInventory(received);
            if (received.stackSize > 0) {
                ItemStack remainder = returnRemainder(received);
                if (remainder != null && remainder.stackSize > 0)
                    player.dropPlayerItemWithRandomChoice(remainder, false);
            }
        }
        player.inventory.markDirty();
        player.inventoryContainer.detectAndSendChanges();
    }
}
