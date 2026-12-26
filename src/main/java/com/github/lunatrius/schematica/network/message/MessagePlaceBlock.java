package com.github.lunatrius.schematica.network.message;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.github.lunatrius.schematica.handler.ConfigurationHandler;
import com.github.lunatrius.schematica.util.PlacementCube;

import cpw.mods.fml.common.eventhandler.Event.Result;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** A supported placement, not a remote right-click. The server derives the destination and supplies the stack. */
public class MessagePlaceBlock implements IMessage, IMessageHandler<MessagePlaceBlock, IMessage> {

    private static final Map<EntityPlayer, Integer> lastAttempt = new WeakHashMap<>();
    private int dimension, x, y, z, side, slot, item, damage;

    public MessagePlaceBlock() {}

    public MessagePlaceBlock(EntityPlayer player, int x, int y, int z, int side) {
        this.dimension = player.dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.slot = player.inventory.currentItem;
        ItemStack held = player.getHeldItem();
        this.item = Item.getIdFromItem(held.getItem());
        this.damage = held.getItemDamage();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf.readableBytes() < 26) {
            side = -1;
            return;
        }
        dimension = buf.readInt();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readUnsignedByte();
        slot = buf.readUnsignedByte();
        item = buf.readInt();
        damage = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension)
            .writeInt(x)
            .writeInt(y)
            .writeInt(z);
        buf.writeByte(side)
            .writeByte(slot)
            .writeInt(item)
            .writeInt(damage);
    }

    @Override
    public IMessage onMessage(MessagePlaceBlock message, MessageContext ctx) {
        // In 1.7.10 non-priority FML packets run in the server tick, in order with C09 and sneak changes.
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        return message.handle(player, player.mcServer.getTickCounter(), player.mcServer.getBuildLimit());
    }

    MessagePlacementComplete handle(EntityPlayer player, int tick, int buildLimit) {
        Integer previous = lastAttempt.put(player, tick);
        if (previous == null || previous != tick) place(player, buildLimit);
        // Queue slot deltas before the completion, even when a listener denied the placement.
        player.inventoryContainer.detectAndSendChanges();
        return new MessagePlacementComplete();
    }

    private boolean canPlace(EntityPlayer player, int buildLimit) {
        int radius = ConfigurationHandler.placementRadius;
        if (!ConfigurationHandler.printerEnabled || !PlacementCube.enabled(radius)
            || player.dimension != dimension
            || !player.isEntityAlive()
            || player.isPlayerSleeping()
            || !player.isSneaking()
            || player.isUsingItem()
            || player.openContainer != player.inventoryContainer
            || player.inventory.currentItem != slot
            || side < 0
            || side >= 6) return false;

        ItemStack held = player.getHeldItem();
        if (held == null || held.stackSize <= 0
            || Item.getIdFromItem(held.getItem()) != item
            || held.getItemDamage() != damage
            || !PlacementCube.supported(held)) return false;

        ForgeDirection face = ForgeDirection.getOrientation(side);
        int tx = x + face.offsetX, ty = y + face.offsetY, tz = z + face.offsetZ;
        World world = player.worldObj;
        if (world.isRemote || y < 0
            || ty < 0
            || y >= buildLimit
            || ty >= buildLimit
            || !PlacementCube.contains(player, radius, x, y, z)
            || !PlacementCube.contains(player, radius, tx, ty, tz)
            || !world.blockExists(x, y, z)
            || !world.blockExists(tx, ty, tz)
            || !canBuild(player, x, y, z)
            || !canBuild(player, tx, ty, tz)
            || !player.canPlayerEdit(tx, ty, tz, side, held)
            || !PlacementCube.validSupport(world, x, y, z)) return false;
        return world.getBlock(tx, ty, tz)
            .isReplaceable(world, tx, ty, tz);
    }

    boolean place(EntityPlayer player, int buildLimit) {
        if (!canPlace(player, buildLimit)) return false;
        World world = player.worldObj;
        ItemStack held = player.getHeldItem();
        // Use the placement part of ItemInWorldManager only. No activation, air use or reach mutation.
        PlayerInteractEvent event = ForgeEventFactory
            .onPlayerInteract(player, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, side, world);
        if (event.isCanceled() || event.useBlock == Result.DENY
            || event.useItem == Result.DENY
            || player.getHeldItem() != held
            || player.worldObj != world
            // Listeners can move the player, change inventory or replace the support.
            || !canPlace(player, buildLimit)) return false;

        ForgeDirection face = ForgeDirection.getOrientation(side);
        int count = held.stackSize;
        boolean placed = held.tryPlaceItemIntoWorld(
            player,
            world,
            x,
            y,
            z,
            side,
            (1 + face.offsetX) * 0.5F,
            (1 + face.offsetY) * 0.5F,
            (1 + face.offsetZ) * 0.5F);
        if (player.capabilities.isCreativeMode) {
            held.stackSize = count;
            held.setItemDamage(damage);
        } else if (held.stackSize <= 0 && player.getHeldItem() == held) {
            player.destroyCurrentEquippedItem();
        }
        return placed;
    }

    private static boolean canBuild(EntityPlayer player, int x, int y, int z) {
        // Check vanilla spawn protection even for dimension providers overriding canMineBlock.
        return (!(player instanceof EntityPlayerMP mp)
            || !mp.mcServer.isBlockProtected(player.worldObj, x, y, z, player))
            && player.worldObj.canMineBlock(player, x, y, z);
    }
}
