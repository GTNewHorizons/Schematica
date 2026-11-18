package com.github.lunatrius.schematica.nbt;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import com.github.lunatrius.schematica.reference.Mods;
import com.github.lunatrius.schematica.reference.Reference;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.versioning.VersionParser;
import cpw.mods.fml.common.versioning.VersionRange;

public class ForgeMultipart {

    private static final String MOD_ID = "ForgeMultipart";
    private static final VersionRange SUPPORTED_VERSIONS = VersionParser.parseRange("[2.0.1,)");

    private static boolean enabled = false;
    private static boolean client = false;

    public static void init() {
        enabled = Mods.FORGE_MULTIPART;
        client = FMLCommonHandler.instance()
            .getSide()
            .isClient();

        if (enabled) {
            final ModContainer container = Loader.instance()
                .getIndexedModList()
                .get(MOD_ID);
            if (!SUPPORTED_VERSIONS.containsVersion(container.getProcessedVersion())) {
                Reference.logger.warn(
                    "Unsupported ForgeMultipart version {} (need {}), disabling FMP integration.",
                    container.getVersion(),
                    SUPPORTED_VERSIONS);
                enabled = false;
            }
        }
    }

    public static TileEntity createFromNBT(final NBTTagCompound tileEntityCompound) {
        return createFromNBT(tileEntityCompound, client);
    }

    public static TileEntity createFromNBT(final NBTTagCompound tileEntityCompound, final boolean client) {
        if (!enabled) {
            return null;
        }

        try {
            if (client) {
                return ForgeMultipartCompat.createPreviewTile(tileEntityCompound);
            } else {
                return createFromNBTServer(tileEntityCompound);
            }
        } catch (final Exception e) {
            Reference.logger.error("Something went wrong!", e);
        }

        return null;
    }

    private static TileEntity createFromNBTServer(final NBTTagCompound tileEntityCompound) {
        try {
            return ForgeMultipartCompat.createServerTile(tileEntityCompound);
        } catch (final Exception e) {
            Reference.logger.warn("Something went wrong!", e);
        }

        return null;
    }
}
