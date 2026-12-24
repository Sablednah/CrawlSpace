package com.sablednah.crawlspace.neoforge;

import java.util.Set;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sablednah.crawlspace.CrawlSpace;
import com.sablednah.crawlspace.build.Blueprint;
import com.sablednah.crawlspace.build.Blueprinter;
import com.sablednah.crawlspace.plan.DungeonPlan;
import com.sablednah.crawlspace.plan.LevelPlan;
import com.sablednah.crawlspace.plan.Planner;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * {@code /crawlspace}: build a dungeon where you stand, visit its levels, undo
 * it. Operators only (permission level 2): a build replaces whatever is in its
 * way. This is the test bench until dungeons generate with the world.
 */
public final class CrawlCommands {

    static final int MAX_LEVELS = 9;

    private CrawlCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("crawlspace")
                .requires(src -> src.hasPermission(2))
                .executes(CrawlCommands::help)
                .then(Commands.literal("build")
                        .executes(ctx -> build(ctx, 0, null))
                        .then(Commands.argument("levels", IntegerArgumentType.integer(1, MAX_LEVELS))
                                .executes(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"), null))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"),
                                                LongArgumentType.getLong(ctx, "seed")))
                                        .then(typeArg(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"),
                                                LongArgumentType.getLong(ctx, "seed"), StringArgumentType.getString(ctx, "type")))))))
                .then(Commands.literal("types").executes(CrawlCommands::types))
                .then(Commands.literal("here").executes(CrawlCommands::here))
                .then(Commands.literal("showcase")
                        // Every feature at once, to see them without hunting (Sable). Six levels: one of each feeling.
                        .executes(ctx -> build(ctx, 6, com.sablednah.crawlspace.plan.Showcase.seed(1)))
                        .then(Commands.argument("levels", IntegerArgumentType.integer(1, MAX_LEVELS))
                                .executes(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"), com.sablednah.crawlspace.plan.Showcase.seed(1)))
                                .then(Commands.argument("seed", LongArgumentType.longArg(0, 0xFFFFFFFFL))
                                        .executes(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"),
                                                com.sablednah.crawlspace.plan.Showcase.seed(LongArgumentType.getLong(ctx, "seed"))))
                                        .then(typeArg(ctx -> build(ctx, IntegerArgumentType.getInteger(ctx, "levels"),
                                                com.sablednah.crawlspace.plan.Showcase.seed(LongArgumentType.getLong(ctx, "seed")),
                                                StringArgumentType.getString(ctx, "type")))))))
                // Every objective room and job in a row off one hall, to test them without hunting (Sable, 2026-10-14).
                .then(Commands.literal("devshowcase")
                        .executes(ctx -> build(ctx, 1, com.sablednah.crawlspace.plan.Gallery.seed(1))))
                .then(Commands.literal("goto")
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, MAX_LEVELS))
                                .executes(ctx -> go(ctx, IntegerArgumentType.getInteger(ctx, "level")))
                                .then(Commands.argument("what", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Tour.KINDS, b))
                                        .executes(ctx -> tour(ctx, IntegerArgumentType.getInteger(ctx, "level"),
                                                StringArgumentType.getString(ctx, "what"))))))
                .then(Commands.literal("gotodoor")
                        .then(Commands.argument("level", IntegerArgumentType.integer(1, MAX_LEVELS))
                                .then(Commands.argument("what", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Tour.KINDS, b))
                                        .executes(ctx -> gotoDoor(ctx, IntegerArgumentType.getInteger(ctx, "level"),
                                                StringArgumentType.getString(ctx, "what"))))))
                .then(Commands.literal("info").executes(CrawlCommands::info)
                        .then(Commands.literal("full").executes(CrawlCommands::infoFull)))
                .then(Commands.literal("breaches").executes(CrawlCommands::breaches))
                .then(Commands.literal("useitem").executes(ctx -> {
                    // Using what is in your hand, through the same handler a real use reaches (a replay tablet).
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(p,
                            net.minecraft.world.InteractionHand.MAIN_HAND);
                    Heroic.onUseItem(event);
                    say(ctx.getSource(), event.isCanceled() ? "Used: the dungeon took it." : "Used: nothing of the dungeon's answered.");
                    return 1;
                }))
                .then(Commands.literal("restock").executes(ctx -> {
                    // Fills the dungeon you stand in again now, as if its hours had passed.
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Site site = Dungeons.any(ctx.getSource().getLevel(), p.blockPosition()).orElse(null);
                    if (site == null) {
                        fail(ctx.getSource(), "Stand inside a dungeon.");
                        return 0;
                    }
                    int rooms = Restocks.restock(ctx.getSource().getLevel(), site);
                    say(ctx.getSource(), "Restocked: " + rooms + " room(s) will wake again, and chests refill as they are opened.");
                    return 1;
                }))
                .then(Commands.literal("use").then(Commands.argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                        .executes(ctx -> {
                            // A right-click on that block, through the same handler a real one reaches: for testing
                            // what a click does without aiming one from a script.
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            net.minecraft.core.BlockPos at = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                            var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(p,
                                    net.minecraft.world.InteractionHand.MAIN_HAND, at, new net.minecraft.world.phys.BlockHitResult(
                                            net.minecraft.world.phys.Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
                            Triggers.onUse(event);
                            say(ctx.getSource(), event.isCanceled() ? "Used: the dungeon took it." : "Used: nothing of the dungeon's answered.");
                            return 1;
                        })))
                .then(Commands.literal("chests")
                        .then(Commands.literal("open").then(Commands.argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                                .executes(ctx -> {
                                    // What a click on that chest does, for testing without aiming one.
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    net.minecraft.core.BlockPos at = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                                    Site site = Dungeons.any(ctx.getSource().getLevel(), at).orElse(null);
                                    if (site == null || p.isCreative()) {
                                        fail(ctx.getSource(), "That is not in a dungeon, or you are in creative.");
                                        return 0;
                                    }
                                    boolean bit = Mimics.open(ctx.getSource().getLevel(), p, site, at);
                                    say(ctx.getSource(), bit ? "It bit." : "It opened (trapped or plain).");
                                    return 1;
                                })))
                        .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    Site site = Dungeons.any(ctx.getSource().getLevel(), p.blockPosition()).orElse(null);
                    int li = site == null ? -1 : Arrivals.levelAt(site, p.blockPosition());
                    if (li < 0) {
                        fail(ctx.getSource(), "Stand inside a dungeon.");
                        return 0;
                    }
                    say(ctx.getSource(), "Level " + (li + 1) + ": " + Mimics.survey(site, li, p.blockPosition()));
                    return 1;
                }))
                .then(Commands.literal("event")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Clock.names(), b))
                                .executes(ctx -> {
                                    if (!Clock.force(ctx.getSource().getLevel(), ctx.getSource().getPlayerOrException(),
                                            StringArgumentType.getString(ctx, "name"))) {
                                        fail(ctx.getSource(), "Stand inside a dungeon, and name one of: " + String.join(", ", Clock.names()));
                                        return 0;
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("trap")
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.Arrays.stream(
                                        com.sablednah.crawlspace.plan.TrapKind.values()).map(k -> k.name().toLowerCase()), b))
                                .executes(ctx -> trap(ctx, StringArgumentType.getString(ctx, "kind")))))
                .then(Commands.literal("summon")
                        .then(Commands.literal("elite")
                                .executes(ctx -> summon(ctx, null, 0, 3))
                                .then(Commands.argument("depth", IntegerArgumentType.integer(0, 9))
                                        .executes(ctx -> summon(ctx, null, 0, IntegerArgumentType.getInteger(ctx, "depth")))))
                        .then(Commands.literal("boss")
                                .then(Commands.argument("theme", StringArgumentType.string())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(DungeonTypes.themes().stream()
                                                .map(t -> t.name().contains(" ") ? "\"" + t.name() + "\"" : t.name()), b))
                                        .executes(ctx -> summon(ctx, StringArgumentType.getString(ctx, "theme"), 0, 3))
                                        .then(Commands.argument("which", IntegerArgumentType.integer(0, 9))
                                                .executes(ctx -> summon(ctx, StringArgumentType.getString(ctx, "theme"),
                                                        IntegerArgumentType.getInteger(ctx, "which"), 3))))))
                .then(Commands.literal("undo").executes(CrawlCommands::undo))
                .then(Commands.literal("cancel").executes(CrawlCommands::cancel))
                .then(Commands.literal("export").executes(CrawlCommands::export))
                .then(Commands.literal("perception")
                        .then(Commands.argument("mode", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("always", "never", "half", "off"), b))
                                .executes(ctx -> perception(ctx, StringArgumentType.getString(ctx, "mode"))))));
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        say(ctx.getSource(), "CrawlSpace builds a dungeon where you stand.\n"
                + "/crawlspace build [levels] [seed]  - the tower goes 6 blocks south of you\n"
                + "/crawlspace goto <level> [what]  - 0 is the tower, 1 the first level down;\n"
                + "    what: a corridor style (straight, angled, winding, curved) or a room (lair, hall, exit...)\n"
                + "/crawlspace info  - your last build's seed and where it is\n"
                + "/crawlspace gotodoor <level> <what>  - outside a door of that room, facing in, out of its wake range\n"
                + "/crawlspace devshowcase  - every objective room and job, in a row off one hall\n"
                + "/crawlspace info full  - everything on every level of the dungeon you are in, each a link to go there\n"
                + "/crawlspace undo  - put back what your last build replaced\n"
                + "/crawlspace cancel  - stop builds in progress\n"
                + "/crawlspace types  - the kinds of dungeon in force, and their themes\n"
                + "/crawlspace here  - the dungeon you are standing in: its type, seed and themes\n"
                + "/crawlspace export  - write the themes, entrances and dungeon types in force as a datapack to edit");
        return 1;
    }

    /** A dungeon type, by id, suggested from those in force. */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> typeArg(
            com.mojang.brigadier.Command<CommandSourceStack> run) {
        return Commands.argument("type", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(DungeonTypes.types().stream().map(DungeonTypes.Type::id), b))
                .executes(run);
    }

    /** Every dungeon type in force: where it is found, how often, and its themes by depth. */
    private static int types(CommandContext<CommandSourceStack> ctx) {
        StringBuilder b = new StringBuilder("Dungeon types:");
        for (DungeonTypes.Type t : DungeonTypes.types()) {
            b.append("\n  ").append(t.id()).append(" (").append(t.name()).append("), weight ").append(t.weight())
                    .append(t.anywhere() ? ", anywhere" : ", in " + (t.biomes().size() + t.tags().size()) + " biome(s)/tag(s)"
                            + (t.exclusive() ? " only" : ""))
                    .append(t.entrance() != null ? ", entrance " + t.entrance() : "")
                    .append(t.maxLevels() > 0 ? ", at most " + t.maxLevels() + " levels" : "")
                    .append(": ").append(String.join(", ", t.levels()));
        }
        say(ctx.getSource(), b.toString());
        return DungeonTypes.types().size();
    }

    private static int build(CommandContext<CommandSourceStack> ctx, int levels, Long seedArg) throws CommandSyntaxException {
        return build(ctx, levels, seedArg, null);
    }

    /** The dungeon you are standing in, generated or built: its type, seed and themes by level. */
    private static int here(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        BlockPos pos = BlockPos.containing(src.getPosition());
        java.util.Optional<Site> found = Dungeons.any(src.getLevel(), pos);
        if (found.isEmpty()) {
            fail(src, "Not inside a dungeon. /locate structure crawlspace:dungeon finds the nearest.");
            return 0;
        }
        Site site = found.get();
        DungeonTypes.Type type = DungeonTypes.type(site.type());
        StringBuilder b = new StringBuilder((type != null ? type.name() + " (" + site.type() + ")" : site.type())
                + " dungeon, seed " + site.seed() + ", tower at " + site.origin().toShortString() + ", a " + site.style()
                + " entrance, planner " + site.planner() + (site.themes() == null ? ", built-in themes" : ", its own copy of its themes") + ".");
        for (LevelPlan l : site.built().plan().levels()) {
            b.append("\n  ").append(l.index + 1).append(": ").append(l.theme.name());
        }
        say(src, b.toString());
        return 1;
    }

    private static int build(CommandContext<CommandSourceStack> ctx, int levels, Long seedArg, String typeArg) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        ServerLevel level = (ServerLevel) player.level();
        BlockPos origin = player.blockPosition().offset(0, 0, 6);
        int room = (origin.getY() - level.getMinBuildHeight() - 6 - DungeonPlan.MIN_TOP) / Planner.LEVEL_SPACING + 1;
        if (room < 1) {
            fail(src, "Too close to the bottom of the world for even one level. Go up and try again.");
            return 0;
        }
        int wanted = levels == 0 ? Math.min(6, room) : levels;
        wanted = Math.min(wanted, room);
        long seed = seedArg != null ? seedArg : level.getRandom().nextLong();
        // The type named, or the one worldgen would pick here; with no types, the classic dungeon.
        DungeonTypes.Type type = typeArg != null ? DungeonTypes.type(typeArg) : DungeonTypes.pick(seed, level.getBiome(origin));
        if (typeArg != null && type == null) {
            fail(src, "No dungeon type called '" + typeArg + "'. /crawlspace types lists them.");
            return 0;
        }
        if (type == null) {
            type = DungeonTypes.type(DungeonTypes.CLASSIC);
        }
        String style = type.entrance() != null ? type.entrance() : EntranceStyle.of(level.getBiome(origin));
        // The ground is read here, on the server thread, from chunks already loaded; the planning (seconds, under
        // load) runs on a worker, and the build starts back on the server thread. It used to load or generate up to
        // fifteen chunks square and plan in the command itself, and once timed a client out.
        Ground ground = Ground.snapshot(level, origin);
        final DungeonTypes.Type chosen = type;
        final int want = wanted;
        final var themes = DungeonTypes.themesOf(type);
        say(src, "Planning...");
        net.minecraft.server.MinecraftServer server = level.getServer();
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            long t0 = System.nanoTime();
            Site site;
            Site.Built built;
            try {
                // Plan, then sink the levels until the land over every part of them is deep enough;
                // fewer levels if that would reach the bottom of the world.
                site = Site.fit(seed, want, 1, origin, ground::at, level.getMinBuildHeight(), style, chosen.id(), themes);
                built = site == null ? null : site.built();
            } catch (RuntimeException e) {
                server.execute(() -> fail(src, "Could not plan seed " + seed + ": " + e.getMessage()));
                return;
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            server.execute(() -> startBuild(src, player, level, origin, seed, want, chosen, site, built, ms));
        });
        return 1;
    }

    /** The second half of /crawlspace build, back on the server thread with the plan in hand. */
    private static void startBuild(CommandSourceStack src, ServerPlayer player, ServerLevel level, BlockPos origin, long seed,
            int wanted, DungeonTypes.Type type, Site site, Site.Built built, long ms) {
        if (site == null) {
            fail(src, "The ground dips too low near here for even one level above the bottom of the world.");
            return;
        }
        Blueprint bp = built.blueprint();
        if (site.levels() < wanted) {
            say(src, "Only room for " + site.levels() + " of " + wanted + " level(s) above the bottom of the world here.");
        }
        say(src, "Planned " + (type.name().matches("(?i)[aeiou].*") ? "an " : "a ") + type.name() + " dungeon, seed " + seed + ", " + site.levels() + " level(s), in " + ms + " ms. Building "
                + bp.blockCount() + " blocks, the first level " + site.top() + " down, a " + site.style()
                + " tower 6 blocks south of you.");
        DungeonPlan plan = built.plan();
        Builds.Placed placed = new Builds.Placed(level, site, built);
        long started = System.currentTimeMillis();
        Builds.build(player.getUUID(), placed, bp,
                pct -> say(src, "Building... " + pct),
                count -> {
                    if (count < 0) {
                        say(src, "Build stopped.");
                    } else {
                        say(src, "Built: " + count + " blocks changed in "
                                + (System.currentTimeMillis() - started) / 1000 + " s. "
                                + "/crawlspace goto 1 visits the first level.");
                        CrawlState.of(level).addBuilt(site); // so its triggers are found after a restart
                        CrawlSpace.LOGGER.info("CrawlSpace built seed {} at {} ({} levels, first {} down, {} tower, {} blocks)",
                                seed, origin, plan.levels().size(), plan.top(), site.style(), count);
                    }
                });
    }

    /**
     * The ground over a dungeon's footprint, relative to its origin, for
     * planning off the server thread. Columns in loaded chunks are read from
     * the world (the lower of OCEAN_FLOOR and MOTION_BLOCKING_NO_LEAVES, as
     * {@link #ground} does); columns in chunks that are not loaded are the
     * generator's estimate, sampled every 8 blocks as worldgen does, so a build
     * never loads or generates a chunk to look at it.
     */
    static final class Ground {
        private static final int R = LevelPlan.RADIUS;
        private static final int SIDE = 2 * R + 1;
        private static final int UNKNOWN = Integer.MIN_VALUE;
        private final int[] known = new int[SIDE * SIDE];
        private final ServerLevel level;
        private final BlockPos origin;
        private final java.util.Map<Long, Integer> estimates = new java.util.HashMap<>();

        private Ground(ServerLevel level, BlockPos origin) {
            this.level = level;
            this.origin = origin;
        }

        /** On the server thread. */
        static Ground snapshot(ServerLevel level, BlockPos origin) {
            Ground g = new Ground(level, origin);
            java.util.Arrays.fill(g.known, UNKNOWN);
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    int x = origin.getX() + dx;
                    int z = origin.getZ() + dz;
                    net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    if (chunk != null) {
                        g.known[(dx + R) * SIDE + dz + R] = Math.min(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15),
                                chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15)) + 1;
                    }
                }
            }
            return g;
        }

        /** The ground at (dx, dz) from the origin, relative to the origin's height. On the planning thread. */
        int at(int dx, int dz) {
            if (Math.abs(dx) <= R && Math.abs(dz) <= R) {
                int k = known[(dx + R) * SIDE + dz + R];
                if (k != UNKNOWN) {
                    return k - origin.getY();
                }
            }
            int lo = Integer.MAX_VALUE;
            int gx = Math.floorDiv(dx, 8) * 8;
            int gz = Math.floorDiv(dz, 8) * 8;
            for (int sx = gx; sx <= gx + 8; sx += 8) {
                for (int sz = gz; sz <= gz + 8; sz += 8) {
                    final int fx = origin.getX() + sx;
                    final int fz = origin.getZ() + sz;
                    lo = Math.min(lo, estimates.computeIfAbsent(((long) sx << 32) ^ (sz & 0xffffffffL),
                            k -> level.getChunkSource().getGenerator().getBaseHeight(fx, fz, Heightmap.Types.OCEAN_FLOOR_WG,
                                    level, level.getChunkSource().randomState())));
                }
            }
            return lo - origin.getY();
        }
    }

    /**
     * Where the ground is: the lower of two heightmaps, because OCEAN_FLOOR
     * counts treetops as ground and MOTION_BLOCKING_NO_LEAVES counts the top of
     * the sea.
     *
     * <p>The chunk is loaded first. {@code Level.getHeight} answers the world's
     * minimum Y for a chunk that is not loaded, and a footprint read that way
     * looks bottomless: a build just after a teleport was refused on a coast
     * because most of it was still loading.</p>
     */
    static int ground(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return Math.min(level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z),
                level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
    }

    private static int go(CommandContext<CommandSourceStack> ctx, int index) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        Builds.Placed last = current(player);
        if (last == null) {
            fail(src, "You are not in a dungeon, and have not built one since the server started. "
                    + "/locate structure crawlspace:dungeon finds one; /crawlspace build makes one.");
            return 0;
        }
        DungeonPlan plan = last.plan();
        if (index > plan.levels().size()) {
            fail(src, "That dungeon has " + plan.levels().size() + " level(s).");
            return 0;
        }
        BlockPos o = last.origin();
        double x;
        double y;
        double z;
        if (index == 0) {
            x = o.getX() + 0.5;
            y = o.getY() + 1;
            z = o.getZ() - 5.5; // outside the tower door
        } else {
            LevelPlan level = plan.levels().get(index - 1);
            int[] s = level.stairsUp.get(0);
            x = o.getX() + s[0] + 2.5; // beside the stair well, in the clear ring round it
            y = o.getY() + Blueprinter.floorY(plan, index - 1) + level.height(s[0] + 2, s[1]);
            z = o.getZ() + s[1] + 0.5;
        }
        player.teleportTo(last.level(), x, y, z, player.getYRot(), player.getXRot());
        say(src, index == 0 ? "At the tower." : "Level " + index + ": " + plan.levels().get(index - 1).theme.name() + ".");
        return 1;
    }

    /** The dungeon you are standing in (generated, or built by anybody, even before a restart), else the last one you built. */
    private static Builds.Placed current(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        return Dungeons.any(level, player.blockPosition())
                .map(site -> new Builds.Placed(level, site, site.built()))
                .orElse(Builds.last(player.getUUID()));
    }

    private static int tour(CommandContext<CommandSourceStack> ctx, int index, String what) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        Builds.Placed last = current(player);
        if (last == null || index < 1 || index > last.plan().levels().size()) {
            fail(src, last == null ? "No build yet this session." : "That dungeon has levels 1 to " + last.plan().levels().size() + ".");
            return 0;
        }
        LevelPlan level = last.plan().levels().get(index - 1);
        double[] spot = spotFor(level, last, what);
        if (spot == null) {
            fail(src, "No " + what + " on level " + index + ". Try one of: " + String.join(", ", Tour.KINDS));
            return 0;
        }
        BlockPos o = last.origin();
        int cx = (int) Math.floor(spot[0]);
        int cz = (int) Math.floor(spot[1]);
        double y = o.getY() + Blueprinter.floorY(last.plan(), index - 1) + level.height(cx, cz);
        player.teleportTo(last.level(), o.getX() + spot[0], y, o.getZ() + spot[1], (float) spot[2], 0f);
        say(src, "Level " + index + ", " + what + ".");
        return 1;
    }

    /** Where {@code what} is on a level: {x, z, yaw} in dungeon coordinates, or null. */
    private static double[] spotFor(LevelPlan level, Builds.Placed last, String what) {
        return switch (what) {
            case "lever", "trap", "pit", "decoy", "secretdoor", "locked", "portcullis", "droptrap", "winch", "oneway", "onewaydoor", "vault", "ice", "numbered", "teleport", "survival", "cube", "tokenvault", "tokens", "objective" -> Tour.findTrigger(level, last.built().blueprint(), what);
            case "window" -> Tour.findWindow(level, last.built().blueprint());
            case "arena" -> Tour.findArena(level, last.built().blueprint());
            case "altar" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.ALTAR);
            case "rumours" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.RUMOURS);
            case "tell" -> Tour.findPart(level, last.built().blueprint(), p -> p.name().startsWith("TELL_"));
            case "preview" -> Tour.findPart(level, last.built().blueprint(),
                    p -> p.name().startsWith("PREVIEW_") && p != com.sablednah.crawlspace.build.Part.PREVIEW_SKULL);
            case "forbidden" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.FORBIDDEN);
            case "tomb" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.OBJ_TOMB);
            case "relic" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.OBJ_RELIC);
            case "corrupt" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.OBJ_CORRUPT);
            // The idol is a statue now (planner 25): its room's objective is the place.
            case "idol" -> Tour.findTrigger(level, last.built().blueprint(), "objective");
            case "exitframe" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.EXIT_FRAME);
            case "bossaltar" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.BOSS_ALTAR);
            case "lairdoor" -> Tour.findPart(level, last.built().blueprint(), com.sablednah.crawlspace.build.Part.PREVIEW_LAIR);
            default -> Tour.find(level, what, level.index * 31L + System.nanoTime() % 7);
        };
    }

    /**
     * Outside a doorway of the room that holds {@code what}, facing in: for
     * testing what happens as you enter (a survival room sealing, the pit's
     * guardian, a room waking). Stands back along the corridor until out of the
     * room's wake range where the corridor allows (Sable, 2026-10-13).
     */
    private static int gotoDoor(CommandContext<CommandSourceStack> ctx, int index, String what) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        Builds.Placed last = current(player);
        if (last == null || index < 1 || index > last.plan().levels().size()) {
            fail(src, last == null ? "No build yet this session." : "That dungeon has levels 1 to " + last.plan().levels().size() + ".");
            return 0;
        }
        LevelPlan level = last.plan().levels().get(index - 1);
        double[] spot = spotFor(level, last, what);
        int region = spot == null ? -1 : level.region((int) Math.floor(spot[0]), (int) Math.floor(spot[1]));
        com.sablednah.crawlspace.plan.Room room = region < 0 ? null : level.room(region);
        if (room == null) {
            fail(src, spot == null ? "No " + what + " on level " + index + "." : "The " + what + " on level " + index + " is not in a room.");
            return 0;
        }
        // The room's waking points, to stand back from.
        java.util.List<int[]> wakes = new java.util.ArrayList<>();
        for (com.sablednah.crawlspace.build.Trigger t : last.built().blueprint().triggers()) {
            if (t.level() == index - 1 && t.kind().isEncounter() && level.region(t.x(), t.z()) == region) {
                wakes.add(new int[] {t.x(), t.z()});
            }
        }
        double[] best = null;
        int bestScore = -1;
        for (com.sablednah.crawlspace.plan.Link l : level.links) {
            if (l.kind == com.sablednah.crawlspace.plan.LinkKind.SECRET) {
                continue;
            }
            int[] door = l.a == room ? l.doorA : l.b == room ? l.doorB : null;
            if (door == null) {
                continue;
            }
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int ox = door[0] + d[0];
                int oz = door[1] + d[1];
                if (!level.cell(ox, oz).isWalkable() || level.region(ox, oz) == region) {
                    continue;
                }
                // Out along the corridor while it runs straight, until nothing in the room is within wake range.
                int sx = ox;
                int sz = oz;
                int score = 0;
                for (int k = 1; k <= 14; k++) {
                    int nx = door[0] + d[0] * k;
                    int nz = door[1] + d[1] * k;
                    if (!level.cell(nx, nz).isWalkable() || level.region(nx, nz) == region) {
                        break;
                    }
                    sx = nx;
                    sz = nz;
                    score = k;
                    boolean clear = true;
                    for (int[] w : wakes) {
                        clear &= Math.max(Math.abs(w[0] - nx), Math.abs(w[1] - nz)) > 11;
                    }
                    if (clear && k >= 2) {
                        score = 100 + k;
                        break;
                    }
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = new double[] {sx + 0.5, sz + 0.5, Math.toDegrees(Math.atan2(d[0], -d[1]))};
                }
            }
        }
        if (best == null) {
            fail(src, "The room with the " + what + " on level " + index + " has no doorway to stand at.");
            return 0;
        }
        BlockPos o = last.origin();
        int bx = (int) Math.floor(best[0]);
        int bz = (int) Math.floor(best[1]);
        double y = o.getY() + Blueprinter.floorY(last.plan(), index - 1) + level.height(bx, bz);
        player.teleportTo(last.level(), o.getX() + best[0], y, o.getZ() + best[1], (float) best[2], 0f);
        say(src, "Level " + index + ", outside the " + what + "'s door" + (bestScore >= 100 ? "." : ": the corridor turns, so the room may already be awake."));
        return 1;
    }

    /**
     * Audits the shell of the dungeon you are in against the world: every
     * protected position whose block is not the one the palette puts there,
     * grouped by what is there instead. That is what worldgen or anything else
     * did to it afterwards (another structure, a feature from a neighbouring
     * chunk, a mod), and each such block is a gap protection cannot hold.
     * Unloaded chunks are counted, not loaded.
     */
    private static int breaches(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer player = src.getPlayerOrException();
        ServerLevel level = (ServerLevel) player.level();
        Site site = Dungeons.any(level, player.blockPosition()).orElse(null);
        if (site == null) {
            fail(src, "You are not in a dungeon's footprint.");
            return 0;
        }
        if (site.planner() != Site.PLANNER_VERSION) {
            say(src, "This dungeon was planned by planner " + site.planner() + "; this version's is " + Site.PLANNER_VERSION
                    + ". Its blueprint no longer matches what is in the world, so it is not protected, and this audit"
                    + " would only measure the difference.");
            return 0;
        }
        Site.Built built = site.built();
        BlockPos o = site.origin();
        CrawlState state = CrawlState.of(level);
        java.util.Map<String, Integer> found = new java.util.TreeMap<>();
        java.util.Map<String, BlockPos> example = new java.util.HashMap<>();
        int[] counts = new int[3]; // shell checked, mismatched, unloaded
        built.blueprint().forEachColumn(col -> {
            int[] codes = col.codes();
            for (int i = 0; i < codes.length; i++) {
                if (codes[i] == 0) {
                    continue;
                }
                com.sablednah.crawlspace.build.Part part = com.sablednah.crawlspace.build.Blueprint.part(codes[i]);
                if (!part.shell() || part.mayBeMissing()) {
                    continue;
                }
                BlockPos p = o.offset(col.x(), col.y0() + i, col.z());
                if (!level.isLoaded(p)) {
                    counts[2]++;
                    continue;
                }
                if (part == com.sablednah.crawlspace.build.Part.SECRET_WALL && state.hasFired(p)) {
                    continue;
                }
                counts[0]++;
                net.minecraft.world.level.block.state.BlockState now = level.getBlockState(p);
                if (now.getBlock() != site.state(built, codes[i], p).getBlock()) {
                    counts[1]++;
                    String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(now.getBlock()).toString()
                            + " (in " + part.name().toLowerCase() + ")";
                    found.merge(name, 1, Integer::sum);
                    example.putIfAbsent(name, p);
                }
            }
        });
        StringBuilder b = new StringBuilder("Shell blocks checked: " + counts[0] + ", not the dungeon's: " + counts[1]
                + (counts[2] > 0 ? ", in unloaded chunks: " + counts[2] : "") + ".");
        found.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(12)
                .forEach(e -> b.append("\n  ").append(e.getValue()).append(" x ").append(e.getKey())
                        .append(", e.g. at ").append(example.get(e.getKey()).toShortString()));
        say(src, b.toString());
        return counts[1];
    }

    /** Springs a trap of a kind where you stand in a dungeon: to try one without finding it. */
    private static int trap(CommandContext<CommandSourceStack> ctx, String kind) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        com.sablednah.crawlspace.build.Trigger.Kind k;
        try {
            k = com.sablednah.crawlspace.build.Trigger.Kind.valueOf(kind.toUpperCase());
            com.sablednah.crawlspace.plan.TrapKind.valueOf(k.name());
        } catch (IllegalArgumentException e) {
            fail(src, "No trap called " + kind + ".");
            return 0;
        }
        if (!Triggers.springHere(src.getLevel(), src.getPlayerOrException(), k)) {
            fail(src, "Stand inside a dungeon to spring one.");
            return 0;
        }
        return 1;
    }

    /** A boss and its pack, or an elite, where you stand: to try them without finding their lair. */
    private static int summon(CommandContext<CommandSourceStack> ctx, String theme, int which, int depth) {
        CommandSourceStack src = ctx.getSource();
        BlockPos at = BlockPos.containing(src.getPosition());
        String made = Bestiary.summon(src.getLevel(), at, theme, which, depth);
        if (made == null) {
            fail(src, theme == null ? "Could not make an elite here." : "No boss " + which + " for " + theme + ": it has "
                    + Bestiary.bossCount(theme) + " (from 0). Themes: Crypt, Sunken Halls, Old Mines, Caverns, Deep Halls.");
            return 0;
        }
        say(src, "Summoned " + made + ".");
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        Builds.Placed last = current(src.getPlayerOrException());
        if (last == null) {
            say(src, "No build yet this session.");
            return 0;
        }
        DungeonTypes.Type type = DungeonTypes.type(last.site().type());
        StringBuilder b = new StringBuilder((type != null ? type.name() : last.site().type()) + " dungeon, seed " + last.plan().seed()
                + ", tower at " + last.origin().toShortString() + ".");
        for (LevelPlan l : last.plan().levels()) {
            b.append("\n  ").append(l.index + 1).append(": ").append(l.theme.name())
                    .append(l.feeling == com.sablednah.crawlspace.plan.Feeling.NONE ? "" : " (" + l.feeling.name().toLowerCase() + ")").append(", ")
                    .append(l.rooms.size()).append(" rooms, ").append(l.stairsDown.size()).append(" stair(s) down, ")
                    .append(l.pits.size()).append(" pit(s)");
        }
        // The level you are standing on: its encounters and traps, woken and sprung.
        ServerPlayer player = src.getPlayerOrException();
        BlockPos o = last.origin();
        int py = player.blockPosition().getY() - o.getY();
        for (int li = 0; li < last.plan().levels().size(); li++) {
            int fy = Blueprinter.floorY(last.plan(), li);
            if (py < fy - 4 || py > fy + 8) {
                continue;
            }
            CrawlState state = CrawlState.of(last.level());
            int enc = 0;
            int woken = 0;
            int traps = 0;
            int sprung = 0;
            double nearest = Double.MAX_VALUE;
            for (com.sablednah.crawlspace.build.Trigger t : last.built().blueprint().triggers()) {
                if (t.level() != li) {
                    continue;
                }
                BlockPos p = o.offset(t.x(), t.y(), t.z());
                boolean fired = state.hasFired(p);
                if (t.kind().isEncounter()) {
                    enc++;
                    woken += fired ? 1 : 0;
                    if (!fired) {
                        nearest = Math.min(nearest, Math.sqrt(p.distToCenterSqr(player.position())));
                    }
                } else if (t.kind().isTrap()) {
                    traps++;
                    sprung += fired ? 1 : 0;
                }
            }
            b.setLength(0);
            b.append("You are on level ").append(li + 1).append(": ").append(woken).append(" of ").append(enc)
                    .append(" rooms awake, ").append(sprung).append(" of ").append(traps).append(" traps sprung");
            if (nearest < Double.MAX_VALUE) {
                b.append(", the nearest sleeping room ").append((int) nearest).append(" blocks away");
            }
            say(src, b.append('.').toString());
        }
        return 1;
    }

    /**
     * Everything on every level of the dungeon you are in, for finding one with
     * a given room in it (Sable, 2026-10-12). Each entry is a link to
     * /crawlspace goto where goto knows the thing.
     */
    private static int infoFull(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        Builds.Placed last = current(src.getPlayerOrException());
        if (last == null) {
            fail(src, "You are not in a dungeon, and have not built one since the server started. "
                    + "/locate structure crawlspace:dungeon finds one.");
            return 0;
        }
        DungeonPlan plan = last.plan();
        String heroic = Heroic.traits(last.level(), last.site());
        say(src, "Seed " + plan.seed() + ", tower at " + last.origin().toShortString() + ", " + plan.levels().size() + " level(s)"
                + (heroic == null ? "" : ", heroic: " + heroic) + ". Click an entry to go there.");
        for (LevelPlan l : plan.levels()) {
            int n = l.index + 1;
            net.minecraft.network.chat.MutableComponent line = Component.literal(n + ": ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(l.theme.name() + (l.feeling == com.sablednah.crawlspace.plan.Feeling.NONE ? ""
                            : " (" + l.feeling.name().toLowerCase(java.util.Locale.ROOT) + ")")).withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" - " + l.rooms.size() + " rooms, " + l.stairsDown.size() + " stair(s) down, "
                            + l.pits.size() + " pit(s)").withStyle(ChatFormatting.GRAY));
            src.sendSystemMessage(line);
            java.util.List<Component> items = new java.util.ArrayList<>();
            // Rooms by role, the ordinary ones left out.
            java.util.Map<com.sablednah.crawlspace.plan.Role, Integer> roles = new java.util.EnumMap<>(com.sablednah.crawlspace.plan.Role.class);
            for (com.sablednah.crawlspace.plan.Room r : l.rooms) {
                roles.merge(r.role, 1, Integer::sum);
            }
            for (var e : roles.entrySet()) {
                String word = switch (e.getKey()) {
                    case LAIR -> "lair";
                    case HALL -> "hall";
                    case GUARD -> "guard";
                    case TREASURE -> "treasure";
                    case SECRET -> "secret";
                    case SHRINE -> "shrine";
                    case KEY -> "key";
                    case PUZZLE -> "puzzle";
                    default -> null;
                };
                if (word == null && e.getKey() != com.sablednah.crawlspace.plan.Role.FALSE_LAIR) {
                    continue; // entry, exit and plain rooms; the objective is listed from its trigger
                }
                String name = e.getKey().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
                items.add(entry(n, word,
                        (e.getValue() > 1 ? e.getValue() + " " : "") + name + (e.getValue() > 1 ? "s" : ""), null));
            }
            // What the blueprint put there.
            java.util.Map<com.sablednah.crawlspace.build.Trigger.Kind, Integer> kinds = new java.util.EnumMap<>(com.sablednah.crawlspace.build.Trigger.Kind.class);
            int traps = 0;
            java.util.Map<String, Integer> trapKinds = new java.util.TreeMap<>();
            for (com.sablednah.crawlspace.build.Trigger t : last.built().blueprint().triggers()) {
                if (t.level() != l.index) {
                    continue;
                }
                if (t.kind() == com.sablednah.crawlspace.build.Trigger.Kind.OBJECTIVE) {
                    items.add(0, entry(n, "objective", "OBJECTIVE: " + ObjectiveRooms.describe(t), ObjectiveRooms.jobText(t)));
                    continue;
                }
                if (t.kind() == com.sablednah.crawlspace.build.Trigger.Kind.BOSS) {
                    boolean altar = Altars.sleeps(last.site(), t);
                    boolean prisoner = Prisoners.keeps(last.site(), t);
                    boolean asleep = Sleepers.sleeps(last.site(), t);
                    items.add(entry(n, altar ? "bossaltar" : "lair", "boss" + (altar ? " (waits at an altar)" : "")
                            + (asleep ? " (asleep: sneak past it)" : "") + (prisoner ? " + prisoner" : ""), null));
                    continue;
                }
                if (t.kind().isTrap()) {
                    traps++;
                    trapKinds.merge(t.kind().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '), 1, Integer::sum);
                    continue;
                }
                kinds.merge(t.kind(), 1, Integer::sum);
            }
            for (var e : kinds.entrySet()) {
                String word = switch (e.getKey()) {
                    case LEVER -> "lever";
                    case SECRET -> "secretdoor";
                    case PORTCULLIS -> "portcullis";
                    case WINCH -> "winch";
                    case ONEWAY -> "oneway";
                    case VAULT -> "vault";
                    case ICE_BOARD -> "ice";
                    case TELEPORT_MAZE -> "teleport";
                    case SURVIVAL -> "survival";
                    case CUBE -> "cube";
                    case TOKEN_VAULT -> "tokenvault";
                    case TOKENS -> "tokens";
                    case ORDERED -> "numbered";
                    case FORBIDDEN -> "forbidden";
                    case ALTAR -> "altar";
                    case DECOY -> "decoy";
                    default -> null;
                };
                String name = switch (e.getKey()) {
                    case ENCOUNTER -> "monster room";
                    case SECRET -> "secret door";
                    case ONEWAY -> "one-way door";
                    case VAULT -> "vault pedestal";
                    case ICE_BOARD -> "ice board";
                    case TELEPORT_MAZE -> "teleport maze";
                    case SURVIVAL -> "survival room";
                    case CUBE -> "gelatinous cube";
                    case TOKEN_VAULT -> "token vault";
                    case TOKENS -> "token guard room";
                    case ORDERED -> "numbered guard room";
                    case FORBIDDEN -> "forbidden seal";
                    case DECOY_BOSS -> "false boss";
                    case PUZZLE -> "puzzle restart";
                    case PIT_EDGE, TREASURE -> null;
                    default -> e.getKey().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
                };
                if (name == null) {
                    continue;
                }
                items.add(entry(n, word, (e.getValue() > 1 ? e.getValue() + " " : "") + name + (e.getValue() > 1 ? "s" : ""), null));
            }
            if (traps > 0) {
                items.add(entry(n, "trap", traps + " trap" + (traps > 1 ? "s" : "") + " " + trapKinds, null));
            }
            net.minecraft.network.chat.MutableComponent row = Component.literal("   ");
            for (int i = 0; i < items.size(); i++) {
                row.append(i == 0 ? Component.empty() : Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY)).append(items.get(i));
            }
            src.sendSystemMessage(row);
        }
        return 1;
    }

    /** One entry of info full: a link to goto when it knows the thing, with what it is on hover. */
    private static Component entry(int level, String gotoWord, String text, String hover) {
        net.minecraft.network.chat.MutableComponent c = Component.literal(text)
                .withStyle(text.startsWith("OBJECTIVE") ? ChatFormatting.AQUA : gotoWord == null ? ChatFormatting.GRAY : ChatFormatting.WHITE);
        if (gotoWord != null) {
            String cmd = "/crawlspace goto " + level + " " + gotoWord;
            String tip = (hover == null ? "" : hover + "\n") + "Click: " + cmd;
            c.withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, cmd))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.literal(tip))));
        }
        return c;
    }

    private static int undo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        Builds.Undo undo = Builds.takeUndo(src.getPlayerOrException().getUUID());
        if (undo == null) {
            fail(src, "Nothing to undo (or the last build was too big to remember).");
            return 0;
        }
        undo.done = n -> say(src, "Put back " + n + " blocks.");
        Builds.add(undo);
        say(src, "Undoing your last build...");
        return 1;
    }

    /**
     * A stand-in perception check, for testing the hook without an RPG mod:
     * always, never or half the time; off removes it. An RPG mod that
     * registers its own replaces this.
     */
    /** Writes the themes and entrances in force as a datapack to edit, in the world folder. */
    private static int export(CommandContext<CommandSourceStack> ctx) {
        java.nio.file.Path root = ctx.getSource().getServer()
                .getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("crawlspace-export").normalize();
        try {
            int n = ThemeData.export(root);
            say(ctx.getSource(), "Wrote " + n + " files to " + root + ". Edit them, keep only what you change,"
                    + " move the folder into this world's datapacks folder, then /reload: new chunks use it.");
            return n;
        } catch (java.io.IOException e) {
            fail(ctx.getSource(), "Could not write " + root + ": " + e.getMessage());
            return 0;
        }
    }

    private static int perception(CommandContext<CommandSourceStack> ctx, String mode) {
        java.util.Random random = new java.util.Random();
        switch (mode) {
            case "off" -> com.sablednah.crawlspace.api.CrawlSpaceApi.setPerception(null);
            case "always", "never", "half" -> com.sablednah.crawlspace.api.CrawlSpaceApi.setPerception(
                    new com.sablednah.crawlspace.api.Perception() {
                        private boolean roll() {
                            return mode.equals("always") || (mode.equals("half") && random.nextBoolean());
                        }

                        @Override
                        public boolean notices(ServerPlayer player, Hidden what, int depth) {
                            return roll();
                        }

                        @Override
                        public boolean disarms(ServerPlayer player, int depth) {
                            return roll();
                        }

                        @Override
                        public boolean recovers(ServerPlayer player, int depth) {
                            return roll();
                        }
                    });
            default -> {
                fail(ctx.getSource(), "always, never, half or off.");
                return 0;
            }
        }
        say(ctx.getSource(), mode.equals("off") ? "Perception: none (CrawlSpace's hints decide)."
                : "Perception: a stand-in that succeeds " + mode + ". Hints set to AUTO now hide what nobody noticed.");
        return 1;
    }

    private static int cancel(CommandContext<CommandSourceStack> ctx) {
        say(ctx.getSource(), "Stopped " + Builds.cancelAll() + " build(s).");
        return 1;
    }

    private static void say(CommandSourceStack src, String text) {
        src.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    private static void fail(CommandSourceStack src, String text) {
        src.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED));
    }
}
