package com.sablednah.crawlspace.neoforge;

import java.util.Optional;

import com.sablednah.crawlspace.CrawlSpace;
import com.sablednah.crawlspace.neoforge.worldgen.DungeonPiece;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Finds which dungeon a position belongs to: one the world generated, or one built by command. */
public final class Dungeons {

    private Dungeons() {
    }

    /**
     * The dungeon whose footprint holds {@code pos}, <b>if its plan is built</b>.
     * This is what the server thread asks, every tick and on every event, so
     * it never plans anything: a dungeon whose plan is not in memory (after a
     * restart, say) answers empty while a planner thread builds it, and is
     * there a moment later. Being left alone for that moment is the price of
     * never stalling a tick on a plan that once took 43 seconds under load.
     */
    public static Optional<Site> at(ServerLevel level, BlockPos pos) {
        return any(level, pos).filter(site -> site.ready() != null);
    }

    /**
     * As {@link #at}, whether or not the plan is built. For operator commands,
     * which may wait for one; anything that runs per tick uses {@link #at}.
     */
    public static Optional<Site> any(ServerLevel level, BlockPos pos) {
        Optional<Site> generated = generatedAt(level, pos);
        if (generated.isPresent()) {
            return generated;
        }
        // Newest first: a dungeon built over an older one's footprint is the one you mean.
        java.util.List<Site> built = CrawlState.of(level).built();
        for (int k = built.size() - 1; k >= 0; k--) {
            if (built.get(k).contains(pos)) {
                return Optional.of(built.get(k));
            }
        }
        return Optional.empty();
    }

    /** The generated dungeon whose footprint holds {@code pos}, if any. */
    public static Optional<Site> generatedAt(ServerLevel level, BlockPos pos) {
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValue(Identifier.fromNamespaceAndPath(CrawlSpace.MODID, "dungeon"));
        if (structure == null) {
            return Optional.empty();
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos.getX(), pos.getY(), pos.getZ(), structure);
        if (!start.isValid()) {
            return Optional.empty();
        }
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof DungeonPiece d) {
                return Optional.of(d.site());
            }
        }
        return Optional.empty();
    }
}
