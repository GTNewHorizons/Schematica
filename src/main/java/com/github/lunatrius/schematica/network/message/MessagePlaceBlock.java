package com.github.lunatrius.schematica.network.message;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBlockWithMetadata;
import net.minecraft.item.ItemCloth;
import net.minecraft.item.ItemColored;
import net.minecraft.item.ItemMultiTexture;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fluids.IFluidBlock;

import com.github.lunatrius.schematica.handler.ConfigurationHandler;

import cpw.mods.fml.common.eventhandler.Event.Result;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** A supported placement, not a remote right-click. The server derives the destination and supplies the stack. */
public class MessagePlaceBlock implements IMessage, IMessageHandler<MessagePlaceBlock, IMessage> {

    private static final Map<EntityPlayerMP, Integer> lastAttempt = new WeakHashMap<>();
    private int dimension, x, y, z, side, slot, item, damage;
    private float hitY;

    public MessagePlaceBlock() {}

    public MessagePlaceBlock(EntityPlayer player, int x, int y, int z, int side, float hitY) {
        this.dimension = player.dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.side = side;
        this.hitY = hitY;
        this.slot = player.inventory.currentItem;
        this.item = Item.getIdFromItem(
            player.getHeldItem()
                .getItem());
        this.damage = player.getHeldItem()
            .getItemDamage();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        side = buf.readUnsignedByte();
        hitY = buf.readFloat();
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
            .writeFloat(hitY)
            .writeByte(slot)
            .writeInt(item)
            .writeInt(damage);
    }

    @Override
    public IMessage onMessage(MessagePlaceBlock message, MessageContext ctx) {
        // In 1.7.10 non-priority FML packets run in the server tick, in order with C09 and sneak changes.
        EntityPlayerMP player = ctx.getServerHandler().playerEntity;
        Integer previous = lastAttempt.put(player, player.ticksExisted);
        if (previous == null || previous != player.ticksExisted) {
            message.place(player, player.mcServer.getBuildLimit());
        }
        return null;
    }

    // Only classes inheriting ItemBlock's standard use/offset logic. Never dispatch tools or custom item actions.
    public static boolean supported(ItemStack stack) {
        Class<?> type = stack.getItem()
            .getClass();
        if (type != ItemBlock.class && type != ItemMultiTexture.class
            && type != ItemBlockWithMetadata.class
            && type != ItemCloth.class
            && type != ItemColored.class) return false;
        Block block = Block.getBlockFromItem(stack.getItem());
        return block != null && block != Blocks.air
            && !(block instanceof BlockLiquid)
            && !(block instanceof IFluidBlock);
    }

    public static boolean contains(EntityPlayer player, int radius, int x, int y, int z) {
        return Math.abs(Math.floor(player.posX) - x) <= radius
            && Math.abs(Math.floor(player.boundingBox.minY) - y) <= radius
            && Math.abs(Math.floor(player.posZ) - z) <= radius;
    }

    public boolean place(EntityPlayer player, int buildLimit) {
        int radius = ConfigurationHandler.placementRadius;
        if (!ConfigurationHandler.printerEnabled || radius <= 3
            || radius > 16
            || player.dimension != dimension
            || !player.isEntityAlive()
            || player.isPlayerSleeping()
            || !player.isSneaking()
            || player.isUsingItem()
            || player.openContainer != player.inventoryContainer
            || player.inventory.currentItem != slot
            || side < 0
            || side >= 6
            || !(hitY >= 0 && hitY <= 1)) return false;

        ItemStack held = player.getHeldItem();
        if (held == null || held.stackSize <= 0
            || Item.getIdFromItem(held.getItem()) != item
            || held.getItemDamage() != damage
            || !supported(held)) return false;

        ForgeDirection face = ForgeDirection.getOrientation(side);
        int tx = x + face.offsetX, ty = y + face.offsetY, tz = z + face.offsetZ;
        World world = player.worldObj;
        if (world.isRemote || y < 0
            || ty < 0
            || y >= buildLimit
            || ty >= buildLimit
            || !contains(player, radius, x, y, z)
            || !contains(player, radius, tx, ty, tz)
            || !world.blockExists(x, y, z)
            || !world.blockExists(tx, ty, tz)
            || !canBuild(player, x, y, z)
            || !canBuild(player, tx, ty, tz)
            || !player.canPlayerEdit(tx, ty, tz, side, held)
            || !validSupport(world)
            || !world.getBlock(tx, ty, tz)
                .isReplaceable(world, tx, ty, tz))
            return false;

        // Use the placement part of ItemInWorldManager only. No activation, air use or reach mutation.
        PlayerInteractEvent event = ForgeEventFactory
            .onPlayerInteract(player, PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK, x, y, z, side, world);
        if (event.isCanceled() || event.useBlock == Result.DENY
            || event.useItem == Result.DENY
            || player.getHeldItem() != held
            || held.stackSize <= 0
            || Item.getIdFromItem(held.getItem()) != item
            || held.getItemDamage() != damage
            || player.worldObj != world
            || !validSupport(world)) return false;

        int count = held.stackSize;
        boolean placed = held.tryPlaceItemIntoWorld(
            player,
            world,
            x,
            y,
            z,
            side,
            (1 + face.offsetX) * 0.5F,
            face.offsetY == 0 ? hitY : (1 + face.offsetY) * 0.5F,
            (1 + face.offsetZ) * 0.5F);
        if (player.capabilities.isCreativeMode) {
            held.stackSize = count;
            held.setItemDamage(damage);
        } else if (held.stackSize <= 0 && player.getHeldItem() == held) {
            player.destroyCurrentEquippedItem();
        }
        player.inventoryContainer.detectAndSendChanges();
        return placed;
    }

    private static boolean canBuild(EntityPlayer player, int x, int y, int z) {
        // Check vanilla spawn protection even for dimension providers overriding canMineBlock.
        return (!(player instanceof EntityPlayerMP mp)
            || !mp.mcServer.isBlockProtected(player.worldObj, x, y, z, player))
            && player.worldObj.canMineBlock(player, x, y, z);
    }

    private boolean validSupport(World world) {
        Block block = world.getBlock(x, y, z);
        return !block.isAir(world, x, y, z) && !block.isReplaceable(world, x, y, z)
            && block != Blocks.vine
            && block != Blocks.tallgrass
            && block != Blocks.deadbush
            && block != Blocks.snow_layer
            && !(block instanceof IFluidBlock)
            && !(block instanceof BlockLiquid);
    }
}
