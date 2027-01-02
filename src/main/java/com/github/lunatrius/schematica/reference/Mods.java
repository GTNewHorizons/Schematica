package com.github.lunatrius.schematica.reference;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.versioning.VersionParser;
import cpw.mods.fml.common.versioning.VersionRange;

/** Snapshots mod presence on first use, after FML mod discovery. */
public final class Mods {

    public static final String COOKING_FOR_BLOCKHEADS_ID = "cookingforblockheads";
    public static final String FORGE_MULTIPART_ID = "ForgeMultipart";
    // FMP integration is compiled against the 2.0.1 Java API, so older versions count as absent.
    public static final VersionRange FORGE_MULTIPART_VERSIONS = VersionParser.parseRange("[2.0.1,)");

    public static final String LITTLE_TILES_ID = "littletiles";
    // The oldest version whose placement classes the integration is compiled against.
    public static final VersionRange LITTLE_TILES_VERSIONS = VersionParser.parseRange("[1.6.67,)");

    public static final boolean ARCHITECTURE_CRAFT = Loader.isModLoaded("ArchitectureCraft");
    public static final boolean CARPENTERS_BLOCKS = Loader.isModLoaded("CarpentersBlocks");
    public static final boolean COOKING_FOR_BLOCKHEADS = Loader.isModLoaded(COOKING_FOR_BLOCKHEADS_ID);
    public static final boolean ENDER_IO = Loader.isModLoaded("EnderIO");
    public static final boolean FORGE_MULTIPART = isLoaded(FORGE_MULTIPART_ID, FORGE_MULTIPART_VERSIONS);
    public static final boolean FORGE_MICROBLOCK = FORGE_MULTIPART && Loader.isModLoaded("ForgeMicroblock");
    public static final boolean GTNH = Loader.isModLoaded("dreamcraft");
    public static final boolean LITTLE_TILES = isLoaded(LITTLE_TILES_ID, LITTLE_TILES_VERSIONS);
    public static final boolean LOTR = Loader.isModLoaded("lotr");
    public static final boolean POSTEA = Loader.isModLoaded("postea");

    private Mods() {}

    private static boolean isLoaded(String modId, VersionRange versions) {
        if (!Loader.isModLoaded(modId)) {
            return false;
        }
        final ModContainer container = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return container != null && versions.containsVersion(container.getProcessedVersion());
    }
}
