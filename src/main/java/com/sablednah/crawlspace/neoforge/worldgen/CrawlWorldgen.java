package com.sablednah.crawlspace.neoforge.worldgen;

import com.sablednah.crawlspace.CrawlSpace;

import java.util.function.Supplier;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * The three registry entries worldgen needs. The structure, its set and its
 * biome tag are data, under {@code data/crawlspace/worldgen}.
 */
public final class CrawlWorldgen {

    private static final StructureType<DungeonStructure> TYPE = () -> DungeonStructure.CODEC;
    private static final StructurePieceType PIECE = (StructurePieceType.ContextlessType) DungeonPiece::new;

    // Suppliers, so that everything using them reads as it does on NeoForge, where they are deferred holders.
    public static final Supplier<StructureType<DungeonStructure>> DUNGEON = () -> TYPE;
    public static final Supplier<StructurePieceType> DUNGEON_PIECE = () -> PIECE;

    private CrawlWorldgen() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id("dungeon"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id("dungeon"), PIECE);
        // On 26.3 the placement registry holds codecs directly; there is no placement type any more.
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("configured_spread"), ConfiguredSpread.CODEC);
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(CrawlSpace.MODID, name);
    }
}
