package com.sablednah.crawlspace.neoforge.worldgen;

import com.sablednah.crawlspace.CrawlSpace;

import java.util.function.Supplier;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * The three registry entries worldgen needs. The structure, its set and its
 * biome tag are data, under {@code data/crawlspace/worldgen}.
 */
public final class CrawlWorldgen {

    private static final StructureType<DungeonStructure> TYPE = () -> DungeonStructure.CODEC;
    private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) DungeonPiece::new;
    private static final StructurePlacementType<ConfiguredSpread> PLACEMENT = () -> ConfiguredSpread.CODEC;

    // Suppliers, so that everything using them reads as it does on NeoForge, where they are deferred holders.
    public static final Supplier<StructureType<DungeonStructure>> DUNGEON = () -> TYPE;
    public static final Supplier<StructurePieceType> DUNGEON_PIECE = () -> PIECE;
    public static final Supplier<StructurePlacementType<ConfiguredSpread>> CONFIGURED_SPREAD = () -> PLACEMENT;

    private CrawlWorldgen() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("dungeon"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("dungeon"), PIECE);
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("configured_spread"), PLACEMENT);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(CrawlSpace.MODID, name);
    }
}
